package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ButtonControlInfo
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.ui.components.HardwareGateStatusCard
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.G102UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ButtonsScreen(
    uiState: G102UiState,
    onRequestButtonRemap: (controlIndex: Int, buttonName: String, targetCid: Int, targetLabel: String, divertTemporary: Boolean) -> Unit,
    onRequestSwitchOnboardMode: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val buttons = uiState.buttonsState
    val onboard = uiState.onboardState

    val canWriteButtons = uiState.connectionState is ConnectionState.Connected &&
        !uiState.readOnlyMode &&
        !uiState.connectionState.readOnlyMode &&
        buttons.supportStatus == FeatureSupportStatus.SUPPORTED &&
        !buttons.pendingWrite

    val remapTargets = remember(buttons.controls) {
        if (buttons.controls.isNotEmpty()) {
            buttons.controls.map { it.cid to it.defaultName }
        } else {
            listOf(
                0x0050 to "Left Click",
                0x0051 to "Right Click",
                0x0052 to "Middle Click",
                0x0053 to "Back",
                0x0056 to "Forward",
                0x00FD to "DPI Cycle"
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HardwareGateStatusCard(
            connectionState = uiState.connectionState,
            readOnlyMode = uiState.readOnlyMode,
            supportStatus = buttons.supportStatus,
            featureIdHex = "0x1B04",
            featureLabel = "Reprogrammable Buttons"
        )

        if (onboard.supportStatus == FeatureSupportStatus.SUPPORTED) {
            NeonGamingCard(accentColor = ElectricPurple) {
                Text(
                    text = "ONBOARD PROFILE MEMORY (0x8100)",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricPurple
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${onboard.modeLabel} • Slots: ${onboard.profileCount} • DPI Stages/Slot: ${onboard.dpiPresetCountPerProfile}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onRequestSwitchOnboardMode(1) },
                        enabled = !uiState.readOnlyMode && onboard.activeMode != 1,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Onboard Mode")
                    }
                    OutlinedButton(
                        onClick = { onRequestSwitchOnboardMode(2) },
                        enabled = !uiState.readOnlyMode && onboard.activeMode != 2,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Host Mode")
                    }
                }
            }
        }

        NeonGamingCard(accentColor = NeonCyan) {
            Text(
                text = "HARDWARE BUTTON CONTROLS (0x1B04)",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Button remapping and diversion are permitted only for controls whose firmware capability flags confirm divert/remap support. Hardware macro recording is excluded if unsupported by device firmware.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (buttons.controls.isEmpty()) {
                Text(
                    text = if (buttons.supportStatus == FeatureSupportStatus.UNSUPPORTED) {
                        "Feature 0x1B04 was not advertised by this device."
                    } else {
                        "Connect mouse to enumerate physical button CIDs and capability flags."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                buttons.controls.forEach { ctrl ->
                    ButtonControlCard(
                        control = ctrl,
                        remapTargets = remapTargets,
                        canWrite = canWriteButtons,
                        onApply = { targetCid, targetLabel, divert ->
                            onRequestButtonRemap(
                                ctrl.controlIndex,
                                ctrl.defaultName,
                                targetCid,
                                targetLabel,
                                divert
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonControlCard(
    control: ButtonControlInfo,
    remapTargets: List<Pair<Int, String>>,
    canWrite: Boolean,
    onApply: (Int, String, Boolean) -> Unit
) {
    var selectedTargetCid by remember(control.cid) {
        mutableIntStateOf(control.mappedTargetCid ?: control.cid)
    }
    var divertTemp by remember(control.cid) {
        mutableStateOf(control.isTemporarilyDiverted)
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(control.defaultName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "CID ${control.cidHex} • Task ${control.taskIdHex} • Flags 0x%02X".format(control.rawFlags),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (control.isRemappable) "Configurable" else "Fixed HW",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (control.isRemappable) VerifiedEmerald else ReadOnlyAmber
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = buildList {
                    if (control.isMouseButton) add("Mouse")
                    if (control.isDivertable) add("Divertable")
                    if (control.isPersistable) add("Persistable")
                }.joinToString(" • ").ifBlank { "Standard input" },
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan
            )

            if (control.isRemappable) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    remapTargets.forEach { (cid, label) ->
                        FilterChip(
                            selected = selectedTargetCid == cid,
                            onClick = { selectedTargetCid = cid },
                            label = { Text(label) }
                        )
                    }
                }
                if (control.isDivertable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Temporary Host Diversion", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = divertTemp, onCheckedChange = { divertTemp = it })
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                val targetLabel = remapTargets.firstOrNull { it.first == selectedTargetCid }?.second
                    ?: "0x%04X".format(selectedTargetCid)
                Button(
                    onClick = { onApply(selectedTargetCid, targetLabel, divertTemp) },
                    enabled = canWrite,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = Color(0xFF060911)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("apply_btn_${control.controlIndex}")
                ) {
                    Text("Apply Mapping")
                }
            }
        }
    }
}
