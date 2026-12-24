package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppLanguage
import com.example.core.Formatters
import com.example.core.LocalAppStrings
import com.example.core.PermissionsHelper
import com.example.core.ReceiptPdfPrinter
import com.example.core.signOutUser
import com.example.data.local.StoreEntity
import com.example.ui.BbfViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BbfViewModel,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onRequestSetPin: () -> Unit,
    onSignOutComplete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val store by viewModel.store.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val cloudDevices by viewModel.cloudDevices.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val cloudAuditLogs by viewModel.cloudAuditLogs.collectAsStateWithLifecycle()
    val deletedProducts by viewModel.deletedProducts.collectAsStateWithLifecycle()
    val deletedBills by viewModel.deletedBills.collectAsStateWithLifecycle()
    val deletedExpenses by viewModel.deletedExpenses.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()

    // Section tabs: 0 = General, 1 = Devices & Backup, 2 = Audit Logs, 3 = Recycle Bin
    var selectedSection by remember { mutableIntStateOf(0) }

    // Editable store fields
    var storeName by remember(store) { mutableStateOf(store?.storeName ?: "BBF – Big Boy's Fashion") }
    var storeMobile by remember(store) { mutableStateOf(store?.mobile.orEmpty()) }
    var storeAddress by remember(store) { mutableStateOf(store?.address.orEmpty()) }
    var storeGstin by remember(store) { mutableStateOf(store?.gstin.orEmpty()) }
    var storeState by remember(store) { mutableStateOf(store?.stateName.orEmpty()) }
    var receiptHeader by remember(store) { mutableStateOf(store?.receiptHeader ?: "Thank you for shopping at BBF!") }
    var exchangePolicy by remember(store) { mutableStateOf(store?.exchangePolicy ?: "Exchange within 7 days with tag & bill. No cash refund.") }
    var receiptFooter by remember(store) { mutableStateOf(store?.receiptFooter ?: "Visit Again! Follow us for new arrivals.") }
    var syncCode by remember(store) { mutableStateOf(store?.syncCode.orEmpty()) }
    var shopLatText by remember(store) { mutableStateOf(if ((store?.shopLat ?: 0.0) != 0.0) store!!.shopLat.toString() else "") }
    var shopLngText by remember(store) { mutableStateOf(if ((store?.shopLng ?: 0.0) != 0.0) store!!.shopLng.toString() else "") }
    var geofenceText by remember(store) { mutableStateOf((store?.geofenceRadiusMeters ?: 150.0).toInt().toString()) }

    // Editable prefs
    var counterName by remember(prefs.counterName) { mutableStateOf(prefs.counterName) }
    var receiptSize by remember(prefs.receiptSize) { mutableStateOf(prefs.receiptSize) }
    var receiptLang by remember(prefs.receiptLanguage) { mutableStateOf(prefs.receiptLanguage) }
    var darkness by remember(prefs.printerDarkness) { mutableFloatStateOf(prefs.printerDarkness.toFloat()) }
    var logoSize by remember(prefs.logoSize) { mutableFloatStateOf(prefs.logoSize.toFloat()) }
    var autoCutter by remember(prefs.autoCutter) { mutableStateOf(prefs.autoCutter) }
    var cashDrawer by remember(prefs.cashDrawerPulse) { mutableStateOf(prefs.cashDrawerPulse) }
    var upiId by remember(prefs.upiId) { mutableStateOf(prefs.upiId) }
    var earnPer100 by remember(prefs.loyaltyEarnPer100) { mutableStateOf(prefs.loyaltyEarnPer100.toString()) }
    var pointVal by remember(prefs.loyaltyPointValueInr) { mutableStateOf(prefs.loyaltyPointValueInr.toString()) }

    var auditTab by remember { mutableIntStateOf(0) }
    var confirmRevokeAll by remember { mutableStateOf(false) }

    // Live runtime permission status (auto-refreshes when returning from App Info settings)
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraGranted by remember { mutableStateOf(PermissionsHelper.hasCamera(context)) }
    var locationGranted by remember { mutableStateOf(PermissionsHelper.hasLocation(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = PermissionsHelper.hasCamera(context)
                locationGranted = PermissionsHelper.hasLocation(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val allPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        cameraGranted = PermissionsHelper.hasCamera(context)
        locationGranted = PermissionsHelper.hasLocation(context)
        if (cameraGranted && locationGranted) {
            viewModel.showMessage("All required permissions granted!")
        } else {
            viewModel.showMessage("Some permissions are denied. Open App Info to enable anytime.")
        }
    }

    // Location helper for setting shop GPS geofence
    @SuppressLint("MissingPermission")
    fun fetchCurrentGps() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    shopLatText = "%.6f".format(loc.latitude)
                    shopLngText = "%.6f".format(loc.longitude)
                    viewModel.showMessage("Shop GPS updated from current location.")
                } else {
                    viewModel.showMessage("No GPS fix yet. Try again outdoors or enter coordinates manually.")
                }
            }
            .addOnFailureListener {
                viewModel.showMessage("Failed to fetch GPS: ${it.localizedMessage}")
            }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchCurrentGps()
        } else {
            viewModel.showMessage("Location permission denied. Enter coordinates manually.")
        }
    }

    // JSON Backup Export & Restore launchers
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.repository.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    viewModel.showMessage("JSON backup exported successfully.")
                }.onFailure {
                    viewModel.showMessage("Backup export failed: ${it.localizedMessage}")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                }.onSuccess { content ->
                    if (content.isNotBlank()) {
                        viewModel.repository.importBackupJson(content)
                            .onSuccess { msg -> viewModel.showMessage(msg) }
                            .onFailure { viewModel.showMessage("Restore failed: ${it.localizedMessage}") }
                    }
                }.onFailure {
                    viewModel.showMessage("Could not read file: ${it.localizedMessage}")
                }
            }
        }
    }

    val firestoreDbId = remember(context) {
        runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("not-configured")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedSection,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                text = { Text("Store & POS") },
                modifier = Modifier.testTag("settings_tab_general")
            )
            Tab(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                text = { Text("Devices & Sync") },
                modifier = Modifier.testTag("settings_tab_devices")
            )
            Tab(
                selected = selectedSection == 2,
                onClick = { selectedSection = 2 },
                text = { Text(strings.auditLogs) },
                modifier = Modifier.testTag("settings_tab_audit")
            )
            Tab(
                selected = selectedSection == 3,
                onClick = { selectedSection = 3 },
                text = { Text("${strings.recycleBin} (${deletedProducts.size + deletedBills.size + deletedExpenses.size})") },
                modifier = Modifier.testTag("settings_tab_recycle")
            )
        }

        when (selectedSection) {
            // ==================== TAB 0: STORE, THEME, LANGUAGE, PRINTER, LOYALTY ====================
            0 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Appearance & Language
                item {
                    SettingsSectionCard(title = "Appearance & Language", icon = Icons.Filled.Palette) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Dark Theme (Premium Navy & Gold)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (prefs.darkTheme) "Night Mode active" else "Day Mode active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.darkTheme,
                                onCheckedChange = { viewModel.setDarkTheme(it) },
                                modifier = Modifier.testTag("settings_theme_switch")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("App Language", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = prefs.language == lang,
                                    onClick = { viewModel.setLanguage(lang) },
                                    label = { Text(lang.label) },
                                    modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = counterName,
                            onValueChange = { counterName = it },
                            label = { Text("Counter / Device Name") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { viewModel.setCounterName(counterName) }) {
                                    Icon(Icons.Filled.Save, contentDescription = "Save counter name")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Store Details & Receipt Branding
                item {
                    SettingsSectionCard(title = "Store Details & Receipt", icon = Icons.Filled.Store) {
                        OutlinedTextField(storeName, { storeName = it }, label = { Text("Store Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(storeMobile, { storeMobile = it }, label = { Text("Store Mobile") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
                            OutlinedTextField(storeGstin, { storeGstin = it.uppercase() }, label = { Text("GSTIN") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(storeAddress, { storeAddress = it }, label = { Text("Shop Address") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(storeState, { storeState = it }, label = { Text("State (for IGST)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(syncCode, { syncCode = it.uppercase() }, label = { Text("Sync Code") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(receiptHeader, { receiptHeader = it }, label = { Text("Receipt Header") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(exchangePolicy, { exchangePolicy = it }, label = { Text("Exchange Policy") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(receiptFooter, { receiptFooter = it }, label = { Text("Receipt Footer") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Shop GPS Geofence (for Attendance)", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(shopLatText, { shopLatText = it }, label = { Text("Lat") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            OutlinedTextField(shopLngText, { shopLngText = it }, label = { Text("Lng") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            OutlinedTextField(geofenceText, { geofenceText = it }, label = { Text("Radius m") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.9f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    if (hasFine || hasCoarse) fetchCurrentGps()
                                    else locationPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Use Current GPS")
                            }
                            Button(
                                onClick = {
                                    if (!isOwnerUnlocked) {
                                        onRequestOwnerUnlock()
                                        return@Button
                                    }
                                    val base = store ?: StoreEntity(storeId = "store_${viewModel.currentUserId}", ownerUid = viewModel.currentUserId)
                                    viewModel.saveStore(
                                        base.copy(
                                            storeName = storeName.trim().ifEmpty { "BBF – Big Boy's Fashion" },
                                            mobile = storeMobile.trim(),
                                            address = storeAddress.trim(),
                                            gstin = storeGstin.trim(),
                                            stateName = storeState.trim(),
                                            syncCode = syncCode.trim(),
                                            receiptHeader = receiptHeader.trim(),
                                            exchangePolicy = exchangePolicy.trim(),
                                            receiptFooter = receiptFooter.trim(),
                                            shopLat = shopLatText.toDoubleOrNull() ?: 0.0,
                                            shopLng = shopLngText.toDoubleOrNull() ?: 0.0,
                                            geofenceRadiusMeters = (geofenceText.toDoubleOrNull() ?: 150.0).coerceAtLeast(25.0)
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_save_store_btn")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.save)
                            }
                        }
                    }
                }

                // Printer Configuration
                item {
                    SettingsSectionCard(title = "Thermal & A4 Printer", icon = Icons.Filled.Print) {
                        Text("Default Paper Size", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("58MM", "80MM", "A4").forEach { sz ->
                                FilterChip(
                                    selected = receiptSize == sz,
                                    onClick = { receiptSize = sz },
                                    label = { Text(sz) }
                                )
                            }
                        }
                        Text("Default Receipt Language", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = receiptLang == "EN", onClick = { receiptLang = "EN" }, label = { Text("English") })
                            FilterChip(selected = receiptLang == "HI", onClick = { receiptLang = "HI" }, label = { Text("हिन्दी") })
                        }
                        Text("Print Darkness: ${darkness.roundToInt()}%", style = MaterialTheme.typography.bodySmall)
                        Slider(value = darkness, onValueChange = { darkness = it }, valueRange = 20f..100f)
                        Text("Logo Size: ${logoSize.roundToInt()} px", style = MaterialTheme.typography.bodySmall)
                        Slider(value = logoSize, onValueChange = { logoSize = it }, valueRange = 24f..96f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto Paper Cutter", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = autoCutter, onCheckedChange = { autoCutter = it })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Cash Drawer Pulse", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = cashDrawer, onCheckedChange = { cashDrawer = it })
                        }
                        Button(
                            onClick = {
                                viewModel.savePrinterConfig(receiptSize, receiptLang, darkness.roundToInt(), logoSize.roundToInt(), autoCutter, cashDrawer)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Save Printer Settings")
                        }
                    }
                }

                // UPI QR & VIP Loyalty
                item {
                    SettingsSectionCard(title = "UPI QR & VIP Loyalty", icon = Icons.Filled.QrCode2) {
                        OutlinedTextField(
                            value = upiId,
                            onValueChange = { upiId = it },
                            label = { Text("Shop UPI ID (e.g. bbfshop@upi)") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { viewModel.saveUpiId(upiId) }) {
                                    Icon(Icons.Filled.Check, contentDescription = "Save UPI ID")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = earnPer100,
                                onValueChange = { earnPer100 = it.filter(Char::isDigit) },
                                label = { Text("Pts per ₹100") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = pointVal,
                                onValueChange = { pointVal = it },
                                label = { Text("1 Pt Value (₹)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                if (!isOwnerUnlocked) { onRequestOwnerUnlock(); return@Button }
                                viewModel.saveLoyaltyRules(earnPer100.toIntOrNull() ?: 2, pointVal.toDoubleOrNull() ?: 1.0)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Save Loyalty Rules")
                        }
                    }
                }

                // App Permissions
                item {
                    SettingsSectionCard(title = "App Permissions", icon = Icons.Filled.VerifiedUser) {
                        Text(
                            "Gallery photo picking uses Android Photo Picker (no storage permission required).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PermissionStatusRow(
                            title = "Camera",
                            detail = "Barcode scan, AI photo search, product photos & attendance",
                            granted = cameraGranted
                        )
                        PermissionStatusRow(
                            title = "Location (GPS)",
                            detail = "Shop geofence verification for staff attendance",
                            granted = locationGranted
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val missing = PermissionsHelper.missingPermissions(context)
                                    if (missing.isEmpty()) viewModel.showMessage("All required permissions are already granted.")
                                    else allPermLauncher.launch(missing)
                                },
                                enabled = !(cameraGranted && locationGranted),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_grant_permissions_btn")
                            ) {
                                Text(if (cameraGranted && locationGranted) "All Granted" else "Grant Permissions")
                            }
                            OutlinedButton(
                                onClick = { PermissionsHelper.openAppSettings(context) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_open_app_info_btn")
                            ) {
                                Text("App Info")
                            }
                        }
                    }
                }

                // Security & Account
                item {
                    SettingsSectionCard(title = "Security & Account", icon = Icons.Filled.Security) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (prefs.ownerPinHash.isNotBlank() && !isOwnerUnlocked) onRequestOwnerUnlock()
                                    else onRequestSetPin()
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_owner_pin_btn")
                            ) {
                                Icon(Icons.Filled.Pin, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (prefs.ownerPinHash.isBlank()) "Set Owner PIN" else "Change PIN")
                            }
                            if (isOwnerUnlocked) {
                                OutlinedButton(
                                    onClick = { viewModel.lockOwnerMode() },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lock Owner")
                                }
                            }
                        }
                        Button(
                            onClick = {
                                signOutUser(credentialManager, scope) {
                                    onSignOutComplete()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_signout_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.signOut)
                        }
                    }
                }
            }

            // ==================== TAB 1: DEVICES, SYNC, BACKUP & DIAGNOSTICS ====================
            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Cloud Sync Card
                item {
                    SettingsSectionCard(title = "Cloud Sync & Status", icon = Icons.Filled.CloudSync) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (pendingSyncCount == 0) strings.synced else "$pendingSyncCount ${strings.pendingSync}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Store Code: ${store?.syncCode.orEmpty().ifBlank { "—" }}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = { viewModel.triggerSync() },
                                enabled = !syncing,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_sync_now_btn")
                            ) {
                                if (syncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("Sync Now")
                            }
                        }
                    }
                }

                // Connected Devices
                item {
                    SettingsSectionCard(title = "Connected Devices (${maxOf(devices.size, cloudDevices.size)})", icon = Icons.Filled.Devices) {
                        val mergedCount = devices.size + cloudDevices.size
                        if (mergedCount == 0) {
                            Text("No devices registered yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            devices.forEach { d ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${d.deviceName} (${d.counterName})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text("Local • Last seen: ${Formatters.dateTime(d.lastSeenAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(if (d.revoked) "Revoked" else if (d.deviceId == viewModel.repository.deviceId) "This Device" else "Active") }
                                    )
                                }
                            }
                            cloudDevices.filter { cd -> devices.none { it.deviceId == cd.id } }.forEach { cd ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${cd.deviceName} (${cd.counterName})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text("Cloud • ${cd.platform}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    AssistChip(onClick = {}, label = { Text(if (cd.revoked) "Revoked" else "Active") })
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                if (!isOwnerUnlocked) onRequestOwnerUnlock() else confirmRevokeAll = true
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_revoke_devices_btn")
                        ) {
                            Icon(Icons.Filled.NoAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Logout All Staff Devices")
                        }
                    }
                }

                // JSON Backup & Restore
                item {
                    SettingsSectionCard(title = strings.backupRestore, icon = Icons.Filled.Backup) {
                        Text(
                            "Export your full offline catalog, customers, staff & expenses as a JSON file or share it securely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    exportJsonLauncher.launch("BBF_Backup_${Formatters.dayKey()}.json")
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_export_backup_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (!isOwnerUnlocked) onRequestOwnerUnlock()
                                    else importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_import_backup_btn")
                            ) {
                                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = viewModel.repository.exportBackupJson()
                                    val file = File(context.cacheDir, "BBF_Backup_${Formatters.dayKey()}.json")
                                    file.writeText(json, Charsets.UTF_8)
                                    ReceiptPdfPrinter.shareFile(context, file, "application/json", "Share BBF Backup JSON")
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share Backup JSON")
                        }
                    }
                }

                // System Health Diagnostics
                item {
                    SettingsSectionCard(title = "System Health Diagnostics", icon = Icons.Filled.HealthAndSafety) {
                        DiagRow("Active Products", products.size.toString())
                        DiagRow("Saved Bills", bills.size.toString())
                        DiagRow("Customers", customers.size.toString())
                        DiagRow("Pending Sync Queue", pendingSyncCount.toString())
                        DiagRow("Device ID", viewModel.repository.deviceId.take(26))
                        DiagRow("Firestore DB", firestoreDbId.take(28))
                    }
                }
            }

            // ==================== TAB 2: AUDIT LOGS (LOCAL + IMMUTABLE CLOUD) ====================
            2 -> Column(modifier = Modifier.fillMaxSize()) {
                PrimaryTabRow(selectedTabIndex = auditTab) {
                    Tab(selected = auditTab == 0, onClick = { auditTab = 0 }, text = { Text("Local (${auditLogs.size})") })
                    Tab(selected = auditTab == 1, onClick = { auditTab = 1 }, text = { Text("Cloud (${cloudAuditLogs.size})") })
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (auditTab == 0) {
                        if (auditLogs.isEmpty()) {
                            item {
                                Text("No local audit entries recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                            }
                        } else {
                            items(auditLogs, key = { it.logId }) { log ->
                                AuditRow(log.action, log.summary, "${log.actorRole} • ${log.deviceName} • ${Formatters.dateTime(log.createdAt)}", if (log.synced) "SYNCED" else "LOCAL")
                            }
                        }
                    } else {
                        if (cloudAuditLogs.isEmpty()) {
                            item {
                                Text("No immutable cloud audit logs yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                            }
                        } else {
                            items(cloudAuditLogs, key = { it.id }) { log ->
                                val ts = log.createdAt?.toDate()?.time?.let { Formatters.dateTime(it) } ?: "Syncing..."
                                AuditRow(log.action, log.summary, "${log.actorRole} • ${log.deviceName} • $ts", "CLOUD")
                            }
                        }
                    }
                }
            }

            // ==================== TAB 3: RECYCLE BIN (OWNER RESTORE / PURGE) ====================
            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isOwnerUnlocked) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Owner PIN Required", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Unlock Owner Mode to restore or permanently delete records from Recycle Bin.", style = MaterialTheme.typography.bodySmall)
                                Button(onClick = onRequestOwnerUnlock, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(strings.unlockOwner)
                                }
                            }
                        }
                    }
                }
                if (deletedProducts.isEmpty() && deletedBills.isEmpty() && deletedExpenses.isEmpty()) {
                    item {
                        Text("Recycle Bin is clean.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                } else {
                    if (deletedProducts.isNotEmpty()) {
                        item { Text("Deleted Garments (${deletedProducts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(deletedProducts, key = { it.productId }) { p ->
                            RecycleRow(
                                title = p.name,
                                subtitle = "${p.sku} • ${Formatters.inr(p.sellingPrice)}",
                                enabled = isOwnerUnlocked,
                                onRestore = { viewModel.restoreProduct(p.productId) },
                                onPurge = { viewModel.purgeProduct(p.productId) }
                            )
                        }
                    }
                    if (deletedBills.isNotEmpty()) {
                        item { Text("Deleted Bills (${deletedBills.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(deletedBills, key = { it.billId }) { b ->
                            RecycleRow(
                                title = b.invoiceNumber,
                                subtitle = "${b.customerName} • ${Formatters.inr(b.grandTotal)}",
                                enabled = isOwnerUnlocked,
                                onRestore = { viewModel.restoreBill(b.billId) },
                                onPurge = { viewModel.purgeBill(b.billId) }
                            )
                        }
                    }
                    if (deletedExpenses.isNotEmpty()) {
                        item { Text("Deleted Expenses (${deletedExpenses.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(deletedExpenses, key = { it.expenseId }) { e ->
                            RecycleRow(
                                title = e.title,
                                subtitle = "${e.category} • ${Formatters.inr(e.amount)}",
                                enabled = isOwnerUnlocked,
                                onRestore = { viewModel.restoreExpense(e.expenseId) },
                                onPurge = { viewModel.purgeExpense(e.expenseId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmRevokeAll) {
        AlertDialog(
            onDismissRequest = { confirmRevokeAll = false },
            title = { Text("Logout All Staff Devices?") },
            text = { Text("All other connected counters will be marked revoked in Firestore immediately. This device stays active.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.revokeAllOtherDevices()
                        confirmRevokeAll = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Revoke Others") }
            },
            dismissButton = { TextButton(onClick = { confirmRevokeAll = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun PermissionStatusRow(title: String, detail: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AssistChip(
            onClick = {},
            label = { Text(if (granted) "Granted" else "Needed") },
            colors = AssistChipDefaults.assistChipColors(
                labelColor = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AuditRow(action: String, summary: String, meta: String, badge: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(summary, style = MaterialTheme.typography.bodySmall)
            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecycleRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onRestore: () -> Unit,
    onPurge: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRestore, enabled = enabled) {
                Icon(Icons.Filled.RestoreFromTrash, contentDescription = "Restore $title", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onPurge, enabled = enabled) {
                Icon(Icons.Filled.DeleteForever, contentDescription = "Permanently delete $title", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
