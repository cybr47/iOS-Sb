# Implementation and verification

## Samsung SystemUI reference

Analyzed `SystemUI-OneUI9-S25.apk` by inspecting the binary manifest, resource table, status bar and header XML, and DEX definitions and instructions. The manifest reports package `com.android.systemui`, version name `17`, version code `37`, and min and target SDK 37. The input SHA-256 is `81a9e975a9a88a92a94f855c1c4a69dc68dcff28b5e28adfac5adc8ebebc68b4`. The supplied filename identifies the Galaxy S25 target. The saved LSPosed logs identify model SM-S931B and firmware S931BXXUCDZIF. The APK manifest carries neither field. The One UI 9.5 ZZKN extract was excluded from the implementation reference.

| Area | Verified symbols and resources | Use |
| --- | --- | --- |
| Main bar and view lifecycle | `layout/status_bar`, `PhoneStatusBarView`, `PhoneStatusBarViewController.onViewAttached()`, `ViewController.mView` | Add one row inside `status_bar_contents` after native setup. Retain the SystemUI window, view height, insets and gestures. Restore and detach on reinflation. |
| Main layout and cutout | `status_bar_left_container`, `status_bar_center_container`, `system_icon_area`, `cutout_space_view`, `PhoneStatusBarView.mDisplayCutout` | Use Android cutout bounds and measured view dimensions. Reserve space for Samsung's active ongoing chips. |
| Main notifications | `notification_icon_area`, `layout/notification_icon_area`, `notificationIcons`, `NotificationIconContainerStatusBarViewBinder.bindWhileAttached(NotificationIconContainer, int)`, `calculateIconXTranslations()` | Move the existing notification area inside the same status bar. Use binder order and native icon eligibility before drawing the separate overflow dot. |
| Notification animation | `NotificationIconContainer.mIconStates`, `IconState.visibleState`, `ViewState.hidden`, `ViewState.setXTranslation(float)`, `applyIconStates()` | Pass the custom positions of the first three icons to the stock animator. |
| Main foreground | `PhoneStatusBarViewController.darkIconDispatcher`, `DarkIconDispatcher.DarkReceiver`, `DarkIconDispatcher.isInAreas(Collection, Rect)` | Register a native dark receiver for region-aware tint. |
| Carrier, cellular and network type | `MobileIconsInteractorImpl`, `MobileIconInteractorImpl.level`, `numberOfLevels`, `networkName`, `isInService`, `ModernStatusBarMobileView` | The APK has a subscriber-aware mobile pipeline. The module reads reception, registration, operator and RAT from Android subscriber callbacks, independently of other modules changing icon visibility. |
| Wi-Fi | `WifiRepositoryImpl.getWifiNetwork()`, `WifiNetworkModel.Active.level`, `showExclamation`, `JavaAdapter.alwaysCollectFlow(Flow, Consumer)` | Observe the native Wi-Fi model. Android Wi-Fi events supply state while that model initializes or is unavailable. |
| Battery | `BatteryControllerImpl.onReceive`, `updatePowerSave()`, `mLevel`, `mCharging`, `mPowerSave`, `BatteryMeterView`, `id/battery` | Read actual battery state. Android's sticky battery event provides initial values. |
| Clock | `id/clock`, `QSClockIndicatorView.notifyTimeChanged(QSClockBellSound)`, `QSClockBellTower` | Format the time in the right group and refresh with native clock and Android time events. Samsung's larger shade clock is defined below the header in `sec_qqs_date_buttons`. |
| Shared shade header | `layout/combined_qs_header`, `NoRemeasureMotionLayout`, `ShadeHeaderController.onViewAttached()`, `shade_header_system_icons`, `carrier_group`, `batteryRemainingIcon`, `SamsungShadeHeaderControllerExt.batteryComposeView` | Bind the same header for Quick Settings and notifications. Keep Samsung's header constraints, privacy chip and expansion controller. |
| Shade system icons and tint | `StatusIconContainer`, `StatusIconDisplayable`, `StatusBarIconView`, `TintedIconManager.mColor`, `setTint(int, int)` | Use active native assets and honor visibility, blocked and ignored slots. Split around the cutout, prioritize critical entries at overflow, and retain shade tint. |
| Keyguard and privacy | `layout/keyguard_status_bar`, `KeyguardStatusBarView`, `StatusBarStateControllerImpl.getState()`, `isDozing()`, `privacy_container`, `OngoingPrivacyChip`, `PrivacyDotViewControllerImpl` | Activate custom rows in unlocked shade state. Leave camera/microphone privacy surfaces intact and budget room for the shade chip. |

### 0.1.2 corrections

- `DarkReceiver.onDarkChangedWithContrast(ArrayList, int tint, int contrastTint)`: `DarkIconDispatcherImpl` calls `onDarkChanged` and then this method. The row previously read argument 2 (the contrast tint) here, so it was always the inverse colour. It now reads argument 1.
- The main bar battery is a Compose view that `StatusBarRootKt` adds to `id/system_icons` beside the GONE `BatteryMeterView`. The row now hides the whole `system_icons` container while active.
- `combined_qs_header` is a `NoRemeasureMotionLayout`. A child that is missing from its MotionScene constraint sets is measured to zero, so the panel row never had a width. The panel row now lives in the header's `ViewGroupOverlay`, is sized from `shade_header_system_icons`, and hides that container (status icons, legacy battery and `SamsungShadeHeaderControllerExt.batteryComposeView`) along with `carrier_group`.
- The shade header sits below the camera, so panel system icons form one centred group. A cutout gap is reserved only when the row shares vertical pixels with the cutout.
- Text uses the native clock's typeface (`QSClock` extends `TextView`, `fontFamily="sec"`), so Samsung's Font style setting applies. AM/PM uses the clock size. The network type label scales from 50% to 150%.

These are static findings from the supplied APK. Live activity and header visibility, animations and boot-time preference delivery still need testing on the Galaxy S25.

Dual SIM selection prefers the active mobile data subscription, then default data, default voice or the first active subscription. Reception, carrier and network type come from that selected subscription. The network type uses Android's NR NSA and NR Advanced display overrides on LTE where applicable. Unvalidated Wi-Fi can show a small warning. Emergency-only service, airplane mode and an absent SIM have distinct presentations.

## Icon references

| Icon | Reference | Geometry used |
| --- | --- | --- |
| Cellular | Touch ID screenshot and cellular icon in the July 2023 capture of Apple's status icon guide, from the iOS 16 period | Four ascending rounded bars on a common bottom edge. Partial reception dims unused bars. |
| Wi-Fi | The same Touch ID screenshot and Apple's enlarged Wi-Fi icon | Two tapered arcs above a curved base. Each segment has independent signal opacity. |
| Battery | Touch ID screenshot, Apple charging symbol and low-battery explanation | Thin rounded outline, right terminal, recessed fill and bolt. The module applies charging, power saving, low and normal tint in that order. |

The published iPhone SE third-generation iOS 18.6 simulator measurements informed the scale cross-check. The July 2023 capture supplies an inspectable Touch ID reference, though its screenshots lack a firmware build number. The design resource index and Apple iOS 18 Figma kit listing were checked. `ipsw` documents inspecting frameworks in dyld caches. No standalone licensed Apple icon files were identified for reuse. Iconify's iOS 16 battery view and cellular preview paths and Ionicons' generic vectors were reviewed for technical context. The Canvas paths were drawn independently and compared with the Apple guide. The launcher uses Android's system typeface.

[Apple status icon guide capture](https://static1.squarespace.com/static/5fcb066de31be40943bb0f08/t/64a2583dcf0db01a69957ce8/1688361022366/Status%2Bicons%2Band%2Bsymbols%2Bon%2Byour%2BiPhone%2B-%2BApple%2BSupport.pdf#page=1) · [Apple iPhone SE specifications](https://support.apple.com/en-us/111866) · [iOS simulator measurements](https://screens.guide/runtimes) · [Apple Design Resources](https://developer.apple.com/design/resources/) · [iOS 18 kit listing](https://help.figma.com/hc/en-us/articles/24037833895831-Get-started-with-Apple-s-UI-kit) · [ipsw](https://github.com/blacktop/ipsw) · [Iconify](https://github.com/Mahmud0808/Iconify) · [Ionicons](https://github.com/ionic-team/ionicons)

## Acceptance tests

The build checks preferences, connectivity presentation, clock formats, battery precedence, notification limits and panel overflow. Packaging checks the launcher, APK signatures, ZIP contents, modern metadata, SystemUI-only scope, entry class and framework API exclusion.

| Area | Galaxy S25 checks still required |
| --- | --- |
| Layout | Three icons and dot with 100% battery and 12:59 PM. Camera clearance in both rows. Long and Unicode carrier text, font and display scaling, rotation, multi-window and fullscreen. |
| Connectivity | Both retention settings, Wi-Fi levels and unvalidated networks, 4G and 5G, data disabled, no reception, emergency only, no SIM, airplane mode and dual SIM. |
| Notifications | 0, 1, 2, 3, 4 and multiple eligible icons, native ordering, arrival, dismissal, silent settings, grouping, and regional tint. |
| Battery and clock | 0%, 1%, 5%, 9%, 10%, 20%, 25%, 50%, 75%, 99% and 100%. Charging, power saving, overlapping states and percentage modes. Midnight, noon, timezone, locale and manual time changes. |
| Shade and privacy | NFC, Bluetooth, alarms, VPN, DND, location, performance profile, overflow and camera/microphone indicators. Quick Settings and notification shade opening and closing. |
| Recovery | Live settings, master toggle, keyguard and AOD, SystemUI recreation, normal and soft reboot, and LSPosed disablement. |
| Module coexistence | OneUIX Smart Connectivity, active and minimized LiveIsland, ShadeSwitch first pull-down and existing lock-screen modifications. |
