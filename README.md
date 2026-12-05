# Classic Status Bar

A standalone LSPosed module for the Galaxy S25 **SM-S931B** running Samsung One UI 9.0 on Android 17. It uses compact Touch ID-era iPhone icon proportions with a Galaxy-specific layout. The configuration app appears in the launcher.

![Main and shade status bar layout preview](docs/layout-preview.svg)

The main bar shows the carrier and connectivity on the left, up to three eligible notification icons plus an overflow dot just to the right of the camera, and battery percentage, horizontal battery and clock on the right. Quick Settings and the notification shade share a header with active native system icons around the camera. Samsung's larger shade clock and date retain their own layout.

## Install

1. Download the newest ZIP from [Build APKs](https://github.com/cybr47/iOS-Sb/actions/workflows/build-apks.yml) and extract it. Each ZIP includes `app-debug.apk` and `app-release.apk`. A ZIP marked `release-unsigned` contains an installable debug APK and a release APK that requires signing.
2. Install the signed APK. In LSPosed Manager, enable **Classic Status Bar** and select **System UI** (`com.android.systemui`) as its only scope.
3. Restart SystemUI or reboot once so LSPosed injects the module. Open **Classic Status Bar** from the launcher. The status text shows the framework version, API and scope when the service connects.

The module requires modern API 102 and framework Remote Preferences. The saved target-device log identifies LSPosed **2.2.2 (7954)** and successful API 102 attachment by an existing module. An earlier saved log identifies **2.2.1 (7943)** and the same API. The configuration app reports the connected framework's API. [LSPosed modern module guide](https://github.com/LSPosed/LSPosed/wiki/Develop-Xposed-Modules-Using-Modern-Xposed-API)

## Settings

| Setting | Effect |
| --- | --- |
| Enable custom status bar | Turns on both custom rows or restores Samsung's rows live. |
| Custom carrier name | The default follows the device carrier. Empty custom text hides the label. The panel uses the same value and has its own visibility toggle. |
| Battery percentage | **Show only in Quick Settings** also applies to the notification shade. **Show everywhere** and **Hide everywhere** apply to both rows. The horizontal battery icon remains visible in every mode. |
| Time format | **Follow system**, **12-hour**, or **24-hour**. |
| Show AM/PM | Adds uppercase AM or PM in 12-hour mode and stores the preference while 24-hour mode is active. |
| Show carrier name in panel | Controls the shade label independently of the main bar. |
| Keep mobile signal icon in panel when connected to Wi-Fi | Shows cellular reception before Wi-Fi in the shade. Whenever Wi-Fi is connected, the main bar shows only Wi-Fi connectivity and both bars omit the mobile data label. |

Both previews share the module's glyphs, text measurement, clock formatting and overflow rules. Their connection, battery and notification controls simulate display states. With cellular only, the status bar displays the current 4G, 5G or other data label while mobile data is enabled. Charging uses green with a bolt and takes precedence over power saving yellow, which in turn takes precedence over the red fill below 20%.

The app keeps pending edits in private storage and syncs over LSPosed Remote Preferences. If the framework's preferences are unavailable before the first unlock, Android uses the Samsung layout until they become available. The launcher app works offline without an account.

## Recovery and compatibility

Turn off **Enable custom status bar** in the launcher app to restore Samsung's rows. If the launcher app or framework service is unavailable, disable **Classic Status Bar** in LSPosed Manager and reboot. LSPosed activation, module updates and removal require a fresh SystemUI process.

The module uses the native layout in landscape, during ordinary keyguard and always-on display, and wherever the verified Samsung views or a usable central cutout are missing. If a native privacy or ongoing activity chip needs space, the row reserves room for it or yields to Samsung's layout. Fewer than three icons may fit at exceptional widths or font scales.

| Module | Compatibility |
| --- | --- |
| OneUIX | Smart Connectivity edits Samsung mobile slot presentation. Classic Status Bar reads subscriber state separately. Turn off only OneUIX Smart Connectivity if the two modules visibly compete in a Samsung view. |
| LiveIsland | LiveIsland has its own camera-relative geometry. An active expanded island can overlap the custom notifications because there is no shared layout boundary. This state needs testing on the device. |
| ShadeSwitch | Classic Status Bar binds the shade header and leaves panel animation methods alone. First pull-down smoothness needs physical-device testing. |
| Other SystemUI mods | Features that independently replace, move or hide the same views can conflict. Disable the specific overlapping feature when diagnosing duplicates or missing icons. |

[Verified Samsung symbols, icon sources and device test checklist](docs/implementation.md)

## Build and signing

Use JDK 21, Android SDK platform 37.0 and Build Tools 36.0.0. Install the SDK package named `platforms;android-37.0`. The SystemUI integration checks Android 17 and the supported model at runtime.

    ./gradlew testDebugUnitTest assembleDebug assembleRelease

The build pins Gradle 9.5.1, Android Gradle Plugin 9.2.1 and libxposed API and service **102.0.0**. The service README lists `102.0.1`. Maven Central returned `102.0.0` as the latest release during verification. The API is compile-only. Both APKs contain modern `META-INF/xposed` metadata. [Maven Central verification](https://github.com/cybr47/iOS-Sb/actions/runs/47512844433)

To sign both CI APKs with a permanent update key, configure the four Actions secrets below and reuse the same key. Increment `versionCode` when publishing updates.

| Secret | Value |
| --- | --- |
| `ANDROID_SIGNING_KEYSTORE_BASE64` | Base64 of the private keystore file |
| `ANDROID_SIGNING_STORE_PASSWORD` | Keystore password |
| `ANDROID_SIGNING_KEY_ALIAS` | Signing key alias |
| `ANDROID_SIGNING_KEY_PASSWORD` | Signing key password |

The stable application ID is `dev.cybr47.iossb`. A default CI debug signature belongs to its runner and is intended for preview installs. To preserve app data across updates, install and continue updating an APK signed with the same permanent key. Local debug builds retain their signature when they reuse the same local debug keystore.

[Third-party notices](NOTICE.md)
