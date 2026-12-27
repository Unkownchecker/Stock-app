package com.officestock.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.repository.InventoryRepository
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.ui.InventoryFilter
import com.officestock.app.ui.components.EntityPhotoThumbnail
import com.officestock.app.ui.components.QrPreviewDialog
import com.officestock.app.ui.components.StockActionDialog
import com.officestock.app.ui.components.StockBadge
import com.officestock.app.ui.components.StockDialogMode
import com.officestock.app.ui.components.WhereKeptSpotsList
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.StatusDangerText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InventoryScreen(
    products: List<ProductWithStock>,
    locations: List<LocationWithPath>,
    filter: InventoryFilter,
    query: String,
    focusTick: Int,
    repository: InventoryRepository,
    onQueryChange: (String) -> Unit,
    onFilterChange: (InventoryFilter) -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenAddProduct: () -> Unit,
    onScanClick: () -> Unit,
    onStockAction: (
        product: ProductWithStock,
        mode: StockDialogMode,
        fromLoc: LocationWithPath?,
        toLoc: LocationWithPath?,
        qty: Int,
        reason: String
    ) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("All") }
    var actionTarget by remember { mutableStateOf<Pair<ProductWithStock, StockDialogMode>?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusTick) {
        if (focusTick > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val categories = remember(products) {
        listOf("All") + products.map { it.product.category }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filtered = remember(products, query, filter, selectedCategory) {
        products.filter { item ->
            val matchesFilter = when (filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.LOW_STOCK -> item.isAlerting
                InventoryFilter.OUT_OF_STOCK -> item.isOutOfStock
            }
            val matchesCategory = selectedCategory == "All" || item.product.category == selectedCategory
            matchesFilter && matchesCategory && StockDomainHelper.matchesProductQuery(item, query)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search product, SKU, barcode, or shelf...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                        IconButton(onClick = onScanClick) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFocusRequester)
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filter == InventoryFilter.ALL,
                    onClick = { onFilterChange(InventoryFilter.ALL) },
                    label = { Text("All (${products.size})") }
                )
                FilterChip(
                    selected = filter == InventoryFilter.LOW_STOCK,
                    onClick = { onFilterChange(InventoryFilter.LOW_STOCK) },
                    label = { Text("Low / Out (${products.count { it.isAlerting }})") }
                )
                FilterChip(
                    selected = filter == InventoryFilter.OUT_OF_STOCK,
                    onClick = { onFilterChange(InventoryFilter.OUT_OF_STOCK) },
                    label = { Text("Out (${products.count { it.isOutOfStock }})") }
                )
                categories.drop(1).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) "All" else cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No matching products found", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onOpenAddProduct) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add Product")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.product.id }) { item ->
                    ProductRowCard(
                        item = item,
                        locations = locations,
                        repository = repository,
                        onClick = { onOpenDetail(item.product.id) },
                        onQuickIn = { actionTarget = item to StockDialogMode.IN },
                        onQuickOut = { actionTarget = item to StockDialogMode.OUT },
                        onQuickMove = { actionTarget = item to StockDialogMode.MOVE }
                    )
                }
            }
        }
    }

    val target = actionTarget
    if (target != null) {
        StockActionDialog(
            product = target.first,
            locations = locations,
            initialMode = target.second,
            repository = repository,
            onDismiss = { actionTarget = null },
            onSubmit = { mode, fromLoc, toLoc, qty, reason ->
                actionTarget = null
                onStockAction(target.first, mode, fromLoc, toLoc, qty, reason)
            }
        )
    }
}

@Composable
private fun ProductRowCard(
    item: ProductWithStock,
    locations: List<LocationWithPath>,
    repository: InventoryRepository,
    onClick: () -> Unit,
    onQuickIn: () -> Unit,
    onQuickOut: () -> Unit,
    onQuickMove: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntityPhotoThumbnail(
                    photoId = item.product.photoId,
                    repository = repository,
                    size = 56.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.product.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        append(item.product.category)
                        if (item.product.sku.isNotBlank()) append(" • ${item.product.sku}")
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                StockBadge(item.totalQuantity, item.product.unit, item.product.minQuantity)
            }

            // Show all racks/shelves and exact quantity at each spot
            WhereKeptSpotsList(
                spots = item.spots,
                unit = item.product.unit,
                locations = locations
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onQuickIn, modifier = Modifier.weight(1f)) {
                    Text("+ In")
                }
                OutlinedButton(
                    enabled = item.totalQuantity > 0,
                    onClick = onQuickOut,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("- Out")
                }
                OutlinedButton(
                    enabled = item.totalQuantity > 0,
                    onClick = onQuickMove,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Move")
                }
            }
        }
    }
}

@Composable
fun ProductDetailScreen(
    product: ProductWithStock,
    locations: List<LocationWithPath>,
    movements: List<StockMovementEntity>,
    repository: InventoryRepository,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenLocation: (String) -> Unit,
    onStockAction: (
        mode: StockDialogMode,
        fromLoc: LocationWithPath?,
        toLoc: LocationWithPath?,
        qty: Int,
        reason: String
    ) -> Unit
) {
    var actionModeAndLoc by remember { mutableStateOf<Pair<StockDialogMode, String?>?>(null) }
    var showQr by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val itemHistory = remember(movements, product.product.id) {
        movements.filter { it.productId == product.product.id }.take(30)
    }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Product Details", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (product.product.barcode.isNotBlank()) {
                    IconButton(onClick = { showQr = true }) {
                        Icon(Icons.Default.QrCode2, contentDescription = "Show QR")
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StatusDangerText)
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    EntityPhotoThumbnail(
                        photoId = product.product.photoId,
                        repository = repository,
                        size = 80.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(product.product.name, style = MaterialTheme.typography.titleLarge)
                        Text("${product.product.category} • Unit: ${product.product.unit}", style = MaterialTheme.typography.bodyMedium)
                        if (product.product.sku.isNotBlank()) {
                            Text("SKU: ${product.product.sku}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (product.product.barcode.isNotBlank()) {
                            Text("Barcode: ${product.product.barcode}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (product.product.minQuantity > 0) {
                            Text("Low stock alert at ≤ ${product.product.minQuantity} ${product.product.unit}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(2.dp))
                        StockBadge(product.totalQuantity, product.product.unit, product.product.minQuantity)
                    }
                }
            }
        }

        if (product.product.notes.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Notes", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(product.product.notes)
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { actionModeAndLoc = StockDialogMode.IN to product.spots.firstOrNull()?.locationId },
                    modifier = Modifier.weight(1f)
                ) { Text("+ Stock In") }
                OutlinedButton(
                    enabled = product.totalQuantity > 0,
                    onClick = { actionModeAndLoc = StockDialogMode.OUT to product.spots.firstOrNull()?.locationId },
                    modifier = Modifier.weight(1f)
                ) { Text("- Stock Out") }
                OutlinedButton(
                    enabled = product.totalQuantity > 0,
                    onClick = { actionModeAndLoc = StockDialogMode.MOVE to product.spots.firstOrNull()?.locationId },
                    modifier = Modifier.weight(1f)
                ) { Text("Move") }
            }
        }

        item {
            Text("Where It's Kept (${product.spots.size} spots)", style = MaterialTheme.typography.titleMedium)
        }

        val rackGroups = StockDomainHelper.groupSpotsByRack(
            product.spots,
            locations.map { it.location }
        )
        if (rackGroups.size >= 2 || rackGroups.any { it.spots.size >= 2 }) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Totals by Rack / Area", style = MaterialTheme.typography.labelMedium)
                        rackGroups.forEach { group ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${group.groupPath} (${group.spots.size} ${if (group.spots.size == 1) "shelf" else "shelves"})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${group.totalQuantity} ${product.product.unit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandEmerald
                                )
                            }
                        }
                    }
                }
            }
        }

        if (product.spots.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No units currently stored at any location. Tap '+ Stock In' to place this product onto a shelf.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(product.spots, key = { it.locationId }) { spot ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenLocation(spot.locationId) }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = BrandEmerald)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spot.locationPath, fontWeight = FontWeight.SemiBold)
                                if (spot.locationCode.isNotBlank()) {
                                    Text("Code: ${spot.locationCode}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Surface(color = BrandMint, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    "${spot.quantity} ${product.product.unit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandEmerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = { actionModeAndLoc = StockDialogMode.IN to spot.locationId },
                                modifier = Modifier.weight(1f)
                            ) { Text("+ In") }
                            OutlinedButton(
                                onClick = { actionModeAndLoc = StockDialogMode.OUT to spot.locationId },
                                modifier = Modifier.weight(1f)
                            ) { Text("- Out") }
                            OutlinedButton(
                                onClick = { actionModeAndLoc = StockDialogMode.MOVE to spot.locationId },
                                modifier = Modifier.weight(1f)
                            ) { Text("Move") }
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = { actionModeAndLoc = StockDialogMode.IN to null },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Put Stock on Another Shelf / Rack")
                }
            }
        }

        item {
            Text("Item History", style = MaterialTheme.typography.titleMedium)
        }

        if (itemHistory.isEmpty()) {
            item {
                Text("No history recorded yet.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            items(itemHistory, key = { it.id }) { mov ->
                MovementCard(mov = mov, formattedTime = timeFmt.format(Date(mov.createdAt)))
            }
        }
    }

    val pendingAction = actionModeAndLoc
    if (pendingAction != null) {
        StockActionDialog(
            product = product,
            locations = locations,
            initialMode = pendingAction.first,
            initialLocationId = pendingAction.second,
            repository = repository,
            onDismiss = { actionModeAndLoc = null },
            onSubmit = { mode, fromLoc, toLoc, qty, reason ->
                actionModeAndLoc = null
                onStockAction(mode, fromLoc, toLoc, qty, reason)
            }
        )
    }

    if (showQr) {
        QrPreviewDialog(
            title = product.product.name,
            subtitle = "SKU: ${product.product.sku.ifBlank { "-" }} • ${product.product.category}",
            code = product.product.barcode,
            qrPayload = product.product.barcode,
            isLabelCard = true,
            onDismiss = { showQr = false }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove ${product.product.name}?") },
            text = { Text("This hides the product from active inventory while keeping past movement logs.") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}
