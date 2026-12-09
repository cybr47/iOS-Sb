package dev.cybr47.iossb.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class SettingsActivity extends Activity {
    /** One UI extended app bar height as a share of the window (SESL appbar height proportion). */
    private static final float APP_BAR_PROPORTION = .3976f;
    private static final int TOOLBAR_DP = 56;
    /** Preview strip height: fits a 150% icon moved 16 dp from the centre either way. */
    private static final int PREVIEW_HEIGHT_DP = 64;

    private SettingsConnection connection;
    private OneUi ui;
    private PreviewBar home, panel;
    private OneUi.SwitchRow enabled, networkType, continuous;
    private Spinner percent, musicWaves;
    private SeekBar iconScale, iconOffset, iconGap, clockGap, roundness, mediaRoundness;
    private TextView iconLabel, offsetLabel, iconGapLabel, gapLabel, roundnessLabel, mediaLabel;
    private Page statusPage, notificationPage;
    private TabBar tabBar;
    private TextView toolbarTitle;
    private NotificationPreview notificationPreview;
    private int tab = TabBar.STATUS_BAR;
    private BarSettings.StatusIcon selectedIcon = BarSettings.StatusIcon.SIGNAL;
    private boolean iconMenuReady;
    private boolean applying;
    private int scenario, previewBattery;
    private final Runnable changed = this::render;

    /** One scrolling tab: extended app bar header followed by list cards. */
    private final class Page {
        final ScrollView scroll = new ScrollView(SettingsActivity.this);
        final LinearLayout content = new LinearLayout(SettingsActivity.this);
        final LinearLayout header = new LinearLayout(SettingsActivity.this);
        final TextView title, subtitle;

        Page(String name) {
            scroll.setFillViewport(true);
            scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(false);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(24));
            scroll.addView(content);
            header.setOrientation(LinearLayout.VERTICAL);
            header.setGravity(Gravity.CENTER);
            header.setPadding(ui.dp(24), ui.dp(TOOLBAR_DP), ui.dp(24), ui.dp(12));
            title = ui.text(name, 34, ui.text, 400);
            title.setGravity(Gravity.CENTER);
            title.setAccessibilityHeading(true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(title);
            subtitle = ui.text("", 15, ui.secondary, 400);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setVisibility(View.GONE);
            LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(-2, -2);
            subtitleParams.topMargin = ui.dp(6);
            header.addView(subtitle, subtitleParams);
            content.addView(header, new LinearLayout.LayoutParams(-1, ui.dp(200)));
            scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
                if (current() == this) updateAppBar();
            });
        }

        void setSubtitle(CharSequence value) {
            subtitle.setText(value);
            subtitle.setVisibility(TextUtils.isEmpty(value) ? View.GONE : View.VISIBLE);
        }

        LinearLayout section(String label) {
            content.addView(ui.subheader(label));
            LinearLayout card = ui.card();
            content.addView(card, new LinearLayout.LayoutParams(-1, -2));
            return card;
        }

        void caption(String value) {
            content.addView(ui.caption(value));
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        connection = ((SettingsApplication) getApplication()).settings();
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        ui = new OneUi(this, dark);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ui.page);
        statusPage = new Page("Classic Status Bar");
        notificationPage = new Page("Notifications");
        root.addView(statusPage.scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(notificationPage.scroll, new FrameLayout.LayoutParams(-1, -1));

        // Collapsed app bar: opaque, shows the page title once the large title scrolls away.
        FrameLayout toolbar = new FrameLayout(this);
        toolbar.setBackgroundColor(ui.page);
        toolbarTitle = ui.text("", 20, ui.text, 600);
        toolbarTitle.setSingleLine(true);
        toolbarTitle.setEllipsize(TextUtils.TruncateAt.END);
        toolbarTitle.setGravity(Gravity.CENTER_VERTICAL);
        toolbarTitle.setPadding(ui.dp(24), 0, ui.dp(24), 0);
        toolbarTitle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        toolbar.addView(toolbarTitle, new FrameLayout.LayoutParams(-1, ui.dp(TOOLBAR_DP), Gravity.BOTTOM));
        FrameLayout.LayoutParams toolbarParams = new FrameLayout.LayoutParams(-1, ui.dp(TOOLBAR_DP), Gravity.TOP);
        root.addView(toolbar, toolbarParams);

        tabBar = new TabBar(ui, this::showTab);
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(tabBar, barParams);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // Leave room for the floating bar below the last setting.
            for (Page page : new Page[] {statusPage, notificationPage}) {
                page.scroll.setPadding(safe.left, safe.top, safe.right, safe.bottom + ui.dp(92));
            }
            toolbar.setPadding(safe.left, safe.top, safe.right, 0);
            toolbarParams.height = safe.top + ui.dp(TOOLBAR_DP);
            toolbar.setLayoutParams(toolbarParams);
            barParams.bottomMargin = safe.bottom + ui.dp(14);
            tabBar.setLayoutParams(barParams);
            return insets;
        });
        root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop || right - left != oldRight - oldLeft) {
                root.post(this::sizeAppBars);
            }
        });
        setContentView(root);
        buildNotificationsPage(notificationPage);
        if (savedInstanceState != null) tab = savedInstanceState.getInt("tab", TabBar.STATUS_BAR);
        buildStatusPage(statusPage);
        showTab(tab);
        render();
    }

    private void buildStatusPage(Page page) {
        LinearLayout previews = page.section("Live previews");
        home = preview(previews, "Status bar", false);
        panel = preview(previews, "Quick Settings and notifications", true);
        dropdown(previews, "Preview connection", new String[]{
                "Wi-Fi", "4G", "5G", "Mobile data off", "Wi-Fi without internet", "Airplane mode",
                "Airplane mode with Wi-Fi", "No SIM", "Emergency calls only"
        }, position -> {
            scenario = position;
            updatePreviews();
        });
        dropdown(previews, "Preview battery", new String[]{
                "100%", "15% · Low battery", "39% · Charging", "62% · Power saving"
        }, position -> {
            previewBattery = position;
            updatePreviews();
        });

        LinearLayout general = page.section("General");
        enabled = toggle(general, "Enable iOS status bar", null, checked ->
                save(connection.settings().withEnabled(checked)));
        percent = dropdown(general, "Battery percentage", new String[]{
                "Show only in Quick Settings", "Show everywhere", "Hide everywhere"
        }, position -> save(connection.settings()
                .withBatteryPercent(BarSettings.BatteryPercent.values()[position])));

        LinearLayout network = page.section("Mobile network");
        networkType = toggle(network, "Show 4G / 5G on mobile data",
                "The status bar hides the mobile signal while Wi-Fi is connected. "
                        + "Quick Settings always shows both.",
                checked -> save(connection.settings().withNetworkType(checked)));

        LinearLayout resize = page.section("Resize status icons");
        // One icon menu drives three sliders: size, height and gap.
        String[] icons = new String[BarSettings.StatusIcon.values().length];
        for (int i = 0; i < icons.length; i++) icons[i] = BarSettings.StatusIcon.values()[i].label;
        dropdown(resize, "Icon", icons, position -> {
            selectedIcon = BarSettings.StatusIcon.values()[position];
            showIconScale();
            // The spinner reports its initial item on layout; only a real pick moves focus.
            if (!iconMenuReady) {
                iconMenuReady = true;
                return;
            }
            // Move focus to the slider so the selected icon can be adjusted straight away.
            iconScale.requestFocus();
            ScrollView scroll = page.scroll;
            scroll.post(() -> {
                Rect area = new Rect();
                iconLabel.getDrawingRect(area);
                scroll.offsetDescendantRectToMyCoords(iconLabel, area);
                scroll.smoothScrollTo(0, Math.max(0, area.top - ui.dp(120)));
            });
        });
        LinearLayout sizeBlock = ui.block(null);
        resize.addView(sizeBlock);
        iconLabel = ui.title("");
        sizeBlock.addView(iconLabel);
        iconScale = fineSlider(sizeBlock, "Icon size", BarSettings.MIN_SCALE * BarSettings.TENTHS,
                BarSettings.MAX_SCALE * BarSettings.TENTHS, value -> {
            iconLabel.setText(scaleText(selectedIcon, value));
            save(connection.settings().withScale(selectedIcon, value));
        });
        iconScale.setFocusable(true);

        LinearLayout offsetBlock = ui.block(null);
        resize.addView(offsetBlock);
        offsetLabel = ui.title("");
        offsetBlock.addView(offsetLabel);
        iconOffset = fineSlider(offsetBlock, "Icon height", -BarSettings.MAX_OFFSET * BarSettings.TENTHS,
                BarSettings.MAX_OFFSET * BarSettings.TENTHS, value -> {
            offsetLabel.setText(offsetText(selectedIcon, value));
            save(connection.settings().withOffset(selectedIcon, value));
        });

        LinearLayout iconGapBlock = ui.block(null);
        resize.addView(iconGapBlock);
        iconGapLabel = ui.title("");
        iconGapBlock.addView(iconGapLabel);
        iconGap = fineSlider(iconGapBlock, "Gap before icon", BarSettings.MIN_ICON_GAP * BarSettings.TENTHS,
                BarSettings.MAX_ICON_GAP * BarSettings.TENTHS, value -> {
                    iconGapLabel.setText(iconGapText(selectedIcon, value));
                    save(connection.settings().withGap(selectedIcon, value));
                });

        resize.addView(ui.action("Reset this icon", () -> {
            save(connection.settings().resetIcon(selectedIcon));
            showIconScale();
        }));
        resize.addView(ui.action("Reset all icons", () -> {
            save(connection.settings().resetIcons());
            showIconScale();
        }));
        page.caption("Pick an icon, then set its size (50% to 150%), its height (up to 16 dp up or down "
                + "from the centre) and the gap to its left (0 to 16 dp), in steps of 0.1. Drag a slider for "
                + "big changes; tap − or + for a 0.1 step, or hold it to keep stepping. Both bars and the "
                + "previews use the same values. Clock changes only the home status bar's clock, never the "
                + "one in Quick Settings or the notification panel, and has size and height only. When the "
                + "icon is the first of the iOS group, its gap moves the whole group towards or away from One UI's own system icons (such as NFC) by the same amount.");

        LinearLayout clockSection = page.section("Clock");
        LinearLayout gapBlock = ui.block("Gap between clock and notification icons");
        clockSection.addView(gapBlock);
        gapLabel = ui.summary("");
        gapLabel.setTextColor(ui.accent);
        gapBlock.addView(gapLabel);
        clockGap = slider(gapBlock, "Gap between clock and notification icons",
                BarSettings.MIN_CLOCK_GAP, BarSettings.MAX_CLOCK_GAP, 1, value -> {
                    gapLabel.setText(gapText(value));
                    save(connection.settings().withClockGap(value));
                });

        LinearLayout recovery = page.section("Recovery");
        recovery.addView(ui.action("Reset settings to defaults", () -> {
            connection.save(BarSettings.DEFAULT);
            render();
            Toast.makeText(this, "Default settings restored", Toast.LENGTH_SHORT).show();
        }));
        page.caption("Turn off the iOS status bar to restore Samsung's icons. After installing, updating, "
                + "or disabling the module in LSPosed Manager, restart System UI or reboot.");
        if (Build.VERSION.SDK_INT != 37 || !"SM-S931B".equals(Build.MODEL)) {
            page.caption("System UI hooks target the Galaxy S25 SM-S931B running One UI 9 on Android 17.");
        }
        page.caption("Signal and battery icons: Iconify by Mahmud0808 (iOS signal pack, iOS 15 battery), GPL-3.0.");
    }

    private void buildNotificationsPage(Page page) {
        page.setSubtitle("Notification cards in the shade, on the lock screen and in pop-ups");

        LinearLayout shape = page.section("Notification shape");
        LinearLayout previewBlock = ui.block(null);
        notificationPreview = new NotificationPreview(this, ui.dark);
        previewBlock.addView(notificationPreview, new LinearLayout.LayoutParams(-1, ui.dp(228)));
        shape.addView(previewBlock);

        LinearLayout roundnessBlock = ui.block("Notification roundness");
        shape.addView(roundnessBlock);
        roundnessLabel = ui.summary("");
        roundnessLabel.setTextColor(ui.accent);
        roundnessBlock.addView(roundnessLabel);
        roundness = slider(roundnessBlock, "Notification roundness", 0, 100, 1, value -> {
            roundnessLabel.setText(roundnessText(value));
            save(connection.settings().withNotificationRoundness(value));
        });
        LinearLayout mediaBlock = ui.block("Music card roundness");
        shape.addView(mediaBlock);
        mediaLabel = ui.summary("");
        mediaLabel.setTextColor(ui.accent);
        mediaBlock.addView(mediaLabel);
        mediaRoundness = slider(mediaBlock, "Music card roundness", 0, 100, 1, value -> {
            mediaLabel.setText(mediaText(value));
            save(connection.settings().withMediaRoundness(value));
        });
        continuous = toggle(shape, "iOS continuous corners",
                "Eases each corner into the straight edges, like iOS, so there is no visible "
                        + "seam where the curve meets the flat side. Applies to notifications and the music card.",
                checked -> save(connection.settings().withContinuousCorners(checked)));
        shape.addView(ui.action("Reset notification shape", () -> {
            save(connection.settings().withNotificationRoundness(BarSettings.DEFAULT_ROUNDNESS)
                    .withMediaRoundness(BarSettings.DEFAULT_ROUNDNESS).withContinuousCorners(true));
            render();
        }));
        page.caption("These options work even when the iOS status bar is turned off. The music card "
                + "has its own roundness, in the shade and in Quick Settings. Cards on screen update "
                + "right away.");

        LinearLayout music = page.section("Music card");
        BarSettings.MusicWaves[] modes = BarSettings.MusicWaves.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = modes[i].label;
        musicWaves = dropdown(music, "Music waves", labels,
                position -> save(connection.settings().withMusicWaves(modes[position])));
        page.caption("One UI redraws the music card's waves on every frame, even while you pull the "
                + "shade down, which can make it stutter while music plays. Smooth keeps the waves but "
                + "holds them still while the panel is moving, then lets them carry on. Off keeps them "
                + "still, as when the music is paused. Works alongside ShadeSwitch.");
    }

    @Override
    protected void onStart() {
        super.onStart();
        connection.addListener(changed);
        render();
    }

    @Override
    protected void onStop() {
        connection.removeListener(changed);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", tab);
    }

    private Page current() {
        return tab == TabBar.NOTIFICATIONS ? notificationPage : statusPage;
    }

    private void showTab(int index) {
        tab = index;
        tabBar.select(index);
        statusPage.scroll.setVisibility(index == TabBar.STATUS_BAR ? View.VISIBLE : View.GONE);
        notificationPage.scroll.setVisibility(index == TabBar.NOTIFICATIONS ? View.VISIBLE : View.GONE);
        toolbarTitle.setText(current().title.getText());
        updateAppBar();
    }

    /**
     * Sizes each extended app bar to One UI's share of the window. In landscape One UI keeps
     * the bar collapsed, so the header shrinks to the toolbar and the small title stays visible.
     */
    private void sizeAppBars() {
        View root = statusPage.scroll;
        int height = root.getHeight(), width = root.getWidth();
        if (height == 0) return;
        boolean expand = height > width;
        int target = expand ? Math.round(height * APP_BAR_PROPORTION) : ui.dp(TOOLBAR_DP);
        for (Page page : new Page[] {statusPage, notificationPage}) {
            page.title.setVisibility(expand ? View.VISIBLE : View.GONE);
            page.subtitle.setVisibility(!expand || TextUtils.isEmpty(page.subtitle.getText())
                    ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) page.header.getLayoutParams();
            if (params.height != target) {
                params.height = target;
                page.header.setLayoutParams(params);
            }
        }
        updateAppBar();
    }

    /** Fades the large title out and the toolbar title in as the header scrolls under it. */
    private void updateAppBar() {
        Page page = current();
        float travel = page.header.getLayoutParams().height - ui.dp(TOOLBAR_DP);
        if (page.title.getVisibility() != View.VISIBLE || travel <= 0) {
            toolbarTitle.setAlpha(1f);
            return;
        }
        float progress = Math.min(1f, Math.max(0f, page.scroll.getScrollY() / travel));
        page.header.setAlpha(Math.max(0f, 1f - progress * 1.6f));
        toolbarTitle.setAlpha(Math.min(1f, Math.max(0f, (progress - .65f) / .35f)));
    }

    private static String roundnessText(int value) {
        float dp = NotificationPreview.ONE_UI_MAX_RADIUS_DP * value / 100f;
        return value + "% · " + Math.round(dp) + " dp corner radius"
                + (value == BarSettings.DEFAULT_ROUNDNESS ? " (One UI maximum)" : "");
    }

    private static String mediaText(int value) {
        return value + "% of One UI's music card corners"
                + (value == BarSettings.DEFAULT_ROUNDNESS ? " (default)" : "");
    }

    private void save(BarSettings next) {
        if (applying || next.equals(connection.settings())) return;
        connection.save(next);
        updatePreviews();
    }

    /** A value in tenths with one decimal and no sign: 85 is "8.5". */
    static String tenths(int value) {
        int magnitude = Math.abs(value);
        return magnitude / 10 + "." + magnitude % 10;
    }

    /** @param value size in tenths of a percent */
    static String scaleText(BarSettings.StatusIcon icon, int value) {
        return icon.label + " size: " + tenths(value) + "%"
                + (value == BarSettings.DEFAULT_SCALE * BarSettings.TENTHS ? " (default)" : "");
    }

    /**
     * Height as a share of the 16 dp range, with the distance in brackets: "+50.0% (+8.0 dp)" is
     * 8 dp up, "-100.0% (-16.0 dp)" is 16 dp down, 0 is the centre.
     *
     * @param value offset in tenths of a dp
     */
    static String offsetText(BarSettings.StatusIcon icon, int value) {
        String sign = value > 0 ? "+" : value < 0 ? "-" : "";
        int percent = Math.round(Math.abs(value) * 1000f / (BarSettings.MAX_OFFSET * BarSettings.TENTHS));
        return icon.label + " height: " + sign + tenths(percent) + "% (" + sign + tenths(value) + " dp)"
                + (value == 0 ? " · centre" : "");
    }

    /** @param value gap in tenths of a dp */
    static String iconGapText(BarSettings.StatusIcon icon, int value) {
        return icon.label + " gap: " + tenths(value) + " dp"
                + (value == icon.defaultGap * BarSettings.TENTHS ? " (default)" : "");
    }

    /** Shows the selected icon's size, height and gap on the three sliders. */
    private void showIconScale() {
        BarSettings current = connection.settings();
        int value = current.scaleTenths(selectedIcon);
        int offset = current.offsetTenths(selectedIcon);
        int gap = current.gapTenths(selectedIcon);
        boolean wasApplying = applying;
        applying = true;
        iconScale.setProgress(value - BarSettings.MIN_SCALE * BarSettings.TENTHS);
        iconOffset.setProgress(offset + BarSettings.MAX_OFFSET * BarSettings.TENTHS);
        iconGap.setProgress(gap - BarSettings.MIN_ICON_GAP * BarSettings.TENTHS);
        applying = wasApplying;
        iconScale.setContentDescription(selectedIcon.label + " size");
        iconOffset.setContentDescription(selectedIcon.label + " height");
        iconGap.setContentDescription(selectedIcon.label + " gap");
        iconLabel.setText(scaleText(selectedIcon, value));
        offsetLabel.setText(offsetText(selectedIcon, offset));
        // The clock has no gap slider of its own ("Gap between clock and notification icons").
        boolean hasGap = selectedIcon.hasGap;
        iconGapLabel.setText(hasGap ? iconGapText(selectedIcon, gap)
                : "Gap: not available for the clock. Use \"Gap between clock and notification icons\" below.");
        iconGapLabel.setAlpha(hasGap ? 1f : .38f);
        View gapRow = (View) iconGap.getParent();
        gapRow.setAlpha(hasGap ? 1f : .38f);
        if (gapRow instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) group.getChildAt(i).setEnabled(hasGap);
        }
        iconGap.setFocusable(hasGap);
    }

    private static String gapText(int value) {
        return value + " dp" + (value == BarSettings.DEFAULT_CLOCK_GAP ? " (default)" : "");
    }

    private void render() {
        if (clockGap == null) return;
        BarSettings current = connection.settings();
        applying = true;
        statusPage.setSubtitle(connection.status());
        if (statusPage.title.getVisibility() != View.VISIBLE) statusPage.subtitle.setVisibility(View.GONE);
        enabled.setChecked(current.enabled());
        percent.setSelection(current.batteryPercent().ordinal());
        networkType.setChecked(current.networkType());
        showIconScale();
        roundness.setProgress(current.notificationRoundness());
        roundnessLabel.setText(roundnessText(current.notificationRoundness()));
        mediaRoundness.setProgress(current.mediaRoundness());
        mediaLabel.setText(mediaText(current.mediaRoundness()));
        continuous.setChecked(current.continuousCorners());
        musicWaves.setSelection(current.musicWaves().ordinal());
        clockGap.setProgress(current.clockGap() - BarSettings.MIN_CLOCK_GAP);
        gapLabel.setText(gapText(current.clockGap()));
        applying = false;
        updatePreviews();
    }

    private void updatePreviews() {
        if (home == null || panel == null) return;
        BarState.MobileService service = switch (scenario) {
            case 5, 6 -> BarState.MobileService.AIRPLANE;
            case 7 -> BarState.MobileService.NO_SIM;
            case 8 -> BarState.MobileService.EMERGENCY_ONLY;
            default -> BarState.MobileService.IN_SERVICE;
        };
        BarState.Radio radio = new BarState.Radio(service, 3,
                scenario == 0 || scenario == 4 || scenario == 6 ? 2 : -1,
                scenario == 4, scenario == 1 || scenario == 2, scenario == 2 ? "5G" : "4G");
        BarState.Battery battery = switch (previewBattery) {
            case 1 -> new BarState.Battery(15, false, false);
            case 2 -> new BarState.Battery(39, true, false);
            case 3 -> new BarState.Battery(62, false, true);
            default -> new BarState.Battery(100, false, false);
        };
        BarState snapshot = new BarState(radio, battery);
        BarSettings current = connection.settings();
        home.setContent(current, snapshot);
        if (notificationPreview != null) notificationPreview.setSettings(current);
        panel.setContent(current, snapshot);
    }

    private PreviewBar preview(LinearLayout card, String name, boolean isPanel) {
        LinearLayout block = ui.block(null);
        TextView label = ui.summary(name);
        label.setPadding(0, 0, 0, ui.dp(8));
        block.addView(label);
        int background = ui.dark ? 0xffe9edff : 0xff212840;
        PreviewBar bar = new PreviewBar(this, isPanel, ui.dark ? 0xff182138 : 0xfff2f5ff);
        bar.setBackground(ui.rounded(background, 14));
        // Fixed height with room for icons moved the full 16 dp up or down. Resizing it while a
        // height slider is dragged would shift the whole page under the finger.
        block.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(PREVIEW_HEIGHT_DP)));
        card.addView(block);
        return bar;
    }

    private SeekBar slider(LinearLayout parent, String description, int min, int max, int step,
                           IntConsumer changed) {
        SeekBar bar = ui.seekBar();
        bar.setMax((max - min) / step);
        bar.setContentDescription(description);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) changed.accept(min + progress * step);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = ui.dp(6);
        // Let the thumb reach the row's text edge, as in One UI's seek bar preference.
        params.setMarginStart(-ui.dp(8));
        params.setMarginEnd(-ui.dp(8));
        parent.addView(bar, params);
        return bar;
    }

    /**
     * Slider in steps of 1 from {@code min} to {@code max} (tenths), between − and + buttons that
     * step by one: a tap for a single 0.1 step, holding to repeat. Dragging covers large changes;
     * the buttons make every 0.1 reachable on a phone-width track.
     */
    private SeekBar fineSlider(LinearLayout parent, String description, int min, int max, IntConsumer changed) {
        SeekBar bar = ui.seekBar();
        bar.setMax(max - min);
        bar.setKeyProgressIncrement(1);
        bar.setContentDescription(description);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) changed.accept(min + progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipToPadding(false);
        row.setClipChildren(false);
        int size = ui.dp(36);
        row.addView(stepper(bar, min, -1, "−", description + ", 0.1 less", changed), new LinearLayout.LayoutParams(size, size));
        LinearLayout.LayoutParams track = new LinearLayout.LayoutParams(0, -2, 1f);
        track.setMarginStart(ui.dp(4));
        track.setMarginEnd(ui.dp(4));
        row.addView(bar, track);
        row.addView(stepper(bar, min, 1, "+", description + ", 0.1 more", changed), new LinearLayout.LayoutParams(size, size));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = ui.dp(8);
        parent.addView(row, params);
        return bar;
    }

    /** A − or + button for {@link #fineSlider}: steps once on tap, repeats while held. */
    private TextView stepper(SeekBar bar, int min, int direction, String symbol, String description,
                             IntConsumer changed) {
        TextView button = ui.stepButton(symbol, description);
        Runnable step = () -> {
            int next = Math.max(0, Math.min(bar.getMax(), bar.getProgress() + direction));
            if (next == bar.getProgress()) return;
            bar.setProgress(next);
            changed.accept(min + next);
        };
        Runnable repeat = new Runnable() {
            @Override public void run() {
                step.run();
                button.postDelayed(this, 60);
            }
        };
        button.setOnClickListener(view -> step.run());
        button.setOnLongClickListener(view -> {
            button.post(repeat);
            return true;
        });
        button.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                button.removeCallbacks(repeat);
            }
            return false;
        });
        return button;
    }

    private OneUi.SwitchRow toggle(LinearLayout card, String label, String summary, Consumer<Boolean> selected) {
        OneUi.SwitchRow row = ui.switchRow(label, summary, selected);
        card.addView(row);
        return row;
    }

    private Spinner dropdown(LinearLayout card, String label, String[] entries, IntConsumer selected) {
        Spinner control = ui.dropdown(label, entries);
        control.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View item, int position, long id) {
                control.setStateDescription(entries[position]);
                selected.accept(position);
            }
        });
        card.addView(control, new LinearLayout.LayoutParams(-1, -2));
        return control;
    }
}
