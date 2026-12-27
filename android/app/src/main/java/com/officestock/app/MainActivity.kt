package com.officestock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.ui.MainTab
import com.officestock.app.ui.OfficeStockViewModel
import com.officestock.app.ui.components.EntityPhotoThumbnail
import com.officestock.app.ui.components.ProductEditorDialog
import com.officestock.app.ui.components.StockActionDialog
import com.officestock.app.ui.components.StockBadge
import com.officestock.app.ui.components.StockDialogMode
import com.officestock.app.ui.components.SyncStatusChip
import com.officestock.app.ui.components.WhereKeptSpotsList
import com.officestock.app.ui.screens.AuthScreen
import com.officestock.app.ui.screens.BarcodeScannerScreen
import com.officestock.app.ui.screens.DashboardScreen
import com.officestock.app.ui.screens.HistoryScreen
import com.officestock.app.ui.screens.InventoryScreen
import com.officestock.app.ui.screens.LocationsScreen
import com.officestock.app.ui.screens.ProductDetailScreen
import com.officestock.app.ui.screens.SettingsScreen
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.OfficeStockTheme

class MainActivity : ComponentActivity() {
    private val viewModel: OfficeStockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OfficeStockTheme {
                OfficeStockRoot(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficeStockRoot(vm: OfficeStockViewModel) {
    val context = LocalContext.current
    val session by vm.sessionState.collectAsState()
    val authUi by vm.authUi.collectAsState()
    val syncStatus by vm.syncStatus.collectAsState()
    val locations by vm.locations.collectAsState()
    val products by vm.products.collectAsState()
    val movements by vm.movements.collectAsState()
    val staffList by vm.staffList.collectAsState()

    val activeTab by vm.activeTab.collectAsState()
    val inventoryFilter by vm.inventoryFilter.collectAsState()
    val inventoryQuery by vm.inventorySearchQuery.collectAsState()
    val searchFocusTick by vm.searchFocusTick.collectAsState()
    val selectedProductId by vm.selectedProductId.collectAsState()
    val selectedLocationId by vm.selectedLocationId.collectAsState()
    val showSettings by vm.showSettings.collectAsState()
    val scannerOpen by vm.scannerOpen.collectAsState()
    val scannedUnknownBarcode by vm.scannedUnknownBarcode.collectAsState()
    val scannedMatchedProduct by vm.scannedMatchedProduct.collectAsState()
    val toastMessage by vm.toastMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.consumeToast()
        }
    }

    LaunchedEffect(session.isLoggedIn) {
        if (session.isLoggedIn) {
            vm.repository.triggerBackgroundSync()
        }
    }

    var productEditorState by remember { mutableStateOf<Triple<ProductEntity?, String, String?>?>(null) }
    var quickStockAction by remember { mutableStateOf<Pair<ProductWithStock, StockDialogMode>?>(null) }
    var linkBarcodePicker by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!session.isLoggedIn) {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
                Box(modifier = Modifier.padding(padding)) {
                    AuthScreen(
                        session = session,
                        authUi = authUi,
                        onConnect = { url, key -> vm.loadAuthDirectory(url, key) },
                        onBootstrap = { url, key, adminName, officeName, pin, allowPinless ->
                            vm.bootstrapAdmin(url, key, adminName, officeName, pin, allowPinless)
                        },
                        onLoginStaff = { staffId, pin -> vm.loginWithStaff(staffId, pin) },
                        onEditConnection = { vm.setEditingConnection(it) },
                        onScanPairingQr = { onScanned -> vm.openScannerForResult(onScanned) },
                        onClearError = { vm.clearAuthError() }
                    )
                }
            }
        } else {
            val selectedProduct = selectedProductId?.let { id ->
                products.firstOrNull { it.product.id == id }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    session.officeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${session.staffName} (${session.staffRole})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.clickable { vm.setShowSettings(true) }
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = { vm.openGlobalSearch() }) {
                                Icon(Icons.Default.Search, contentDescription = "Search products")
                            }
                            SyncStatusChip(
                                status = syncStatus,
                                onClick = { vm.syncNow(false) }
                            )
                            IconButton(onClick = { vm.setShowSettings(!showSettings) }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                },
                floatingActionButton = {
                    if (!showSettings && selectedProduct == null) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeTab == MainTab.PRODUCTS) {
                                FloatingActionButton(
                                    onClick = { productEditorState = Triple(null, "", null) },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Add product")
                                }
                            }
                            FloatingActionButton(
                                onClick = { vm.openMainScanner() },
                                containerColor = BrandEmerald,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan")
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!showSettings && selectedProduct == null) {
                        NavigationBar {
                            NavigationBarItem(
                                selected = activeTab == MainTab.HOME,
                                onClick = { vm.selectTab(MainTab.HOME) },
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("Home") }
                            )
                            NavigationBarItem(
                                selected = activeTab == MainTab.PRODUCTS,
                                onClick = { vm.selectTab(MainTab.PRODUCTS) },
                                icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                                label = { Text("Products") }
                            )
                            NavigationBarItem(
                                selected = activeTab == MainTab.LOCATIONS,
                                onClick = { vm.selectTab(MainTab.LOCATIONS) },
                                icon = { Icon(Icons.Default.Place, contentDescription = null) },
                                label = { Text("Where Kept") }
                            )
                            NavigationBarItem(
                                selected = activeTab == MainTab.HISTORY,
                                onClick = { vm.selectTab(MainTab.HISTORY) },
                                icon = { Icon(Icons.Default.History, contentDescription = null) },
                                label = { Text("History") }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    when {
                        showSettings -> {
                            SettingsScreen(
                                session = session,
                                syncStatus = syncStatus,
                                staffList = staffList,
                                onBack = { vm.setShowSettings(false) },
                                onSyncNow = { vm.syncNow(it) },
                                onSwitchStaff = { vm.switchStaff() },
                                onSaveOfficeSettings = { name, allow -> vm.saveOfficeSettings(name, allow) },
                                onCreateStaff = { name, role, pin -> vm.createStaff(name, role, pin) },
                                onUpdateStaff = { id, name, role, pin, active ->
                                    vm.updateStaff(id, name, role, pin, active)
                                },
                                onExportInventoryCsv = { vm.exportInventoryCsv(context) },
                                onExportBackupJson = { vm.exportFullBackupJson(context) },
                                onDisconnectWorkspace = { vm.disconnectWorkspace() }
                            )
                        }
                        selectedProduct != null -> {
                            ProductDetailScreen(
                                product = selectedProduct,
                                locations = locations,
                                movements = movements,
                                repository = vm.repository,
                                onBack = { vm.openProductDetail(null) },
                                onEdit = {
                                    productEditorState = Triple(selectedProduct.product, selectedProduct.product.barcode, null)
                                },
                                onDelete = { vm.deleteProduct(selectedProduct.product.id) },
                                onOpenLocation = { locId -> vm.openLocation(locId) },
                                onStockAction = { mode, fromLoc, toLoc, qty, reason ->
                                    vm.executeStockAction(selectedProduct, mode, fromLoc, toLoc, qty, reason)
                                }
                            )
                        }
                        activeTab == MainTab.HOME -> {
                            DashboardScreen(
                                products = products,
                                locations = locations,
                                movements = movements,
                                repository = vm.repository,
                                onScanClick = { vm.openMainScanner() },
                                onAddProductClick = { productEditorState = Triple(null, "", null) },
                                onLocationsClick = { vm.selectTab(MainTab.LOCATIONS) },
                                onLocationClick = { locId -> vm.openLocation(locId) },
                                onLowStockClick = { vm.openLowStockInventory() },
                                onProductClick = { id -> vm.openProductDetail(id) }
                            )
                        }
                        activeTab == MainTab.PRODUCTS -> {
                            InventoryScreen(
                                products = products,
                                locations = locations,
                                filter = inventoryFilter,
                                query = inventoryQuery,
                                focusTick = searchFocusTick,
                                repository = vm.repository,
                                onQueryChange = { vm.setInventorySearchQuery(it) },
                                onFilterChange = { vm.setInventoryFilter(it) },
                                onOpenDetail = { id -> vm.openProductDetail(id) },
                                onOpenAddProduct = { productEditorState = Triple(null, "", null) },
                                onScanClick = { vm.openMainScanner() },
                                onStockAction = { prod, mode, fromLoc, toLoc, qty, reason ->
                                    vm.executeStockAction(prod, mode, fromLoc, toLoc, qty, reason)
                                }
                            )
                        }
                        activeTab == MainTab.LOCATIONS -> {
                            LocationsScreen(
                                locations = locations,
                                products = products,
                                selectedLocationId = selectedLocationId,
                                repository = vm.repository,
                                onSelectLocation = { vm.openLocation(it) },
                                onSaveLocation = { id, parentId, level, name, code, notes, photoId ->
                                    vm.saveLocation(id, parentId, level, name, code, notes, photoId)
                                },
                                onQuickSaveLocation = { zone, rack, shelf ->
                                    vm.saveQuickLocation(zone, rack, shelf)
                                },
                                onDeleteLocation = { id, onDeleted -> vm.deleteLocation(id, onDeleted) },
                                onOpenProduct = { prodId ->
                                    vm.selectTab(MainTab.PRODUCTS)
                                    vm.openProductDetail(prodId)
                                },
                                onAddProductAtLocation = { locId ->
                                    productEditorState = Triple(null, "", locId)
                                }
                            )
                        }
                        activeTab == MainTab.HISTORY -> {
                            HistoryScreen(
                                movements = movements,
                                onExportInventoryCsv = { vm.exportInventoryCsv(context) },
                                onExportMovementsCsv = { vm.exportMovementsCsv(context) },
                                onExportBackupJson = { vm.exportFullBackupJson(context) }
                            )
                        }
                    }
                }
            }
        }

        // Scanned matched product quick-action dialog
        val matched = scannedMatchedProduct?.let { m ->
            products.firstOrNull { it.product.id == m.product.id } ?: m
        }
        if (matched != null) {
            AlertDialog(
                onDismissRequest = { vm.dismissScanModals() },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EntityPhotoThumbnail(
                            photoId = matched.product.photoId,
                            repository = vm.repository,
                            size = 48.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(matched.product.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            StockBadge(matched.totalQuantity, matched.product.unit, matched.product.minQuantity)
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Where it's kept:", style = MaterialTheme.typography.labelMedium)
                        WhereKeptSpotsList(
                            spots = matched.spots,
                            unit = matched.product.unit,
                            locations = locations
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    vm.dismissScanModals()
                                    quickStockAction = matched to StockDialogMode.IN
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("+ In") }
                            OutlinedButton(
                                enabled = matched.totalQuantity > 0,
                                onClick = {
                                    vm.dismissScanModals()
                                    quickStockAction = matched to StockDialogMode.OUT
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("- Out") }
                            OutlinedButton(
                                enabled = matched.totalQuantity > 0,
                                onClick = {
                                    vm.dismissScanModals()
                                    quickStockAction = matched to StockDialogMode.MOVE
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Move") }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val id = matched.product.id
                        vm.dismissScanModals()
                        vm.selectTab(MainTab.PRODUCTS)
                        vm.openProductDetail(id)
                    }) { Text("Open Details") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.dismissScanModals() }) { Text("Close") }
                }
            )
        }

        // Scanned unknown barcode prompt
        val unknownCode = scannedUnknownBarcode
        if (unknownCode != null) {
            AlertDialog(
                onDismissRequest = { vm.dismissScanModals() },
                title = { Text("New Barcode Scanned") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Code: $unknownCode", fontWeight = FontWeight.Bold)
                        Text("No product or shelf matches this code yet.")
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        vm.dismissScanModals()
                        productEditorState = Triple(null, unknownCode, null)
                    }) { Text("Create New Product") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            vm.dismissScanModals()
                            linkBarcodePicker = unknownCode
                        }) { Text("Link Existing") }
                        TextButton(onClick = { vm.dismissScanModals() }) { Text("Cancel") }
                    }
                }
            )
        }

        val linkCode = linkBarcodePicker
        if (linkCode != null) {
            var q by remember { mutableStateOf("") }
            val candidates = products.filter {
                q.isBlank() || it.product.name.lowercase().contains(q.trim().lowercase())
            }
            AlertDialog(
                onDismissRequest = { linkBarcodePicker = null },
                title = { Text("Link $linkCode to Product") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = q,
                            onValueChange = { q = it },
                            placeholder = { Text("Search product...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                            items(candidates, key = { it.product.id }) { p ->
                                Text(
                                    text = p.product.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            linkBarcodePicker = null
                                            vm.linkBarcodeToExistingProduct(p.product, linkCode)
                                        }
                                        .padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { linkBarcodePicker = null }) { Text("Close") }
                }
            )
        }

        val editor = productEditorState
        if (editor != null) {
            ProductEditorDialog(
                existing = editor.first,
                prefilledBarcode = editor.second,
                prefilledLocationId = editor.third,
                locations = locations,
                repository = vm.repository,
                onRequestBarcodeScan = { onCode -> vm.openScannerForResult(onCode) },
                onDismiss = { productEditorState = null },
                onSave = { name, sku, barcode, category, unit, minQty, notes, photoId, initLoc, initQty, zone, rack, shelf ->
                    val existing = editor.first
                    productEditorState = null
                    vm.saveProduct(
                        existing?.id, name, sku, barcode, category, unit, minQty, notes, photoId,
                        initLoc, initQty, zone, rack, shelf
                    )
                }
            )
        }

        val quick = quickStockAction
        if (quick != null) {
            StockActionDialog(
                product = quick.first,
                locations = locations,
                initialMode = quick.second,
                repository = vm.repository,
                onDismiss = { quickStockAction = null },
                onSubmit = { mode, fromLoc, toLoc, qty, reason ->
                    quickStockAction = null
                    vm.executeStockAction(quick.first, mode, fromLoc, toLoc, qty, reason)
                }
            )
        }

        // Full-screen CameraX ML Kit Scanner Overlay
        if (scannerOpen) {
            BarcodeScannerScreen(
                onResult = { vm.handleScannedCode(it) },
                onClose = { vm.closeScanner() }
            )
        }
    }
}
