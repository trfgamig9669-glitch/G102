package com.example.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.UsbOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.model.RgbEffectMode
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ReadOnlyAmber
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.PendingHardwareConfirmation

@Composable
fun NeonGamingCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun ConnectionStatusPill(
    connectionState: ConnectionState,
    readOnlyMode: Boolean,
    modifier: Modifier = Modifier
) {
    val (label, color, icon) = when (connectionState) {
        is ConnectionState.Disconnected -> Triple("DISCONNECTED", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.UsbOff)
        is ConnectionState.DeviceDetectedNeedsPermission -> Triple("USB PERMISSION NEEDED", ReadOnlyAmber, Icons.Filled.Usb)
        is ConnectionState.ConnectingHandshake -> Triple("HID++ HANDSHAKE", NeonCyan, Icons.Filled.Sync)
        is ConnectionState.Connected -> {
            if (readOnlyMode || connectionState.readOnlyMode) {
                Triple("CONNECTED • READ-ONLY", ReadOnlyAmber, Icons.Filled.Lock)
            } else {
                Triple("HID++ ${connectionState.protocolMajor}.${connectionState.protocolMinor} READY", VerifiedEmerald, Icons.Filled.CheckCircle)
            }
        }
        is ConnectionState.Error -> Triple("CONNECTION ERROR", AlertCrimson, Icons.Filled.ErrorOutline)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LiveRgbAccentBar(
    mode: RgbEffectMode,
    red: Int,
    green: Int,
    blue: Int,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "rgb_bar")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val cycleColor1 by transition.animateColor(
        initialValue = NeonCyan,
        targetValue = ElectricPurple,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cycle_1"
    )
    val cycleColor2 by transition.animateColor(
        initialValue = ElectricPurple,
        targetValue = CyberMagenta,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cycle_2"
    )

    val userColor = Color(red.coerceIn(0, 255), green.coerceIn(0, 255), blue.coerceIn(0, 255))
    val brush = when (mode) {
        RgbEffectMode.OFF -> Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))
        RgbEffectMode.STATIC -> Brush.horizontalGradient(listOf(userColor, userColor.copy(alpha = 0.85f), userColor))
        RgbEffectMode.BREATHING -> Brush.horizontalGradient(
            listOf(userColor.copy(alpha = pulseAlpha), userColor.copy(alpha = pulseAlpha * 0.6f), userColor.copy(alpha = pulseAlpha))
        )
        RgbEffectMode.COLOR_CYCLE -> Brush.horizontalGradient(listOf(cycleColor1, cycleColor2, NeonCyan))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(brush)
    )
}

@Composable
fun ReadOnlySafetyBanner(
    onDisableReadOnly: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = ReadOnlyAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, ReadOnlyAmber.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Read-only mode active",
                    tint = ReadOnlyAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Read-Only Diagnostic Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = ReadOnlyAmber
                    )
                    Text(
                        text = "Device inspection works normally; all hardware writes are blocked.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onDisableReadOnly,
                border = BorderStroke(1.dp, ReadOnlyAmber),
                modifier = Modifier.testTag("disable_readonly_banner_btn")
            ) {
                Text("Unlock", color = ReadOnlyAmber)
            }
        }
    }
}

@Composable
fun HardwareGateStatusCard(
    connectionState: ConnectionState,
    readOnlyMode: Boolean,
    supportStatus: FeatureSupportStatus,
    featureIdHex: String,
    featureLabel: String,
    modifier: Modifier = Modifier
) {
    val message: String? = when {
        connectionState !is ConnectionState.Connected ->
            "Mouse not connected. Attach Logitech G102 via USB-C OTG and complete the HID++ 2.0 handshake on Dashboard before writing $featureLabel."
        readOnlyMode || connectionState.readOnlyMode ->
            "Read-Only Diagnostic Mode is active. Hardware writes to $featureLabel ($featureIdHex) are locked."
        supportStatus == FeatureSupportStatus.UNSUPPORTED ->
            "This mouse firmware did not report HID++ feature $featureIdHex ($featureLabel) during discovery. Write actions are disabled rather than faked."
        supportStatus == FeatureSupportStatus.UNKNOWN ->
            "Feature $featureIdHex ($featureLabel) has not been verified yet."
        else -> null
    }

    if (message != null) {
        val isError = supportStatus == FeatureSupportStatus.UNSUPPORTED
        val tint = if (isError) AlertCrimson else ReadOnlyAmber
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = tint.copy(alpha = 0.11f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.WarningAmber,
                    contentDescription = "Hardware safety notice",
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun StatusNotificationBar(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (isError) AlertCrimson else VerifiedEmerald
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = accent)
            }
        }
    }
}

@Composable
fun HardwareConfirmationDialog(
    confirmation: PendingHardwareConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = ReadOnlyAmber
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(confirmation.title, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Text(
                text = confirmation.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonCyan,
                    contentColor = Color(0xFF060911)
                ),
                modifier = Modifier.testTag("confirm_hardware_action_btn")
            ) {
                Text(confirmation.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_hardware_action_btn")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = NeonCyan,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        onClick = onClick ?: {},
        enabled = onClick != null
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accentColor
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
