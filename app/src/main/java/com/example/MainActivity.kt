package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.LocalAppStrings
import com.example.core.PermissionsHelper
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.stringsFor
import com.example.data.BbfRepository
import com.example.data.local.AppPreferences
import com.example.data.local.BbfDatabase
import com.example.data.local.StoreEntity
import com.example.data.remote.CloudSyncRepository
import com.example.ui.BbfViewModel
import com.example.ui.components.OwnerPinDialog
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.screens.*
import com.example.ui.theme.BbfPosTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private enum class MainTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    POS(Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale, "nav_pos"),
    STOCK(Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_stock"),
    OWNER(Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_owner"),
    ERP(Icons.Filled.Apps, Icons.Outlined.Apps, "nav_erp"),
    SETTINGS(Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must be called BEFORE setContent, ViewModels, or Firebase AI/Firestore usage
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val authUser by Firebase.auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val user = authUser
            if (user == null) {
                BbfPosTheme(darkTheme = true) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AuthScreen(onAuthSuccess = {})
                    }
                }
            } else {
                key(user.uid) {
                    val bbfViewModel: BbfViewModel = viewModel(
                        key = "bbf_${user.uid}",
                        factory = viewModelFactory {
                            initializer {
                                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                                val db = BbfDatabase.getInstance(app, user.uid)
                                val cloud = CloudSyncRepository(app)
                                val prefs = AppPreferences(app)
                                val repo = BbfRepository(db, cloud, prefs, app)
                                BbfViewModel(
                                    app = app,
                                    repository = repo,
                                    currentUserId = user.uid,
                                    userEmail = user.email.orEmpty(),
                                    userDisplayName = user.displayName.orEmpty().ifBlank { "Store Owner" }
                                )
                            }
                        }
                    )
                    BbfAppShell(viewModel = bbfViewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BbfAppShell(viewModel: BbfViewModel) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val store by viewModel.store.collectAsStateWithLifecycle()
    val isOwnerUnlocked by viewModel.isOwnerUnlocked.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val lastReceipt by viewModel.lastReceipt.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(MainTab.POS) }
    var opsDestination by remember { mutableStateOf(OpsDestination.HUB) }
    var showAiOverlay by remember { mutableStateOf(false) }
    var showOwnerPinDialog by remember { mutableStateOf(false) }
    var pinDialogForceSetup by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }

    val startupPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.markPermissionsPromptShown()
        val ok = PermissionsHelper.allGranted(context)
        if (ok) viewModel.showMessage("Camera & Location permissions enabled!")
    }

    LaunchedEffect(prefs.permissionsPromptShown) {
        if (prefs.permissionsPromptShown || PermissionsHelper.allGranted(context)) {
            showPermissionsDialog = false
        } else {
            kotlinx.coroutines.delay(400L)
            if (!prefs.permissionsPromptShown && !PermissionsHelper.allGranted(context)) {
                showPermissionsDialog = true
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val strings = remember(prefs.language) { stringsFor(prefs.language) }

    fun tabLabel(tab: MainTab): String = when (tab) {
        MainTab.POS -> strings.navPos
        MainTab.STOCK -> strings.navInventory
        MainTab.OWNER -> strings.navDashboard
        MainTab.ERP -> strings.navOperations
        MainTab.SETTINGS -> strings.navSettings
    }

    CompositionLocalProvider(LocalAppStrings provides strings) {
        BbfPosTheme(darkTheme = prefs.darkTheme) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = store?.storeName ?: "BBF – Big Boy's Fashion",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isOwnerUnlocked) "${strings.ownerMode} • ${prefs.counterName}"
                                        else "${strings.staffMode} • ${prefs.counterName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOwnerUnlocked) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                // Pending Sync Pill
                                if (pendingSyncCount > 0 || syncing) {
                                    Surface(
                                        onClick = { viewModel.triggerSync() },
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("topbar_sync_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (syncing) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(
                                                    Icons.Filled.CloudUpload,
                                                    contentDescription = "Sync pending items",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            Text(
                                                text = "$pendingSyncCount",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                // Owner / Staff lock button
                                IconButton(
                                    onClick = {
                                        if (isOwnerUnlocked) {
                                            viewModel.lockOwnerMode()
                                            viewModel.showMessage("Switched to Staff Counter Mode.")
                                        } else {
                                            pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                            showOwnerPinDialog = true
                                        }
                                    },
                                    modifier = Modifier.testTag("topbar_owner_lock_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isOwnerUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                        contentDescription = if (isOwnerUnlocked) strings.lockOwner else strings.unlockOwner,
                                        tint = if (isOwnerUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Quick Day/Night toggle
                                IconButton(
                                    onClick = { viewModel.setDarkTheme(!prefs.darkTheme) },
                                    modifier = Modifier.testTag("topbar_theme_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (prefs.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = if (prefs.darkTheme) "Switch to Day Theme" else "Switch to Night Theme"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    },
                    bottomBar = {
                        if (!useRail && !showAiOverlay) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = tab
                                            if (tab == MainTab.ERP) opsDestination = OpsDestination.HUB
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tabLabel(tab)
                                            )
                                        },
                                        label = { Text(tabLabel(tab), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && !showAiOverlay) {
                            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = tab
                                            if (tab == MainTab.ERP) opsDestination = OpsDestination.HUB
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tabLabel(tab)
                                            )
                                        },
                                        label = { Text(tabLabel(tab), maxLines = 1) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (showAiOverlay) {
                                BackHandler { showAiOverlay = false }
                                AiSearchScreen(
                                    viewModel = viewModel,
                                    onBack = { showAiOverlay = false }
                                )
                            } else {
                                when (currentTab) {
                                    MainTab.POS -> PosScreen(
                                        viewModel = viewModel,
                                        onOpenAiSearch = { showAiOverlay = true },
                                        onOpenAddStock = { currentTab = MainTab.STOCK }
                                    )
                                    MainTab.STOCK -> InventoryScreen(
                                        viewModel = viewModel,
                                        isOwnerUnlocked = isOwnerUnlocked,
                                        onRequestOwnerUnlock = {
                                            pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                            showOwnerPinDialog = true
                                        }
                                    )
                                    MainTab.OWNER -> OwnerDashboardScreen(
                                        viewModel = viewModel,
                                        isOwnerUnlocked = isOwnerUnlocked,
                                        onRequestUnlock = {
                                            pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                            showOwnerPinDialog = true
                                        }
                                    )
                                    MainTab.ERP -> when (opsDestination) {
                                        OpsDestination.HUB -> OperationsHubScreen(
                                            onOpen = { opsDestination = it }
                                        )
                                        OpsDestination.BILLS -> BillsReturnsScreen(
                                            viewModel = viewModel,
                                            isOwnerUnlocked = isOwnerUnlocked,
                                            onRequestOwnerUnlock = {
                                                pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                                showOwnerPinDialog = true
                                            },
                                            onEditBillInPos = {
                                                opsDestination = OpsDestination.HUB
                                                currentTab = MainTab.POS
                                            },
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                        OpsDestination.KHATA_EXPENSES -> KhataExpensesScreen(
                                            viewModel = viewModel,
                                            isOwnerUnlocked = isOwnerUnlocked,
                                            onRequestOwnerUnlock = {
                                                pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                                showOwnerPinDialog = true
                                            },
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                        OpsDestination.STAFF -> StaffManagementScreen(
                                            viewModel = viewModel,
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                        OpsDestination.ATTENDANCE -> AttendanceScreen(
                                            viewModel = viewModel,
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                        OpsDestination.CASH_DRAWER -> CashDrawerScreen(
                                            viewModel = viewModel,
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                        OpsDestination.AI_SEARCH -> AiSearchScreen(
                                            viewModel = viewModel,
                                            onBack = { opsDestination = OpsDestination.HUB }
                                        )
                                    }
                                    MainTab.SETTINGS -> SettingsScreen(
                                        viewModel = viewModel,
                                        isOwnerUnlocked = isOwnerUnlocked,
                                        onRequestOwnerUnlock = {
                                            pinDialogForceSetup = prefs.ownerPinHash.isBlank()
                                            showOwnerPinDialog = true
                                        },
                                        onRequestSetPin = {
                                            pinDialogForceSetup = true
                                            showOwnerPinDialog = true
                                        },
                                        onSignOutComplete = { }
                                    )
                                }
                            }
                        }
                    }
                }

                // Receipt preview modal
                lastReceipt?.let { (bill, items) ->
                    ReceiptPreviewDialog(
                        store = store ?: StoreEntity(storeId = "default"),
                        bill = bill,
                        items = items,
                        prefs = prefs,
                        onDismiss = { viewModel.clearLastReceipt() }
                    )
                }

                // Owner PIN setup / unlock modal
                if (showOwnerPinDialog) {
                    OwnerPinDialog(
                        hasExistingPin = !pinDialogForceSetup && prefs.ownerPinHash.isNotBlank(),
                        onDismiss = { showOwnerPinDialog = false },
                        onVerify = { pin -> viewModel.verifyOwnerPin(pin) },
                        onSetPin = { newPin -> viewModel.setOwnerPin(newPin) }
                    )
                }

                // One-time Permissions Setup prompt
                if (showPermissionsDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showPermissionsDialog = false
                            viewModel.markPermissionsPromptShown()
                        },
                        icon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text("Enable Shop Permissions") },
                        text = {
                            Text(
                                "To run smoothly, BBF POS needs:\n• Camera — barcode scan, AI garment photo search, product photos & live attendance.\n• Location (GPS) — verify staff attendance inside your shop geofence.\n\nNo broad storage permission is needed for gallery photos."
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showPermissionsDialog = false
                                    startupPermLauncher.launch(PermissionsHelper.RUNTIME_PERMISSIONS)
                                },
                                modifier = Modifier.testTag("startup_grant_permissions_btn")
                            ) { Text("Allow Permissions") }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showPermissionsDialog = false
                                    viewModel.markPermissionsPromptShown()
                                }
                            ) { Text("Later") }
                        }
                    )
                }
            }
        }
    }
}
