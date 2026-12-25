package com.officestock.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.officestock.app.data.local.SessionState
import com.officestock.app.data.remote.RemoteStaff
import com.officestock.app.data.repository.StockDomainHelper
import com.officestock.app.ui.AuthUiState
import com.officestock.app.ui.theme.BrandEmerald
import com.officestock.app.ui.theme.BrandMint
import com.officestock.app.ui.theme.StatusDangerBg
import com.officestock.app.ui.theme.StatusDangerText

@Composable
fun AuthScreen(
    session: SessionState,
    authUi: AuthUiState,
    onConnect: (url: String, key: String) -> Unit,
    onBootstrap: (url: String, key: String, adminName: String, officeName: String, pin: String, allowPinless: Boolean) -> Unit,
    onLoginStaff: (staffId: String, pin: String?) -> Unit,
    onEditConnection: (Boolean) -> Unit,
    onScanPairingQr: (((String) -> Unit) -> Unit),
    onClearError: () -> Unit
) {
    var serverUrl by remember(session.serverUrl) { mutableStateOf(session.serverUrl) }
    var officeKey by remember(session.officeAccessKey) { mutableStateOf(session.officeAccessKey) }

    LaunchedEffect(session.isPaired, authUi.editingConnection) {
        if (session.isPaired && !authUi.editingConnection && authUi.initialized == null && !authUi.loading) {
            onConnect(session.serverUrl, session.officeAccessKey)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = BrandEmerald,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("OfficeStock", style = MaterialTheme.typography.headlineSmall)
                Text("Track stock quantities & exact locations", style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (authUi.error != null) {
            Surface(
                color = StatusDangerBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = authUi.error,
                    color = StatusDangerText,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        val showConnectionCard = !session.isPaired || authUi.editingConnection || authUi.initialized == null
        if (showConnectionCard) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = BrandEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text("Connect to Office Cloud", style = MaterialTheme.typography.titleMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            onScanPairingQr { raw ->
                                val parsed = StockDomainHelper.parsePairingJson(raw)
                                if (parsed != null) {
                                    serverUrl = parsed.url
                                    officeKey = parsed.key
                                    onClearError()
                                    onConnect(parsed.url, parsed.key)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan Office Pairing QR")
                    }

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Cloudflare Worker URL") },
                        placeholder = { Text("https://office-stock-sync.<you>.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = officeKey,
                        onValueChange = { officeKey = it },
                        label = { Text("Office Access Key") },
                        placeholder = { Text("Secret key set on Cloudflare Worker") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !authUi.loading && serverUrl.isNotBlank() && officeKey.isNotBlank(),
                        onClick = { onConnect(serverUrl, officeKey) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (authUi.loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Connect")
                    }
                }
            }
        } else if (authUi.initialized == false) {
            BootstrapOfficeCard(
                loading = authUi.loading,
                onSubmit = { officeName, adminName, pin, allowPinless ->
                    onBootstrap(serverUrl, officeKey, adminName, officeName, pin, allowPinless)
                },
                onChangeServer = { onEditConnection(true) }
            )
        } else {
            StaffPickerSection(
                authUi = authUi,
                onLoginStaff = onLoginStaff,
                onRefresh = { onConnect(session.serverUrl, session.officeAccessKey) },
                onChangeServer = { onEditConnection(true) }
            )
        }
    }
}

@Composable
private fun BootstrapOfficeCard(
    loading: Boolean,
    onSubmit: (officeName: String, adminName: String, pin: String, allowPinless: Boolean) -> Unit,
    onChangeServer: () -> Unit
) {
    var officeName by remember { mutableStateOf("Hakimi Office") }
    var adminName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var allowPinless by remember { mutableStateOf(true) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("First-Time Office Setup", style = MaterialTheme.typography.titleLarge)
            Text(
                "Create the Admin profile for your office. You can add staff members and shelves right after.",
                style = MaterialTheme.typography.bodyMedium
            )

            OutlinedTextField(
                value = officeName,
                onValueChange = { officeName = it },
                label = { Text("Office Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = adminName,
                onValueChange = { adminName = it },
                label = { Text("Your Admin Name *") },
                placeholder = { Text("e.g., Afsar") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(8) },
                label = { Text("Admin PIN (4–8 digits, optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow quick 1-tap staff login", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Staff without a PIN can tap their name without typing a password.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Switch(checked = allowPinless, onCheckedChange = { allowPinless = it })
            }

            Button(
                enabled = !loading && adminName.isNotBlank() && (pin.isEmpty() || pin.length >= 4),
                onClick = { onSubmit(officeName, adminName, pin, allowPinless) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Create Office & Start")
            }

            TextButton(onClick = onChangeServer) {
                Text("Change Server Connection")
            }
        }
    }
}

@Composable
private fun StaffPickerSection(
    authUi: AuthUiState,
    onLoginStaff: (staffId: String, pin: String?) -> Unit,
    onRefresh: () -> Unit,
    onChangeServer: () -> Unit
) {
    var pinPromptUser by remember { mutableStateOf<RemoteStaff?>(null) }
    var pinInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(authUi.officeName, style = MaterialTheme.typography.titleLarge)
                Text("Tap your name to enter", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onChangeServer) {
                Text("Server")
            }
        }

        if (authUi.loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        authUi.publicStaff.forEach { member ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !authUi.loading) {
                        if (member.hasPin) {
                            pinInput = ""
                            pinPromptUser = member
                        } else {
                            onLoginStaff(member.id, null)
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Surface(
                        color = BrandMint,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (member.role == "ADMIN") Icons.Default.AdminPanelSettings else Icons.Default.Person,
                                contentDescription = null,
                                tint = BrandEmerald
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (member.role == "ADMIN") "Admin" else "Staff",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Icon(
                        imageVector = if (member.hasPin) Icons.Default.Lock else Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = BrandEmerald
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (member.hasPin) "PIN" else "1-Tap",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandEmerald
                    )
                }
            }
        }

        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Refresh Staff List")
        }
    }

    val target = pinPromptUser
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pinPromptUser = null },
            title = { Text("Enter PIN for ${target.name}") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = pinInput.length >= 4,
                    onClick = {
                        val id = target.id
                        val entered = pinInput
                        pinPromptUser = null
                        onLoginStaff(id, entered)
                    }
                ) { Text("Sign In") }
            },
            dismissButton = {
                TextButton(onClick = { pinPromptUser = null }) { Text("Cancel") }
            }
        )
    }
}
