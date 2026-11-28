package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.HidppLogEntry
import com.example.model.LogDirection
import com.example.protocol.HidppConstants
import com.example.protocol.HidppProtocolCodec
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.G102UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    uiState: G102UiState,
    onScanUsb: () -> Unit,
    onSelectInterfaceOverride: (Int?) -> Unit,
    onConnectWithInterface: (String, Int?) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("USB & Endpoints", "HID++ Features", "Protocol Logs")

    Column(modifier = modifier.fillMaxSize()) {
        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) },
                    modifier = Modifier.testTag("diag_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> UsbInterfacesTab(
                uiState = uiState,
                onScanUsb = onScanUsb,
                onSelectInterfaceOverride = onSelectInterfaceOverride,
                onConnectWithInterface = onConnectWithInterface
            )
            1 -> HidppFeaturesTab(uiState = uiState)
            2 -> ProtocolLogsTab(
                logs = uiState.logs,
                onClearLogs = onClearLogs
            )
        }
    }
}

@Composable
private fun UsbInterfacesTab(
    uiState: G102UiState,
    onScanUsb: () -> Unit,
    onSelectInterfaceOverride: (Int?) -> Unit,
    onConnectWithInterface: (String, Int?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ATTACHED USB DEVICES (${uiState.usbDevices.size})",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan
            )
            OutlinedButton(onClick = onScanUsb, modifier = Modifier.testTag("diag_scan_usb_btn")) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Rescan")
            }
        }

        uiState.outputModeLabel?.let { mode ->
            NeonGamingCard(accentColor = VerifiedEmerald) {
                Text("ACTIVE TRANSFER PATH", style = MaterialTheme.typography.labelMedium, color = VerifiedEmerald)
                Spacer(modifier = Modifier.height(4.dp))
                Text(mode, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (uiState.usbDevices.isEmpty()) {
            NeonGamingCard {
                Text("No USB Host devices enumerated.", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Connect your Logitech G102 via a USB-C OTG data adapter. Some USB-C charging-only adapters do not route USB D+/D- lines.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            uiState.usbDevices.forEach { dev ->
                NeonGamingCard(
                    accentColor = if (dev.isLogitechVendor) NeonCyan else MaterialTheme.colorScheme.outline
                ) {
                    Text(
                        text = dev.productName ?: "USB Device ${dev.vidHex}:${dev.pidHex}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "VID ${dev.vidHex} • PID ${dev.pidHex} • Perm=${dev.hasPermission} • Key=${dev.deviceKey}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (dev.isLogitechVendor) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (dev.isKnownG102LightsyncPid) {
                        Text(
                            text = "Matched known G102 LIGHTSYNC Gen 2 PID (${dev.pidHex})",
                            style = MaterialTheme.typography.labelMedium,
                            color = VerifiedEmerald
                        )
                    } else if (dev.isLogitechVendor) {
                        Text(
                            text = "Logitech VID detected; runtime HID++ 2.0 handshake will verify compatibility.",
                            style = MaterialTheme.typography.labelMedium,
                            color = ReadOnlyAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    dev.interfaces.forEach { intf ->
                        val isOverride = uiState.selectedInterfaceOverride == intf.id
                        val isActiveClaim = (uiState.connectionState as? ConnectionState.Connected)?.claimedInterfaceId == intf.id
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isActiveClaim -> VerifiedEmerald
                                    isOverride -> NeonCyan
                                    intf.isHidppCandidate -> ElectricPurple.copy(alpha = 0.6f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Interface ${intf.id} (${intf.classLabel})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val badge = when {
                                        isActiveClaim -> "CLAIMED"
                                        intf.isBootMouse -> "Boot Mouse"
                                        intf.isHidppCandidate -> "HID++ Candidate"
                                        else -> "Other"
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActiveClaim || intf.isHidppCandidate) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "SubClass=${intf.interfaceSubclass} • Protocol=${intf.interfaceProtocol}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                intf.endpoints.forEach { ep ->
                                    Text(
                                        text = "  EP 0x%02X [%s %s] maxPkt=%dB interval=%dms".format(
                                            ep.address, ep.directionLabel, ep.transferTypeLabel, ep.maxPacketSize, ep.intervalMs
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                intf.hidDescriptor?.let { desc ->
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "HID Descriptor (${desc.byteLength}B) UsagePages=${desc.usagePages.joinToString { "0x%04X".format(it) }} Reports=${desc.reportIds.joinToString { "0x%02X".format(it) }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VerifiedEmerald
                                    )
                                }
                                if (dev.hasPermission && !intf.isBootMouse) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = isOverride,
                                            onClick = {
                                                onSelectInterfaceOverride(if (isOverride) null else intf.id)
                                            },
                                            label = { Text(if (isOverride) "Override Selected" else "Select IF#${intf.id}") }
                                        )
                                        Button(
                                            onClick = { onConnectWithInterface(dev.deviceKey, intf.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                                        ) {
                                            Text("Probe IF#${intf.id}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HidppFeaturesTab(uiState: G102UiState) {
    val samplePing = remember { HidppProtocolCodec.buildRootPing(softwareId = 1) }
    val sampleDpi = remember { HidppProtocolCodec.buildSetSensorDpi(HidppConstants.DEVICE_INDEX_DIRECT_USB, featureIndex = 0x05, softwareId = 2, dpi = 1600) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        uiState.deviceInfo?.let { info ->
            NeonGamingCard(accentColor = NeonCyan) {
                Text("DEVICE & FIRMWARE ENTITIES (0x0003 / 0x0005)", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Name: ${info.hardwareName ?: "Unknown"} (${info.deviceTypeLabel ?: "Unknown"})", style = MaterialTheme.typography.bodyMedium)
                Text("Unit ID: ${info.unitIdHex ?: "--"} • Model ID: ${info.modelIdHex ?: "--"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                info.entities.forEach { entity ->
                    Text(
                        text = "• [${entity.entityIndex}] ${entity.typeLabel}: ${entity.prefix} ${entity.version} (Build ${entity.build}, Active=${entity.isActive}, PID=0x%04X)".format(entity.transportPid),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        NeonGamingCard(accentColor = ElectricPurple) {
            Text(
                text = "DISCOVERED HID++ 2.0 FEATURE TABLE (${uiState.discoveredFeatures.size})",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricPurple
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (uiState.discoveredFeatures.isEmpty()) {
                Text(
                    text = "No feature table read yet. Connect the mouse and run the read-only HID++ 2.0 handshake.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                uiState.discoveredFeatures.forEach { feat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(feat.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Idx ${feat.featureIndexHex} • ID ${feat.featureIdHex} • v${feat.version}" +
                                    if (feat.isHidden) " [Hidden]" else if (feat.isInternal) " [Internal]" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(feat.featureIdHex, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                    }
                }
            }
        }

        NeonGamingCard {
            Text("OFFLINE PACKET DRY-RUN INSPECTOR (NOT SENT)", style = MaterialTheme.typography.labelMedium, color = ReadOnlyAmber)
            Spacer(modifier = Modifier.height(6.dp))
            Text("IRoot.ping (20B Report 0x11):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(samplePing.toHexString(), style = MaterialTheme.typography.labelSmall, color = NeonCyan)
            Spacer(modifier = Modifier.height(6.dp))
            Text("IAdjustableDPI.setSensorDpi(1600) example:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sampleDpi.toHexString(), style = MaterialTheme.typography.labelSmall, color = ElectricPurple)
        }
    }
}

@Composable
private fun ProtocolLogsTab(
    logs: List<HidppLogEntry>,
    onClearLogs: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val dump = logs.joinToString("\n") { entry ->
                        val t = timeFormatter.format(Date(entry.timestampMs))
                        "[$t] [${entry.direction}] ${entry.tag}: ${entry.message}" +
                            (entry.rawHex?.let { " | $it" } ?: "")
                    }
                    clipboard.setText(AnnotatedString(dump))
                },
                enabled = logs.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("copy_logs_btn")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Logs")
            }
            OutlinedButton(
                onClick = onClearLogs,
                enabled = logs.isNotEmpty(),
                modifier = Modifier.testTag("clear_logs_btn")
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear logs", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (logs.isEmpty()) {
            NeonGamingCard {
                Text("No protocol traffic recorded yet.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(logs, key = { it.id }) { entry ->
                    val badgeColor = when (entry.direction) {
                        LogDirection.TX -> NeonCyan
                        LogDirection.RX -> VerifiedEmerald
                        LogDirection.INFO -> ElectricPurple
                        LogDirection.WARN -> ReadOnlyAmber
                        LogDirection.ERROR -> AlertCrimson
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.direction.name} • ${entry.tag}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = badgeColor
                                )
                                Text(
                                    text = timeFormatter.format(Date(entry.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            entry.rawHex?.let { hex ->
                                Text(
                                    text = hex,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
