package com.officestock.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TouchApp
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.SessionState
import com.officestock.app.data.local.StaffEntity
import com.officestock.app.data.local.StockMovementEntity
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.data.repository.SyncStatusUi
import com.officestock.app.ui.components.QrPreviewDialog
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.StatusDangerText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    movements: List<StockMovementEntity>,
    onExportInventoryCsv: () -> Unit,
    onExportMovementsCsv: () -> Unit,
    onExportBackupJson: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    val timeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    val filtered = remember(movements, query, typeFilter) {
        val q = query.trim().lowercase()
        movements.filter { m ->
            val matchesType = typeFilter == "ALL" || m.type == typeFilter
            val matchesQuery = q.isEmpty() ||
                m.productName.lowercase().contains(q) ||
                m.staffName.lowercase().contains(q) ||
                m.fromLocationLabel.lowercase().contains(q) ||
                m.toLocationLabel.lowercase().contains(q) ||
                m.reason.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = onExportInventoryCsv) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stock CSV")
                }
                FilledTonalButton(onClick = onExportMovementsCsv) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("History CSV")
                }
                OutlinedButton(onClick = onExportBackupJson) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Backup JSON")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search product, staff, or shelf...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL" to "All", "IN" to "Stock In", "OUT" to "Stock Out", "MOVE" to "Moved", "ADJUST" to "Adjusted")
                    .forEach { (key, label) ->
                        FilterChip(
                            selected = typeFilter == key,
                            onClick = { typeFilter = key },
                            label = { Text(label) }
                        )
                    }
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No movement logs match your filter", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { mov ->
                    MovementCard(mov = mov, formattedTime = timeFmt.format(Date(mov.createdAt)))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    session: SessionState,
    syncStatus: SyncStatusUi,
    staffList: List<StaffEntity>,
    onBack: () -> Unit,
    onSyncNow: (forceFull: Boolean) -> Unit,
    onSwitchStaff: () -> Unit,
    onSaveOfficeSettings: (officeName: String, allowPinless: Boolean) -> Unit,
    onCreateStaff: (name: String, role: String, pin: String) -> Unit,
    onUpdateStaff: (staffId: String, name: String?, role: String?, pin: String?, active: Boolean?) -> Unit,
    onExportInventoryCsv: () -> Unit,
    onExportBackupJson: () -> Unit,
    onDisconnectWorkspace: () -> Unit
) {
    var showPairingQr by remember { mutableStateOf(false) }
    var showAddStaff by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffEntity?>(null) }
    var confirmDisconnect by remember { mutableStateOf(false) }

    var officeNameInput by remember(session.officeName) { mutableStateOf(session.officeName) }
    var allowPinlessInput by remember(session.allowPinlessStaff) { mutableStateOf(session.allowPinlessStaff) }

    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Office & Sync Settings", style = MaterialTheme.typography.titleLarge)
            }
        }

        // Active Staff Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Surface(color = BrandMint, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = BrandEmerald,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(session.staffName, style = MaterialTheme.typography.titleMedium)
                        Text("${session.staffRole} • ${session.officeName}", style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedButton(onClick = onSwitchStaff) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Switch")
                    }
                }
            }
        }

        // Sync & Cloud Connection
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cloud Sync (Cloudflare D1)", style = MaterialTheme.typography.titleMedium)
                    Text("Server: ${session.serverUrl}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (syncStatus.lastSyncAt > 0L) {
                            "Last synced: ${timeFmt.format(Date(syncStatus.lastSyncAt))} • Pending local changes: ${syncStatus.pendingCount}"
                        } else {
                            "Not synced yet • Pending: ${syncStatus.pendingCount}"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (syncStatus.lastError != null) {
                        Text(syncStatus.lastError, color = StatusDangerText, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !syncStatus.syncing,
                            onClick = { onSyncNow(false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            enabled = !syncStatus.syncing,
                            onClick = { onSyncNow(true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full Resync")
                        }
                    }

                    OutlinedButton(
                        onClick = { showPairingQr = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pair Another Phone (Show QR)")
                    }
                }
            }
        }

        // Export & Backup
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reports & Backup", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onExportInventoryCsv, modifier = Modifier.weight(1f)) {
                            Text("Export CSV")
                        }
                        OutlinedButton(onClick = onExportBackupJson, modifier = Modifier.weight(1f)) {
                            Text("JSON Backup")
                        }
                    }
                }
            }
        }

        // Admin Settings & Staff Manager
        if (session.isAdmin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Admin: Office Settings", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = officeNameInput,
                            onValueChange = { officeNameInput = it },
                            label = { Text("Office Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Allow 1-tap login without PIN")
                                Text("Applies to staff who have no PIN set", style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(checked = allowPinlessInput, onCheckedChange = { allowPinlessInput = it })
                        }
                        Button(
                            enabled = officeNameInput.isNotBlank(),
                            onClick = { onSaveOfficeSettings(officeNameInput, allowPinlessInput) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Office Policy")
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Staff Members (${staffList.size})", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { showAddStaff = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Staff")
                    }
                }
            }

            items(staffList, key = { it.id }) { member ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingStaff = member }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (member.active) member.name else "${member.name} (Disabled)",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(member.role, style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(
                            imageVector = if (member.hasPin) Icons.Default.Lock else Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = BrandEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (member.hasPin) "PIN" else "1-Tap", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { confirmDisconnect = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Disconnect This Phone from Workspace", color = StatusDangerText)
            }
        }
    }

    if (showPairingQr) {
        val payload = StockDomainHelper.createPairingJson(session.serverUrl, session.officeAccessKey)
        QrPreviewDialog(
            title = "Pair Office Phone",
            subtitle = "On another phone, tap 'Scan Office Pairing QR' on the connection screen.",
            code = session.officeName,
            qrPayload = payload,
            isLabelCard = false,
            onDismiss = { showPairingQr = false }
        )
    }

    if (showAddStaff) {
        StaffEditorDialog(
            existing = null,
            onDismiss = { showAddStaff = false },
            onSave = { name, role, pin, _ ->
                showAddStaff = false
                onCreateStaff(name, role, pin ?: "")
            }
        )
    }

    val editTarget = editingStaff
    if (editTarget != null) {
        StaffEditorDialog(
            existing = editTarget,
            onDismiss = { editingStaff = null },
            onSave = { name, role, pin, active ->
                editingStaff = null
                onUpdateStaff(editTarget.id, name, role, pin, active)
            }
        )
    }

    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text("Disconnect workspace?") },
            text = { Text("This clears cached data on this phone. Synced data stays safe on your Cloudflare server.") },
            confirmButton = {
                Button(onClick = {
                    confirmDisconnect = false
                    onDisconnectWorkspace()
                }) { Text("Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StaffEditorDialog(
    existing: StaffEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, role: String, pin: String?, active: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var role by remember { mutableStateOf(existing?.role ?: "STAFF") }
    var changePin by remember { mutableStateOf(existing == null) }
    var pin by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Staff Member" else "Edit Staff Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = role == "STAFF",
                        onClick = { role = "STAFF" },
                        label = { Text("Staff") }
                    )
                    FilterChip(
                        selected = role == "ADMIN",
                        onClick = { role = "ADMIN" },
                        label = { Text("Admin") }
                    )
                }
                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Account Active", modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Change / Clear PIN", modifier = Modifier.weight(1f))
                        Switch(checked = changePin, onCheckedChange = { changePin = it })
                    }
                }
                if (changePin) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(8) },
                        label = { Text("PIN (4–8 digits, leave blank for 1-tap)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val pinValid = !changePin || pin.isEmpty() || pin.length >= 4
            Button(
                enabled = name.isNotBlank() && pinValid,
                onClick = {
                    onSave(name, role, if (changePin) pin else null, active)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
