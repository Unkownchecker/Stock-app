package com.officestock.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "locations",
    indices = [Index("parentId"), Index("qrCode"), Index("deletedAt")]
)
data class LocationEntity(
    @PrimaryKey val id: String,
    val parentId: String?,
    val level: String, // ZONE | RACK | BIN
    val name: String,
    val code: String,
    val qrCode: String,
    val notes: String,
    val photoId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val dirty: Boolean = false
)

@Entity(
    tableName = "products",
    indices = [Index("barcode"), Index("sku"), Index("deletedAt")]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val barcode: String,
    val category: String,
    val unit: String,
    val minQuantity: Int,
    val notes: String,
    val photoId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val dirty: Boolean = false
)

@Entity(
    tableName = "stock_balances",
    indices = [Index("productId"), Index("locationId")]
)
data class StockBalanceEntity(
    @PrimaryKey val id: String, // "${productId}::${locationId}"
    val productId: String,
    val locationId: String,
    val quantity: Int,
    val updatedAt: Long
)

@Entity(
    tableName = "stock_movements",
    indices = [Index("productId"), Index("createdAt"), Index("synced")]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val productName: String,
    val type: String, // IN | OUT | MOVE | ADJUST
    val quantityDelta: Int,
    val fromLocationId: String?,
    val fromLocationLabel: String,
    val toLocationId: String?,
    val toLocationLabel: String,
    val reason: String,
    val staffId: String,
    val staffName: String,
    val createdAt: Long,
    val synced: Boolean = false
)

@Entity(tableName = "staff_users")
data class StaffEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val hasPin: Boolean,
    val active: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "pending_photos")
data class PendingPhotoEntity(
    @PrimaryKey val id: String,
    val mimeType: String,
    val localPath: String,
    val uploaded: Boolean = false,
    val createdAt: Long
)
