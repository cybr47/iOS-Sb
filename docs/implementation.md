# Implementation and verification

## Samsung SystemUI reference

Static analysis of the supplied One UI 9 `SystemUI.apk` (package `com.android.systemui`, version 17 / 37) and `framework-res.apk`. Symbols below were read from the DEX and the compiled layouts.

| Area | Verified symbols | Use |
| --- | --- | --- |
| Home bar | `layout/status_bar`, `PhoneStatusBarViewController.onViewAttached()`, `ViewController.mView`, `darkIconDispatcher` | Bind once the bar is attached. |
| Clock and notifications | `left_clock_container` (holds `clock`, a `QSClock` / `TextView`), then `samsung_notification_indicator_container` > `notification_icon_area` | The clock container's end margin is the clock-to-notifications gap. The clock's typeface is reused for the module's text. |
| Home system icons | `layout/system_icons`: `system_icons` > `statusIcons` (`StatusIconContainer`) and a GONE `BatteryMeterView`. `StatusBarRootKt` adds Samsung's Compose battery (`androidx.compose.ui.platform.ComposeView`) to `system_icons` at runtime. | Insert the iOS cluster after `statusIcons`; set the Compose battery GONE. |
| Slot hiding | `StatusIconContainer.addIgnoredSlot(String)` / `removeIgnoredSlot(String)`, honoured in `onMeasure` and `onLayout` through `mIgnoredSlots`. The only other caller is `HeaderPrivacyIconsController.updatePrivacyIconSlots` (privacy slots). Slot names come from `android:string/status_bar_wifi` = `wifi` and `status_bar_mobile` = `mobile`. | Hide native Wi-Fi and mobile icons without touching other icons. |
| Home tint | `DarkIconDispatcher$DarkReceiver.onDarkChanged(ArrayList, float, int tint)` and `onDarkChangedWithContrast(ArrayList, int tint, int contrastTint)`; `DarkIconDispatcherImpl` calls both. `DarkIconDispatcher.isInAreas(Collection, View)`, `DEFAULT_ICON_TINT`. | Use `tint`, never `contrastTint`. |
| Shade header | `layout/combined_qs_header` (`NoRemeasureMotionLayout`), `ShadeHeaderController.header`, `onViewAttached()`, `iconManager`; `shade_header_system_icons` > `hover_system_icons_container` > `statusIcons`, GONE `batteryRemainingIcon`, and the Compose battery added in `ShadeHeaderController.onInit` (`SamsungShadeHeaderControllerExt.batteryComposeView`). `carrier_group` on the left. | Same insertion inside `hover_system_icons_container`, carrier group made transparent. Nothing is added to the MotionLayout itself. |
| Shade tint | `TintedIconManager.mColor`, `setTint(int, int)` | Follow the header icon colour. |
| Battery state | `BatteryControllerImpl.onReceive`, `updatePowerSave`, `mLevel`, `mCharging`, `mPluggedIn`, `mPowerSave`, `mHasReceivedBattery` | Level, charging, power saving. |
| Charging animation | `ChargingVIViewModel.shouldHideStatusBarForChargingVI` → `SamsungHomeStatusBarInteractor` → `HomeStatusBarViewModelImpl`; `HomeStatusBarViewModelImpl$shouldHomeStatusBarBeVisible$1.invoke(allowed, secureCamera, systemEvent, animationState, hideForChargingVI, continuation)` returns `allowed && !secureCamera && !systemEvent && !hideForChargingVI`. The animation (`ChargingVIKt`) plays at One UI's battery bounds. | One UI hides the whole home bar while it plays its charging animation on its own battery icon. That icon is replaced, so only the hiding remained (the bar vanished for 1–2 s on plugging in). While the iOS bar is on, the fifth argument is passed as false. |
| Wi-Fi state | `WifiRepositoryImpl.getWifiNetwork()`, `WifiNetworkModel$Active.level` / `showExclamation`, `JavaAdapter.alwaysCollectFlow` | Wi-Fi level and no-internet warning. |

Cellular reception, registration and network type come from Android's subscriber callbacks (`DeviceSignals`). Dual SIM uses the active data subscription, then the default data, default voice or first active subscription.

## Icon positions and gaps

`IosCluster` lays its icons out left to right; each icon has a gap to its left (defaults: airplane mode 0, mobile signal 4, 4G / 5G 3, Wi-Fi 4, battery percentage 6, battery 3 dp, the spacing earlier versions drew) and a vertical offset of up to 16 dp either way. The first icon of the group (usually mobile signal, or Wi-Fi on the home bar while connected) has no group icon to its left; its gap's difference from the default becomes the cluster's start margin, negative values included, so its slider moves the group relative to One UI's system icons (0.4.0 applied gaps only after another group icon, so these sliders did nothing in normal use). With the percentage hidden, the battery sits at the percentage gap plus the battery gap's difference from its default. The cluster is inserted with -16 dp top and bottom margins, so its area extends 16 dp past the strip without changing One UI's layout. While any offset is non-zero, `clipChildren` and `clipToPadding` are turned off from the strip up to the bar's root and restored afterwards. Sizes, offsets and gaps are stored in tenths (0.1% and 0.1 dp) and drawn at fractional pixel positions, which costs nothing extra: the cluster already draws with float coordinates. The first icon's shift is applied as a start margin in whole pixels (floored), and the sub-pixel remainder (0 to 1 px) is drawn as a translation inside the cluster, so 0.1 dp steps are exact rather than rounded to the nearest pixel. Settings version 8 stores the icon count, then sizes, offsets and gaps in tenths, then the music card roundness; version 7 had the same layout in whole units and is multiplied by 10 on read (version 6 also lacks the music card field and reads it as 100%).

The resize menu's Clock entry acts on `left_clock_container` > `clock` of the home bar only (`HomeBinding`); the shade header's clock is a different view and is never touched. Size sets the clock's text size to One UI's size times the factor, so the clock's width, and the notification icons after it, follow. Height is the clock's `translationY`. Both are checked before each frame with two float comparisons, since One UI can set a new text size (font or display size changes): a size other than the one last applied becomes the new stock size. Both are restored when the module is switched off. While the clock is moved, clipping is also lifted along its parents. It has no gap slider: its gap is the clock-to-notifications gap.

## Notification corners

| Area | Verified symbols | Use |
| --- | --- | --- |
| Maximum radius | `ExpandableOutlineView.calculateMaxRadius()` reads `dimen/notification_corner_radius` = 36 dp (`notification_shadow_radius` = 0 when always rounded) into `RoundableState.maxRadius` | 100% of the slider. |
| Outline and clip | `ExpandableOutlineView.getRoundedRectPath(int, int, int, int, float top, float bottom, Path)`, called by `getClipPath`, which feeds `ExpandableOutlineView$1.getOutline` (`Outline.setPath`) and child clipping | Radii scaled; with continuous corners the path is replaced. |
| Background | `NotificationBackgroundView.setRadius(float, float)` → `mCornerRadii` → `updateBackgroundRadii()` → each `GradientDrawable` layer of `mBackground` (`SeslRecoilDrawable`), drawn in `onDraw`. `mDontModifyCorners` opts out. | Radii scaled; with continuous corners the background radius is 85% of the target and `SeslRecoilDrawable.draw` is clipped to the continuous path, only for drawables owned by a notification background. |
| Music card | Samsung's player (`SecMediaControlPanel`, `MediaType.ENR` in the shade as a notification row with `NotificationBackgroundView.mediaPadding`, `MediaType.QS` in Quick Settings) is inflated from `oneui_90_sec_media_view` / `sec_media_view`, whose root `QSMediaCornerRoundedView.draw` clips to `Path.addRoundRect(mRect, mRadius)`; `mRadius` comes from a media dimen read in the constructor. `SecMediaHost` can turn the clip off through `mIsCornerRound`. | Uses its own "Music card roundness". In the shade the row is recognised by `mediaPadding > 0` (set to 1 px only for the media card), so its outline, background and blur take the music radius. `SecMediaHost` clears `mIsCornerRound` for types without rounded-corner support (the shade), so there the row clips; in Quick Settings `draw` clips to the scaled radius (continuous when enabled) and runs Samsung's draw with `mIsCornerRound` cleared. In both, rounded `GradientDrawable` layers inside the card that cover at least 80% of it are mutated and scaled, and restored when the setting returns to stock. |
| Blur | `BackgroundBlurDrawable` (framework, `com.android.internal.graphics.drawable`) is the background view's own `View` background under `NotiRune.NOTI_STYLE_ENR_WINDOW_BLUR`; `NotificationBackgroundView` positions it with `setBounds`. It fills the visible tint through `mRectPath` and passes a rounded blur region to SurfaceFlinger, both from its own `mCornerRadius*` fields (`setCornerRadius(TL, TR, BL, BR)` x/y pairs). This is the card the user sees, so scaling only `setRadius` reshaped just the white pressed overlay (0.3.1 device report). | 0.4.0: after `NotificationBackgroundView.onDraw` the blur gets the card's scaled radii; Samsung's own `setCornerRadius` calls on a tracked blur are redirected to them, and One UI's values are restored when custom corners are off. With continuous corners `draw` fills the tint through the continuous path and the circular blur region uses 1.56× the radius, the smallest circular corner inside the 60%-smoothed shape (solved numerically). |

On the device (0.3.0) the hooks installed but never ran: these small `final` methods had been compiled into their callers. 0.3.1 deoptimizes the callers (`getClipPath`, `drawChild`, `ExpandableOutlineView$1.getOutline`, `getCustomClipPath`, `applyRoundnessAndInvalidate`, `NotificationTransitionAnimatorController.applyParams`, `NotificationBackgroundView.onDraw` / `setRadius` / `setCustomBackground`). Nothing is logged except a single warning per distinct failure.

Continuous corners follow Figma's corner-smoothing construction at 60% smoothing. With the same radius the shape lies inside the circular rounded rectangle (checked numerically), so clipping a circular background gives the continuous edge.

## Icons

| Icon | Source |
| --- | --- |
| Mobile signal, airplane mode | Owner-supplied VectorDrawables `px_ic_mobile_N_4_bar_26` and `px_stat_sys_airplane_mode_26`, path data and group transforms copied unchanged (`PxVectors`). Unlit bars use the source's 25% alpha. Samsung's `airplane` slot is ignored while the module is active and the glyph is drawn first in the cluster. |
| Battery | Iconify `LandscapeBatteryiOS15` and `battery_configs.xml` (`config_landscapeBattery*iOS15`): 24 x 12 perimeter with right terminal, fill mask, bolt. Colours `#34C759` charging, `#FFCC0A` power saving, `#FF3B30` at 20% or less. Percentage is drawn as text to the left. |
| Wi-Fi | Iconify has no iOS Wi-Fi pack; the module's earlier three-segment iOS fan is kept. |

## Device checks still required

- Home bar: tint on light and dark wallpapers and apps, clock gap, Samsung battery fully hidden, no gap where it was, system icons unchanged.
- Smart connectivity: Wi-Fi on/off, mobile data on/off, 4G/5G switch, airplane mode, no SIM, emergency only, dual SIM.
- Shade header: icons visible in both Quick Settings and the notification shade, carrier hidden, header tint, privacy chip.
- Battery: 0–100%, charging, power saving, percentage modes.
- Recovery: master switch live, System UI restart, LSPosed disablement.
- Coexistence: OneUIX Smart Connectivity off, LiveIsland, ShadeSwitch.

## Battery and performance

The hooks run inside SystemUI for as long as the phone is on, so:

* Draw-time hooks keep per-view state in weak maps and rebuild corner paths only when bounds or radii change; `ContinuousCorners` allocates nothing. Each draw reads the blur's top and bottom radius (two field reads, no allocation) and re-applies the card's only when they differ: One UI re-applies row blurs through `View.semSetBlurInfo` (long press, highlight, heads-up), which can replace the blur or reset its radius in framework code no hook sees, so a cache of what was applied is not enough (0.4.1–0.4.3 used one, and cards reverted to stock after a long press or a half swipe). The pressed layer's card is found through its drawable callback, which One UI sets to the background view whenever it installs a new pressed layer, so it always takes the card's shape.
* A settings change re-applies radii once (`setRadius` with One UI's last requested values, then invalidating the rows and music cards), instead of checking settings in every frame.
* The home bar's pre-draw callback only compares the clock typeface and gap; the dark-area tint lookup (reflection) runs when the dark areas or the cluster's position change.
* The broadcast receiver listens only to battery, power saving, airplane mode and Wi-Fi state. Frequent RSSI broadcasts skip the Wi-Fi binder queries while SystemUI's own Wi-Fi model supplies the level, and battery broadcasts do not query power saving.
* No debug or info logging; a failure is reported once as a warning and the affected feature falls back to One UI.
