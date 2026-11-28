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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.NeonGamingCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.viewmodel.G102UiState

@Composable
fun SettingsScreen(
    uiState: G102UiState,
    onSelectTheme: (AppThemeMode) -> Unit,
    onToggleReadOnly: (Boolean) -> Unit,
    onToggleConfirmDisruptive: (Boolean) -> Unit,
    onResetPreferences: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        NeonGamingCard(accentColor = NeonCyan) {
            Text(
                text = "APPEARANCE & DISPLAY",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.themeMode == mode,
                        onClick = { onSelectTheme(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                    )
                }
            }
        }

        NeonGamingCard(accentColor = ReadOnlyAmber) {
            Text(
                text = "HARDWARE SAFETY & PERMISSIONS",
                style = MaterialTheme.typography.labelMedium,
                color = ReadOnlyAmber
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read-Only Diagnostic Mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Block all DPI, RGB, polling rate, and button writes while keeping full HID++ inspection active.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.readOnlyMode,
                    onCheckedChange = onToggleReadOnly,
                    modifier = Modifier.testTag("switch_readonly_mode")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Confirm Disruptive Changes", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Prompt before changing polling rate, switching onboard/host mode, remapping buttons, or restoring presets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.confirmDisruptiveWrites,
                    onCheckedChange = onToggleConfirmDisruptive,
                    modifier = Modifier.testTag("switch_confirm_disruptive")
                )
            }
        }

        NeonGamingCard(accentColor = ElectricPurple) {
            Text(
                text = "SAMSUNG GALAXY Z FOLD4 OTG GUIDE",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricPurple
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "• Use a USB-C OTG adapter wired for USB data (not charge-only).\n" +
                    "• When plugging in the G102 LIGHTSYNC, tap OK on Samsung One UI's USB Host permission dialog.\n" +
                    "• Interface 0 is the Boot Mouse HID pointer; Interface 1 (or vendor usage 0xFF00) is the HID++ 2.0 channel.\n" +
                    "• If Polling Rate (0x8060) returns ERR_INVALID_ARGUMENT (0x02), switch Memory Mode (0x8100) to Host Software Mode first.\n" +
                    "• Never unplug mid-transfer; use Disconnect in Dashboard to release the claimed USB interface cleanly.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        NeonGamingCard(accentColor = AlertCrimson) {
            Text(
                text = "RESET OPTIONS",
                style = MaterialTheme.typography.labelMedium,
                color = AlertCrimson
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Clears saved local presets, theme choice, and safety toggle defaults. Does not flash or modify mouse firmware.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onResetPreferences,
                border = BorderStroke(1.dp, AlertCrimson),
                modifier = Modifier.fillMaxWidth().testTag("reset_app_prefs_btn")
            ) {
                Text("Reset App Preferences & Local Presets", color = AlertCrimson)
            }
        }
    }
}
