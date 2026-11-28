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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.ui.components.HardwareGateStatusCard
import com.example.ui.components.MetricTile
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.G102UiState

@Composable
fun PollingRateScreen(
    uiState: G102UiState,
    onRequestPollingRate: (Int) -> Unit,
    onRequestSwitchOnboardMode: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val polling = uiState.pollingState
    val onboard = uiState.onboardState
    val standardRates = listOf(125, 250, 500, 1000)

    val canWrite = uiState.connectionState is ConnectionState.Connected &&
        !uiState.readOnlyMode &&
        !uiState.connectionState.readOnlyMode &&
        polling.supportStatus == FeatureSupportStatus.SUPPORTED &&
        !polling.pendingWrite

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
            supportStatus = polling.supportStatus,
            featureIdHex = "0x8060",
            featureLabel = "USB Report Rate"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                label = "ACTIVE POLLING RATE",
                value = polling.currentRateHz?.let { "$it Hz" } ?: "-- Hz",
                subtitle = polling.currentIntervalMs?.let { "${it}ms USB interval" } ?: "Feature 0x8060",
                accentColor = NeonCyan,
                icon = Icons.Filled.Speed,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "MEMORY MODE (0x8100)",
                value = if (onboard.supportStatus == FeatureSupportStatus.SUPPORTED) {
                    if (onboard.activeMode == 2) "Host" else "Onboard"
                } else "N/A",
                subtitle = onboard.modeLabel,
                accentColor = ElectricPurple,
                modifier = Modifier.weight(1f)
            )
        }

        if (polling.requiresHostModeHint && onboard.supportStatus == FeatureSupportStatus.SUPPORTED) {
            NeonGamingCard(accentColor = ReadOnlyAmber) {
                Text(
                    text = "ONBOARD MEMORY LOCK DETECTED",
                    style = MaterialTheme.typography.labelMedium,
                    color = ReadOnlyAmber
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Logitech HID++ 2.0 firmware often rejects direct 0x8060 report-rate changes while Onboard Memory Mode (1) is active. Switch to Host Software Mode (2) first if you want temporary software polling changes.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onRequestSwitchOnboardMode(2) },
                    enabled = !uiState.readOnlyMode,
                    border = BorderStroke(1.dp, ReadOnlyAmber)
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = ReadOnlyAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Switch to Host Software Mode", color = ReadOnlyAmber)
                }
            }
        }

        NeonGamingCard(accentColor = ElectricPurple) {
            Text(
                text = "SUPPORTED USB REPORT RATES",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricPurple
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only polling intervals confirmed by the mouse's 0x8060 bitmask can be selected.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            standardRates.forEach { hz ->
                val intervalMs = 1000 / hz
                val isSupported = polling.supportedIntervalsMs.isEmpty() || intervalMs in polling.supportedIntervalsMs
                val isCurrent = polling.currentRateHz == hz

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isCurrent) NeonCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isCurrent) NeonCyan else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$hz Hz",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (isCurrent) NeonCyan else MaterialTheme.colorScheme.onSurface
                                )
                                if (isCurrent) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Active rate",
                                        tint = VerifiedEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${intervalMs}ms polling interval" + if (!isSupported) " • Unsupported by firmware" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onRequestPollingRate(hz) },
                            enabled = canWrite && isSupported && !isCurrent,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCurrent) VerifiedEmerald else ElectricPurple,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("set_polling_${hz}hz_btn")
                        ) {
                            Text(if (isCurrent) "Active" else "Set")
                        }
                    }
                }
            }

            polling.lastVerifiedMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
