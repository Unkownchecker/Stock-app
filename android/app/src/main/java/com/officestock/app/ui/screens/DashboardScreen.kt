package com.officestock.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.repository.InventoryRepository
import com.officestock.app.data.repository.LocationWithPath
import com.officestock.app.data.repository.ProductWithStock
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.ui.components.EntityPhotoThumbnail
import com.officestock.app.ui.components.StockBadge
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.StatusDangerBg
import com.officestock.app.ui.theme.StatusDangerText
import com.officestock.app.ui.theme.StatusOkText
import com.officestock.app.ui.theme.StatusWarnBg
import com.officestock.app.ui.theme.StatusWarnText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    products: List<ProductWithStock>,
    locations: List<LocationWithPath>,
    movements: List<StockMovementEntity>,
    repository: InventoryRepository,
    onScanClick: () -> Unit,
    onAddProductClick: () -> Unit,
    onLocationsClick: () -> Unit,
    onLocationClick: (String) -> Unit,
    onLowStockClick: () -> Unit,
    onProductClick: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val totalUnits = remember(products) { products.sumOf { it.totalQuantity } }
    val alertingItems = remember(products) { products.filter { it.isAlerting } }
    val recentMovements = remember(movements) { movements.take(8) }
    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val matchingProducts = remember(products, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else products.filter { StockDomainHelper.matchesProductQuery(it, searchQuery) }
    }
    val matchingLocations = remember(locations, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else locations.filter { StockDomainHelper.matchesLocationQuery(it, searchQuery) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search item, SKU, barcode, or shelf...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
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
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (searchQuery.isNotBlank()) {
            if (matchingProducts.isEmpty() && matchingLocations.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No items or locations match \"$searchQuery\"", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = onAddProductClick) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Add New Product")
                            }
                        }
                    }
                }
            } else {
                if (matchingProducts.isNotEmpty()) {
                    item {
                        Text("Matching Products (${matchingProducts.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(matchingProducts.take(20), key = { "dash_search_p_${it.product.id}" }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProductClick(item.product.id) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                EntityPhotoThumbnail(
                                    photoId = item.product.photoId,
                                    repository = repository,
                                    size = 50.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.product.name,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val spotSummary = if (item.spots.isEmpty()) {
                                        "No shelf assigned"
                                    } else {
                                        "Kept at: " + item.spots.joinToString(", ") { "${it.locationPath} (${it.quantity})" }
                                    }
                                    Text(
                                        spotSummary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StockBadge(item.totalQuantity, item.product.unit, item.product.minQuantity)
                            }
                        }
                    }
                }

                if (matchingLocations.isNotEmpty()) {
                    item {
                        Text("Matching Locations (${matchingLocations.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(matchingLocations.take(10), key = { "dash_search_l_${it.location.id}" }) { loc ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLocationClick(loc.location.id) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(Icons.Default.Place, contentDescription = null, tint = BrandEmerald)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(loc.path, fontWeight = FontWeight.SemiBold)
                                    Text("${loc.productCount} products • ${loc.totalUnits} units", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onScanClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.2f).height(52.dp)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan QR / Barcode")
                    }
                    FilledTonalButton(
                        onClick = onAddProductClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(0.9f).height(52.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Product")
                    }
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiCard(
                        title = "Products",
                        value = products.size.toString(),
                        subtitle = "$totalUnits total units",
                        icon = Icons.Default.Inventory2,
                        bg = BrandMint.copy(alpha = 0.65f),
                        tint = BrandEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = onLowStockClick
                    )
                    KpiCard(
                        title = "Low / Out",
                        value = alertingItems.size.toString(),
                        subtitle = if (alertingItems.isEmpty()) "All stocked" else "Needs restock",
                        icon = Icons.Default.Warning,
                        bg = if (alertingItems.isEmpty()) BrandMint.copy(alpha = 0.5f) else StatusWarnBg,
                        tint = if (alertingItems.isEmpty()) BrandEmerald else StatusWarnText,
                        modifier = Modifier.weight(1f),
                        onClick = onLowStockClick
                    )
                    KpiCard(
                        title = "Locations",
                        value = locations.size.toString(),
                        subtitle = "Rooms & bins",
                        icon = Icons.Default.Place,
                        bg = MaterialTheme.colorScheme.secondaryContainer,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onLocationsClick
                    )
                }
            }

            if (alertingItems.isNotEmpty()) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Low Stock Watchlist", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onLowStockClick) { Text("View All") }
                    }
                }
                items(alertingItems.take(4), key = { "alert_${it.product.id}" }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onProductClick(item.product.id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            EntityPhotoThumbnail(
                                photoId = item.product.photoId,
                                repository = repository,
                                size = 48.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.product.name,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val spotSummary = if (item.spots.isEmpty()) {
                                    "No location assigned"
                                } else {
                                    "Kept at: " + item.spots.joinToString(", ") { "${it.locationPath} (${it.quantity})" }
                                }
                                Text(
                                    spotSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StockBadge(item.totalQuantity, item.product.unit, item.product.minQuantity)
                        }
                    }
                }
            }

            item {
                Text("Recent Stock Activity", style = MaterialTheme.typography.titleMedium)
            }

            if (recentMovements.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No stock movements yet. Add a storage location and your first product to get started!",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(recentMovements, key = { "dash_${it.id}" }) { mov ->
                    MovementCard(mov = mov, formattedTime = timeFmt.format(Date(mov.createdAt)))
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = tint)
            Text(title, style = MaterialTheme.typography.labelMedium, color = tint)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun MovementCard(mov: StockMovementEntity, formattedTime: String) {
    val (badgeBg, badgeFg, signText) = when (mov.type) {
        "IN" -> Triple(BrandMint, StatusOkText, "+${kotlin.math.abs(mov.quantityDelta)}")
        "OUT" -> Triple(StatusDangerBg, StatusDangerText, "-${kotlin.math.abs(mov.quantityDelta)}")
        "MOVE" -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, "Move ${kotlin.math.abs(mov.quantityDelta)}")
        else -> {
            val prefix = if (mov.quantityDelta >= 0) "+" else ""
            Triple(StatusWarnBg, StatusWarnText, "Adj $prefix${mov.quantityDelta}")
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Surface(color = badgeBg, shape = RoundedCornerShape(10.dp)) {
                Text(
                    text = signText,
                    color = badgeFg,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(mov.productName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val locLine = when (mov.type) {
                    "IN" -> "Into: ${mov.toLocationLabel}"
                    "OUT" -> "From: ${mov.fromLocationLabel}"
                    "MOVE" -> "${mov.fromLocationLabel} → ${mov.toLocationLabel}"
                    else -> "At: ${mov.toLocationLabel.ifBlank { mov.fromLocationLabel }}"
                }
                Text(locLine, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = buildString {
                    append(mov.staffName)
                    append(" • ")
                    append(formattedTime)
                    if (mov.reason.isNotBlank()) append(" • ${mov.reason}")
                }
                Text(meta, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
