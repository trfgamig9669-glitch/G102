package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.viewmodel.G102UiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DpiScreen(
    uiState: G102UiState,
    onApplyDpi: (Int) -> Unit,
    onRefreshDpi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dpi = uiState.dpiState
    val minDpi = dpi.minDpi ?: 200
    val maxDpi = dpi.maxDpi ?: 8000
    val stepDpi = (dpi.stepDpi ?: 50).coerceAtLeast(1)

    var sliderValue by remember { mutableFloatStateOf((dpi.currentDpi ?: 800).toFloat()) }
    LaunchedEffect(dpi.currentDpi) {
        dpi.currentDpi?.let { sliderValue = it.toFloat() }
    }

    val snappedDpi = remember(sliderValue, minDpi, maxDpi, stepDpi, dpi.discreteDpiValues) {
        if (dpi.discreteDpiValues.isNotEmpty()) {
            dpi.discreteDpiValues.minByOrNull { kotlin.math.abs(it - sliderValue.roundToInt()) }
                ?: sliderValue.roundToInt()
        } else {
            val clamped = sliderValue.roundToInt().coerceIn(minDpi, maxDpi)
            val steps = ((clamped - minDpi) + stepDpi / 2) / stepDpi
            (minDpi + steps * stepDpi).coerceIn(minDpi, maxDpi)
        }
    }

    val canWrite = uiState.connectionState is ConnectionState.Connected &&
        !uiState.readOnlyMode &&
        !uiState.connectionState.readOnlyMode &&
        dpi.supportStatus == FeatureSupportStatus.SUPPORTED &&
        !dpi.pendingWrite

    val candidatePresets = remember(dpi.discreteDpiValues, minDpi, maxDpi) {
        if (dpi.discreteDpiValues.isNotEmpty()) {
            dpi.discreteDpiValues
        } else {
            listOf(400, 800, 1200, 1600, 2400, 3200, 6400, 8000).filter { it in minDpi..maxDpi }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HardwareGateStatusCard(
                connectionState = uiState.connectionState,
                readOnlyMode = uiState.readOnlyMode,
                supportStatus = dpi.supportStatus,
                featureIdHex = "0x2201",
                featureLabel = "Adjustable DPI"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTile(
                    label = "VERIFIED ACTIVE DPI",
                    value = dpi.currentDpi?.let { "$it" } ?: "--",
                    subtitle = dpi.defaultDpi?.let { "Default: $it DPI" } ?: "Read from 0x2201",
                    accentColor = NeonCyan,
                    icon = Icons.Filled.Tune,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "HARDWARE RANGE",
                    value = if (dpi.supportStatus == FeatureSupportStatus.SUPPORTED) "$minDpi–$maxDpi" else "--",
                    subtitle = "Step: $stepDpi DPI • Sensors: ${dpi.sensorCount}",
                    accentColor = ElectricPurple,
                    modifier = Modifier.weight(1f)
                )
            }

            NeonGamingCard(accentColor = NeonCyan) {
                Text(
                    text = "TARGET SENSOR RESOLUTION",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$snappedDpi DPI",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = sliderValue.coerceIn(minDpi.toFloat(), maxDpi.toFloat()),
                    onValueChange = { sliderValue = it },
                    valueRange = minDpi.toFloat()..maxDpi.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("dpi_slider")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "PRESET STAGES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    candidatePresets.forEach { preset ->
                        val selected = snappedDpi == preset
                        FilterChip(
                            selected = selected,
                            onClick = { sliderValue = preset.toFloat() },
                            label = { Text("$preset") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("dpi_preset_$preset")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onApplyDpi(snappedDpi) },
                        enabled = canWrite,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = Color(0xFF060911)
                        ),
                        modifier = Modifier.weight(1f).testTag("apply_dpi_button")
                    ) {
                        if (dpi.pendingWrite) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply $snappedDpi DPI")
                    }
                    OutlinedButton(
                        onClick = onRefreshDpi,
                        enabled = uiState.connectionState is ConnectionState.Connected,
                        modifier = Modifier.testTag("refresh_dpi_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh DPI", modifier = Modifier.size(18.dp))
                    }
                }

                dpi.lastVerifiedMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
