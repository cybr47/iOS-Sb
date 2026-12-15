# iBar

A standalone LSPosed module for the Galaxy S25 **SM-S931B** running Samsung One UI 9.0 on Android 17. It keeps Samsung's status bar layout and swaps the connectivity, battery and several system icons for ones drawn to iOS 16 measurements. The configuration app appears in the launcher.

| Bar | Left | Right |
| --- | --- | --- |
| Status bar (home screen and apps) | Samsung's clock, then its notification icons after an adjustable gap (6 dp by default) | One UI's system icons where One UI puts them, then the mobile signal (hidden while Wi-Fi is connected, unless Wi-Fi and mobile signal are separated), 4G / 5G on mobile data, Wi-Fi, battery percentage and a horizontal battery with its terminal on the right |
| Quick Settings and notification shade header | Empty | One UI's system icons, then mobile signal and Wi-Fi side by side (always both), battery percentage and battery |

Samsung's larger shade clock and date, the lock screen and always-on display are not changed.

## Install

1. Download the newest ZIP from [Build APKs](https://github.com/cybr47/iOS-Sb/actions/workflows/build-apks.yml) and extract it. Each ZIP includes `app-debug.apk` and `app-release.apk`. A ZIP marked `release-unsigned` contains an installable debug APK and a release APK that requires signing.
2. Install the signed APK. In LSPosed Manager, enable **iBar** and select **System UI** (`com.android.systemui`) as its only scope.
3. Restart SystemUI or reboot once so LSPosed injects the module. Open **iBar** from the launcher. The status text shows the framework version, API and scope when the service connects.

The module requires modern API 102 and framework Remote Preferences. The saved target-device log identifies LSPosed **2.2.2 (7954)** and successful API 102 attachment by an existing module. An earlier saved log identifies **2.2.1 (7943)** and the same API. The configuration app reports the connected framework's API. [LSPosed modern module guide](https://github.com/LSPosed/LSPosed/wiki/Develop-Xposed-Modules-Using-Modern-Xposed-API)

## Settings

| Setting | Effect |
| --- | --- |
| Enable iOS status bar | Applies or removes the iOS icons live. |
| Battery percentage | **Show only in Quick Settings**, **Show everywhere** or **Hide everywhere**. The battery icon is always shown. |
| Enable old Samsung battery icon (OneBat tab) | Only with **Enable iOS status bar** off (greyed out otherwise): One UI 6's standing battery replaces One UI 9's pill in the status bar and the Quick Settings header. Its **Battery percentage** is hidden, left of the icon (default) or right of it. **Battery size** (its height, 6.5 to 19.5 dp, 13.0 by default; the width follows in proportion) and **Battery height** (up or down by up to 16 dp) go in steps of 0.1 dp, with the same − / + buttons as the icon sliders, and apply to both the status bar and the Quick Settings header. **Percentage size** (8.0 to 20.0 sp, 12.5 by default) and **Percentage height** (up or down by up to 16 dp, on top of the battery's height) style the number the same way. **Reset battery and percentage** restores 13.0 dp, centred, and the default percentage. The lock screen keeps One UI 9's battery. |
| Combine Wi-Fi and mobile signal | On (default): the status bar hides the mobile signal bars while Wi-Fi is connected. Off: both are shown. The Quick Settings header always shows both. |
| Show 4G / 5G on mobile data | Shows the network type after the signal bars when Wi-Fi is off and mobile data is on. |
| Resize status icons | Two tabs, **Status Bar** and **Panel Icons**, each with its own sizes. Pick an icon from the tab's grid, then set its size (50% to 150%), its height (up to 16 dp up or down) and the gap to its left, in steps of 0.1: drag the slider, tap − or +, or hold them. **Reset this icon** restores that icon only, **Reset all status bar icons** / **Reset all panel icons** restore every icon of that tab. |
| Gap between clock and notification icons | 0 to 16 dp, 6 dp by default. |

**Status Bar** changes the icons of the status bar: mobile signal, 4G / 5G, Wi-Fi, airplane mode, battery, battery percentage, clock, hotspot, silent, vibrate, Do Not Disturb, location and work profile. **Panel Icons** changes the icons of the Quick Settings and notification panel header, separately: the same icons except the clock, plus the ones One UI 9 shows only there (Bluetooth, VPN, alarm, NFC, headphones, rotation lock and data saver). Settings saved by 0.6.2 or earlier give the panel the status bar's sizes, as before.

- Hotspot, silent, vibrate, Do Not Disturb, location, work profile, NFC and data saver keep Samsung's artwork at any size or position. The grid loads their pictures from System UI on the phone.
- For the icons One UI places itself (hotspot onwards, and Bluetooth onwards in the panel) the gap is the change from One UI's spacing, from -8 to +16 dp.
- For the first icon of the module's own group, usually mobile signal or Wi-Fi, the gap moves the whole group.
- Clock changes only the status bar's clock, not the one in the panel. Its gap is the setting below.

The height of the status bar itself cannot be changed. One UI uses that one value for the status bar's window and for the space every app leaves at the top, so changing it would mean changing window management. [Details](docs/implementation.md#status-bar-height)

Battery colours follow iOS 16: yellow in power saving, then red at 20% or less, then green while charging. A phone charging at 20% or less therefore shows red with a bolt and turns green at 21%.

The app keeps pending edits in private storage and syncs over LSPosed Remote Preferences. The launcher app works offline without an account.

## Notifications tab

The app follows One UI's look (Samsung's SESL components): an extended app bar whose large title collapses into the toolbar, rounded list cards, One UI switches, seek bars and dropdown menus. A floating tab bar switches pages: the Wi-Fi tab holds the status bar settings, the battery tab ("OneBat") holds One UI 6's standing battery, the bell tab holds notification styling. Notification settings work even when the iOS status bar is off.

| Setting | Effect |
| --- | --- |
| Change notification roundness | 0% (square) to 100%, which is One UI 9's own maximum (`notification_corner_radius`, 36 dp). |
| iOS continuous corners | Draws each corner with iOS-style continuous curvature (the shape UIKit draws, with its small kink smoothed out), so there is no visible seam where the curve meets the straight edge. On by default. |

**Change music card roundness** sets the music card (Samsung's media player in the notification shade and Quick Settings) separately, 0% to 100% of One UI's own radius. iOS continuous corners apply to both. Changes reach cards already on screen right away. The blurred, tinted card One UI 9 draws behind each notification follows the setting too. With continuous corners its tint uses the continuous shape; the blur itself can only have circular corners, so it uses a radius 2% larger, which stays within a pixel of the continuous outline, so the white layer you see when pressing a notification lines up with the card. The music card's corners are cut with an anti-aliased mask instead of One UI's hard-edged clip, so the album art has smooth corners instead of pixelated ones. The settings view a notification turns into (long press, or the gear after a half swipe) takes the card's corners too.

**Music card artwork:** One UI shows album art larger than the card at full size (a size check in its artwork binder is the wrong way round), so a 2000 x 2000 cover from Apple Music was uploaded to the GPU again on every pull-down, costing 13 to 19 ms in the first frame. The module scales such art down to the card's size before One UI processes it, which looks the same and keeps the pull-down smooth.

**Music waves** (Notifications tab, Music card) controls the animated waves of One UI's music card. One UI redraws them on every frame, even while the shade is being pulled down, which can make it stutter while music plays. *Smooth* (default) keeps the waves but holds them still while the shade or the notification / Quick Settings switch is moving, then lets them carry on. *Always animate* is One UI's behaviour, and *Off* keeps the waves still, as when the music is paused. It works alongside ShadeSwitch: ShadeSwitch does not hook the wave callbacks, and its later builds that hold the seek bar wave still the same way combine without conflict.

## Recovery and compatibility

Turn off **Enable iOS status bar** to restore Samsung's icons. One UI's own battery then gets a seamless pill shape, on the home bar, the lock screen and the Quick Settings header; its number, charging icon, size and colours stay Samsung's. With **Enable old Samsung battery icon** on, the home bar and the Quick Settings header show One UI 6's standing battery instead; the lock screen keeps the pill. Disable the module for the untouched battery. If the app or framework service is unavailable, disable **iBar** in LSPosed Manager and reboot. LSPosed activation, module updates and removal require a fresh System UI process.

How it works: the module asks Samsung's `StatusIconContainer` to ignore the `wifi`, `mobile` and `airplane` slots (the same mechanism One UI uses for privacy icons), adds one icon view before the battery, and sets Samsung's Compose battery to `GONE`. It also shows iOS drawings in One UI's own Bluetooth, alarm, VPN, wired headphones, portrait lock, screen mirroring, screen recording and TTY icons, keeping their place, size and behaviour. Hotspot, sound mode, Do Not Disturb, location, camera and microphone indicators, VoLTE, NFC and every icon not listed keep Samsung's artwork.

| Module | Compatibility |
| --- | --- |
| OneUIX Smart Connectivity | Does the same job for the home bar. Turn it off so the two modules do not both act on the mobile icon. |
| Iconify | Iconify's own signal or battery overlays are hidden behind this module's icons while it is enabled. |
| LiveIsland, ShadeSwitch | The module does not touch the cutout area or panel animations. Needs testing on the device. |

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

## License

Earlier versions included icon geometry from Iconify, which is GPL-3.0. This project is distributed under the [GNU General Public License v3.0](LICENSE). [Third-party notices](NOTICE.md)
