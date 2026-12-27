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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.repository.InventoryRepository
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.ui.components.EntityPhotoThumbnail
import com.officestock.app.ui.components.LocationEditorDialog
import com.officestock.app.ui.components.QrPreviewDialog
import com.officestock.app.ui.components.QuickLocationDialog
import com.officestock.app.ui.components.StockBadge
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.StatusDangerText

@Composable
fun LocationsScreen(
    locations: List<LocationWithPath>,
    products: List<ProductWithStock>,
    selectedLocationId: String?,
    repository: InventoryRepository,
    onSelectLocation: (String?) -> Unit,
    onSaveLocation: (existingId: String?, parentId: String?, level: String, name: String, code: String, notes: String, photoId: String?) -> Unit,
    onQuickSaveLocation: (zone: String, rack: String, shelf: String) -> Unit,
    onDeleteLocation: (String, onDeleted: () -> Unit) -> Unit,
    onOpenProduct: (String) -> Unit,
    onAddProductAtLocation: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editorState by remember { mutableStateOf<Triple<LocationEntity?, LocationWithPath?, String>?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var qrPreviewLoc by remember { mutableStateOf<LocationWithPath?>(null) }
    var confirmDeleteLoc by remember { mutableStateOf<LocationWithPath?>(null) }

    val locMap = remember(locations) { locations.associateBy { it.location.id } }
    val currentLoc = selectedLocationId?.let { locMap[it] }

    // Breadcrumb trail from root down to currentLoc
    val breadcrumbs = remember(currentLoc, locMap) {
        val list = mutableListOf<LocationWithPath>()
        var cursor = currentLoc
        val visited = mutableSetOf<String>()
        while (cursor != null && visited.add(cursor.location.id)) {
            list.add(0, cursor)
            cursor = cursor.location.parentId?.let { locMap[it] }
        }
        list
    }

    val childLocations = remember(locations, selectedLocationId, search) {
        if (search.isNotBlank()) {
            locations.filter { StockDomainHelper.matchesLocationQuery(it, search) }
        } else {
            locations.filter { it.location.parentId == selectedLocationId }
        }
    }

    val nextChildLevel = when (currentLoc?.location?.level) {
        null -> "ZONE"
        "ZONE" -> "RACK"
        else -> "BIN"
    }
    val addChildLabel = when (nextChildLevel) {
        "ZONE" -> "+ Room / Zone"
        "RACK" -> "+ Rack / Cabinet"
        else -> "+ Shelf / Bin"
    }

    // Products stored in currentLoc OR any of its descendant racks/shelves
    val storedProducts = remember(currentLoc, locations, products) {
        if (currentLoc == null) emptyList()
        else {
            val rawLocs = locations.map { it.location }
            val subtreeIds = StockDomainHelper.collectDescendantIds(currentLoc.location.id, rawLocs)
            products.mapNotNull { prod ->
                val matchingSpots = prod.spots.filter { it.locationId in subtreeIds }
                if (matchingSpots.isEmpty()) null else prod to matchingSpots
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search any room, rack, or shelf...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Breadcrumb bar
            if (search.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (currentLoc != null) {
                        IconButton(onClick = { onSelectLocation(currentLoc.location.parentId) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up one level")
                        }
                    }
                    AssistChip(
                        onClick = { onSelectLocation(null) },
                        label = { Text("All Zones") }
                    )
                    breadcrumbs.forEach { crumb ->
                        Text("›", style = MaterialTheme.typography.titleMedium)
                        AssistChip(
                            onClick = { onSelectLocation(crumb.location.id) },
                            label = { Text(crumb.location.name) }
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Current location header card when drilled in
            if (currentLoc != null && search.isBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BrandMint.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EntityPhotoThumbnail(
                                    photoId = currentLoc.location.photoId,
                                    repository = repository,
                                    size = 56.dp,
                                    fallbackIcon = Icons.Default.Place
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(currentLoc.location.name, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        "${currentLoc.location.level} • ${currentLoc.productCount} products • ${currentLoc.totalUnits} units",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (currentLoc.location.code.isNotBlank()) {
                                        Text("Code: ${currentLoc.location.code}", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                IconButton(onClick = { qrPreviewLoc = currentLoc }) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "QR Label")
                                }
                                IconButton(onClick = {
                                    val parent = currentLoc.location.parentId?.let { locMap[it] }
                                    editorState = Triple(currentLoc.location, parent, currentLoc.location.level)
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { confirmDeleteLoc = currentLoc }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StatusDangerText)
                                }
                            }
                            if (currentLoc.location.notes.isNotBlank()) {
                                Text(currentLoc.location.notes, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (currentLoc.location.level != "BIN") {
                                    Button(
                                        onClick = { editorState = Triple(null, currentLoc, nextChildLevel) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(addChildLabel)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onAddProductAtLocation(currentLoc.location.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Product Here")
                                }
                            }
                        }
                    }
                }
            } else if (search.isBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Zones & Rooms", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { showQuickAdd = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Quick Zone / Rack")
                            }
                        }
                        FilledTonalButton(
                            onClick = { editorState = Triple(null, null, "ZONE") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Single Zone / Room (with Photo)")
                        }
                    }
                }
            }

            if (childLocations.isEmpty() && currentLoc == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No storage locations yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Create Rooms/Zones first, then add Racks/Cabinets and Shelves/Bins inside them.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else if (childLocations.isNotEmpty()) {
                if (currentLoc != null && search.isBlank()) {
                    item {
                        Text(
                            if (currentLoc.location.level == "ZONE") "Racks & Cabinets inside ${currentLoc.location.name}"
                            else "Shelves & Bins inside ${currentLoc.location.name}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
                items(childLocations, key = { it.location.id }) { loc ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                search = ""
                                onSelectLocation(loc.location.id)
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            EntityPhotoThumbnail(
                                photoId = loc.location.photoId,
                                repository = repository,
                                size = 50.dp,
                                fallbackIcon = if (loc.location.level == "BIN") Icons.Default.Place else Icons.Default.Folder
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (search.isNotBlank()) loc.path else loc.location.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildString {
                                    append(loc.location.level)
                                    if (loc.location.code.isNotBlank()) append(" • ${loc.location.code}")
                                    if (loc.childCount > 0) append(" • ${loc.childCount} sub-spots")
                                }
                                Text(sub, style = MaterialTheme.typography.bodyMedium)
                            }
                            Surface(color = BrandMint, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = "${loc.totalUnits} units",
                                    color = BrandEmerald,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(onClick = { qrPreviewLoc = loc }) {
                                Icon(Icons.Default.QrCode2, contentDescription = "QR Label")
                            }
                        }
                    }
                }
            }

            if (currentLoc != null && search.isBlank()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Products Kept Here (${storedProducts.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (storedProducts.isEmpty()) {
                    item {
                        Text(
                            "No products stored in ${currentLoc.location.name} yet.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(storedProducts, key = { "locprod_${it.first.product.id}" }) { (prod, spotsHere) ->
                        val qtyHere = spotsHere.sumOf { it.quantity }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProduct(prod.product.id) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                EntityPhotoThumbnail(
                                    photoId = prod.product.photoId,
                                    repository = repository,
                                    size = 46.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.product.name, fontWeight = FontWeight.SemiBold)
                                    val detailLine = spotsHere.joinToString(", ") {
                                        "${it.locationPath}: ${it.quantity}"
                                    }
                                    Text(detailLine, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                }
                                StockBadge(qtyHere, prod.product.unit, prod.product.minQuantity)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickLocationDialog(
            locations = locations,
            onDismiss = { showQuickAdd = false },
            onSave = { zone, rack, shelf ->
                showQuickAdd = false
                onQuickSaveLocation(zone, rack, shelf)
            }
        )
    }

    val editTriple = editorState
    if (editTriple != null) {
        LocationEditorDialog(
            existing = editTriple.first,
            parentLocation = editTriple.second,
            forcedLevel = editTriple.third,
            repository = repository,
            onDismiss = { editorState = null },
            onSave = { name, code, notes, photoId ->
                val existing = editTriple.first
                val parent = editTriple.second
                val level = existing?.level ?: editTriple.third
                editorState = null
                onSaveLocation(existing?.id, parent?.location?.id, level, name, code, notes, photoId)
            }
        )
    }

    val qrTarget = qrPreviewLoc
    if (qrTarget != null) {
        QrPreviewDialog(
            title = qrTarget.location.name,
            subtitle = qrTarget.path,
            code = qrTarget.location.code,
            qrPayload = qrTarget.location.qrCode,
            isLabelCard = true,
            onDismiss = { qrPreviewLoc = null }
        )
    }

    val delTarget = confirmDeleteLoc
    if (delTarget != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteLoc = null },
            title = { Text("Delete ${delTarget.location.name}?") },
            text = { Text("Only empty spots without sub-locations or stock can be deleted.") },
            confirmButton = {
                Button(onClick = {
                    val parentId = delTarget.location.parentId
                    val id = delTarget.location.id
                    confirmDeleteLoc = null
                    onDeleteLocation(id) { onSelectLocation(parentId) }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteLoc = null }) { Text("Cancel") }
            }
        )
    }
}
