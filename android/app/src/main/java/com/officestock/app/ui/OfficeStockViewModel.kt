package com.officestock.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.officestock.app.OfficeStockApp
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.local.SessionState
import com.officestock.app.data.local.StaffEntity
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.remote.RemoteStaff
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.data.repository.SyncStatusUi
import com.officestock.app.ui.components.StockDialogMode
import com.officestock.app.util.ExportUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab { HOME, PRODUCTS, LOCATIONS, HISTORY }
enum class InventoryFilter { ALL, LOW_STOCK, OUT_OF_STOCK }

data class AuthUiState(
    val loading: Boolean = false,
    val initialized: Boolean? = null,
    val officeName: String = "My Office",
    val allowPinlessStaff: Boolean = true,
    val publicStaff: List<RemoteStaff> = emptyList(),
    val error: String? = null,
    val editingConnection: Boolean = false
)

class OfficeStockViewModel(application: Application) : AndroidViewModel(application) {
    val repository = (application as OfficeStockApp).repository

    val sessionState: StateFlow<SessionState> = repository.sessionState
    val syncStatus: StateFlow<SyncStatusUi> = repository.syncStatus
    val locations: StateFlow<List<LocationWithPath>> = repository.locationsWithPath
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products: StateFlow<List<ProductWithStock>> = repository.productsWithStock
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val movements: StateFlow<List<StockMovementEntity>> = repository.movements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val staffList: StateFlow<List<StaffEntity>> = repository.staffList
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _authUi = MutableStateFlow(AuthUiState())
    val authUi: StateFlow<AuthUiState> = _authUi.asStateFlow()

    private val _activeTab = MutableStateFlow(MainTab.HOME)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _inventoryFilter = MutableStateFlow(InventoryFilter.ALL)
    val inventoryFilter: StateFlow<InventoryFilter> = _inventoryFilter.asStateFlow()

    private val _inventorySearchQuery = MutableStateFlow("")
    val inventorySearchQuery: StateFlow<String> = _inventorySearchQuery.asStateFlow()

    private val _searchFocusTick = MutableStateFlow(0)
    val searchFocusTick: StateFlow<Int> = _searchFocusTick.asStateFlow()

    private val _selectedProductId = MutableStateFlow<String?>(null)
    val selectedProductId: StateFlow<String?> = _selectedProductId.asStateFlow()

    private val _selectedLocationId = MutableStateFlow<String?>(null)
    val selectedLocationId: StateFlow<String?> = _selectedLocationId.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Scanner & scan resolution state
    private val _scannerOpen = MutableStateFlow(false)
    val scannerOpen: StateFlow<Boolean> = _scannerOpen.asStateFlow()

    private var customScanCallback: ((String) -> Unit)? = null

    private val _scannedUnknownBarcode = MutableStateFlow<String?>(null)
    val scannedUnknownBarcode: StateFlow<String?> = _scannedUnknownBarcode.asStateFlow()

    private val _scannedMatchedProduct = MutableStateFlow<ProductWithStock?>(null)
    val scannedMatchedProduct: StateFlow<ProductWithStock?> = _scannedMatchedProduct.asStateFlow()

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
        _showSettings.value = false
        _selectedProductId.value = null
    }

    fun openLowStockInventory() {
        _inventoryFilter.value = InventoryFilter.LOW_STOCK
        _selectedProductId.value = null
        _showSettings.value = false
        _activeTab.value = MainTab.PRODUCTS
    }

    fun setInventoryFilter(filter: InventoryFilter) {
        _inventoryFilter.value = filter
    }

    fun setInventorySearchQuery(query: String) {
        _inventorySearchQuery.value = query
    }

    fun openGlobalSearch() {
        _selectedProductId.value = null
        _showSettings.value = false
        _activeTab.value = MainTab.PRODUCTS
        _searchFocusTick.value += 1
    }

    fun openProductDetail(productId: String?) {
        _selectedProductId.value = productId
    }

    fun openLocation(locationId: String?) {
        _selectedLocationId.value = locationId
        _activeTab.value = MainTab.LOCATIONS
        _showSettings.value = false
        _selectedProductId.value = null
    }

    fun setShowSettings(open: Boolean) {
        _showSettings.value = open
    }

    fun openMainScanner() {
        customScanCallback = null
        _scannerOpen.value = true
    }

    fun openScannerForResult(onResult: (String) -> Unit) {
        customScanCallback = onResult
        _scannerOpen.value = true
    }

    fun closeScanner() {
        customScanCallback = null
        _scannerOpen.value = false
    }

    fun dismissScanModals() {
        _scannedUnknownBarcode.value = null
        _scannedMatchedProduct.value = null
    }

    fun handleScannedCode(rawCode: String) {
        val code = rawCode.trim()
        val cb = customScanCallback
        _scannerOpen.value = false
        customScanCallback = null
        if (cb != null) {
            cb(code)
            return
        }

        // 1. Check if this is a Location QR code
        val locIdFromQr = StockDomainHelper.extractLocationIdFromQr(code)
        val matchedLoc = if (locIdFromQr != null) {
            locations.value.firstOrNull { it.location.id == locIdFromQr || it.location.qrCode.equals(code, ignoreCase = true) }
        } else {
            locations.value.firstOrNull {
                it.location.qrCode.equals(code, ignoreCase = true) ||
                    (it.location.code.isNotBlank() && it.location.code.equals(code, ignoreCase = true))
            }
        }
        if (matchedLoc != null) {
            openLocation(matchedLoc.location.id)
            showMessage("Opened ${matchedLoc.path}")
            return
        }

        // 2. Check if this matches a Product barcode or SKU
        val matchedProd = products.value.firstOrNull {
            it.product.barcode.equals(code, ignoreCase = true) ||
                (it.product.sku.isNotBlank() && it.product.sku.equals(code, ignoreCase = true))
        }
        if (matchedProd != null) {
            _scannedMatchedProduct.value = matchedProd
            return
        }

        // 3. Unknown barcode -> let user create new product or link existing
        _scannedUnknownBarcode.value = code
    }

    fun linkBarcodeToExistingProduct(product: ProductEntity, barcode: String) {
        viewModelScope.launch {
            repository.saveProduct(
                existingId = product.id,
                name = product.name,
                sku = product.sku,
                barcode = barcode,
                category = product.category,
                unit = product.unit,
                minQuantity = product.minQuantity,
                notes = product.notes,
                photoId = product.photoId
            )
            _scannedUnknownBarcode.value = null
            showMessage("Linked barcode to ${product.name}")
            openProductDetail(product.id)
            _activeTab.value = MainTab.PRODUCTS
        }
    }

    fun loadAuthDirectory(serverUrl: String? = null, officeKey: String? = null) {
        val s = sessionState.value
        val url = (serverUrl ?: s.serverUrl).trim()
        val key = (officeKey ?: s.officeAccessKey).trim()
        if (url.isBlank() || key.isBlank()) return

        viewModelScope.launch {
            _authUi.value = _authUi.value.copy(loading = true, error = null)
            runCatching {
                val status = repository.verifyConnection(url, key)
                val staffResp = if (status.initialized) {
                    repository.fetchPublicStaff(url, key)
                } else null
                status to staffResp
            }.onSuccess { (status, staffResp) ->
                _authUi.value = AuthUiState(
                    loading = false,
                    initialized = status.initialized,
                    officeName = staffResp?.officeName ?: status.officeName,
                    allowPinlessStaff = staffResp?.allowPinlessStaff ?: status.allowPinlessStaff,
                    publicStaff = staffResp?.staff ?: emptyList(),
                    editingConnection = false
                )
            }.onFailure { err ->
                _authUi.value = _authUi.value.copy(
                    loading = false,
                    error = err.message ?: "Could not connect to server"
                )
            }
        }
    }

    fun setEditingConnection(editing: Boolean) {
        _authUi.value = _authUi.value.copy(editingConnection = editing, error = null)
    }

    fun clearAuthError() {
        _authUi.value = _authUi.value.copy(error = null)
    }

    fun bootstrapAdmin(
        serverUrl: String,
        officeKey: String,
        adminName: String,
        officeName: String,
        pin: String,
        allowPinlessStaff: Boolean
    ) {
        viewModelScope.launch {
            _authUi.value = _authUi.value.copy(loading = true, error = null)
            runCatching {
                repository.bootstrapAdmin(serverUrl, officeKey, adminName, officeName, pin, allowPinlessStaff)
            }.onSuccess {
                _authUi.value = AuthUiState()
                showMessage("Office workspace created!")
            }.onFailure { err ->
                _authUi.value = _authUi.value.copy(loading = false, error = err.message ?: "Setup failed")
            }
        }
    }

    fun loginWithStaff(staffId: String, pin: String?) {
        viewModelScope.launch {
            _authUi.value = _authUi.value.copy(loading = true, error = null)
            runCatching {
                repository.loginStaff(staffId, pin)
            }.onSuccess {
                _authUi.value = AuthUiState()
            }.onFailure { err ->
                _authUi.value = _authUi.value.copy(loading = false, error = err.message ?: "Login failed")
            }
        }
    }

    fun switchStaff() {
        viewModelScope.launch {
            repository.switchStaffLogout()
            loadAuthDirectory()
        }
    }

    fun disconnectWorkspace() {
        viewModelScope.launch {
            repository.disconnectWorkspace()
            _authUi.value = AuthUiState()
            _showSettings.value = false
            _selectedProductId.value = null
            _selectedLocationId.value = null
        }
    }

    fun syncNow(forceFull: Boolean = false) {
        viewModelScope.launch {
            val res = repository.syncNow(forceFull)
            res.onSuccess {
                val warn = syncStatus.value.lastWarning
                showMessage(warn ?: "Synced with office cloud")
            }.onFailure { err ->
                showMessage(err.message ?: "Sync failed")
            }
        }
    }

    fun saveLocation(
        existingId: String?,
        parentId: String?,
        level: String,
        name: String,
        code: String,
        notes: String,
        photoId: String?
    ) {
        viewModelScope.launch {
            repository.saveLocation(existingId, parentId, level, name, code, notes, photoId)
            showMessage(if (existingId == null) "Location added" else "Location updated")
        }
    }

    fun deleteLocation(locationId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteLocation(locationId)
                .onSuccess {
                    showMessage("Location deleted")
                    onDeleted()
                }
                .onFailure { showMessage(it.message ?: "Cannot delete location") }
        }
    }

    suspend fun resolveStructuredLocation(
        zoneInput: String,
        rackInput: String,
        shelfInput: String
    ): LocationWithPath {
        return repository.resolveOrCreateStructuredLocation(zoneInput, rackInput, shelfInput)
    }

    fun saveQuickLocation(zoneInput: String, rackInput: String, shelfInput: String) {
        viewModelScope.launch {
            runCatching {
                repository.resolveOrCreateStructuredLocation(zoneInput, rackInput, shelfInput)
            }.onSuccess { loc ->
                showMessage("Saved ${loc.path}")
            }.onFailure { err ->
                showMessage(err.message ?: "Could not save location")
            }
        }
    }

    fun saveProduct(
        existingId: String?,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        unit: String,
        minQuantity: Int,
        notes: String,
        photoId: String?,
        initialLoc: LocationWithPath?,
        initialQty: Int,
        zoneInput: String = "",
        rackInput: String = "",
        shelfInput: String = ""
    ) {
        viewModelScope.launch {
            val resolvedLoc = if (existingId == null && zoneInput.isNotBlank()) {
                repository.resolveOrCreateStructuredLocation(zoneInput, rackInput, shelfInput)
            } else {
                initialLoc
            }
            repository.saveProduct(
                existingId = existingId,
                name = name,
                sku = sku,
                barcode = barcode,
                category = category,
                unit = unit,
                minQuantity = minQuantity,
                notes = notes,
                photoId = photoId,
                initialLocationId = resolvedLoc?.location?.id,
                initialLocationLabel = resolvedLoc?.path ?: "",
                initialQuantity = initialQty
            )
            showMessage(if (existingId == null) "Product added" else "Product updated")
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            repository.deleteProduct(productId)
            _selectedProductId.value = null
            showMessage("Product removed")
        }
    }

    fun executeStockAction(
        product: ProductWithStock,
        mode: StockDialogMode,
        fromLoc: LocationWithPath?,
        toLoc: LocationWithPath?,
        quantity: Int,
        reason: String
    ) {
        viewModelScope.launch {
            val result: Result<Unit> = when (mode) {
                StockDialogMode.IN -> {
                    val dest = toLoc ?: return@launch
                    repository.recordStockIn(product.product.id, product.product.name, dest.location.id, dest.path, quantity, reason)
                    Result.success(Unit)
                }
                StockDialogMode.OUT -> {
                    val src = fromLoc ?: return@launch
                    repository.recordStockOut(product.product.id, product.product.name, src.location.id, src.path, quantity, reason)
                }
                StockDialogMode.MOVE -> {
                    val src = fromLoc ?: return@launch
                    val dst = toLoc ?: return@launch
                    repository.recordStockMove(
                        product.product.id,
                        product.product.name,
                        src.location.id,
                        src.path,
                        dst.location.id,
                        dst.path,
                        quantity,
                        reason
                    )
                }
                StockDialogMode.ADJUST -> {
                    val spot = toLoc ?: return@launch
                    repository.recordStockAdjust(product.product.id, product.product.name, spot.location.id, spot.path, quantity, reason)
                    Result.success(Unit)
                }
            }

            result.onSuccess {
                val msg = when (mode) {
                    StockDialogMode.IN -> "+$quantity ${product.product.unit} added to ${toLoc?.path}"
                    StockDialogMode.OUT -> "-$quantity ${product.product.unit} taken from ${fromLoc?.path}"
                    StockDialogMode.MOVE -> "Moved $quantity ${product.product.unit} to ${toLoc?.path}"
                    StockDialogMode.ADJUST -> "Updated count at ${toLoc?.path} to $quantity"
                }
                showMessage(msg)
            }.onFailure {
                showMessage(it.message ?: "Action failed")
            }
        }
    }

    fun createStaff(name: String, role: String, pin: String) {
        viewModelScope.launch {
            runCatching { repository.createStaffMember(name, role, pin) }
                .onSuccess { showMessage("Added staff: ${it.name}") }
                .onFailure { showMessage(it.message ?: "Failed to add staff") }
        }
    }

    fun updateStaff(staffId: String, name: String?, role: String?, pin: String?, active: Boolean?) {
        viewModelScope.launch {
            runCatching { repository.updateStaffMember(staffId, name, role, pin, active) }
                .onSuccess { showMessage("Updated ${it.name}") }
                .onFailure { showMessage(it.message ?: "Failed to update staff") }
        }
    }

    fun saveOfficeSettings(officeName: String, allowPinless: Boolean) {
        viewModelScope.launch {
            runCatching { repository.saveOfficeSettings(officeName, allowPinless) }
                .onSuccess { showMessage("Office settings saved") }
                .onFailure { showMessage(it.message ?: "Failed to update office settings") }
        }
    }

    fun exportInventoryCsv(context: Context) {
        val csv = ExportUtils.buildInventoryCsv(products.value)
        ExportUtils.shareTextFile(
            context = context,
            fileName = "officestock_inventory_${System.currentTimeMillis()}.csv",
            mimeType = "text/csv",
            content = csv,
            chooserTitle = "Export Inventory CSV"
        )
    }

    fun exportMovementsCsv(context: Context) {
        val csv = ExportUtils.buildMovementsCsv(movements.value)
        ExportUtils.shareTextFile(
            context = context,
            fileName = "officestock_history_${System.currentTimeMillis()}.csv",
            mimeType = "text/csv",
            content = csv,
            chooserTitle = "Export Movement History CSV"
        )
    }

    fun exportFullBackupJson(context: Context) {
        viewModelScope.launch {
            val (locs, prods, pair) = repository.getSnapshotForExport()
            val (bals, movs) = pair
            val json = ExportUtils.buildBackupJson(
                officeName = sessionState.value.officeName,
                exportedAt = System.currentTimeMillis(),
                locations = locs,
                products = prods,
                balances = bals,
                movements = movs
            )
            ExportUtils.shareTextFile(
                context = context,
                fileName = "officestock_backup_${System.currentTimeMillis()}.json",
                mimeType = "application/json",
                content = json,
                chooserTitle = "Export Full Office Backup"
            )
        }
    }
}
