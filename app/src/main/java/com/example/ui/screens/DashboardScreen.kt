package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.model.SavedProfilePreset
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.LiveRgbAccentBar
import com.example.ui.components.MetricTile
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.G102UiState

@Composable
fun DashboardScreen(
    uiState: G102UiState,
    onScanUsb: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onNavigateToDpi: () -> Unit,
    onNavigateToRgb: () -> Unit,
    onNavigateToPolling: () -> Unit,
    onNavigateToButtons: () -> Unit,
    onNavigateToDiagnostics: () -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (SavedProfilePreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var presetNameInput by remember { mutableStateOf("") }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    HeroDeviceCard(
                        uiState = uiState,
                        onScanUsb = onScanUsb,
                        onRequestPermission = onRequestPermission,
                        onConnectDevice = onConnectDevice,
                        onDisconnect = onDisconnect,
                        onNavigateToDiagnostics = onNavigateToDiagnostics,
                        modifier = Modifier.weight(1.1f)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        QuickTelemetryGrid(
                            uiState = uiState,
                            onNavigateToDpi = onNavigateToDpi,
                            onNavigateToRgb = onNavigateToRgb,
                            onNavigateToPolling = onNavigateToPolling,
                            onNavigateToButtons = onNavigateToButtons
                        )
                        SavedPresetsCard(
                            uiState = uiState,
                            presetNameInput = presetNameInput,
                            onPresetNameChange = { presetNameInput = it },
                            onSavePreset = {
                                onSavePreset(presetNameInput)
                                presetNameInput = ""
                            },
                            onApplyPreset = onApplyPreset,
                            onDeletePreset = onDeletePreset
                        )
                    }
                }
            } else {
                HeroDeviceCard(
                    uiState = uiState,
                    onScanUsb = onScanUsb,
                    onRequestPermission = onRequestPermission,
                    onConnectDevice = onConnectDevice,
                    onDisconnect = onDisconnect,
                    onNavigateToDiagnostics = onNavigateToDiagnostics
                )
                QuickTelemetryGrid(
                    uiState = uiState,
                    onNavigateToDpi = onNavigateToDpi,
                    onNavigateToRgb = onNavigateToRgb,
                    onNavigateToPolling = onNavigateToPolling,
                    onNavigateToButtons = onNavigateToButtons
                )
                SavedPresetsCard(
                    uiState = uiState,
                    presetNameInput = presetNameInput,
                    onPresetNameChange = { presetNameInput = it },
                    onSavePreset = {
                        onSavePreset(presetNameInput)
                        presetNameInput = ""
                    },
                    onApplyPreset = onApplyPreset,
                    onDeletePreset = onDeletePreset
                )
            }
        }
    }
}

@Composable
private fun HeroDeviceCard(
    uiState: G102UiState,
    onScanUsb: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onNavigateToDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val conn = uiState.connectionState
    val logitechCandidate = uiState.usbDevices.firstOrNull { it.isLogitechVendor }
        ?: uiState.usbDevices.firstOrNull()

    NeonGamingCard(
        modifier = modifier,
        accentColor = when (conn) {
            is ConnectionState.Connected -> NeonCyan
            is ConnectionState.Error -> AlertCrimson
            is ConnectionState.DeviceDetectedNeedsPermission -> ReadOnlyAmber
            else -> ElectricPurple
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(MaterialTheme.shapes.small)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_mouse_hero),
                contentDescription = stringResource(R.string.cd_mouse_hero),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x22060911),
                                Color(0xCC060911),
                                Color(0xF50A0F1D)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                ConnectionStatusPill(
                    connectionState = conn,
                    readOnlyMode = uiState.readOnlyMode
                )
                Column {
                    val title = when (conn) {
                        is ConnectionState.Connected ->
                            uiState.deviceInfo?.hardwareName
                                ?: conn.device.productName
                                ?: "Logitech HID++ Mouse"
                        is ConnectionState.DeviceDetectedNeedsPermission ->
                            conn.device.productName ?: "Logitech USB Device (${conn.device.pidHex})"
                        is ConnectionState.ConnectingHandshake ->
                            conn.device.productName ?: "Connecting..."
                        else -> "Logitech G102 LIGHTSYNC"
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    val subtitle = when (conn) {
                        is ConnectionState.Connected -> {
                            val fw = uiState.deviceInfo?.entities?.firstOrNull()?.let {
                                "${it.prefix} ${it.version} (b${it.build})"
                            } ?: "Firmware info unavailable"
                            "VID ${conn.device.vidHex} • PID ${conn.device.pidHex} • IF#${conn.claimedInterfaceId} • $fw"
                        }
                        is ConnectionState.ConnectingHandshake -> conn.stage
                        is ConnectionState.DeviceDetectedNeedsPermission ->
                            "Detected ${conn.device.vidHex}:${conn.device.pidHex} — grant Android USB Host permission"
                        is ConnectionState.Error -> conn.message
                        ConnectionState.Disconnected ->
                            if (logitechCandidate != null) {
                                "USB device attached: ${logitechCandidate.vidHex}:${logitechCandidate.pidHex}"
                            } else {
                                "Connect G102 via USB-C OTG adapter to begin"
                            }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (conn is ConnectionState.Error) AlertCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        LiveRgbAccentBar(
            mode = uiState.rgbState.selectedMode,
            red = uiState.rgbState.red,
            green = uiState.rgbState.green,
            blue = uiState.rgbState.blue
        )
        Spacer(modifier = Modifier.height(14.dp))

        when (conn) {
            is ConnectionState.Disconnected -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onScanUsb,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF060911)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scan_usb_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_scan_usb))
                    }
                    if (logitechCandidate != null) {
                        Button(
                            onClick = {
                                if (logitechCandidate.hasPermission) {
                                    onConnectDevice(logitechCandidate.deviceKey)
                                } else {
                                    onRequestPermission(logitechCandidate.deviceKey)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_candidate_button")
                        ) {
                            Icon(Icons.Filled.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (logitechCandidate.hasPermission) "Connect" else "Permit")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "OTG Checklist: Use a USB-C OTG data adapter on Galaxy Z Fold4, tap Scan USB OTG, and approve Android's USB access prompt. Feature discovery runs read-only before any writes are allowed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is ConnectionState.DeviceDetectedNeedsPermission -> {
                Button(
                    onClick = { onRequestPermission(conn.device.deviceKey) },
                    colors = ButtonDefaults.buttonColors(containerColor = ReadOnlyAmber, contentColor = Color(0xFF060911)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_usb_permission_button")
                ) {
                    Icon(Icons.Filled.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_request_permission))
                }
            }
            is ConnectionState.ConnectingHandshake -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = NeonCyan, strokeWidth = 2.5.dp)
                    Text(
                        text = conn.stage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan
                    )
                }
            }
            is ConnectionState.Connected -> {
                if (conn.device.isLegacyG102ProdigyPid) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = ReadOnlyAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ReadOnlyAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Text(
                            text = "Note: PID 0xC084 corresponds to Gen 1 G102 Prodigy rather than Gen 2 LIGHTSYNC (0xC092/0xC09D). Only discovered features will be enabled.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReadOnlyAmber,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onConnectDevice(conn.device.deviceKey) },
                        modifier = Modifier.weight(1f).testTag("resync_device_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-inspect")
                    }
                    OutlinedButton(
                        onClick = onDisconnect,
                        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f).testTag("disconnect_device_button")
                    ) {
                        Text(stringResource(R.string.action_disconnect), color = AlertCrimson)
                    }
                }
            }
            is ConnectionState.Error -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onScanUsb,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF060911)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rescan USB")
                    }
                    OutlinedButton(
                        onClick = onNavigateToDiagnostics,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Diagnostics")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTelemetryGrid(
    uiState: G102UiState,
    onNavigateToDpi: () -> Unit,
    onNavigateToRgb: () -> Unit,
    onNavigateToPolling: () -> Unit,
    onNavigateToButtons: () -> Unit
) {
    val dpiText = uiState.dpiState.currentDpi?.let { "$it DPI" }
        ?: if (uiState.dpiState.supportStatus == FeatureSupportStatus.UNSUPPORTED) "Unsupported" else "-- DPI"

    val pollingText = uiState.pollingState.currentRateHz?.let { "$it Hz" }
        ?: if (uiState.pollingState.supportStatus == FeatureSupportStatus.UNSUPPORTED) "Unsupported" else "-- Hz"

    val rgbText = if (uiState.rgbState.supportStatus == FeatureSupportStatus.SUPPORTED) {
        uiState.rgbState.selectedMode.label
    } else if (uiState.rgbState.supportStatus == FeatureSupportStatus.UNSUPPORTED) {
        "Unsupported"
    } else {
        "Not Read"
    }

    val buttonsText = if (uiState.buttonsState.supportStatus == FeatureSupportStatus.SUPPORTED) {
        "${uiState.buttonsState.controls.size} Controls"
    } else if (uiState.buttonsState.supportStatus == FeatureSupportStatus.UNSUPPORTED) {
        "Unsupported"
    } else {
        "--"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                label = "SENSOR DPI",
                value = dpiText,
                subtitle = uiState.dpiState.minDpi?.let { min ->
                    "Range $min–${uiState.dpiState.maxDpi ?: "?"}"
                } ?: "Feature 0x2201",
                accentColor = NeonCyan,
                icon = Icons.Filled.Tune,
                onClick = onNavigateToDpi,
                modifier = Modifier.weight(1f).testTag("tile_dpi")
            )
            MetricTile(
                label = "POLLING RATE",
                value = pollingText,
                subtitle = uiState.pollingState.currentIntervalMs?.let { "${it}ms interval" } ?: "Feature 0x8060",
                accentColor = ElectricPurple,
                icon = Icons.Filled.Speed,
                onClick = onNavigateToPolling,
                modifier = Modifier.weight(1f).testTag("tile_polling")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                label = "LIGHTSYNC RGB",
                value = rgbText,
                subtitle = uiState.rgbState.activeFeatureId?.let { "Feature 0x%04X".format(it) } ?: "0x8071 / 0x8070",
                accentColor = CyberMagenta,
                icon = Icons.Filled.Palette,
                onClick = onNavigateToRgb,
                modifier = Modifier.weight(1f).testTag("tile_rgb")
            )
            MetricTile(
                label = "BUTTONS & MEMORY",
                value = buttonsText,
                subtitle = if (uiState.onboardState.supportStatus == FeatureSupportStatus.SUPPORTED) {
                    uiState.onboardState.modeLabel
                } else {
                    "Feature 0x1B04"
                },
                accentColor = VerifiedEmerald,
                icon = Icons.Filled.TouchApp,
                onClick = onNavigateToButtons,
                modifier = Modifier.weight(1f).testTag("tile_buttons")
            )
        }
    }
}

@Composable
private fun SavedPresetsCard(
    uiState: G102UiState,
    presetNameInput: String,
    onPresetNameChange: (String) -> Unit,
    onSavePreset: () -> Unit,
    onApplyPreset: (SavedProfilePreset) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    val isConnected = uiState.connectionState is ConnectionState.Connected
    NeonGamingCard(accentColor = ElectricPurple) {
        Text(
            text = "LOCAL PROFILES & BACKUP",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricPurple
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Save current DPI, RGB, and polling settings locally for quick restore.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = presetNameInput,
                onValueChange = onPresetNameChange,
                label = { Text("Profile name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("preset_name_input")
            )
            Button(
                onClick = onSavePreset,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple),
                modifier = Modifier.testTag("save_preset_button")
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save preset", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save")
            }
        }
        if (uiState.savedPresets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            uiState.savedPresets.forEach { preset ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${preset.dpi} DPI • ${preset.pollingRateHz} Hz • ${preset.rgbMode.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onApplyPreset(preset) },
                                enabled = isConnected && !uiState.readOnlyMode
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Restore")
                            }
                            IconButton(onClick = { onDeletePreset(preset.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete preset ${preset.name}",
                                    tint = AlertCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
