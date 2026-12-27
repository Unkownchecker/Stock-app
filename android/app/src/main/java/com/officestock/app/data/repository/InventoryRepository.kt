package com.officestock.app.data.repository

import android.content.Context
import android.os.Build
import com.officestock.app.data.local.AppDatabase
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.PendingPhotoEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.local.SessionPrefs
import com.officestock.app.data.local.SessionState
import com.officestock.app.data.local.StaffEntity
import com.officestock.app.data.local.StockBalanceEntity
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.remote.ApiException
import com.officestock.app.data.remote.AuthStaffResponse
import com.officestock.app.data.remote.AuthStatusResponse
import com.officestock.app.data.remote.CloudApiClient
import com.officestock.app.data.remote.RemoteLocation
import com.officestock.app.data.remote.RemoteMovement
import com.officestock.app.data.remote.RemoteProduct
import com.officestock.app.data.remote.RemoteStaff
import com.officestock.app.data.remote.SyncRequest
import com.officestock.app.util.PhotoUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class InventoryRepository(private val context: Context) {
    private val db = AppDatabase.getInstance(context)
    private val dao = db.inventoryDao()
    private val api = CloudApiClient()
    val sessionPrefs = SessionPrefs(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val inFlightPhotoDownloads = mutableSetOf<String>()

    private val _syncStatus = MutableStateFlow(SyncStatusUi(lastSyncAt = sessionPrefs.state.value.lastSyncAt))
    val syncStatus: StateFlow<SyncStatusUi> = _syncStatus.asStateFlow()

    val sessionState: StateFlow<SessionState> = sessionPrefs.state
    val rawLocations: Flow<List<LocationEntity>> = dao.observeActiveLocations()
    val rawProducts: Flow<List<ProductEntity>> = dao.observeActiveProducts()
    val rawBalances: Flow<List<StockBalanceEntity>> = dao.observePositiveBalances()
    val movements: Flow<List<StockMovementEntity>> = dao.observeRecentMovements()
    val staffList: Flow<List<StaffEntity>> = dao.observeStaff()

    val locationsWithPath: Flow<List<LocationWithPath>> = combine(
        rawLocations,
        rawBalances,
        rawProducts
    ) { locs, bals, prods ->
        val activeProdIds = prods.map { it.id }.toSet()
        StockDomainHelper.enrichLocations(locs, bals, activeProdIds)
    }

    val productsWithStock: Flow<List<ProductWithStock>> = combine(
        rawProducts,
        rawLocations,
        rawBalances
    ) { prods, locs, bals ->
        StockDomainHelper.enrichProducts(prods, locs, bals)
    }

    init {
        scope.launch {
            dao.observePendingCount().collect { count ->
                _syncStatus.value = _syncStatus.value.copy(pendingCount = count)
            }
        }
    }

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    suspend fun verifyConnection(serverUrl: String, officeKey: String): AuthStatusResponse {
        api.checkHealth(serverUrl)
        val status = api.getAuthStatus(serverUrl, officeKey)
        sessionPrefs.saveConnection(serverUrl, officeKey)
        return status
    }

    suspend fun fetchPublicStaff(serverUrl: String, officeKey: String): AuthStaffResponse {
        return api.getPublicStaff(serverUrl, officeKey)
    }

    suspend fun bootstrapAdmin(
        serverUrl: String,
        officeKey: String,
        adminName: String,
        officeName: String,
        pin: String,
        allowPinlessStaff: Boolean
    ) {
        val resp = api.bootstrapAdmin(
            baseUrl = serverUrl,
            officeKey = officeKey,
            adminName = adminName,
            officeName = officeName,
            pin = pin,
            allowPinlessStaff = allowPinlessStaff,
            deviceName = deviceName()
        )
        sessionPrefs.saveConnection(serverUrl, officeKey)
        sessionPrefs.saveSession(
            authToken = resp.token,
            staffId = resp.staff.id,
            staffName = resp.staff.name,
            staffRole = resp.staff.role,
            officeName = resp.officeName,
            allowPinlessStaff = resp.allowPinlessStaff
        )
        syncNow(forceFull = true)
    }

    suspend fun loginStaff(staffId: String, pin: String?) {
        val s = sessionPrefs.state.value
        val resp = api.login(
            baseUrl = s.serverUrl,
            officeKey = s.officeAccessKey,
            staffId = staffId,
            pin = pin,
            deviceName = deviceName()
        )
        sessionPrefs.saveSession(
            authToken = resp.token,
            staffId = resp.staff.id,
            staffName = resp.staff.name,
            staffRole = resp.staff.role,
            officeName = resp.officeName,
            allowPinlessStaff = resp.allowPinlessStaff
        )
        syncNow(forceFull = s.lastSyncAt == 0L)
    }

    suspend fun switchStaffLogout() {
        val s = sessionPrefs.state.value
        if (s.authToken.isNotBlank() && s.serverUrl.isNotBlank()) {
            api.logout(s.serverUrl, s.authToken)
        }
        sessionPrefs.clearSessionOnly()
    }

    suspend fun disconnectWorkspace() {
        val s = sessionPrefs.state.value
        if (s.authToken.isNotBlank() && s.serverUrl.isNotBlank()) {
            api.logout(s.serverUrl, s.authToken)
        }
        dao.clearAllWorkspaceData()
        sessionPrefs.resetAll()
        _syncStatus.value = SyncStatusUi()
    }

    fun triggerBackgroundSync() {
        scope.launch {
            runCatching { syncNow(forceFull = false) }
        }
    }

    suspend fun syncNow(forceFull: Boolean = false): Result<Unit> = syncMutex.withLock {
        val session = sessionPrefs.state.value
        if (!session.isLoggedIn) {
            return Result.failure(IllegalStateException("Not logged in"))
        }

        _syncStatus.value = _syncStatus.value.copy(syncing = true, lastError = null, lastWarning = null)
        return try {
            // 1. Upload pending photos first so products/locations referencing them render on other phones
            val pendingPhotos = dao.getPendingPhotos()
            for (photo in pendingPhotos) {
                val file = File(photo.localPath)
                if (file.exists()) {
                    api.uploadPhoto(
                        baseUrl = session.serverUrl,
                        token = session.authToken,
                        photoId = photo.id,
                        mimeType = photo.mimeType,
                        bytes = file.readBytes()
                    )
                }
                dao.markPhotoUploaded(photo.id)
            }

            // 2. Gather dirty local records and unsynced stock movements
            val dirtyLocs = dao.getDirtyLocations()
            val dirtyProds = dao.getDirtyProducts()
            val unsyncedMovs = dao.getUnsyncedMovements()

            val since = if (forceFull || session.lastSyncAt <= 0L) 0L else maxOf(0L, session.lastSyncAt - 1000L)
            val req = SyncRequest(
                since = since,
                locations = dirtyLocs.map {
                    RemoteLocation(
                        id = it.id,
                        parentId = it.parentId,
                        level = it.level,
                        name = it.name,
                        code = it.code,
                        qrCode = it.qrCode,
                        notes = it.notes,
                        photoId = it.photoId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt
                    )
                },
                products = dirtyProds.map {
                    RemoteProduct(
                        id = it.id,
                        name = it.name,
                        sku = it.sku,
                        barcode = it.barcode,
                        category = it.category,
                        unit = it.unit,
                        minQuantity = it.minQuantity,
                        notes = it.notes,
                        photoId = it.photoId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt
                    )
                },
                movements = unsyncedMovs.map {
                    RemoteMovement(
                        id = it.id,
                        productId = it.productId,
                        productName = it.productName,
                        type = it.type,
                        quantityDelta = it.quantityDelta,
                        fromLocationId = it.fromLocationId,
                        fromLocationLabel = it.fromLocationLabel,
                        toLocationId = it.toLocationId,
                        toLocationLabel = it.toLocationLabel,
                        reason = it.reason,
                        staffId = it.staffId,
                        staffName = it.staffName,
                        createdAt = it.createdAt
                    )
                }
            )

            val resp = api.sync(session.serverUrl, session.authToken, req)
            val warning = resp.ack?.movements?.firstOrNull { !it.warning.isNullOrBlank() }?.warning

            dao.applySyncSnapshot(
                fullSync = resp.fullSync,
                pushedLocations = dirtyLocs.map { it.id to it.updatedAt },
                pushedProducts = dirtyProds.map { it.id to it.updatedAt },
                pushedMovementIds = unsyncedMovs.map { it.id },
                serverLocations = resp.locations.map {
                    LocationEntity(
                        id = it.id,
                        parentId = it.parentId,
                        level = it.level,
                        name = it.name,
                        code = it.code,
                        qrCode = it.qrCode,
                        notes = it.notes,
                        photoId = it.photoId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                        dirty = false
                    )
                },
                serverProducts = resp.products.map {
                    ProductEntity(
                        id = it.id,
                        name = it.name,
                        sku = it.sku,
                        barcode = it.barcode,
                        category = it.category,
                        unit = it.unit,
                        minQuantity = it.minQuantity,
                        notes = it.notes,
                        photoId = it.photoId,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt,
                        deletedAt = it.deletedAt,
                        dirty = false
                    )
                },
                serverBalances = resp.balances.map {
                    StockBalanceEntity(
                        id = it.id,
                        productId = it.productId,
                        locationId = it.locationId,
                        quantity = it.quantity,
                        updatedAt = it.updatedAt
                    )
                },
                serverMovements = resp.movements.map {
                    StockMovementEntity(
                        id = it.id,
                        productId = it.productId,
                        productName = it.productName,
                        type = it.type,
                        quantityDelta = it.quantityDelta,
                        fromLocationId = it.fromLocationId,
                        fromLocationLabel = it.fromLocationLabel,
                        toLocationId = it.toLocationId,
                        toLocationLabel = it.toLocationLabel,
                        reason = it.reason,
                        staffId = it.staffId,
                        staffName = it.staffName,
                        createdAt = it.createdAt,
                        synced = true
                    )
                },
                serverStaff = resp.staff.map {
                    StaffEntity(
                        id = it.id,
                        name = it.name,
                        role = it.role,
                        hasPin = it.hasPin,
                        active = it.active,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                }
            )

            sessionPrefs.updateOfficeSettings(
                officeName = resp.officeSettings.officeName,
                allowPinlessStaff = resp.officeSettings.allowPinlessStaff
            )
            sessionPrefs.updateLastSyncAt(resp.serverTime)
            _syncStatus.value = _syncStatus.value.copy(
                syncing = false,
                lastSyncAt = resp.serverTime,
                lastError = null,
                lastWarning = warning
            )
            Result.success(Unit)
        } catch (e: ApiException) {
            if (e.statusCode == 401) {
                sessionPrefs.clearSessionOnly()
            }
            _syncStatus.value = _syncStatus.value.copy(syncing = false, lastError = e.message)
            Result.failure(e)
        } catch (e: Exception) {
            _syncStatus.value = _syncStatus.value.copy(
                syncing = false,
                lastError = "Offline or sync failed: ${e.message ?: "Check connection"}"
            )
            Result.failure(e)
        }
    }

    suspend fun queuePhotoForUpload(photoId: String, file: File) {
        dao.insertPendingPhoto(
            PendingPhotoEntity(
                id = photoId,
                mimeType = "image/jpeg",
                localPath = file.absolutePath,
                uploaded = false,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun ensureLocalPhoto(photoId: String?): File? = withContext(Dispatchers.IO) {
        if (photoId.isNullOrBlank()) return@withContext null
        val local = PhotoUtils.getPhotoFile(context, photoId)
        if (local.exists() && local.length() > 0) return@withContext local

        val session = sessionPrefs.state.value
        if (!session.isLoggedIn) return@withContext null

        val shouldFetch = synchronized(inFlightPhotoDownloads) {
            inFlightPhotoDownloads.add(photoId)
        }
        if (!shouldFetch) return@withContext null

        try {
            val bytes = api.downloadPhotoBytes(session.serverUrl, session.authToken, photoId)
            local.parentFile?.mkdirs()
            local.writeBytes(bytes)
            local
        } catch (_: Exception) {
            null
        } finally {
            synchronized(inFlightPhotoDownloads) {
                inFlightPhotoDownloads.remove(photoId)
            }
        }
    }

    suspend fun saveLocation(
        existingId: String?,
        parentId: String?,
        level: String,
        name: String,
        code: String,
        notes: String,
        photoId: String?
    ): LocationEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getLocationById(it) }
        val id = existing?.id ?: "loc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = LocationEntity(
            id = id,
            parentId = parentId,
            level = level,
            name = name.trim(),
            code = code.trim(),
            qrCode = existing?.qrCode?.ifBlank { null } ?: "OFFICESTOCK:LOC:$id",
            notes = notes.trim(),
            photoId = photoId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null,
            dirty = true
        )
        dao.upsertLocation(entity)
        triggerBackgroundSync()
        return entity
    }

    suspend fun resolveOrCreateStructuredLocation(
        zoneInput: String,
        rackInput: String,
        shelfInput: String
    ): LocationWithPath {
        val zoneRaw = zoneInput.trim()
        require(zoneRaw.isNotEmpty()) { "Zone is required" }

        val allActive = dao.getAllActiveLocations().toMutableList()

        // 1. Zone
        val zone = StockDomainHelper.findMatchingChildLocation(allActive, null, "ZONE", zoneRaw)
            ?: run {
                val (zName, zCode) = StockDomainHelper.normalizeLocationPart(zoneRaw, "ZONE")
                saveLocation(null, null, "ZONE", zName, zCode, "", null).also { allActive.add(it) }
            }

        var target = zone
        val rackRaw = rackInput.trim()
        if (rackRaw.isNotEmpty()) {
            val rack = StockDomainHelper.findMatchingChildLocation(allActive, zone.id, "RACK", rackRaw)
                ?: run {
                    val (rName, rShortCode) = StockDomainHelper.normalizeLocationPart(rackRaw, "RACK")
                    val fullCode = listOf(zone.code, rShortCode).filter { it.isNotBlank() }.joinToString("-")
                    saveLocation(null, zone.id, "RACK", rName, fullCode, "", null).also { allActive.add(it) }
                }
            target = rack

            val shelfRaw = shelfInput.trim()
            if (shelfRaw.isNotEmpty()) {
                val shelf = StockDomainHelper.findMatchingChildLocation(allActive, rack.id, "BIN", shelfRaw)
                    ?: run {
                        val (sName, sShortCode) = StockDomainHelper.normalizeLocationPart(shelfRaw, "BIN")
                        val fullCode = listOf(rack.code.ifBlank { zone.code }, sShortCode)
                            .filter { it.isNotBlank() }
                            .joinToString("-")
                        saveLocation(null, rack.id, "BIN", sName, fullCode, "", null).also { allActive.add(it) }
                    }
                target = shelf
            }
        }

        val pathMap = StockDomainHelper.buildLocationPathMap(allActive)
        return LocationWithPath(
            location = target,
            path = pathMap[target.id] ?: target.name,
            childCount = allActive.count { it.parentId == target.id },
            productCount = 0,
            totalUnits = 0
        )
    }

    suspend fun deleteLocation(locationId: String): Result<Unit> {
        val allLocs = dao.getAllActiveLocations()
        val subtree = StockDomainHelper.collectDescendantIds(locationId, allLocs)
        val hasChildren = allLocs.any { it.parentId == locationId }
        if (hasChildren) {
            return Result.failure(IllegalStateException("Delete or move sub-racks/shelves inside this location first."))
        }
        val activeUnits = dao.getAllPositiveBalances().filter { it.locationId in subtree }.sumOf { it.quantity }
        if (activeUnits > 0) {
            return Result.failure(IllegalStateException("This spot still holds $activeUnits units. Move or take stock out first."))
        }
        val existing = dao.getLocationById(locationId) ?: return Result.success(Unit)
        val now = System.currentTimeMillis()
        dao.upsertLocation(existing.copy(deletedAt = now, updatedAt = now, dirty = true))
        triggerBackgroundSync()
        return Result.success(Unit)
    }

    suspend fun saveProduct(
        existingId: String?,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        unit: String,
        minQuantity: Int,
        notes: String,
        photoId: String?,
        initialLocationId: String? = null,
        initialLocationLabel: String = "",
        initialQuantity: Int = 0
    ): ProductEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getProductById(it) }
        val id = existing?.id ?: "prd_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = ProductEntity(
            id = id,
            name = name.trim(),
            sku = sku.trim(),
            barcode = barcode.trim(),
            category = category.trim().ifBlank { "General" },
            unit = unit.trim().ifBlank { "pcs" },
            minQuantity = maxOf(0, minQuantity),
            notes = notes.trim(),
            photoId = photoId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null,
            dirty = true
        )
        dao.upsertProduct(entity)

        if (existing == null && initialLocationId != null && initialQuantity > 0) {
            val staff = sessionPrefs.state.value
            dao.recordLocalMovement(
                StockMovementEntity(
                    id = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    productId = entity.id,
                    productName = entity.name,
                    type = "IN",
                    quantityDelta = initialQuantity,
                    fromLocationId = null,
                    fromLocationLabel = "",
                    toLocationId = initialLocationId,
                    toLocationLabel = initialLocationLabel,
                    reason = "Opening stock",
                    staffId = staff.staffId,
                    staffName = staff.staffName,
                    createdAt = now + 1,
                    synced = false
                )
            )
        }
        triggerBackgroundSync()
        return entity
    }

    suspend fun deleteProduct(productId: String) {
        val existing = dao.getProductById(productId) ?: return
        val now = System.currentTimeMillis()
        dao.upsertProduct(existing.copy(deletedAt = now, updatedAt = now, dirty = true))
        triggerBackgroundSync()
    }

    suspend fun recordStockIn(
        productId: String,
        productName: String,
        locationId: String,
        locationLabel: String,
        quantity: Int,
        reason: String
    ) {
        require(quantity > 0) { "Quantity must be greater than 0" }
        val staff = sessionPrefs.state.value
        dao.recordLocalMovement(
            StockMovementEntity(
                id = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                productId = productId,
                productName = productName,
                type = "IN",
                quantityDelta = quantity,
                fromLocationId = null,
                fromLocationLabel = "",
                toLocationId = locationId,
                toLocationLabel = locationLabel,
                reason = reason.trim().ifBlank { "Stock added" },
                staffId = staff.staffId,
                staffName = staff.staffName,
                createdAt = System.currentTimeMillis(),
                synced = false
            )
        )
        triggerBackgroundSync()
    }

    suspend fun recordStockOut(
        productId: String,
        productName: String,
        locationId: String,
        locationLabel: String,
        quantity: Int,
        reason: String
    ): Result<Unit> {
        require(quantity > 0) { "Quantity must be greater than 0" }
        val available = dao.getBalance(productId, locationId)?.quantity ?: 0
        if (quantity > available) {
            return Result.failure(IllegalStateException("Only $available available at $locationLabel"))
        }
        val staff = sessionPrefs.state.value
        dao.recordLocalMovement(
            StockMovementEntity(
                id = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                productId = productId,
                productName = productName,
                type = "OUT",
                quantityDelta = -quantity,
                fromLocationId = locationId,
                fromLocationLabel = locationLabel,
                toLocationId = null,
                toLocationLabel = "",
                reason = reason.trim().ifBlank { "Stock issued" },
                staffId = staff.staffId,
                staffName = staff.staffName,
                createdAt = System.currentTimeMillis(),
                synced = false
            )
        )
        triggerBackgroundSync()
        return Result.success(Unit)
    }

    suspend fun recordStockMove(
        productId: String,
        productName: String,
        fromLocationId: String,
        fromLocationLabel: String,
        toLocationId: String,
        toLocationLabel: String,
        quantity: Int,
        reason: String
    ): Result<Unit> {
        require(quantity > 0) { "Quantity must be greater than 0" }
        if (fromLocationId == toLocationId) {
            return Result.failure(IllegalArgumentException("Source and destination spots must be different"))
        }
        val available = dao.getBalance(productId, fromLocationId)?.quantity ?: 0
        if (quantity > available) {
            return Result.failure(IllegalStateException("Only $available available at $fromLocationLabel"))
        }
        val staff = sessionPrefs.state.value
        dao.recordLocalMovement(
            StockMovementEntity(
                id = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                productId = productId,
                productName = productName,
                type = "MOVE",
                quantityDelta = quantity,
                fromLocationId = fromLocationId,
                fromLocationLabel = fromLocationLabel,
                toLocationId = toLocationId,
                toLocationLabel = toLocationLabel,
                reason = reason.trim().ifBlank { "Relocated" },
                staffId = staff.staffId,
                staffName = staff.staffName,
                createdAt = System.currentTimeMillis(),
                synced = false
            )
        )
        triggerBackgroundSync()
        return Result.success(Unit)
    }

    suspend fun recordStockAdjust(
        productId: String,
        productName: String,
        locationId: String,
        locationLabel: String,
        newCount: Int,
        reason: String
    ) {
        val current = dao.getBalance(productId, locationId)?.quantity ?: 0
        val target = maxOf(0, newCount)
        val delta = target - current
        if (delta == 0) return
        val staff = sessionPrefs.state.value
        dao.recordLocalMovement(
            StockMovementEntity(
                id = "mov_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                productId = productId,
                productName = productName,
                type = "ADJUST",
                quantityDelta = delta,
                fromLocationId = null,
                fromLocationLabel = "",
                toLocationId = locationId,
                toLocationLabel = locationLabel,
                reason = reason.trim().ifBlank { "Physical count adjustment" },
                staffId = staff.staffId,
                staffName = staff.staffName,
                createdAt = System.currentTimeMillis(),
                synced = false
            )
        )
        triggerBackgroundSync()
    }

    suspend fun createStaffMember(name: String, role: String, pin: String): RemoteStaff {
        val s = sessionPrefs.state.value
        val created = api.createStaff(s.serverUrl, s.authToken, name, role, pin)
        syncNow(forceFull = false)
        return created
    }

    suspend fun updateStaffMember(
        staffId: String,
        name: String?,
        role: String?,
        pin: String?,
        active: Boolean?
    ): RemoteStaff {
        val s = sessionPrefs.state.value
        val updated = api.updateStaff(s.serverUrl, s.authToken, staffId, name, role, pin, active)
        syncNow(forceFull = false)
        return updated
    }

    suspend fun saveOfficeSettings(officeName: String, allowPinlessStaff: Boolean) {
        val s = sessionPrefs.state.value
        val updated = api.updateOfficeSettings(s.serverUrl, s.authToken, officeName, allowPinlessStaff)
        sessionPrefs.updateOfficeSettings(updated.officeName, updated.allowPinlessStaff)
    }

    suspend fun getSnapshotForExport(): Triple<List<LocationEntity>, List<ProductEntity>, Pair<List<StockBalanceEntity>, List<StockMovementEntity>>> {
        val locs = dao.getAllActiveLocations()
        val prods = dao.getAllActiveProducts()
        val bals = dao.getAllPositiveBalances()
        val movs = dao.getAllMovements()
        return Triple(locs, prods, bals to movs)
    }
}
