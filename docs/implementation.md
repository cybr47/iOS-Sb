# Implementation and verification

## Samsung SystemUI reference

Static analysis of the supplied One UI 9 `SystemUI.apk` (package `com.android.systemui`, version 17 / 37) and `framework-res.apk`. Symbols below were read from the DEX and the compiled layouts.

| Area | Verified symbols | Use |
| --- | --- | --- |
| Home bar | `layout/status_bar`, `PhoneStatusBarViewController.onViewAttached()`, `ViewController.mView`, `darkIconDispatcher` | Bind once the bar is attached. |
| Clock and notifications | `left_clock_container` (holds `clock`, a `QSClock` / `TextView`), then `samsung_notification_indicator_container` > `notification_icon_area` | The clock container's end margin is the clock-to-notifications gap. The clock's typeface is reused for the module's text. |
| Home system icons | `layout/system_icons`: `system_icons` > `statusIcons` (`StatusIconContainer`) and a GONE `BatteryMeterView`. `StatusBarRootKt` adds Samsung's Compose battery (`androidx.compose.ui.platform.ComposeView`) to `system_icons` at runtime. | Insert the iOS cluster after `statusIcons`; set the Compose battery GONE. |
| Slot hiding | `StatusIconContainer.addIgnoredSlot(String)` / `removeIgnoredSlot(String)`, honoured in `onMeasure` and `onLayout` through `mIgnoredSlots`. The only other caller is `HeaderPrivacyIconsController.updatePrivacyIconSlots` (privacy slots). Slot names come from `android:string/status_bar_wifi` = `wifi` and `status_bar_mobile` = `mobile`. | Hide native Wi-Fi and mobile icons without touching other icons. |
| System icon views | `StatusIconContainer` children are `StatusBarIconView` (extends `AnimatedImageView` → `ImageView`). `mIcon` is a `com.android.internal.statusbar.StatusBarIcon` whose `icon` (`android.graphics.drawable.Icon`) carries the resource package and id. The header's views also keep a separate shadow, `mDoubleShadowIconDrawable` (`phone.DoubleShadowStatusBarIconDrawable(Drawable, Context, int, int)`, `drawShadowOnly`). | Recognise an icon by its exact resource and change only the drawable its view holds. |
| Home tint | `DarkIconDispatcher$DarkReceiver.onDarkChanged(ArrayList, float, int tint)` and `onDarkChangedWithContrast(ArrayList, int tint, int contrastTint)`; `DarkIconDispatcherImpl` calls both. `DarkIconDispatcher.isInAreas(Collection, View)`, `DEFAULT_ICON_TINT`. | Use `tint`, never `contrastTint`. |
| Shade header | `layout/combined_qs_header` (`NoRemeasureMotionLayout`), `ShadeHeaderController.header`, `onViewAttached()`, `iconManager`; `shade_header_system_icons` > `hover_system_icons_container` > `statusIcons`, GONE `batteryRemainingIcon`, and the Compose battery added in `ShadeHeaderController.onInit` (`SamsungShadeHeaderControllerExt.batteryComposeView`). `carrier_group` on the left. | Same insertion inside `hover_system_icons_container`, carrier group made transparent. Nothing is added to the MotionLayout itself. |
| Shade tint | `TintedIconManager.mColor`, `setTint(int, int)` | Follow the header icon colour. |
| Battery state | `BatteryControllerImpl.onReceive`, `updatePowerSave`, `mLevel`, `mCharging`, `mPluggedIn`, `mPowerSave`, `mHasReceivedBattery` | Level, charging, power saving. |
| Charging animation | `ChargingVIViewModel.shouldHideStatusBarForChargingVI` → `SamsungHomeStatusBarInteractor` → `HomeStatusBarViewModelImpl`; `HomeStatusBarViewModelImpl$shouldHomeStatusBarBeVisible$1.invoke(allowed, secureCamera, systemEvent, animationState, hideForChargingVI, continuation)` returns `allowed && !secureCamera && !systemEvent && !hideForChargingVI`. The animation (`ChargingVIKt`) plays at One UI's battery bounds. | One UI hides the whole home bar while it plays its charging animation on its own battery icon. That icon is replaced, so only the hiding remained (the bar vanished for 1–2 s on plugging in). While the iOS bar is on, the fifth argument is passed as false. |
| Wi-Fi state | `WifiRepositoryImpl.getWifiNetwork()`, `WifiNetworkModel$Active.level` / `showExclamation`, `JavaAdapter.alwaysCollectFlow` | Wi-Fi level and no-internet warning. |

Cellular reception, registration and network type come from Android's subscriber callbacks (`DeviceSignals`). Dual SIM uses the active data subscription, then the default data, default voice or first active subscription.

## Icon positions and gaps

`IosCluster` lays its icons out left to right; each icon has a gap to its left (defaults: airplane mode 0, mobile signal 4, 4G / 5G 3, Wi-Fi 4, battery percentage 6, battery 3 dp, the spacing earlier versions drew) and a vertical offset of up to 16 dp either way. The first icon of the group (usually mobile signal, or Wi-Fi on the home bar while connected) has no group icon to its left; its gap's difference from the default becomes the cluster's start margin, negative values included, so its slider moves the group relative to One UI's system icons (0.4.0 applied gaps only after another group icon, so these sliders did nothing in normal use). With the percentage hidden, the battery sits at the percentage gap plus the battery gap's difference from its default. The cluster is inserted with -16 dp top and bottom margins, so its area extends 16 dp past the strip without changing One UI's layout. While any offset is non-zero, `clipChildren` and `clipToPadding` are turned off from the strip up to the bar's root and restored afterwards. Sizes, offsets and gaps are stored in tenths (0.1% and 0.1 dp) and drawn at fractional pixel positions, which costs nothing extra: the cluster already draws with float coordinates. The first icon's shift is applied as a start margin in whole pixels (floored), and the sub-pixel remainder (0 to 1 px) is drawn as a translation inside the cluster, so 0.1 dp steps are exact rather than rounded to the nearest pixel. Settings version 9 stores the icon count, then sizes, offsets and gaps in tenths, then the music card roundness and the music wave mode (version 8 lacks the wave mode and reads it as Smooth); version 7 had the same layout in whole units and is multiplied by 10 on read (version 6 also lacks the music card field and reads it as 100%).

### Icons One UI places

The size, height and gap of hotspot, silent, vibrate, Do Not Disturb, location, work profile, Bluetooth, VPN, alarm, NFC, headphones, rotation lock and data saver are applied by `SystemIcons`, again without a hook. `AdjustedIcon` wraps whatever drawable the icon view holds (Samsung's, or the iOS drawing) and reports a different intrinsic width; `StatusIconContainer.onLayout` places icons by `getWidth()`, so the neighbours follow through Samsung's own layout. The intrinsic height stays the same, so rows do not change. The wrapped drawable is never modified and goes back when the icon is reset, the module is switched off or anything fails. Icons are recognised by `StatusBarIconView.mSlot`, so silent (`mute`) and vibrate (`volume`) are separate. Settings version 9 stores the icon count, so older settings load unchanged and the added icons start at One UI's values.

An enlarged or moved header icon can lose part of its soft shadow, because `DoubleShadowStatusBarIconDrawable` is clipped to the view.

The two sections follow `config_status_bar_system_icon_allowlist` and `StatusBarIconControllerImpl.hideBySimplification`: the home and lock screen bars drop every slot that is not on the list. `alarm_clock`, `bluetooth`, `bluetooth_connected`, `vpn`, `nfc`, `headset`, `rotate` and `data_saver` are not on it. A carrier configuration can add slots. The same setting applies wherever the icon appears.

Not offered: cast, screen recording and TTY (rare or temporary), camera and microphone (privacy indicators), and carrier icons.

### Status bar height

Not adjustable. `StatusBarWindowControllerImpl` owns the height: `mBarHeight` comes from the framework's `SystemBarUtils.getStatusBarHeight`, and sets the window's `LayoutParams` and the `InsetsFrameProvider`s for the status bar, tappable element and mandatory gesture insets. The same value decides the space apps leave at the top. Changing it needs a hook in window management and changes the insets of every app; changing only the content's height would clip or misplace it without changing the bar. Icon heights can be adjusted instead.

### Clock

The Clock entry acts on `left_clock_container` > `clock` of the home bar only (`HomeBinding`); the shade header's clock is a different view and is never touched. Size sets the clock's text size to One UI's size times the factor, so the clock's width, and the notification icons after it, follow. Height is the clock's `translationY`. Both are checked before each frame with two float comparisons, since One UI can set a new text size (font or display size changes): a size other than the one last applied becomes the new stock size. Both are restored when the module is switched off. While the clock is moved, clipping is also lifted along its parents. It has no gap slider: its gap is the clock-to-notifications gap.

## Notification corners

| Area | Verified symbols | Use |
| --- | --- | --- |
| Maximum radius | `ExpandableOutlineView.calculateMaxRadius()` reads `dimen/notification_corner_radius` = 36 dp (`notification_shadow_radius` = 0 when always rounded) into `RoundableState.maxRadius` | 100% of the slider. |
| Outline and clip | `ExpandableOutlineView.getRoundedRectPath(int, int, int, int, float top, float bottom, Path)`, called by `getClipPath`, which feeds `ExpandableOutlineView$1.getOutline` (`Outline.setPath`) and child clipping | Radii scaled; with continuous corners the path is replaced. |
| Background | `NotificationBackgroundView.setRadius(float, float)` → `mCornerRadii` → `updateBackgroundRadii()` → each `GradientDrawable` layer of `mBackground` (`SeslRecoilDrawable`), drawn in `onDraw`. `mDontModifyCorners` opts out. | Radii scaled; with continuous corners the background radius is 85% of the target and `SeslRecoilDrawable.draw` is clipped to the continuous path, only for drawables owned by a notification background. |
| Music card | Samsung's player (`SecMediaControlPanel`, `MediaType.ENR` in the shade as a notification row with `NotificationBackgroundView.mediaPadding`, `MediaType.QS` in Quick Settings) is inflated from `oneui_90_sec_media_view` / `sec_media_view`, whose root `QSMediaCornerRoundedView.draw` clips to `Path.addRoundRect(mRect, mRadius)`; `mRadius` comes from a media dimen read in the constructor. `SecMediaHost` can turn the clip off through `mIsCornerRound`. | Uses its own "Music card roundness". In the shade the row is recognised by `mediaPadding > 0` (set to 1 px only for the media card), so its outline, background and blur take the music radius. `SecMediaHost` clears `mIsCornerRound` for types without rounded-corner support (the shade), so there the row clips; in Quick Settings `draw` clips to the scaled radius (continuous when enabled) and runs Samsung's draw with `mIsCornerRound` cleared. In both, rounded `GradientDrawable` layers inside the card that cover at least 80% of it are mutated and scaled, and restored when the setting returns to stock. |
| Blur | `BackgroundBlurDrawable` (framework, `com.android.internal.graphics.drawable`) is the background view's own `View` background under `NotiRune.NOTI_STYLE_ENR_WINDOW_BLUR`; `NotificationBackgroundView` positions it with `setBounds`. It fills the visible tint through `mRectPath` and passes a rounded blur region to SurfaceFlinger, both from its own `mCornerRadius*` fields (`setCornerRadius(TL, TR, BL, BR)` x/y pairs). This is the card the user sees, so scaling only `setRadius` reshaped just the white pressed overlay (0.3.1 device report). | 0.4.0: after `NotificationBackgroundView.onDraw` the blur gets the card's scaled radii; Samsung's own `setCornerRadius` calls on a tracked blur are redirected to them, and One UI's values are restored when custom corners are off. With continuous corners `draw` fills the tint through the continuous path and the circular blur region uses 1.02× the radius (0.6.0): it stays within about 1.2% of the radius of the continuous outline on either side (solved numerically), under a pixel. 0.4.0 to 0.4.5 used 1.56×, the smallest circle inside the outline, which left unblurred crescents 0.23× the radius deep at each corner that showed as a mismatched rim around the pressed layer. |
| Music card edges | `ExpandableOutlineView.drawChild` clips a row's children with `canvas.clipPath(getClipPath())` when `childNeedsClipping`; hardware rendering does not anti-alias that clip. Only the music card has content (album art) out to its corners, so only there the stair-stepped edge shows, scaling with the radius. In Quick Settings `QSMediaCornerRoundedView.draw` clips the same way. | 0.4.7: for the music row, `drawChild` draws the child into a layer the size of the row; during it `getRoundedRectPath` keeps the requested shape and hands Samsung a plain rectangle, and afterwards the area outside the shape is erased with an anti-aliased `DST_OUT` paint (inverse fill). Quick Settings uses the same layer and mask instead of `clipPath`. One offscreen layer per music card draw; other notifications are unchanged. |
| Settings view (guts) | `NotificationGuts.onDraw` draws `mBackground` (drawable `0x7e081137`); its content, e.g. `SecNotificationAppInfo` (`sec_notification_app_info`), has the same drawable as its `View` background. Neither follows `setRadius`, and the row outline does not clip them. | 0.4.6: before `onDraw`, rounded `GradientDrawable`s of `mBackground` and of full-width children's backgrounds are mutated and set to the radii of the row's own background view (as `setRadius` left them), and restored when custom corners are off. Work is skipped while the radii and drawables are unchanged. |

On the device (0.3.0) the hooks installed but never ran: these small `final` methods had been compiled into their callers. 0.3.1 deoptimizes the callers (`getClipPath`, `drawChild`, `ExpandableOutlineView$1.getOutline`, `getCustomClipPath`, `applyRoundnessAndInvalidate`, `NotificationTransitionAnimatorController.applyParams`, `NotificationBackgroundView.onDraw` / `setRadius` / `setCustomBackground`). Nothing is logged except a single warning per distinct failure.

Continuous corners (0.6.0) follow iOS 16.0's own shape. Core Animation's expansion factor is 1.528665, so a corner starts 1.53 radii from the corner point. UIKit builds each corner from three Bézier curves; where they meet, the path turns by 2.45° and its curvature jumps from 0.72 to 1.07 of 1/r. `ContinuousCorners` uses the same extent and joins, with control points solved so that direction and curvature are continuous: curvature rises steadily from 0 to about 1.08/r and stays there. The result is within 0.2% of the radius of UIKit's path. Versions up to 0.5.0 used Figma's construction at 60% smoothing, whose curvature peaked at 1.3/r before dropping at the join. Where a side is too short for the full ease-in, each edge blends towards a circular arc on its own, down to a half circle. `ContinuousCornersTest` checks this.

With the same radius the shape lies inside the circular rounded rectangle (checked numerically), so clipping a circular background gives the continuous edge.

## Icons

| Icon | Source |
| --- | --- |
| Mobile signal | Four bars, 3.33 pt wide every 5.33 pt, unlit bars at 20%. Measured on iOS 16.0. |
| Wi-Fi | Dot and two arcs, inactive segments at 20%. Measured on iOS 16.0. The exclamation mark for "no internet" is the module's own. |
| Battery | Classic outline: 1 pt rim at 40%, a 1 pt gap on every side, separate fill, terminal centred on the body. The fill is 21 pt wide at 100%, never below 1 pt, and gets shorter and rounder below about 18%. Colours in iOS 16's order: yellow `#FFCC00` in power saving, red `#FF3B30` at 20% or less (also while charging), green `#34C759` while charging, otherwise the icon colour. The percentage stays outside, drawn as text. |
| Network type | Letters drawn from strokes to iOS 16.0's measured widths, weight, baseline and stacked suffixes (`NetworkLabel`). 5G, 4G, 3G, LTE, E, G, 1x, 5G+, 5G UW, 5G UC and 5G E follow measurements; LTE+, LTE-A, 4G+, H, H+ and 2G do not exist in iOS 16 and are made from the same letters. Anything else ("No SIM") is text. |
| Airplane mode and system icons | Drawn after the iOS 16.0 symbols (`StatusSymbol`). |

All shapes are written in code for this project from measurements (`IosSpec`, sizes in points). The repository contains no Apple or Samsung files, fonts or copied path data. One point is 11.6 / 12.33 dp, which keeps the signal bars at their earlier height; network types also follow the font size setting, as the text before them did.

`DeviceSignals` decides which network type is shown and is unchanged: it reports 5G, 4G, H+, H, 3G, 1x, E, G and 2G. It does not tell 5G+, 5G UW, 5G UC, 5G E, LTE, LTE+ or LTE-A apart, so those are ready to draw but never shown, rather than guessed.

### Edge quality

Up to 0.6.0 the icons were drawn as paths on the bar's hardware canvas, where the GPU smooths edges with four samples per pixel. A device screenshot showed exactly that: every edge pixel of the Wi-Fi icon was 25%, 50% or 75% of full brightness, while One UI's icons, vector drawables that the CPU renders into a bitmap, had the full range. Since 0.6.1 the module's icons are rendered the same way. `IosCluster` is a view with a software layer. `SymbolDrawable` uses `SmoothShape`, which renders the shape once for the exact size and sub-pixel position in the canvas matrix and draws that bitmap on whole pixels, so neither `StatusBarIconView`'s canvas scale nor a chosen size or position resamples it. Shapes and positions are unchanged.

## System icons

`SystemIcons` swaps the drawable inside One UI's own icon views. It adds no hook: each bar's existing pre-draw callback compares every visible icon's drawable with the one last seen, and only a new drawable is looked at.

| Icon | SystemUI drawable | Replacement |
| --- | --- | --- |
| Bluetooth on / connected | `sec_stat_sys_data_bluetooth` / `sec_stat_sys_data_bluetooth_connected` | Bluetooth rune at 50% / 100% |
| Alarm | `stat_sys_alarm` | Alarm clock |
| VPN | `stat_sys_vpn_ic`, `stat_sys_branded_vpn` | Framed "VPN" |
| Wired headphones | `stat_sys_headset`, `stat_sys_headset_mic` | Headphones |
| Portrait lock | `stat_sys_rotate_portrait` | Lock in a circular arrow |
| Screen mirroring | `stat_sys_cast` | Screen with a triangle |
| Screen recording | `stat_sys_screen_record` | Record symbol, in the bar's icon colour (One UI's is a red chip) |
| TTY | `stat_sys_tty_mode` | Telephone with keypad |

Kept as One UI draws them:

* By choice, at any size or position: hotspot, sound mode (silent, vibrate), Do Not Disturb, location, camera and microphone indicators, notification icons.
* No iOS 16 counterpart, or one that would mislead: landscape lock, the recording countdown, VPN without internet, Bluetooth tethering, data saver, sensors off, managed profile, Ethernet, Secure Wi-Fi, NFC, connected display, satellite.
* For safety: Wi-Fi calling and VoLTE (carrier drawables bound by One UI's connectivity views) and a second SIM's signal, which would need another telephony listener and a different layout.

Rules:

* The view's class, the resource package and the resource id must all match. An icon supplied by another app, or a bitmap, never does.
* At the default size and position the replacement has Samsung's intrinsic size, so order, spacing, overflow and layout are One UI's. Tint, alpha, visibility and the content description belong to the view and are untouched.
* Samsung's drawable is kept and put back when the module is switched off, the bar is detached, One UI removes the view, or a swap fails. If One UI has set something newer, that stays.
* An unknown resource drops that icon. A missing class or field turns only this feature off. A symbol that fails once is not tried again in that bar, and is reported once.

## Samsung's battery with the iOS status bar off

| Verified symbol | Use |
| --- | --- |
| `battery.SamsungBatteryKt.SamsungBattery` → `battery.view.SamsungBatteryComposeViewKt.SamsungBatteryComposeView` | One composable draws the battery of the home bar, the lock screen and the Quick Settings header. |
| `SamsungBatteryComposeViewKt$$ExternalSyntheticLambda0.invoke(DrawScope)`; `f$0` (boolean, pill shown), `f$1` (`BatteryLayoutState`) | Draws three layers when `f$0` is set: a rounded rectangle with half-circle ends in `frameColor`, the uncharged part in `backgroundColor` (`SrcIn`, clipped), the charged part in `gaugeColor`. Then the icon and the number, whatever `f$0` is. |
| `BatteryLayoutState.displayLevel`, `isFixedPercent`, `isFull`, `isRtl` | Up to 4% only the frame is drawn, from 96% the charged part is full, and the fixed low level is 15% of the width. |

`StockBattery` (0.6.2) intercepts that one `invoke`, and only acts while Remote Preferences are connected, **Enable iOS status bar** is off and `f$0` is set. It draws the pill with `BatteryPill` from the same size, level and colours, then runs Samsung's code with `f$0` cleared, so the icon and the number are Samsung's. `f$0` is put back afterwards, also after an error. The lambda is found by its fields, not its number. Anything unexpected leaves Samsung's battery, for good until System UI restarts, and is reported once. The Compose runtime is not hooked. One `MutableState` is read while drawing, so that flipping the switch redraws a battery already on screen; without it the shape would change at the next level or colour change.

`BatteryPill` starts each end 1.528665 half-heights before the tip, as iOS's continuous corners do. Curvature grows evenly from zero over the first part of the curve and is constant round the tip, so nothing marks where the straight edge ends. A pill too short for that gets a shorter ease-in, down to a half circle. Every pixel is painted once, in the colour Samsung's layers add up to, and `SmoothShape` gives the edge full smoothing. The pill is never larger than Samsung's.

Not changed: One UI's charging animation on plugging in (`ChargingVIKt`) is a separate drawing and keeps Samsung's shape for the second or two it plays.

## One UI 6 battery with the iOS status bar off (0.7.0)

Source: One UI 6 SystemUI (Galaxy A14), `com.android.systemui.battery.LegacySamsungBatteryMeterDrawable.draw`, its vector drawables `stat_sys_battery_over_95` (cap), `stat_sys_battery_under_15` (base) and `stat_sys_battery_charging` (bolt), all in an 8 x 14 viewport, and `status_bar_battery_icon_width` / `_height` (7.8 x 13 dp), `battery_level_margin_end` (2 dp), `battery_meter_text_size_ratio` (0.666), `batterymeter_color_levels` (15, 100).

| Level / state | Drawn |
| --- | --- |
| Cap | Tint; alpha 89 below 96% |
| Base | Level colour above 4%, otherwise tint at alpha 89 |
| Body (between y 3.867 and 11.0) | Split at the level: tint at `0x59` above, level colour below. Empty up to 15%, full from 96%, otherwise `(level − 15) / 80` |
| Level colour | Tint while charging; `?android:colorError` at 15% or less; otherwise tint |
| Charging | Samsung's bolt, light (white ↔ `#141414` by the tint's darkness) above the split, dark below it (light at 4% or less) |
| 4% or less, not charging | Bold "!" in the error colour, 0.666 × height |
| Whole icon | Alpha 0.93 for light icons ↔ 0.70 for dark icons |

`SamsungBatteryView` draws it. The body comes from the paths' known edges (floor and ceil of the cap's and the base's edges, drawn with `SRC` inside one layer as Samsung's paints are) instead of Samsung's per-frame bitmap scan, and the two-tone bolt is drawn twice with a clip instead of a gradient bitmap, so drawing allocates nothing. The battery's missing-battery "X" and overheat blink are not drawn: the module does not read battery presence or health.

Size and height (0.7.1): the size setting is the icon's height in tenths of a dp (6.5 to 19.5 dp, One UI 6's 13 dp by default) and the width follows at 7.8 : 13, both rounded to whole pixels so the body's edges stay on pixel boundaries at any size; "!" scales with it. Height is a vertical offset of up to 16 dp either way, positive up, applied to the icon and its percentage together. One value of each serves the home bar and the Quick Settings header. `Binding` gives the battery view the same negative top and bottom margins as the iOS cluster, so a larger or moved battery has room without changing the bar's height, and stops the strip and its parents clipping while `samsungOverflows()` (offset not 0, or size above 13.0 dp) is true; stock clipping comes back when the battery fits again or the mode ends.

OneBat tab and percentage (0.7.2): the battery settings moved from the Status bar tab to their own tab, "OneBat", between Status bar and Notifications (`TabBar.ONEBAT`, page built by `buildOneBatPage`). Settings version 14 adds the percentage text's own size (8.0 to 20.0 sp in tenths, 12.5 sp by default, `setTextSize` in sp so the system font scale still applies) and height (up to 16 dp either way, positive up, added to the percentage only, on top of the battery's height). `SamsungBatteryView` re-measures when the size changes and only offsets the text baseline in `onDraw`. `samsungOverflows()` also counts a moved or enlarged percentage so the strip is not clipped. The two sliders are greyed out when the percentage is hidden. Versions up to 13 load with 12.5 sp and no offset.

`Binding` has a second mode for it: with Remote Preferences connected, **Enable iOS status bar** off and **Enable old Samsung battery icon** on, the home bar and the Quick Settings header set Samsung's Compose battery GONE (the same code as the iOS mode, re-checked before each frame) and show `SamsungBatteryView` after `statusIcons`. Slots, system icons, the clock and the carrier group are not touched. Battery state is read and the charging-animation visibility hook applies in this mode as in the iOS mode. The lock screen is not bound, so it keeps One UI 9's battery with the seamless pill.

## Hooks

0.5.0 to 0.6.1 add no hook; 0.6.2 adds one, for Samsung's battery. 0.6.0 connects to the settings before either bar is bound, and applies status bar, notification and music card settings separately, so the notification options work with the iOS status bar off or unavailable. Existing hooks run in LSPosed's protective mode, so an exception in the module does not reach SystemUI.

| Hook | Purpose | Runs | Samsung's method |
| --- | --- | --- | --- |
| `PhoneStatusBarViewController.onViewAttached` | Bind the home bar | When the bar is created | Called first, unchanged |
| `ShadeHeaderController.onViewAttached` | Bind the panel header | When the shade is created | Called first, unchanged |
| `TintedIconManager.setTint` | Follow the header colour | On tint changes | Unchanged |
| `BatteryControllerImpl.onReceive`, `updatePowerSave` | Read level, charging, power saving | On battery events | Unchanged, read only |
| `JavaAdapter`, `WifiRepositoryImpl` constructors | Read One UI's Wi-Fi level | Once | Unchanged, read only |
| `HomeStatusBarViewModelImpl$shouldHomeStatusBarBeVisible$1.invoke` | Keep the bar visible during the charging animation | On visibility changes | Called with its fifth argument set to false |
| `SamsungBatteryComposeViewKt$$ExternalSyntheticLambda0.invoke` | Seamless pill with the iOS status bar off | When Samsung's battery is drawn | Called with its pill flag cleared; unchanged while the iOS bar is on |
| Notification corners, music waves, artwork | See below and above | See "Battery and performance" | 0.6.0 changes only the corner path and the blur radius |

The visibility hook is the only status bar hook that changes a value One UI computes. It is limited to the charging animation; the secure camera and other reasons to hide the bar still apply.

## Device checks still required

- Home bar: tint on light and dark wallpapers and apps, clock gap, Samsung battery fully hidden, no gap where it was, hotspot, sound mode, Do Not Disturb and location unchanged.
- System icons, in both bars: Bluetooth on and connected, alarm, VPN, wired headset, portrait lock, screen mirroring, screen recording with its countdown, TTY. Check tint, spacing and the header's shadow, also after a theme, font size and display size change.
- Resizing and moving each grid icon, above all the header's shadow under an enlarged icon, and the bar with many icons; resetting one and all.
- Notification roundness, continuous corners, music card and waves with the iOS status bar switched off.
- Continuous corners: card, blur, pressed layer and music card edges line up, also on single-line and grouped cards.
- Switching the module off and on: every Samsung icon returns and changes back.
- Stability: several hours of normal use, calls, lock and unlock, rotation, and scrolling the shade at 120 Hz, without System UI restarts.
- Smart connectivity: Wi-Fi on/off, mobile data on/off, 4G/5G switch, airplane mode, no SIM, emergency only, dual SIM.
- Shade header: icons visible in both Quick Settings and the notification shade, carrier hidden, header tint, privacy chip.
- Battery: 0–100%, charging, power saving, percentage modes.
- iOS status bar off: battery shape on the home bar, lock screen and Quick Settings header, with and without the number, charging, at low and full level, light and dark, and the switch flipped while the battery is visible.
- One UI 6 battery size and height: 6.5, 13.0 and 19.5 dp, and 16 dp up and down, in the home bar and the Quick Settings header, without clipping, with the percentage on either side; reset restores 13.0 dp, centred; the sliders greyed out with the iOS bar on or the switch off.
- OneBat tab: third tab right of Status bar, selection survives rotation; percentage size 8.0, 12.5 and 20.0 sp and height 16 dp up and down, left and right, in the home bar and the Quick Settings header, without clipping; the two sliders greyed out while the percentage is hidden; reset restores battery and percentage.
- One UI 6 battery (iOS status bar off, option on): home bar and Quick Settings header, percentage hidden / left / right, red at 15% or less, "!" at 4% or less, cap filled from 96%, bolt colours while charging, light and dark bars, the switch flipped live, Samsung's battery back when it is turned off, and the option greyed out with the iOS bar on.
- Recovery: master switch live, System UI restart, LSPosed disablement.
- Coexistence: OneUIX Smart Connectivity off, LiveIsland, ShadeSwitch.

## Battery and performance

The hooks run inside SystemUI for as long as the phone is on, so:

* Draw-time hooks keep per-view state in weak maps and rebuild corner paths only when bounds or radii change; `ContinuousCorners` allocates nothing. Each draw reads the blur's top and bottom radius (two field reads, no allocation) and re-applies the card's only when they differ: One UI re-applies row blurs through `View.semSetBlurInfo` (long press, highlight, heads-up), which can replace the blur or reset its radius in framework code no hook sees, so a cache of what was applied is not enough (0.4.1–0.4.3 used one, and cards reverted to stock after a long press or a half swipe). The pressed layer's card is found through its drawable callback, which One UI sets to the background view whenever it installs a new pressed layer, so it always takes the card's shape.
* A settings change re-applies radii once (`setRadius` with One UI's last requested values, then invalidating the rows and music cards), instead of checking settings in every frame.
* The home bar's pre-draw callback only compares the clock typeface and gap; the dark-area tint lookup (reflection) runs when the dark areas or the cluster's position change.
* The system icon check in both bars' pre-draw callbacks is one map lookup and one reference comparison per visible icon, with no allocation or reflection until One UI sets a new drawable.
* Icon shapes are built once and kept. The iOS group is rendered again only when its content, size or tint changes, and a system icon's bitmap only when its size or sub-pixel position changes; moving or fading the bar reuses both. Drawing otherwise allocates nothing; only a charging battery needs an offscreen layer, to cut the bolt's outline out.
* The broadcast receiver listens only to battery, power saving, airplane mode and Wi-Fi state. Frequent RSSI broadcasts skip the Wi-Fi binder queries while SystemUI's own Wi-Fi model supplies the level, and battery broadcasts do not query power saving.
* No debug or info logging; a failure is reported once as a warning and the affected feature falls back to One UI.

## Music waves

One UI 9's music card animates two views from `com.android.systemui.media.colorfulwave`: `WaveView` (the cover waves) and `WaveSeekbar` (the wavy seek bar). Each has a `frameCallback` whose `doFrame(long)` calls `invalidate()` and posts itself again while `isWavePlaying`; `SecSeekBarObserver` and `WaveSeekbar.showWave` start it. Every invalidate re-records the card on the main thread, during the shade's own per-frame work when it is pulled down.

`MusicWaves` hooks both `doFrame` methods and two `SecQSImplAnimatorManager` listeners, `onPanelExpansionChanged(ShadeExpansionChangeEvent)` and `onPanelTransitionStateChanged(PanelTransitionStateChangeEvent)`, which only read the event and always proceed. A position strictly between 0 and 1 that changed marks the panel as moving for 80 ms. In Smooth, a frame during motion (view in `NotificationShadeWindowView`, not pressed) posts the callback again without calling through, so the invalidate is skipped and the display list reused. Off does not post it again; `isWavePlaying` stays set, so One UI does not restart it, and the module posts the stopped callbacks again when the setting changes back. Until Remote Preferences connect, One UI's behaviour is kept.

ShadeSwitch 2.6.x hooks `onPanelTransitionStateChanged` and may skip duplicate events; that does not matter here, because a duplicate does not move the position. ShadeSwitch's later `MediaWaveHooks` defers `WaveSeekbar` the same way; when both skip a frame, the callback is still posted once.

## Music card artwork

A device trace (Apple Music, 120 Hz) showed every pull-down with a music session start with a 20 to 30 ms frame: the main thread waited in `postAndWait` while the RenderThread ran `Texture upload 2000x2000` for 13 to 19 ms. HWUI drops the texture while the shade is hidden, so the upload repeats on every pull. Without a music session there was no such upload; per-frame main-thread time differed by under half a millisecond.

The art reaches the card at full size because of the size check in `SecMediaControlPanel$$ExternalSyntheticLambda21.run` (the background artwork binder): when the loaded drawable is no larger than the art width (`f$3`, the panel's `mWidth`) it is cropped to a square and scaled with `Bitmap.createScaledBitmap(…, f$3, f$4, true)`, but when it is larger it is used unscaled.

`MediaArtwork` hooks that `run` and, for bitmap art larger than `f$3`, sets `MediaData.artwork` to a filtered copy whose longer side is `f$3` for the duration of the call, then restores it, so other users of the `MediaData` keep the full image. Samsung's own crop-and-scale path then handles it as it does small art. Copies are cached per source bitmap. The work happens on Samsung's background executor; the hook always proceeds, and ShadeSwitch hooks nothing in this path.
