package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.model.RgbEffectMode
import com.example.ui.components.HardwareGateStatusCard
import com.example.ui.components.LiveRgbAccentBar
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.G102UiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RgbScreen(
    uiState: G102UiState,
    onApplyRgb: (RgbEffectMode, Int, Int, Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rgb = uiState.rgbState
    var selectedMode by remember { mutableStateOf(rgb.selectedMode) }
    var red by remember { mutableIntStateOf(rgb.red) }
    var green by remember { mutableIntStateOf(rgb.green) }
    var blue by remember { mutableIntStateOf(rgb.blue) }
    var speedMs by remember { mutableIntStateOf(rgb.speedMs) }
    var brightness by remember { mutableIntStateOf(rgb.brightnessPercent) }

    LaunchedEffect(rgb.selectedMode, rgb.red, rgb.green, rgb.blue) {
        selectedMode = rgb.selectedMode
        red = rgb.red
        green = rgb.green
        blue = rgb.blue
        speedMs = rgb.speedMs
        brightness = rgb.brightnessPercent
    }

    val canWrite = uiState.connectionState is ConnectionState.Connected &&
        !uiState.readOnlyMode &&
        !uiState.connectionState.readOnlyMode &&
        rgb.supportStatus == FeatureSupportStatus.SUPPORTED &&
        !rgb.pendingWrite

    val swatches = listOf(
        "Cyan" to Color(0xFF00E5FF),
        "Purple" to Color(0xFF8B5CF6),
        "Magenta" to Color(0xFFEC4899),
        "Emerald" to Color(0xFF10B981),
        "Crimson" to Color(0xFFEF4444),
        "Ice" to Color(0xFFE2E8F0)
    )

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
                supportStatus = rgb.supportStatus,
                featureIdHex = rgb.activeFeatureId?.let { "0x%04X".format(it) } ?: "0x8071 / 0x8070",
                featureLabel = "LIGHTSYNC RGB"
            )

            NeonGamingCard(accentColor = CyberMagenta) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "LIGHTSYNC EFFECT PREVIEW",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberMagenta
                        )
                        Text(
                            text = selectedMode.label,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(red, green, blue),
                        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.size(36.dp)
                    ) {}
                }
                Spacer(modifier = Modifier.height(12.dp))
                LiveRgbAccentBar(mode = selectedMode, red = red, green = green, blue = blue)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = rgb.activeFeatureId?.let {
                        "Active Protocol Feature: 0x%04X (v${rgb.featureVersion ?: 0}, Zones/Clusters: ${rgb.zoneOrClusterCount})"
                            .format(it)
                    } ?: "Protocol Feature: Pending USB HID++ discovery (0x8071 or 0x8070)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            NeonGamingCard(accentColor = ElectricPurple) {
                Text(
                    text = "EFFECT MODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricPurple
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RgbEffectMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricPurple.copy(alpha = 0.25f),
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier.testTag("rgb_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = selectedMode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (selectedMode == RgbEffectMode.STATIC || selectedMode == RgbEffectMode.BREATHING) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "COLOR PALETTE & CHANNELS (#%02X%02X%02X)".format(red, green, blue),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        swatches.forEach { (label, swatchColor) ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .clickable {
                                        red = (swatchColor.red * 255).roundToInt()
                                        green = (swatchColor.green * 255).roundToInt()
                                        blue = (swatchColor.blue * 255).roundToInt()
                                    }
                                    .testTag("rgb_swatch_${label.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    ChannelSlider("Red", red, Color(0xFFEF4444)) { red = it }
                    ChannelSlider("Green", green, VerifiedEmerald) { green = it }
                    ChannelSlider("Blue", blue, NeonCyan) { blue = it }
                }

                if (selectedMode == RgbEffectMode.BREATHING || selectedMode == RgbEffectMode.COLOR_CYCLE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Animation Period: ${speedMs}ms",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = speedMs.toFloat(),
                        onValueChange = { speedMs = it.roundToInt() },
                        valueRange = 1000f..15000f,
                        colors = SliderDefaults.colors(thumbColor = CyberMagenta, activeTrackColor = CyberMagenta)
                    )
                    Text(
                        text = "Brightness: $brightness%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = brightness.toFloat(),
                        onValueChange = { brightness = it.roundToInt() },
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onApplyRgb(selectedMode, red, green, blue, speedMs, brightness) },
                    enabled = canWrite,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberMagenta,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("apply_rgb_button")
                ) {
                    Icon(Icons.Filled.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Apply ${selectedMode.label} to Mouse")
                }

                rgb.lastVerifiedMessage?.let { msg ->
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
}

@Composable
private fun ChannelSlider(
    label: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "$label ($value)",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.width(84.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.weight(1f)
        )
    }
}
