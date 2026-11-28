package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.G102Repository
import com.example.data.PreferencesRepository
import com.example.model.ButtonsState
import com.example.model.ConnectionState
import com.example.model.DpiConfigState
import com.example.model.HidppDeviceInfo
import com.example.model.HidppFeature
import com.example.model.HidppLogEntry
import com.example.model.LogDirection
import com.example.model.OnboardProfileState
import com.example.model.PollingRateState
import com.example.model.RgbConfigState
import com.example.model.RgbEffectMode
import com.example.model.SavedProfilePreset
import com.example.model.UsbDeviceSummary
import com.example.ui.theme.AppThemeMode
import com.example.usb.AndroidUsbTransport
import com.example.usb.UsbReceiverManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface PendingHardwareConfirmation {
    val title: String
    val message: String
    val confirmLabel: String

    data class ChangePollingRate(val targetHz: Int) : PendingHardwareConfirmation {
        override val title = "Confirm Polling Rate Change"
        override val message = "Change USB HID report rate to $targetHz Hz? Rapidly changing polling intervals may briefly re-sync USB HID input."
        override val confirmLabel = "Set $targetHz Hz"
    }

    data class SwitchOnboardMode(val targetMode: Int, val modeLabel: String) : PendingHardwareConfirmation {
        override val title = "Switch Mouse Memory Mode"
        override val message = "Switch mouse to $modeLabel via HID++ 0x8100? Polling rate and RGB behavior depend on the active mode."
        override val confirmLabel = "Switch Mode"
    }

    data class RemapButton(
        val controlIndex: Int,
        val buttonName: String,
        val targetCid: Int,
        val targetLabel: String,
        val divertTemporary: Boolean
    ) : PendingHardwareConfirmation {
        override val title = "Confirm Button Remap"
        override val message = "Update $buttonName reporting to $targetLabel" +
            (if (divertTemporary) " (temporarily diverted)" else "") +
            "? Incorrectly remapping primary clicks can affect pointer control until mouse reconnect."
        override val confirmLabel = "Apply Mapping"
    }

    data class ApplyPreset(val preset: SavedProfilePreset) : PendingHardwareConfirmation {
        override val title = "Restore Saved Profile"
        override val message = "Apply '${preset.name}' (${preset.dpi} DPI, ${preset.pollingRateHz} Hz, ${preset.rgbMode.label}) to connected hardware?"
        override val confirmLabel = "Restore Profile"
    }
}

data class G102UiState(
    val usbDevices: List<UsbDeviceSummary> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val discoveredFeatures: List<HidppFeature> = emptyList(),
    val deviceInfo: HidppDeviceInfo? = null,
    val dpiState: DpiConfigState = DpiConfigState(),
    val rgbState: RgbConfigState = RgbConfigState(),
    val pollingState: PollingRateState = PollingRateState(),
    val buttonsState: ButtonsState = ButtonsState(),
    val onboardState: OnboardProfileState = OnboardProfileState(),
    val outputModeLabel: String? = null,
    val logs: List<HidppLogEntry> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.CYBER_NAVY,
    val readOnlyMode: Boolean = false,
    val confirmDisruptiveWrites: Boolean = true,
    val savedPresets: List<SavedProfilePreset> = emptyList(),
    val selectedInterfaceOverride: Int? = null,
    val statusBannerMessage: String? = null,
    val isStatusError: Boolean = false,
    val pendingConfirmation: PendingHardwareConfirmation? = null
)

class G102ViewModel(application: Application) : AndroidViewModel(application) {

    private val transport = AndroidUsbTransport(application)
    private val repository = G102Repository(transport)
    private val preferences = PreferencesRepository(application)

    private val selectedInterfaceOverride = MutableStateFlow<Int?>(null)
    private val statusBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
    private val pendingConfirmation = MutableStateFlow<PendingHardwareConfirmation?>(null)

    private val usbReceiverManager = UsbReceiverManager(
        context = application,
        onPermissionResult = { device, granted ->
            val name = device?.productName ?: device?.deviceName ?: "USB device"
            if (granted) {
                repository.appendLog(LogDirection.INFO, "USB", "Permission granted for $name")
                postStatus("USB permission granted for $name", isError = false)
                scanUsbDevices()
                val summary = repository.usbDevices.value.firstOrNull {
                    device != null && it.deviceId == device.deviceId
                } ?: repository.usbDevices.value.firstOrNull { it.isLogitechVendor && it.hasPermission }
                if (summary != null) {
                    connectToDevice(summary.deviceKey)
                }
            } else {
                repository.appendLog(LogDirection.WARN, "USB", "USB permission denied by user for $name")
                postStatus("USB permission denied for $name. Grant permission to inspect device.", isError = true)
                scanUsbDevices()
            }
        },
        onDeviceAttached = { device ->
            val vid = device?.vendorId ?: 0
            val pid = device?.productId ?: 0
            repository.appendLog(
                LogDirection.INFO,
                "USB",
                "USB device attached: VID=0x%04X PID=0x%04X".format(vid, pid)
            )
            scanUsbDevices()
        },
        onDeviceDetached = { device ->
            val vid = device?.vendorId ?: 0
            val pid = device?.productId ?: 0
            repository.appendLog(
                LogDirection.WARN,
                "USB",
                "USB device detached: VID=0x%04X PID=0x%04X".format(vid, pid)
            )
            val currentConn = repository.connectionState.value
            val activeDeviceId = when (currentConn) {
                is ConnectionState.Connected -> currentConn.device.deviceId
                is ConnectionState.ConnectingHandshake -> currentConn.device.deviceId
                else -> null
            }
            if (device == null || activeDeviceId == device.deviceId) {
                viewModelScope.launch {
                    repository.disconnect()
                    postStatus("Mouse disconnected. USB interface released safely.", isError = true)
                }
            } else {
                scanUsbDevices()
            }
        }
    )

    private val coreFlow = combine(
        repository.usbDevices,
        repository.connectionState,
        repository.discoveredFeatures,
        repository.deviceInfo,
        repository.dpiState
    ) { devices, conn, features, info, dpi ->
        CoreSlice(devices, conn, features, info, dpi)
    }

    private val hardwareFlow = combine(
        repository.rgbState,
        repository.pollingState,
        repository.buttonsState,
        repository.onboardState,
        repository.outputModeLabel
    ) { rgb, polling, buttons, onboard, outMode ->
        HardwareSlice(rgb, polling, buttons, onboard, outMode)
    }

    private val prefsFlow = combine(
        preferences.themeMode,
        preferences.readOnlyMode,
        preferences.confirmDisruptiveWrites,
        preferences.savedPresets
    ) { theme, readOnly, confirm, presets ->
        PrefsSlice(theme, readOnly, confirm, presets)
    }

    private val uiExtrasFlow = combine(
        repository.logs,
        selectedInterfaceOverride,
        statusBanner,
        pendingConfirmation
    ) { logs, ifaceOverride, banner, confirmDialog ->
        ExtrasSlice(logs, ifaceOverride, banner, confirmDialog)
    }

    val uiState: StateFlow<G102UiState> = combine(
        coreFlow,
        hardwareFlow,
        prefsFlow,
        uiExtrasFlow
    ) { core, hw, prefs, extras ->
        G102UiState(
            usbDevices = core.devices,
            connectionState = core.connection,
            discoveredFeatures = core.features,
            deviceInfo = core.deviceInfo,
            dpiState = core.dpi,
            rgbState = hw.rgb,
            pollingState = hw.polling,
            buttonsState = hw.buttons,
            onboardState = hw.onboard,
            outputModeLabel = hw.outMode,
            logs = extras.logs,
            themeMode = prefs.theme,
            readOnlyMode = prefs.readOnly,
            confirmDisruptiveWrites = prefs.confirm,
            savedPresets = prefs.presets,
            selectedInterfaceOverride = extras.ifaceOverride,
            statusBannerMessage = extras.banner?.first,
            isStatusError = extras.banner?.second ?: false,
            pendingConfirmation = extras.confirmDialog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = G102UiState()
    )

    init {
        usbReceiverManager.register()
        viewModelScope.launch {
            preferences.readOnlyMode.collect { readOnly ->
                repository.setReadOnlyMode(readOnly)
            }
        }
        scanUsbDevices()
    }

    override fun onCleared() {
        usbReceiverManager.unregister()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            transport.close()
        }
        super.onCleared()
    }

    fun scanUsbDevices() {
        repository.scanUsbDevices()
    }

    fun requestUsbPermission(deviceKey: String) {
        val manager = getApplication<Application>().getSystemService(Context.USB_SERVICE) as? UsbManager
        val rawDevice = transport.getRawUsbDevice(deviceKey)
        if (manager == null || rawDevice == null) {
            postStatus("USB device no longer available. Scan again.", isError = true)
            scanUsbDevices()
            return
        }
        if (manager.hasPermission(rawDevice)) {
            connectToDevice(deviceKey)
        } else {
            repository.appendLog(LogDirection.INFO, "USB", "Requesting Android USB Host permission for $deviceKey")
            usbReceiverManager.requestPermission(manager, rawDevice)
        }
    }

    fun selectInterfaceOverride(interfaceId: Int?) {
        selectedInterfaceOverride.value = interfaceId
        repository.appendLog(
            LogDirection.INFO,
            "USB",
            if (interfaceId == null) "Interface selection reset to auto-detect"
            else "Manual USB interface override set to Interface $interfaceId"
        )
    }

    fun connectToDevice(deviceKey: String, interfaceId: Int? = selectedInterfaceOverride.value) {
        viewModelScope.launch {
            val result = repository.connectAndInspect(deviceKey, interfaceId)
            if (result.isSuccess) {
                val conn = result.getOrThrow()
                postStatus(
                    "Connected to ${conn.device.productName ?: "Logitech Mouse"} (HID++ ${conn.protocolMajor}.${conn.protocolMinor})",
                    isError = false
                )
            } else {
                postStatus(
                    result.exceptionOrNull()?.message ?: "HID++ handshake failed",
                    isError = true
                )
            }
        }
    }

    fun disconnectDevice() {
        viewModelScope.launch {
            repository.disconnect()
            postStatus("Disconnected and released USB interface.", isError = false)
        }
    }

    fun applyDpi(dpi: Int) {
        viewModelScope.launch {
            val result = repository.setDpi(dpi)
            if (result.isSuccess) {
                postStatus("Verified ${result.getOrThrow()} DPI on mouse hardware.", isError = false)
            } else {
                postStatus(result.exceptionOrNull()?.message ?: "DPI update failed", isError = true)
            }
        }
    }

    fun refreshDpi() {
        viewModelScope.launch { repository.refreshDpiState() }
    }

    fun applyRgb(
        mode: RgbEffectMode,
        red: Int,
        green: Int,
        blue: Int,
        speedMs: Int,
        brightnessPercent: Int
    ) {
        viewModelScope.launch {
            val result = repository.applyRgbConfig(mode, red, green, blue, speedMs, brightnessPercent)
            if (result.isSuccess) {
                postStatus(result.getOrThrow(), isError = false)
            } else {
                postStatus(result.exceptionOrNull()?.message ?: "RGB update failed", isError = true)
            }
        }
    }

    fun requestPollingRateChange(targetHz: Int) {
        if (uiState.value.confirmDisruptiveWrites) {
            pendingConfirmation.value = PendingHardwareConfirmation.ChangePollingRate(targetHz)
        } else {
            executePollingRateChange(targetHz)
        }
    }

    private fun executePollingRateChange(targetHz: Int) {
        viewModelScope.launch {
            val result = repository.setPollingRateHz(targetHz)
            if (result.isSuccess) {
                postStatus("Polling rate verified at ${result.getOrThrow()} Hz.", isError = false)
            } else {
                postStatus(result.exceptionOrNull()?.message ?: "Polling rate change failed", isError = true)
            }
        }
    }

    fun requestSwitchOnboardMode(targetMode: Int) {
        val label = if (targetMode == 1) "Onboard Memory Mode" else "Host Software Mode"
        if (uiState.value.confirmDisruptiveWrites) {
            pendingConfirmation.value = PendingHardwareConfirmation.SwitchOnboardMode(targetMode, label)
        } else {
            executeSwitchOnboardMode(targetMode)
        }
    }

    private fun executeSwitchOnboardMode(targetMode: Int) {
        viewModelScope.launch {
            val result = repository.setOnboardMode(targetMode)
            if (result.isSuccess) {
                val label = if (result.getOrThrow() == 1) "Onboard Memory Mode" else "Host Software Mode"
                postStatus("Mouse switched to $label.", isError = false)
            } else {
                postStatus(result.exceptionOrNull()?.message ?: "Mode switch failed", isError = true)
            }
        }
    }

    fun requestButtonRemap(
        controlIndex: Int,
        buttonName: String,
        targetCid: Int,
        targetLabel: String,
        divertTemporary: Boolean
    ) {
        if (uiState.value.confirmDisruptiveWrites) {
            pendingConfirmation.value = PendingHardwareConfirmation.RemapButton(
                controlIndex, buttonName, targetCid, targetLabel, divertTemporary
            )
        } else {
            executeButtonRemap(controlIndex, targetCid, divertTemporary)
        }
    }

    private fun executeButtonRemap(
        controlIndex: Int,
        targetCid: Int,
        divertTemporary: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.remapOrDivertButton(controlIndex, targetCid, divertTemporary)
            if (result.isSuccess) {
                postStatus(result.getOrThrow(), isError = false)
            } else {
                postStatus(result.exceptionOrNull()?.message ?: "Button remap failed", isError = true)
            }
        }
    }

    fun saveCurrentAsPreset(name: String) {
        val state = uiState.value
        val dpi = state.dpiState.currentDpi ?: 800
        val hz = state.pollingState.currentRateHz ?: 1000
        val rgb = state.rgbState
        val preset = SavedProfilePreset(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Profile ${state.savedPresets.size + 1}" },
            dpi = dpi,
            pollingRateHz = hz,
            rgbMode = rgb.selectedMode,
            red = rgb.red,
            green = rgb.green,
            blue = rgb.blue,
            speedMs = rgb.speedMs,
            brightnessPercent = rgb.brightnessPercent
        )
        viewModelScope.launch {
            preferences.savePreset(preset)
            postStatus("Saved local preset '${preset.name}'.", isError = false)
        }
    }

    fun requestApplyPreset(preset: SavedProfilePreset) {
        if (uiState.value.confirmDisruptiveWrites) {
            pendingConfirmation.value = PendingHardwareConfirmation.ApplyPreset(preset)
        } else {
            executeApplyPreset(preset)
        }
    }

    private fun executeApplyPreset(preset: SavedProfilePreset) {
        viewModelScope.launch {
            val results = mutableListOf<String>()
            val dpiRes = repository.setDpi(preset.dpi)
            results += if (dpiRes.isSuccess) "DPI=${dpiRes.getOrThrow()}" else "DPI failed (${dpiRes.exceptionOrNull()?.message})"

            val rgbRes = repository.applyRgbConfig(
                mode = preset.rgbMode,
                red = preset.red,
                green = preset.green,
                blue = preset.blue,
                speedMs = preset.speedMs,
                brightnessPercent = preset.brightnessPercent
            )
            results += if (rgbRes.isSuccess) "RGB=${preset.rgbMode.label}" else "RGB failed"

            val pollRes = repository.setPollingRateHz(preset.pollingRateHz)
            results += if (pollRes.isSuccess) "Poll=${pollRes.getOrThrow()}Hz" else "Poll skipped/failed"

            val allOk = dpiRes.isSuccess && rgbRes.isSuccess
            postStatus("Preset '${preset.name}': ${results.joinToString(" • ")}", isError = !allOk)
        }
    }

    fun deletePreset(id: String) {
        viewModelScope.launch {
            preferences.deletePreset(id)
        }
    }

    fun confirmPendingAction() {
        val action = pendingConfirmation.value ?: return
        pendingConfirmation.value = null
        when (action) {
            is PendingHardwareConfirmation.ChangePollingRate -> executePollingRateChange(action.targetHz)
            is PendingHardwareConfirmation.SwitchOnboardMode -> executeSwitchOnboardMode(action.targetMode)
            is PendingHardwareConfirmation.RemapButton ->
                executeButtonRemap(action.controlIndex, action.targetCid, action.divertTemporary)
            is PendingHardwareConfirmation.ApplyPreset -> executeApplyPreset(action.preset)
        }
    }

    fun dismissPendingAction() {
        pendingConfirmation.value = null
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setReadOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setReadOnlyMode(enabled)
            repository.setReadOnlyMode(enabled)
        }
    }

    fun setConfirmDisruptiveWrites(enabled: Boolean) {
        viewModelScope.launch { preferences.setConfirmDisruptiveWrites(enabled) }
    }

    fun resetAppPreferences() {
        viewModelScope.launch {
            preferences.clearAllPreferences()
            selectedInterfaceOverride.value = null
            postStatus("App preferences and saved presets cleared.", isError = false)
        }
    }

    fun clearLogs() {
        repository.clearLogs()
    }

    fun dismissBanner() {
        statusBanner.value = null
    }

    private fun postStatus(message: String, isError: Boolean) {
        statusBanner.value = message to isError
    }

    private data class CoreSlice(
        val devices: List<UsbDeviceSummary>,
        val connection: ConnectionState,
        val features: List<HidppFeature>,
        val deviceInfo: HidppDeviceInfo?,
        val dpi: DpiConfigState
    )

    private data class HardwareSlice(
        val rgb: RgbConfigState,
        val polling: PollingRateState,
        val buttons: ButtonsState,
        val onboard: OnboardProfileState,
        val outMode: String?
    )

    private data class PrefsSlice(
        val theme: AppThemeMode,
        val readOnly: Boolean,
        val confirm: Boolean,
        val presets: List<SavedProfilePreset>
    )

    private data class ExtrasSlice(
        val logs: List<HidppLogEntry>,
        val ifaceOverride: Int?,
        val banner: Pair<String, Boolean>?,
        val confirmDialog: PendingHardwareConfirmation?
    )
}
