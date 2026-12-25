package com.officestock.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {

    @Query("SELECT * FROM locations WHERE deletedAt IS NULL ORDER BY level ASC, name ASC")
    fun observeActiveLocations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM products WHERE deletedAt IS NULL ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM stock_balances WHERE quantity > 0")
    fun observePositiveBalances(): Flow<List<StockBalanceEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 500")
    fun observeRecentMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM staff_users ORDER BY active DESC, role ASC, name ASC")
    fun observeStaff(): Flow<List<StaffEntity>>

    @Query(
        """
        SELECT 
          (SELECT COUNT(*) FROM locations WHERE dirty = 1) +
          (SELECT COUNT(*) FROM products WHERE dirty = 1) +
          (SELECT COUNT(*) FROM stock_movements WHERE synced = 0) +
          (SELECT COUNT(*) FROM pending_photos WHERE uploaded = 0)
        """
    )
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM locations WHERE dirty = 1")
    suspend fun getDirtyLocations(): List<LocationEntity>

    @Query("SELECT * FROM products WHERE dirty = 1")
    suspend fun getDirtyProducts(): List<ProductEntity>

    @Query("SELECT * FROM stock_movements WHERE synced = 0 ORDER BY createdAt ASC")
    suspend fun getUnsyncedMovements(): List<StockMovementEntity>

    @Query("SELECT * FROM pending_photos WHERE uploaded = 0")
    suspend fun getPendingPhotos(): List<PendingPhotoEntity>

    @Query("SELECT * FROM locations WHERE id = :id")
    suspend fun getLocationById(id: String): LocationEntity?

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM stock_balances WHERE productId = :productId AND locationId = :locationId")
    suspend fun getBalance(productId: String, locationId: String): StockBalanceEntity?

    @Query("SELECT * FROM stock_balances WHERE quantity > 0")
    suspend fun getAllPositiveBalances(): List<StockBalanceEntity>

    @Query("SELECT * FROM locations WHERE deletedAt IS NULL")
    suspend fun getAllActiveLocations(): List<LocationEntity>

    @Query("SELECT * FROM products WHERE deletedAt IS NULL")
    suspend fun getAllActiveProducts(): List<ProductEntity>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC")
    suspend fun getAllMovements(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocation(location: LocationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocations(locations: List<LocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalance(balance: StockBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBalances(balances: List<StockBalanceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMovements(movements: List<StockMovementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStaff(staff: List<StaffEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingPhoto(photo: PendingPhotoEntity)

    @Query("UPDATE pending_photos SET uploaded = 1 WHERE id = :id")
    suspend fun markPhotoUploaded(id: String)

    @Query("UPDATE locations SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun clearLocationDirtyIfUnchanged(id: String, updatedAt: Long)

    @Query("UPDATE products SET dirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun clearProductDirtyIfUnchanged(id: String, updatedAt: Long)

    @Query("UPDATE stock_movements SET synced = 1 WHERE id IN (:ids)")
    suspend fun markMovementsSynced(ids: List<String>)

    @Query("DELETE FROM locations WHERE dirty = 0")
    suspend fun clearSyncedLocations()

    @Query("DELETE FROM products WHERE dirty = 0")
    suspend fun clearSyncedProducts()

    @Query("DELETE FROM stock_balances")
    suspend fun clearBalances()

    @Query("DELETE FROM staff_users")
    suspend fun clearStaff()

    @Query("DELETE FROM locations")
    suspend fun nukeLocations()

    @Query("DELETE FROM products")
    suspend fun nukeProducts()

    @Query("DELETE FROM stock_movements")
    suspend fun nukeMovements()

    @Query("DELETE FROM pending_photos")
    suspend fun nukePendingPhotos()

    @Transaction
    suspend fun clearAllWorkspaceData() {
        clearBalances()
        nukeMovements()
        nukeProducts()
        nukeLocations()
        clearStaff()
        nukePendingPhotos()
    }

    @Transaction
    suspend fun recordLocalMovement(movement: StockMovementEntity) {
        insertMovement(movement)
        when (movement.type) {
            "IN" -> {
                val locId = movement.toLocationId ?: return
                adjustBalanceInternal(movement.productId, locId, movement.quantityDelta, movement.createdAt)
            }
            "OUT" -> {
                val locId = movement.fromLocationId ?: return
                adjustBalanceInternal(movement.productId, locId, movement.quantityDelta, movement.createdAt)
            }
            "MOVE" -> {
                val fromId = movement.fromLocationId ?: return
                val toId = movement.toLocationId ?: return
                val moved = kotlin.math.abs(movement.quantityDelta)
                adjustBalanceInternal(movement.productId, fromId, -moved, movement.createdAt)
                adjustBalanceInternal(movement.productId, toId, moved, movement.createdAt)
            }
            "ADJUST" -> {
                val locId = movement.toLocationId ?: movement.fromLocationId ?: return
                adjustBalanceInternal(movement.productId, locId, movement.quantityDelta, movement.createdAt)
            }
        }
    }

    private suspend fun adjustBalanceInternal(
        productId: String,
        locationId: String,
        delta: Int,
        timestamp: Long
    ) {
        val current = getBalance(productId, locationId)?.quantity ?: 0
        val next = maxOf(0, current + delta)
        upsertBalance(
            StockBalanceEntity(
                id = "${productId}::${locationId}",
                productId = productId,
                locationId = locationId,
                quantity = next,
                updatedAt = timestamp
            )
        )
    }

    @Transaction
    suspend fun applySyncSnapshot(
        fullSync: Boolean,
        pushedLocations: List<Pair<String, Long>>,
        pushedProducts: List<Pair<String, Long>>,
        pushedMovementIds: List<String>,
        serverLocations: List<LocationEntity>,
        serverProducts: List<ProductEntity>,
        serverBalances: List<StockBalanceEntity>,
        serverMovements: List<StockMovementEntity>,
        serverStaff: List<StaffEntity>
    ) {
        for ((id, updatedAt) in pushedLocations) {
            clearLocationDirtyIfUnchanged(id, updatedAt)
        }
        for ((id, updatedAt) in pushedProducts) {
            clearProductDirtyIfUnchanged(id, updatedAt)
        }
        if (pushedMovementIds.isNotEmpty()) {
            markMovementsSynced(pushedMovementIds)
        }

        if (fullSync) {
            clearSyncedLocations()
            clearSyncedProducts()
            clearBalances()
        }

        // Preserve any dirty local edits that occurred while the sync request was in flight
        val dirtyLocIds = getDirtyLocations().map { it.id }.toSet()
        val locToInsert = serverLocations.filterNot { it.id in dirtyLocIds }
        if (locToInsert.isNotEmpty()) upsertLocations(locToInsert)

        val dirtyProdIds = getDirtyProducts().map { it.id }.toSet()
        val prodToInsert = serverProducts.filterNot { it.id in dirtyProdIds }
        if (prodToInsert.isNotEmpty()) upsertProducts(prodToInsert)

        if (serverBalances.isNotEmpty()) {
            upsertBalances(serverBalances)
        }

        // Re-apply any brand-new unsynced movements created while sync was in-flight
        val remainingUnsynced = getUnsyncedMovements()
        for (pendingMov in remainingUnsynced) {
            when (pendingMov.type) {
                "IN" -> pendingMov.toLocationId?.let {
                    adjustBalanceInternal(pendingMov.productId, it, pendingMov.quantityDelta, pendingMov.createdAt)
                }
                "OUT" -> pendingMov.fromLocationId?.let {
                    adjustBalanceInternal(pendingMov.productId, it, pendingMov.quantityDelta, pendingMov.createdAt)
                }
                "MOVE" -> {
                    val fromId = pendingMov.fromLocationId
                    val toId = pendingMov.toLocationId
                    if (fromId != null && toId != null) {
                        val qty = kotlin.math.abs(pendingMov.quantityDelta)
                        adjustBalanceInternal(pendingMov.productId, fromId, -qty, pendingMov.createdAt)
                        adjustBalanceInternal(pendingMov.productId, toId, qty, pendingMov.createdAt)
                    }
                }
                "ADJUST" -> {
                    val locId = pendingMov.toLocationId ?: pendingMov.fromLocationId
                    if (locId != null) {
                        adjustBalanceInternal(pendingMov.productId, locId, pendingMov.quantityDelta, pendingMov.createdAt)
                    }
                }
            }
        }

        if (serverMovements.isNotEmpty()) {
            upsertMovements(serverMovements)
        }

        clearStaff()
        if (serverStaff.isNotEmpty()) {
            upsertStaff(serverStaff)
        }
    }
}
