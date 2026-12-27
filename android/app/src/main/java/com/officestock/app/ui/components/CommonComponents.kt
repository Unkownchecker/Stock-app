package com.officestock.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.officestock.app.data.local.LocationEntity
import com.officestock.app.data.local.ProductEntity
import com.officestock.app.data.repository.InventoryRepository
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductSpotBalance
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.data.repository.SyncStatusUi
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.BrandMuted
import com.officestock.app.ui.theme.StatusDangerBg
import com.officestock.app.ui.theme.StatusDangerText
import com.officestock.app.ui.theme.StatusInfoBg
import com.officestock.app.ui.theme.StatusInfoText
import com.officestock.app.ui.theme.StatusOkBg
import com.officestock.app.ui.theme.StatusOkText
import com.officestock.app.ui.theme.StatusWarnBg
import com.officestock.app.ui.theme.StatusWarnText
import com.officestock.app.util.PhotoUtils
import com.officestock.app.util.QrLabelGenerator
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun EntityPhotoThumbnail(
    photoId: String?,
    repository: InventoryRepository,
    size: Dp = 56.dp,
    fallbackIcon: ImageVector = Icons.Default.Inventory2,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var photoFile by remember(photoId) {
        val candidate = photoId?.let { PhotoUtils.getPhotoFile(context, it) }
        mutableStateOf(if (candidate != null && candidate.exists()) candidate else null)
    }

    LaunchedEffect(photoId) {
        if (!photoId.isNullOrBlank() && (photoFile == null || !photoFile!!.exists())) {
            photoFile = repository.ensureLocalPhoto(photoId)
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(BrandMint.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        if (photoFile != null && photoFile!!.exists()) {
            AsyncImage(
                model = photoFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = BrandEmerald,
                modifier = Modifier.size(size * 0.48f)
            )
        }
    }
}

@Composable
fun StockBadge(
    quantity: Int,
    unit: String,
    minQuantity: Int
) {
    val (bg, fg, label) = when {
        quantity <= 0 -> Triple(StatusDangerBg, StatusDangerText, "0 $unit • OUT")
        minQuantity > 0 && quantity <= minQuantity -> Triple(StatusWarnBg, StatusWarnText, "$quantity $unit • LOW")
        else -> Triple(StatusOkBg, StatusOkText, "$quantity $unit")
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SyncStatusChip(
    status: SyncStatusUi,
    onClick: () -> Unit
) {
    val (bg, fg, icon, text) = when {
        status.syncing -> listOf(StatusInfoBg, StatusInfoText, Icons.Default.CloudSync, "Syncing...")
        status.pendingCount > 0 -> listOf(StatusWarnBg, StatusWarnText, Icons.Default.CloudSync, "${status.pendingCount} pending")
        status.lastError != null -> listOf(StatusDangerBg, StatusDangerText, Icons.Default.CloudOff, "Offline")
        else -> listOf(StatusOkBg, StatusOkText, Icons.Default.CloudDone, "Synced")
    }
    Surface(
        color = bg as Color,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (status.syncing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = fg as Color,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Icon(
                    imageVector = icon as ImageVector,
                    contentDescription = null,
                    tint = fg as Color,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = text as String,
                color = fg,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun PhotoPickerRow(
    currentPhotoId: String?,
    repository: InventoryRepository,
    onPhotoReady: (String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            busy = true
            scope.launch {
                val saved = PhotoUtils.compressAndSaveUri(context, uri)
                if (saved != null) {
                    val (id, _) = saved
                    repository.queuePhotoForUpload(id, PhotoUtils.getPhotoFile(context, id))
                    onPhotoReady(id)
                }
                busy = false
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val tempFile = PhotoUtils.createTempCameraFile(context)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val saved = PhotoUtils.compressAndSaveUri(context, uri)
                if (saved != null) {
                    val (id, _) = saved
                    repository.queuePhotoForUpload(id, PhotoUtils.getPhotoFile(context, id))
                    onPhotoReady(id)
                }
                busy = false
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        EntityPhotoThumbnail(
            photoId = currentPhotoId,
            repository = repository,
            size = 54.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (currentPhotoId != null) "Photo attached" else "No photo attached",
                style = MaterialTheme.typography.titleMedium
            )
            if (busy) {
                Text("Compressing photo...", style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) {
                            val tempFile = PhotoUtils.createTempCameraFile(context)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                tempFile
                            )
                            pendingCameraUri = uri
                            takePictureLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Camera")
                    }
                    TextButton(onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery")
                    }
                    if (currentPhotoId != null) {
                        IconButton(onClick = { onPhotoReady(null) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove photo", tint = StatusDangerText)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhereKeptSpotsList(
    spots: List<ProductSpotBalance>,
    unit: String,
    locations: List<LocationWithPath> = emptyList(),
    onSpotClick: ((String) -> Unit)? = null
) {
    if (spots.isEmpty()) {
        Text("Not placed on any shelf yet", style = MaterialTheme.typography.bodyMedium)
        return
    }

    val rackGroups = remember(spots, locations) {
        if (locations.isEmpty()) emptyList()
        else StockDomainHelper.groupSpotsByRack(spots, locations.map { it.location })
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (rackGroups.size >= 2 || rackGroups.any { it.spots.size >= 2 }) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rackGroups.forEach { group ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${group.groupPath}: ${group.totalQuantity} $unit",
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        spots.forEach { spot ->
            Surface(
                color = BrandMint.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = if (onSpotClick != null) {
                    Modifier.fillMaxWidth().clickable { onSpotClick(spot.locationId) }
                } else {
                    Modifier.fillMaxWidth()
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = BrandEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = spot.locationPath,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${spot.quantity} $unit",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandEmerald
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StructuredZoneRackShelfForm(
    zone: String,
    rack: String,
    shelf: String,
    locations: List<LocationWithPath>,
    onZoneChange: (String) -> Unit,
    onRackChange: (String) -> Unit,
    onShelfChange: (String) -> Unit
) {
    val rawLocs = remember(locations) { locations.map { it.location } }
    val zoneChoices = remember(locations) { locations.filter { it.location.level == "ZONE" } }
    val matchedZoneEntity = remember(rawLocs, zone) {
        if (zone.isBlank()) null
        else StockDomainHelper.findMatchingChildLocation(rawLocs, null, "ZONE", zone)
    }
    val rackChoices = remember(locations, matchedZoneEntity) {
        if (matchedZoneEntity == null) emptyList()
        else locations.filter { it.location.parentId == matchedZoneEntity.id && it.location.level == "RACK" }
    }
    val matchedRackEntity = remember(rawLocs, matchedZoneEntity, rack) {
        if (matchedZoneEntity == null || rack.isBlank()) null
        else StockDomainHelper.findMatchingChildLocation(rawLocs, matchedZoneEntity.id, "RACK", rack)
    }
    val shelfChoices = remember(locations, matchedRackEntity) {
        if (matchedRackEntity == null) emptyList()
        else locations.filter { it.location.parentId == matchedRackEntity.id && it.location.level == "BIN" }
    }

    val previewText = remember(zone, rack, shelf) {
        val parts = buildList {
            if (zone.isNotBlank()) add(StockDomainHelper.normalizeLocationPart(zone, "ZONE").first)
            if (rack.isNotBlank()) add(StockDomainHelper.normalizeLocationPart(rack, "RACK").first)
            if (shelf.isNotBlank()) add(StockDomainHelper.normalizeLocationPart(shelf, "BIN").first)
        }
        parts.joinToString(" › ")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = zone,
                onValueChange = onZoneChange,
                label = { Text("Zone *") },
                placeholder = { Text("1, A, Store") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = rack,
                onValueChange = onRackChange,
                label = { Text("Rack") },
                placeholder = { Text("4, B") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = shelf,
            onValueChange = onShelfChange,
            label = { Text("Shelf / Bin (optional)") },
            placeholder = { Text("e.g., 2, Top, Box 3") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (previewText.isNotBlank()) {
            Surface(color = BrandMint.copy(alpha = 0.55f), shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = "Spot: $previewText",
                    color = BrandEmerald,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (zoneChoices.isNotEmpty()) {
            Text("Existing Zones (tap to pick)", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                zoneChoices.take(8).forEach { z ->
                    FilterChip(
                        selected = matchedZoneEntity?.id == z.location.id,
                        onClick = { onZoneChange(z.location.name) },
                        label = { Text(z.location.name) }
                    )
                }
            }
        }

        if (rackChoices.isNotEmpty()) {
            Text("Racks in ${matchedZoneEntity?.name}", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rackChoices.take(8).forEach { r ->
                    FilterChip(
                        selected = matchedRackEntity?.id == r.location.id,
                        onClick = { onRackChange(r.location.name) },
                        label = { Text(r.location.name) }
                    )
                }
            }
        }

        if (shelfChoices.isNotEmpty()) {
            Text("Shelves in ${matchedRackEntity?.name}", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                shelfChoices.take(8).forEach { s ->
                    FilterChip(
                        selected = shelf.equals(s.location.name, ignoreCase = true),
                        onClick = { onShelfChange(s.location.name) },
                        label = { Text(s.location.name) }
                    )
                }
            }
        }
    }
}

@Composable
fun QuickLocationDialog(
    locations: List<LocationWithPath>,
    onDismiss: () -> Unit,
    onSave: (zone: String, rack: String, shelf: String) -> Unit
) {
    var zone by remember { mutableStateOf("") }
    var rack by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Add Zone / Rack / Shelf") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                StructuredZoneRackShelfForm(
                    zone = zone,
                    rack = rack,
                    shelf = shelf,
                    locations = locations,
                    onZoneChange = { zone = it },
                    onRackChange = { rack = it },
                    onShelfChange = { shelf = it }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = zone.isNotBlank(),
                onClick = { onSave(zone, rack, shelf) }
            ) { Text("Save Spot") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LocationPickerDialog(
    title: String,
    locations: List<LocationWithPath>,
    selectedLocationId: String?,
    spotQuantities: Map<String, Int> = emptyMap(),
    unit: String = "",
    repository: InventoryRepository? = null,
    onSelect: (LocationWithPath) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var quickMode by remember { mutableStateOf(repository != null && locations.isEmpty()) }
    var zone by remember { mutableStateOf("") }
    var rack by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val filtered = remember(locations, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) locations
        else locations.filter {
            it.path.lowercase().contains(q) || it.location.code.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (repository != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !quickMode,
                            onClick = { quickMode = false },
                            label = { Text("Pick Existing") }
                        )
                        FilterChip(
                            selected = quickMode,
                            onClick = { quickMode = true },
                            label = { Text("Enter Zone / Rack") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (quickMode && repository != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StructuredZoneRackShelfForm(
                            zone = zone,
                            rack = rack,
                            shelf = shelf,
                            locations = locations,
                            onZoneChange = { zone = it },
                            onRackChange = { rack = it },
                            onShelfChange = { shelf = it }
                        )
                        Button(
                            enabled = zone.isNotBlank() && !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    val resolved = repository.resolveOrCreateStructuredLocation(zone, rack, shelf)
                                    saving = false
                                    onSelect(resolved)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (saving) "Saving..." else "Use This Spot")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search zone, rack, or shelf...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (filtered.isEmpty()) {
                        Text(
                            if (repository != null) "No matching spots. Switch to 'Enter Zone / Rack' above to add one right now."
                            else "No locations yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            items(filtered, key = { it.location.id }) { loc ->
                                val isSelected = loc.location.id == selectedLocationId
                                Surface(
                                    color = if (isSelected) BrandMint else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clickable { onSelect(loc) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Place,
                                            contentDescription = null,
                                            tint = BrandEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(loc.path, style = MaterialTheme.typography.bodyLarge)
                                            val qtyHere = spotQuantities[loc.location.id] ?: 0
                                            val meta = buildString {
                                                append(loc.location.level)
                                                if (loc.location.code.isNotBlank()) append(" • ${loc.location.code}")
                                                if (qtyHere > 0) append(" • $qtyHere $unit here".trimEnd())
                                            }
                                            Text(meta, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (isSelected) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = BrandEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

enum class StockDialogMode { IN, OUT, MOVE, ADJUST }

@Composable
fun StockActionDialog(
    product: ProductWithStock,
    locations: List<LocationWithPath>,
    initialMode: StockDialogMode = StockDialogMode.IN,
    initialLocationId: String? = null,
    repository: InventoryRepository? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        mode: StockDialogMode,
        fromLoc: LocationWithPath?,
        toLoc: LocationWithPath?,
        quantity: Int,
        reason: String
    ) -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    val existingSpotIds = remember(product) { product.spots.map { it.locationId }.toSet() }

    var fromLoc by remember {
        mutableStateOf(
            locations.firstOrNull { it.location.id == initialLocationId && it.location.id in existingSpotIds }
                ?: locations.firstOrNull { it.location.id in existingSpotIds }
        )
    }
    var toLoc by remember {
        mutableStateOf(
            locations.firstOrNull { it.location.id == initialLocationId }
                ?: locations.firstOrNull { it.location.id in existingSpotIds }
                ?: locations.firstOrNull()
        )
    }
    var qtyText by remember { mutableStateOf(if (initialMode == StockDialogMode.ADJUST) "0" else "1") }
    var reason by remember { mutableStateOf("") }
    var pickingFor by remember { mutableStateOf<String?>(null) } // "FROM" | "TO"

    LaunchedEffect(mode, toLoc) {
        if (mode == StockDialogMode.ADJUST) {
            val currentAtSpot = product.spots.firstOrNull { it.locationId == toLoc?.location?.id }?.quantity ?: 0
            qtyText = currentAtSpot.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(product.product.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Total in stock: ${product.totalQuantity} ${product.product.unit}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockDialogMode.entries.forEach { m ->
                        val label = when (m) {
                            StockDialogMode.IN -> "+ Stock In"
                            StockDialogMode.OUT -> "- Stock Out"
                            StockDialogMode.MOVE -> "Move Spot"
                            StockDialogMode.ADJUST -> "Set Count"
                        }
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(label) }
                        )
                    }
                }

                if (mode == StockDialogMode.OUT || mode == StockDialogMode.MOVE) {
                    val availableSpots = locations.filter { loc ->
                        product.spots.any { it.locationId == loc.location.id && it.quantity > 0 }
                    }
                    OutlinedButton(
                        onClick = { pickingFor = "FROM" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val qtyHere = product.spots.firstOrNull { it.locationId == fromLoc?.location?.id }?.quantity ?: 0
                        Text(
                            text = if (fromLoc != null) "From: ${fromLoc!!.path} ($qtyHere)" else "Pick Source Location",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (availableSpots.isEmpty()) {
                        Text("No stock currently in any location.", color = StatusDangerText, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (mode == StockDialogMode.IN || mode == StockDialogMode.MOVE || mode == StockDialogMode.ADJUST) {
                    OutlinedButton(
                        onClick = { pickingFor = "TO" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val prefix = when (mode) {
                            StockDialogMode.MOVE -> "To: "
                            StockDialogMode.ADJUST -> "Spot: "
                            else -> "Store in: "
                        }
                        Text(
                            text = if (toLoc != null) "$prefix${toLoc!!.path}" else "Pick Destination Location",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                    label = {
                        Text(
                            if (mode == StockDialogMode.ADJUST) "Actual Physical Count (${product.product.unit})"
                            else "Quantity (${product.product.unit})"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Note / Reason (optional)") },
                    placeholder = { Text("e.g., Issued to Reception / New box") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedQty = qtyText.toIntOrNull() ?: -1
            val valid = when (mode) {
                StockDialogMode.IN -> toLoc != null && parsedQty > 0
                StockDialogMode.OUT -> fromLoc != null && parsedQty > 0
                StockDialogMode.MOVE -> fromLoc != null && toLoc != null && fromLoc!!.location.id != toLoc!!.location.id && parsedQty > 0
                StockDialogMode.ADJUST -> toLoc != null && parsedQty >= 0
            }
            Button(
                enabled = valid,
                onClick = { onSubmit(mode, fromLoc, toLoc, parsedQty, reason) }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    val spotQtyMap = remember(product) { product.spots.associate { it.locationId to it.quantity } }
    if (pickingFor == "FROM") {
        val spotsOnly = locations.filter { l -> (spotQtyMap[l.location.id] ?: 0) > 0 }
        LocationPickerDialog(
            title = "Select Source Location",
            locations = spotsOnly,
            selectedLocationId = fromLoc?.location?.id,
            spotQuantities = spotQtyMap,
            unit = product.product.unit,
            onSelect = {
                fromLoc = it
                pickingFor = null
            },
            onDismiss = { pickingFor = null }
        )
    } else if (pickingFor == "TO") {
        LocationPickerDialog(
            title = "Select Storage Location",
            locations = locations,
            selectedLocationId = toLoc?.location?.id,
            spotQuantities = spotQtyMap,
            unit = product.product.unit,
            repository = repository,
            onSelect = {
                toLoc = it
                pickingFor = null
            },
            onDismiss = { pickingFor = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductEditorDialog(
    existing: ProductEntity?,
    prefilledBarcode: String = "",
    prefilledLocationId: String? = null,
    locations: List<LocationWithPath>,
    repository: InventoryRepository,
    onRequestBarcodeScan: ((String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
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
        zoneInput: String,
        rackInput: String,
        shelfInput: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: prefilledBarcode) }
    var category by remember { mutableStateOf(existing?.category ?: "General") }
    var unit by remember { mutableStateOf(existing?.unit ?: "pcs") }
    var minQtyText by remember { mutableStateOf((existing?.minQuantity ?: 2).toString()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var photoId by remember { mutableStateOf(existing?.photoId) }

    var useQuickLocationEntry by remember { mutableStateOf(prefilledLocationId == null) }
    var zoneInput by remember { mutableStateOf("") }
    var rackInput by remember { mutableStateOf("") }
    var shelfInput by remember { mutableStateOf("") }
    var initialLoc by remember {
        mutableStateOf(
            locations.firstOrNull { it.location.id == prefilledLocationId } ?: locations.firstOrNull()
        )
    }
    var initialQtyText by remember { mutableStateOf(if (existing == null && prefilledLocationId != null) "1" else "0") }
    var showLocPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PhotoPickerRow(
                    currentPhotoId = photoId,
                    repository = repository,
                    onPhotoReady = { photoId = it }
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU / Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minQtyText,
                        onValueChange = { minQtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Min Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode / QR Value") },
                    singleLine = true,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                onRequestBarcodeScan { scanned -> barcode = scanned }
                            }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                            }
                            IconButton(onClick = {
                                barcode = "OS-${UUID.randomUUID().toString().take(8).uppercase()}"
                            }) {
                                Icon(Icons.Default.QrCode2, contentDescription = "Generate QR code")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("General", "Stationery", "IT & Cables", "Printer Supplies", "Tools", "Pantry").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Custom Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Unit", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("pcs", "box", "pack", "ream", "set", "roll").forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u) }
                        )
                    }
                }

                if (existing == null) {
                    Text("Where Kept & Opening Quantity", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = useQuickLocationEntry,
                            onClick = { useQuickLocationEntry = true },
                            label = { Text("Zone / Rack") }
                        )
                        FilterChip(
                            selected = !useQuickLocationEntry,
                            onClick = { useQuickLocationEntry = false },
                            label = { Text("Pick Existing") }
                        )
                    }
                    if (useQuickLocationEntry) {
                        StructuredZoneRackShelfForm(
                            zone = zoneInput,
                            rack = rackInput,
                            shelf = shelfInput,
                            locations = locations,
                            onZoneChange = { zoneInput = it },
                            onRackChange = { rackInput = it },
                            onShelfChange = { shelfInput = it }
                        )
                    } else {
                        OutlinedButton(
                            onClick = { showLocPicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(initialLoc?.path ?: "Select Shelf / Location")
                        }
                    }
                    OutlinedTextField(
                        value = initialQtyText,
                        onValueChange = { initialQtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Opening Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (useQuickLocationEntry && zoneInput.isBlank() && (rackInput.isNotBlank() || shelfInput.isNotBlank() || (initialQtyText.toIntOrNull() ?: 0) > 0)) {
                        Text(
                            text = "Enter Zone above to place opening stock in that spot.",
                            color = StatusWarnText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Supplier") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        name,
                        sku,
                        barcode,
                        category,
                        unit,
                        minQtyText.toIntOrNull() ?: 0,
                        notes,
                        photoId,
                        if (useQuickLocationEntry) null else initialLoc,
                        initialQtyText.toIntOrNull() ?: 0,
                        if (useQuickLocationEntry) zoneInput else "",
                        if (useQuickLocationEntry) rackInput else "",
                        if (useQuickLocationEntry) shelfInput else ""
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showLocPicker) {
        LocationPickerDialog(
            title = "Select Initial Storage Spot",
            locations = locations,
            selectedLocationId = initialLoc?.location?.id,
            repository = repository,
            onSelect = {
                initialLoc = it
                showLocPicker = false
            },
            onDismiss = { showLocPicker = false }
        )
    }
}

@Composable
fun LocationEditorDialog(
    existing: LocationEntity?,
    parentLocation: LocationWithPath?,
    forcedLevel: String,
    repository: InventoryRepository,
    onDismiss: () -> Unit,
    onSave: (name: String, code: String, notes: String, photoId: String?) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var code by remember { mutableStateOf(existing?.code ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var photoId by remember { mutableStateOf(existing?.photoId) }

    val levelLabel = when (existing?.level ?: forcedLevel) {
        "ZONE" -> "Room / Zone"
        "RACK" -> "Rack / Cabinet"
        else -> "Shelf / Bin / Drawer"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (existing == null) "New $levelLabel" else "Edit $levelLabel")
                if (parentLocation != null) {
                    Text("Inside: ${parentLocation.path}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PhotoPickerRow(
                    currentPhotoId = photoId,
                    repository = repository,
                    onPhotoReady = { photoId = it }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("$levelLabel Name *") },
                    placeholder = {
                        Text(
                            when (forcedLevel) {
                                "ZONE" -> "e.g., Main Store Room"
                                "RACK" -> "e.g., Steel Rack A"
                                else -> "e.g., Top Shelf / Box 4"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Short Code (optional)") },
                    placeholder = { Text("e.g., SR-A-01") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(name, code, notes, photoId) }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun QrPreviewDialog(
    title: String,
    subtitle: String,
    code: String,
    qrPayload: String,
    isLabelCard: Boolean = true,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val previewBitmap = remember(qrPayload) {
        QrLabelGenerator.generateQrBitmap(qrPayload, 480)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                }
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "QR Code",
                    modifier = Modifier
                        .size(220.dp)
                        .border(1.dp, MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(8.dp)
                )
                Spacer(Modifier.height(8.dp))
                if (code.isNotBlank()) {
                    Text(code, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val shareBmp: Bitmap = if (isLabelCard) {
                    QrLabelGenerator.generateShelfLabelBitmap(title, subtitle, code, qrPayload)
                } else {
                    previewBitmap
                }
                QrLabelGenerator.shareBitmap(
                    context = context,
                    bitmap = shareBmp,
                    fileName = "label_${System.currentTimeMillis()}.png",
                    title = "Share QR Label"
                )
            }) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share / Print")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
