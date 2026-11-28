# G102 Control — Hardware Compatibility Report, Architecture & Build Guide

## 1. Hardware Compatibility & Protocol Verification Report

### Target Hardware
- **Phone**: Samsung Galaxy Z Fold4 (Android 12L–15+, USB-C OTG Host)
- **Mouse**: Logitech G102 LIGHTSYNC (2nd Generation) wired gaming mouse
- **Vendor ID**: `0x046D` (Logitech Inc.)
- **Candidate Product IDs**: `0xC092` (primary G102/G203 LIGHTSYNC), `0xC09D` (revision variant). Any `0x046D` device is discovered dynamically at runtime so uncatalogued revisions can still be inspected safely. (`0xC084` G102 Prodigy Gen 1 is flagged separately with a compatibility notice.)

### Protocol Inspection (Verified against `ste4ik/g102-lightsync-control`, `libratbag`, `g203-led`)
1. **USB Interface Separation**:
   - **Interface 0** (`bInterfaceClass=3, bInterfaceSubClass=1, bInterfaceProtocol=2`) is the standard **Boot Mouse HID** interface used by Android for cursor movement. Never claim this exclusively for configuration or assume all interfaces are interchangeable.
   - **Interface 1** (non-boot HID interface, typically exposing Vendor Usage Page `0xFF00` and Interrupt IN endpoint `0x82`) is the **HID++ 2.0** control channel.
   - Output reports (`0x11` 20-byte Long Reports) are sent via Interrupt OUT if present, or via standard USB HID Class Control Transfer `SET_REPORT` (`bmRequestType=0x21`, `bRequest=0x09`, `wValue=0x0211`, `wIndex=claimedInterfaceId`), while replies are read asynchronously on the Interrupt IN endpoint and correlated via Software ID (`1..15`).
2. **HID++ 2.0 Feature Discovery**:
   - `0x0000` (`IRoot`): `ping` (`fn 0x01`) verifies protocol version `>= 2.0`; `getFeature` (`fn 0x00`) resolves runtime feature indices.
   - `0x0001` (`IFeatureSet`): enumerates all implemented feature IDs, versions, and flags.
   - `0x0003` (`IFirmwareInfo`) & `0x0005` (`IDeviceTypeAndName`): read device name, unit ID, and firmware entities.
   - `0x2201` (`IAdjustableDPI`): reads sensor count, supported DPI range (including `0xE000 + step` range encoding, e.g., `200..8000` step `50`), current DPI, and writes + reads back target DPI.
   - `0x8060` (`IReportRate`): reads supported polling interval bitmask (`1ms`=1000Hz, `2ms`=500Hz, `4ms`=250Hz, `8ms`=125Hz) and current interval. Note: Onboard Memory Mode (`0x8100` mode `1`) can reject `0x8060` writes with `ERR_INVALID_ARGUMENT (0x02)`; Host Mode (`0x8100` mode `2`) may be required.
   - `0x8071` (`IRgbEffects`) / `0x8070` (`IColorLedEffects`): dynamically selected based on which feature ID the mouse exposes in `0x0001`. Supports Off, Static Color, Breathing, and Color Cycle.
   - `0x1B04` (`IReprogControlsV4`): reads physical control IDs (`CID`), Task IDs, and capability flags (`Mouse`, `Divertable`, `Persistable`). Remapping is only enabled for buttons whose hardware flags advertise support.
   - `0x8100` (`IOnboardProfiles`): inspects onboard slot count, memory mode (`Onboard` vs `Host`), and allows mode switching with user confirmation.

### Verified Here vs. Requires Physical Device Testing
- **Verified in JVM / Unit Tests (`HidppProtocolTest.kt`)**:
  - HID++ 2.0 packet framing (20-byte `0x11` reports, big-endian DPI, error frame `0xFF` decoding)
  - HID Report Descriptor parser (`0xFF00` Usage Page & `0x11` Report ID detection)
  - Handshake sequence, `0x0001` feature enumeration, `0x2201` DPI range/step parsing, `0x8060` bitmask parsing, Read-Only safety gate, and fake-transport read-back confirmation.
- **Requires Physical Hardware Testing (Galaxy Z Fold4 + G102 via OTG)**:
  - Actual Android kernel USB interface claiming (`claimInterface(intf, true)`) under Samsung One UI when Android's HID input driver is bound to the mouse.
  - Exact `0x8071` vs `0x8070` lighting payload acceptance on your specific G102 firmware build.
  - Hardware polling rate switching behavior between Onboard Mode (`1`) and Host Mode (`2`).

---

## 2. Project Architecture (MVVM + Offline-First)
- `com.example.model`: Immutable USB and HID++ state models (`ConnectionState`, `DpiConfigState`, `RgbConfigState`, `PollingRateState`, `ButtonsState`, `HidppLogEntry`).
- `com.example.protocol`: Pure Kotlin HID++ 2.0 codec (`HidppConstants`, `HidppPacket`, `HidReportDescriptorParser`, `HidppProtocolCodec`).
- `com.example.usb`: `UsbTransport` abstraction, `AndroidUsbTransport` (Android USB Host API), `UsbReceiverManager` (permission & attach/detach broadcasts).
- `com.example.data`: `G102Repository` (handshake, feature cache, write safety gate, TX/RX logging) and `PreferencesRepository` (DataStore theme, Read-Only toggle, confirmation guard, local preset backup).
- `com.example.viewmodel`: `G102ViewModel` exposing `StateFlow<G102UiState>` and confirmation modal state.
- `com.example.ui`: Adaptive Material 3 dark gaming UI (`G102App` switching between `NavigationBar`+Drawer on Z Fold4 cover screen and `NavigationRail` on unfolded inner display) across all 7 screens.

---

## 3. Build & Installation Instructions (Linux + Android Studio + Galaxy Z Fold4)

### Prerequisites on Linux
- Android Studio (Ladybug / Meerkat or newer) with JDK 11+ and Android SDK Platform 36 (`minSdk = 26`, `targetSdk = 36`).
- Enable **Developer Options** and **USB Debugging** on Samsung Galaxy Z Fold4 (`Settings -> Developer options -> USB debugging`).

### Build from Terminal (Linux)
```bash
# Debug APK
gradle :app:assembleDebug

# Run JVM + Robolectric Unit Tests
gradle :app:testDebugUnitTest

# Release APK (requires KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars)
gradle :app:assembleRelease
```
Generated debug APK path:
`app/build/outputs/apk/debug/app-debug.apk`

### Install onto Samsung Galaxy Z Fold4
```bash
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
*(Or click **Run** in Android Studio with the Fold4 connected via USB-C.)*

---

## 4. Testing & Troubleshooting Guide

### Step-by-Step Hardware Verification
1. Open **G102 Control** on the Galaxy Z Fold4 (works both folded and unfolded).
2. Connect a **data-capable USB-C OTG adapter** and plug in the **Logitech G102 LIGHTSYNC**.
3. Approve the Android USB Host permission popup (`Allow G102 Control to access G102 LIGHTSYNC Gaming Mouse?`).
4. On **Dashboard**, verify the status pill turns green (`HID++ 4.x READY` or `CONNECTED • READ-ONLY`).
5. Open **Diagnostics -> USB & Endpoints** and confirm **Interface 1** (non-boot HID) was claimed and **HID++ Features** populated (`0x2201`, `0x8060`, `0x8071`/`0x8070`, `0x1B04`, `0x8100`).
6. Test **DPI** (`800` -> `1600`) and verify the cursor speed physically changes and the read-back value confirms `1600 DPI`.
7. Test **RGB** (`Static Color`, `Breathing`, `Color Cycle`) and inspect **Diagnostics -> Protocol Logs** for any `ERR_*` frames.

### Troubleshooting
- **No USB devices found**: Many cheap USB-C adapters are power/audio-only. Ensure the adapter supports USB OTG host data, and check **Settings -> Connections -> USB** or test another mouse/flash drive.
- **`claimInterface` failed**: Some Android kernels/input managers hold Interface 0 exclusively; use **Diagnostics -> USB & Endpoints -> Select IF#1 / Probe IF#1** to target the vendor HID++ interface directly.
- **Polling rate returns `ERR_INVALID_ARGUMENT (0x02)`**: Switch **Memory Mode (`0x8100`)** to **Host Software Mode** in Polling Rate or Buttons screen, then retry.
- **USB permission prompt doesn't stick**: Samsung One UI clears temporary USB permission on unplug/reboot unless "Always open G102 Control" is checked in the system dialog.
