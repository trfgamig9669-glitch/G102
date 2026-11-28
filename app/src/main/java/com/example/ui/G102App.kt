package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.HardwareConfirmationDialog
import com.example.ui.components.ReadOnlySafetyBanner
import com.example.ui.components.StatusNotificationBar
import com.example.ui.screens.ButtonsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DpiScreen
import com.example.ui.screens.PollingRateScreen
import com.example.ui.screens.RgbScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.G102ControlTheme
import com.example.ui.theme.NeonCyan
import com.example.viewmodel.G102ViewModel
import kotlinx.coroutines.launch

enum class G102Destination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val showInCompactBar: Boolean
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Filled.Dashboard, true),
    DPI("dpi", R.string.nav_dpi, Icons.Filled.Tune, true),
    RGB("rgb", R.string.nav_rgb, Icons.Filled.Palette, true),
    POLLING("polling", R.string.nav_polling, Icons.Filled.Speed, true),
    BUTTONS("buttons", R.string.nav_buttons, Icons.Filled.TouchApp, false),
    DIAGNOSTICS("diagnostics", R.string.nav_diagnostics, Icons.Filled.BugReport, true),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun G102App(viewModel: G102ViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: G102Destination.DASHBOARD.route
    val currentDestination = G102Destination.entries.firstOrNull { it.route == currentRoute }
        ?: G102Destination.DASHBOARD

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    fun navigateTo(dest: G102Destination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    G102ControlTheme(themeMode = uiState.themeMode) {
        uiState.pendingConfirmation?.let { pending ->
            HardwareConfirmationDialog(
                confirmation = pending,
                onConfirm = { viewModel.confirmPendingAction() },
                onDismiss = { viewModel.dismissPendingAction() }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Samsung Galaxy Z Fold4: Cover screen (~374dp) = Compact; Unfolded (~717dp+) / Tablet = Wide Rail
            val useNavigationRail = maxWidth >= 600.dp

            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !useNavigationRail,
                drawerContent = {
                    ModalDrawerSheet {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "G102 CONTROL",
                            style = MaterialTheme.typography.titleLarge,
                            color = NeonCyan,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                        G102Destination.entries.forEach { dest ->
                            NavigationDrawerItem(
                                label = { Text(stringResource(dest.labelRes)) },
                                icon = { Icon(dest.icon, contentDescription = null) },
                                selected = currentRoute == dest.route,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    navigateTo(dest)
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            G102Destination.entries.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest) },
                                    icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                navigationIcon = {
                                    if (!useNavigationRail) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("open_drawer_btn")
                                        ) {
                                            Icon(
                                                Icons.Filled.Menu,
                                                contentDescription = stringResource(R.string.cd_open_menu)
                                            )
                                        }
                                    }
                                },
                                title = {
                                    Row {
                                        Text(
                                            text = stringResource(currentDestination.labelRes),
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                },
                                actions = {
                                    ConnectionStatusPill(
                                        connectionState = uiState.connectionState,
                                        readOnlyMode = uiState.readOnlyMode,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    IconButton(
                                        onClick = { navigateTo(G102Destination.SETTINGS) },
                                        modifier = Modifier.testTag("top_settings_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Settings,
                                            contentDescription = stringResource(R.string.nav_settings)
                                        )
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            if (!useNavigationRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    G102Destination.entries
                                        .filter { it.showInCompactBar }
                                        .forEach { dest ->
                                            NavigationBarItem(
                                                selected = currentRoute == dest.route,
                                                onClick = { navigateTo(dest) },
                                                icon = {
                                                    Icon(
                                                        dest.icon,
                                                        contentDescription = stringResource(dest.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(dest.labelRes)) },
                                                modifier = Modifier.testTag("nav_${dest.route}")
                                            )
                                        }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (uiState.readOnlyMode) {
                                ReadOnlySafetyBanner(
                                    onDisableReadOnly = { viewModel.setReadOnlyMode(false) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            uiState.statusBannerMessage?.let { msg ->
                                StatusNotificationBar(
                                    message = msg,
                                    isError = uiState.isStatusError,
                                    onDismiss = { viewModel.dismissBanner() },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }

                            NavHost(
                                navController = navController,
                                startDestination = G102Destination.DASHBOARD.route,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(G102Destination.DASHBOARD.route) {
                                    DashboardScreen(
                                        uiState = uiState,
                                        onScanUsb = { viewModel.scanUsbDevices() },
                                        onRequestPermission = { viewModel.requestUsbPermission(it) },
                                        onConnectDevice = { viewModel.connectToDevice(it) },
                                        onDisconnect = { viewModel.disconnectDevice() },
                                        onNavigateToDpi = { navigateTo(G102Destination.DPI) },
                                        onNavigateToRgb = { navigateTo(G102Destination.RGB) },
                                        onNavigateToPolling = { navigateTo(G102Destination.POLLING) },
                                        onNavigateToButtons = { navigateTo(G102Destination.BUTTONS) },
                                        onNavigateToDiagnostics = { navigateTo(G102Destination.DIAGNOSTICS) },
                                        onSavePreset = { viewModel.saveCurrentAsPreset(it) },
                                        onApplyPreset = { viewModel.requestApplyPreset(it) },
                                        onDeletePreset = { viewModel.deletePreset(it) }
                                    )
                                }
                                composable(G102Destination.DPI.route) {
                                    DpiScreen(
                                        uiState = uiState,
                                        onApplyDpi = { viewModel.applyDpi(it) },
                                        onRefreshDpi = { viewModel.refreshDpi() }
                                    )
                                }
                                composable(G102Destination.RGB.route) {
                                    RgbScreen(
                                        uiState = uiState,
                                        onApplyRgb = { mode, r, g, b, speed, brightness ->
                                            viewModel.applyRgb(mode, r, g, b, speed, brightness)
                                        }
                                    )
                                }
                                composable(G102Destination.POLLING.route) {
                                    PollingRateScreen(
                                        uiState = uiState,
                                        onRequestPollingRate = { viewModel.requestPollingRateChange(it) },
                                        onRequestSwitchOnboardMode = { viewModel.requestSwitchOnboardMode(it) }
                                    )
                                }
                                composable(G102Destination.BUTTONS.route) {
                                    ButtonsScreen(
                                        uiState = uiState,
                                        onRequestButtonRemap = { idx, name, targetCid, targetLabel, divert ->
                                            viewModel.requestButtonRemap(idx, name, targetCid, targetLabel, divert)
                                        },
                                        onRequestSwitchOnboardMode = { viewModel.requestSwitchOnboardMode(it) }
                                    )
                                }
                                composable(G102Destination.DIAGNOSTICS.route) {
                                    DiagnosticsScreen(
                                        uiState = uiState,
                                        onScanUsb = { viewModel.scanUsbDevices() },
                                        onSelectInterfaceOverride = { viewModel.selectInterfaceOverride(it) },
                                        onConnectWithInterface = { key, ifaceId ->
                                            viewModel.connectToDevice(key, ifaceId)
                                        },
                                        onClearLogs = { viewModel.clearLogs() }
                                    )
                                }
                                composable(G102Destination.SETTINGS.route) {
                                    SettingsScreen(
                                        uiState = uiState,
                                        onSelectTheme = { viewModel.setThemeMode(it) },
                                        onToggleReadOnly = { viewModel.setReadOnlyMode(it) },
                                        onToggleConfirmDisruptive = { viewModel.setConfirmDisruptiveWrites(it) },
                                        onResetPreferences = { viewModel.resetAppPreferences() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
