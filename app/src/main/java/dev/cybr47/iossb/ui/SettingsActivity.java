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

import dev.cybr47.iossb.R;
import dev.cybr47.iossb.core.BarSettings;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class SettingsActivity extends Activity {
    /** One UI extended app bar height as a share of the window (SESL appbar height proportion). */
    private static final float APP_BAR_PROPORTION = .3976f;
    private static final int TOOLBAR_DP = 56;
    /** One UI 9's largest notification corner radius, which 100% roundness stands for. */
    private static final int ONE_UI_MAX_RADIUS_DP = 36;

    private SettingsConnection connection;
    private OneUi ui;
    private OneUi.SwitchRow enabled, combineSignal, networkType, continuous, samsungBattery;
    private Spinner percent, musicWaves, samsungPercent;
    private SeekBar iconScale, iconOffset, iconGap, clockGap, roundness, mediaRoundness;
    /** The One UI 6 battery's own size and height, in tenths of a dp. */
    private SeekBar samsungSize, samsungOffset, samsungText, samsungTextOffset;
    private TextView samsungSizeLabel, samsungOffsetLabel, samsungTextLabel, samsungTextOffsetLabel;
    private View samsungSizeBlock, samsungOffsetBlock, samsungTextBlock, samsungTextOffsetBlock, samsungReset;
    private TextView iconLabel, offsetLabel, iconGapLabel, gapLabel, roundnessLabel, mediaLabel;
    private Page statusPage, oneBatPage, notificationPage;
    private TabBar tabBar;
    private TextView toolbarTitle;
    private int tab = TabBar.STATUS_BAR;
    private IconPicker homeIcons, panelIcons;
    private SegmentedTabs iconTabs;
    private TextView resetIconsLabel;
    private LinearLayout iconControls;
    private View iconGapBlock;
    /** Whether the resize card shows the panel header's icons rather than the status bar's. */
    private boolean panelSurface;
    /** The selected icon of each resize tab; each tab keeps its own. */
    private BarSettings.StatusIcon homeIcon = BarSettings.StatusIcon.SIGNAL,
            panelIcon = BarSettings.StatusIcon.SIGNAL;
    private boolean applying;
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

        /** Another card of the same section. */
        LinearLayout card() {
            LinearLayout card = ui.card();
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = ui.dp(12);
            content.addView(card, params);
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
        statusPage = new Page(getString(R.string.app_name));
        oneBatPage = new Page("OneBat");
        notificationPage = new Page("Notifications");
        root.addView(statusPage.scroll, new FrameLayout.LayoutParams(-1, -1));
        root.addView(oneBatPage.scroll, new FrameLayout.LayoutParams(-1, -1));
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
            for (Page page : new Page[] {statusPage, oneBatPage, notificationPage}) {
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
        buildOneBatPage(oneBatPage);
        if (savedInstanceState != null) {
            tab = savedInstanceState.getInt("tab", TabBar.STATUS_BAR);
            panelSurface = savedInstanceState.getBoolean("panelIcons", false);
            homeIcon = restoredIcon(savedInstanceState.getInt("icon", 0), BarSettings.StatusIcon.HOME);
            panelIcon = restoredIcon(savedInstanceState.getInt("panelIcon", 0), BarSettings.StatusIcon.PANEL_ICONS);
        }
        buildStatusPage(statusPage);
        showTab(tab);
        render();
    }

    private void buildOneBatPage(Page page) {
        page.setSubtitle("One UI 6's standing battery for One UI 9");
        LinearLayout samsung = page.section("Battery");
        samsungBattery = toggle(samsung, "Enable old Samsung battery icon",
                "One UI 6's standing battery in One UI 9's own status bar and Quick Settings.",
                checked -> save(connection.settings().withSamsungBattery(checked)));
        BarSettings.SamsungPercent[] placements = BarSettings.SamsungPercent.values();
        String[] placementLabels = new String[placements.length];
        for (int i = 0; i < placements.length; i++) placementLabels[i] = placements[i].label;
        samsungPercent = dropdown(samsung, "Battery percentage", placementLabels,
                position -> save(connection.settings().withSamsungPercent(placements[position])));
        samsungSizeBlock = ui.block(null);
        samsung.addView(samsungSizeBlock);
        samsungSizeLabel = ui.title("");
        ((LinearLayout) samsungSizeBlock).addView(samsungSizeLabel);
        samsungSize = fineSlider((LinearLayout) samsungSizeBlock, BarSettings.MIN_SAMSUNG_SIZE,
                BarSettings.MAX_SAMSUNG_SIZE, value -> {
                    samsungSizeLabel.setText(samsungSizeText(value));
                    save(connection.settings().withSamsungSize(value));
                });
        samsungOffsetBlock = ui.block(null);
        samsung.addView(samsungOffsetBlock);
        samsungOffsetLabel = ui.title("");
        ((LinearLayout) samsungOffsetBlock).addView(samsungOffsetLabel);
        samsungOffset = fineSlider((LinearLayout) samsungOffsetBlock, -BarSettings.MAX_OFFSET * BarSettings.TENTHS,
                BarSettings.MAX_OFFSET * BarSettings.TENTHS, value -> {
                    samsungOffsetLabel.setText(samsungOffsetText(value));
                    save(connection.settings().withSamsungOffset(value));
                });
        samsungReset = ui.action("Reset battery and percentage",
                () -> save(connection.settings().resetSamsungBattery()));

        samsungTextBlock = ui.block(null);
        samsung.addView(samsungTextBlock);
        samsungTextLabel = ui.title("");
        ((LinearLayout) samsungTextBlock).addView(samsungTextLabel);
        samsungText = fineSlider((LinearLayout) samsungTextBlock, BarSettings.MIN_SAMSUNG_TEXT,
                BarSettings.MAX_SAMSUNG_TEXT, value -> {
                    samsungTextLabel.setText(samsungTextText(value));
                    save(connection.settings().withSamsungPercentSize(value));
                });
        samsungTextOffsetBlock = ui.block(null);
        samsung.addView(samsungTextOffsetBlock);
        samsungTextOffsetLabel = ui.title("");
        ((LinearLayout) samsungTextOffsetBlock).addView(samsungTextOffsetLabel);
        samsungTextOffset = fineSlider((LinearLayout) samsungTextOffsetBlock,
                -BarSettings.MAX_OFFSET * BarSettings.TENTHS, BarSettings.MAX_OFFSET * BarSettings.TENTHS, value -> {
                    samsungTextOffsetLabel.setText(samsungTextOffsetText(value));
                    save(connection.settings().withSamsungPercentOffset(value));
                });
        // Last, so the reset sits under every slider it restores.
        samsung.addView(samsungReset);
        page.caption("Turn off Enable iOS status bar (Status bar tab) to use this battery. "
                + "Size and height apply to the status bar and Quick Settings alike.");
    }

    private void buildStatusPage(Page page) {
        LinearLayout general = page.section("General");
        enabled = toggle(general, "Enable iOS status bar",
                "When off, One UI's own battery gets a seamless pill shape.", checked ->
                save(connection.settings().withEnabled(checked)));
        percent = dropdown(general, "Battery percentage", new String[]{
                "Show only in Quick Settings", "Show everywhere", "Hide everywhere"
        }, position -> save(connection.settings()
                .withBatteryPercent(BarSettings.BatteryPercent.values()[position])));

        LinearLayout network = page.section("Mobile network");
        combineSignal = toggle(network, "Combine Wi-Fi and mobile signal",
                "Hides the mobile signal bars in the status bar while Wi-Fi is connected. Off shows both.",
                checked -> save(connection.settings().withCombineSignal(checked)));
        networkType = toggle(network, "Show 4G / 5G on mobile data",
                "Shown after the signal bars while Wi-Fi is off.",
                checked -> save(connection.settings().withNetworkType(checked)));

        LinearLayout resize = page.section("Resize status icons");
        iconTabs = new SegmentedTabs(ui, new String[] {"Status Bar", "Panel Icons"}, this::pickSurface);
        LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(-1, -2);
        tabParams.setMargins(ui.dp(14), ui.dp(14), ui.dp(14), 0);
        resize.addView(iconTabs, tabParams);
        // The status bar's icons and the panel header's icons each have their own size, height
        // and gap; one grid is shown at a time.
        homeIcons = new IconPicker(ui, null, BarSettings.StatusIcon.HOME, this::pickIcon);
        resize.addView(homeIcons);
        panelIcons = new IconPicker(ui, null, BarSettings.StatusIcon.PANEL_ICONS, this::pickIcon);
        resize.addView(panelIcons);
        buildIconControls();
        LinearLayout resetAll = (LinearLayout) ui.action("", () -> {
            save(connection.settings().resetIcons(panelSurface));
            showIconScale();
        });
        resetIconsLabel = (TextView) resetAll.getChildAt(0);
        page.card().addView(resetAll);
        showSurface();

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
        page.caption("To get Samsung's icons back, turn off the iOS status bar. Restart the phone after "
                + "changing the module in LSPosed.");
        if (Build.VERSION.SDK_INT != 37 || !"SM-S931B".equals(Build.MODEL)) {
            page.caption("System UI hooks target the Galaxy S25 SM-S931B running One UI 9 on Android 17.");
        }
    }

    /** Size, height and gap of the selected icon; {@link IconPicker} puts them below its row. */
    private void buildIconControls() {
        iconControls = new LinearLayout(this);
        iconControls.setOrientation(LinearLayout.VERTICAL);
        iconControls.setBackground(ui.rounded(ui.inset, 20));
        iconControls.setClipToOutline(true);

        LinearLayout sizeBlock = ui.block(null);
        iconControls.addView(sizeBlock);
        iconLabel = ui.title("");
        sizeBlock.addView(iconLabel);
        iconScale = fineSlider(sizeBlock, BarSettings.MIN_SCALE * BarSettings.TENTHS,
                BarSettings.MAX_SCALE * BarSettings.TENTHS, value -> {
                    iconLabel.setText(scaleText(selectedIcon(), value));
                    save(connection.settings().withScale(selectedIcon(), panelSurface, value));
                });

        LinearLayout offsetBlock = ui.block(null);
        iconControls.addView(offsetBlock);
        offsetLabel = ui.title("");
        offsetBlock.addView(offsetLabel);
        iconOffset = fineSlider(offsetBlock, -BarSettings.MAX_OFFSET * BarSettings.TENTHS,
                BarSettings.MAX_OFFSET * BarSettings.TENTHS, value -> {
                    offsetLabel.setText(offsetText(selectedIcon(), value));
                    save(connection.settings().withOffset(selectedIcon(), panelSurface, value));
                });

        LinearLayout gapBlock = ui.block(null);
        iconGapBlock = gapBlock;
        iconControls.addView(gapBlock);
        iconGapLabel = ui.title("");
        gapBlock.addView(iconGapLabel);
        iconGap = fineSlider(gapBlock, BarSettings.MIN_ICON_GAP * BarSettings.TENTHS,
                BarSettings.MAX_ICON_GAP * BarSettings.TENTHS, value -> {
                    iconGapLabel.setText(iconGapText(selectedIcon(), value));
                    save(connection.settings().withGap(selectedIcon(), panelSurface, value));
                });

        iconControls.addView(ui.action("Reset this icon", () -> {
            save(connection.settings().resetIcon(selectedIcon(), panelSurface));
            showIconScale();
        }));
    }

    /** Moves the controls below the selected icon's row in the shown grid and returns that row. */
    private View placeIconControls() {
        return (panelSurface ? panelIcons : homeIcons).select(selectedIcon(), iconControls);
    }

    private BarSettings.StatusIcon selectedIcon() {
        return panelSurface ? panelIcon : homeIcon;
    }

    private static BarSettings.StatusIcon restoredIcon(int ordinal, java.util.List<BarSettings.StatusIcon> icons) {
        BarSettings.StatusIcon[] all = BarSettings.StatusIcon.values();
        return ordinal >= 0 && ordinal < all.length && icons.contains(all[ordinal])
                ? all[ordinal] : BarSettings.StatusIcon.SIGNAL;
    }

    /** Switches the resize card between the status bar's icons (0) and the panel's (1). */
    private void pickSurface(int index) {
        panelSurface = index == 1;
        showSurface();
        showIconScale();
    }

    /** Shows the grid, controls and reset label of the current resize tab. */
    private void showSurface() {
        iconTabs.select(panelSurface ? 1 : 0);
        homeIcons.setVisibility(panelSurface ? View.GONE : View.VISIBLE);
        panelIcons.setVisibility(panelSurface ? View.VISIBLE : View.GONE);
        resetIconsLabel.setText(panelSurface ? "Reset all panel icons" : "Reset all status bar icons");
        placeIconControls();
    }

    private void pickIcon(BarSettings.StatusIcon icon) {
        if (panelSurface) panelIcon = icon;
        else homeIcon = icon;
        View row = placeIconControls();
        showIconScale();
        ScrollView scroll = statusPage.scroll;
        // Once laid out, scroll just far enough to show the controls, but keep the icon in view.
        scroll.post(() -> {
            Rect area = new Rect(0, 0, iconControls.getWidth(), iconControls.getHeight());
            scroll.offsetDescendantRectToMyCoords(iconControls, area);
            int low = area.bottom + ui.dp(12) - (scroll.getHeight() - scroll.getPaddingBottom());
            area.set(0, 0, row.getWidth(), row.getHeight());
            scroll.offsetDescendantRectToMyCoords(row, area);
            int high = area.top - scroll.getPaddingTop() - ui.dp(TOOLBAR_DP + 8);
            int y = scroll.getScrollY();
            int target = Math.min(Math.max(y, low), Math.max(0, high));
            if (target != y) scroll.smoothScrollTo(0, target);
        });
    }

    private void buildNotificationsPage(Page page) {
        page.setSubtitle("Notification cards in the shade, on the lock screen and in pop-ups");

        LinearLayout shape = page.section("Notification shape");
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
                "Corners flow into the straight edges, as on iOS.",
                checked -> save(connection.settings().withContinuousCorners(checked)));
        shape.addView(ui.action("Reset notification shape", () -> {
            save(connection.settings().withNotificationRoundness(BarSettings.DEFAULT_ROUNDNESS)
                    .withMediaRoundness(BarSettings.DEFAULT_ROUNDNESS).withContinuousCorners(true));
            render();
        }));
        page.caption("Works with the iOS status bar on or off.");

        LinearLayout music = page.section("Music card");
        BarSettings.MusicWaves[] modes = BarSettings.MusicWaves.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = modes[i].label;
        musicWaves = dropdown(music, "Music waves", labels,
                position -> save(connection.settings().withMusicWaves(modes[position])));
        page.caption("Smooth pauses the waves while the panel is moving, so it opens without stutter.");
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
        outState.putInt("icon", homeIcon.ordinal());
        outState.putInt("panelIcon", panelIcon.ordinal());
        outState.putBoolean("panelIcons", panelSurface);
    }

    private Page current() {
        return tab == TabBar.NOTIFICATIONS ? notificationPage : tab == TabBar.ONEBAT ? oneBatPage : statusPage;
    }

    private void showTab(int index) {
        tab = index;
        tabBar.select(index);
        statusPage.scroll.setVisibility(index == TabBar.STATUS_BAR ? View.VISIBLE : View.GONE);
        oneBatPage.scroll.setVisibility(index == TabBar.ONEBAT ? View.VISIBLE : View.GONE);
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
        for (Page page : new Page[] {statusPage, oneBatPage, notificationPage}) {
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
        float dp = (float) ONE_UI_MAX_RADIUS_DP * value / 100f;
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
    }

    /** A value in tenths with one decimal and no sign: 85 is "8.5". */
    static String tenths(int value) {
        int magnitude = Math.abs(value);
        return magnitude / 10 + "." + magnitude % 10;
    }

    /** @param value the One UI 6 battery's height in tenths of a dp */
    static String samsungSizeText(int value) {
        return "Battery size: " + tenths(value) + " dp"
                + (value == BarSettings.DEFAULT_SAMSUNG_SIZE ? " (default)" : "");
    }

    /** @param value vertical position in tenths of a dp, positive is up */
    static String samsungOffsetText(int value) {
        String sign = value > 0 ? "+" : value < 0 ? "-" : "";
        return "Battery height: " + sign + tenths(value) + " dp" + (value == 0 ? " · centre" : "");
    }

    /** @param value the percentage's size in tenths of an sp */
    static String samsungTextText(int value) {
        return "Percentage size: " + tenths(value) + " sp"
                + (value == BarSettings.DEFAULT_SAMSUNG_TEXT ? " (default)" : "");
    }

    /** @param value the percentage's own vertical shift in tenths of a dp, positive is up */
    static String samsungTextOffsetText(int value) {
        String sign = value > 0 ? "+" : value < 0 ? "-" : "";
        return "Percentage height: " + sign + tenths(value) + " dp" + (value == 0 ? " · level with battery" : "");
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

    /**
     * The space to an icon's left. For One UI's own icons it is the change from One UI's spacing,
     * so it has a sign.
     *
     * @param value gap in tenths of a dp
     */
    static String iconGapText(BarSettings.StatusIcon icon, int value) {
        String sign = value < 0 ? "-" : value > 0 && icon.isNative() ? "+" : "";
        return icon.label + " gap: " + sign + tenths(value) + " dp"
                + (value == icon.defaultGap * BarSettings.TENTHS ? " (default)" : "");
    }

    /** Shows the selected icon's size, height and gap on the three sliders. */
    private void showIconScale() {
        BarSettings current = connection.settings();
        BarSettings.StatusIcon selectedIcon = selectedIcon();
        int value = current.scaleTenths(selectedIcon, panelSurface);
        int offset = current.offsetTenths(selectedIcon, panelSurface);
        int gap = current.gapTenths(selectedIcon, panelSurface);
        boolean wasApplying = applying;
        applying = true;
        iconScale.setProgress(value);
        iconOffset.setProgress(offset);
        iconGap.setMin(selectedIcon.minGap() * BarSettings.TENTHS);
        iconGap.setProgress(gap);
        applying = wasApplying;
        iconScale.setContentDescription(selectedIcon.label + " size");
        iconOffset.setContentDescription(selectedIcon.label + " height");
        iconGap.setContentDescription(selectedIcon.label + " gap");
        iconLabel.setText(scaleText(selectedIcon, value));
        offsetLabel.setText(offsetText(selectedIcon, offset));
        iconGapLabel.setText(iconGapText(selectedIcon, gap));
        // The clock's gap has its own setting in the Clock section.
        iconGapBlock.setVisibility(selectedIcon.hasGap ? View.VISIBLE : View.GONE);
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
        combineSignal.setChecked(current.combineSignal());
        samsungBattery.setChecked(current.samsungBattery());
        samsungPercent.setSelection(current.samsungPercent().ordinal());
        // Only with One UI's own status bar: greyed out while the iOS bar is on.
        available(samsungBattery, !current.enabled());
        boolean batteryOptions = !current.enabled() && current.samsungBattery();
        available(samsungPercent, batteryOptions);
        samsungSize.setProgress(current.samsungSize());
        samsungSizeLabel.setText(samsungSizeText(current.samsungSize()));
        samsungOffset.setProgress(current.samsungOffset());
        samsungOffsetLabel.setText(samsungOffsetText(current.samsungOffset()));
        samsungSize.setContentDescription("Battery size");
        samsungOffset.setContentDescription("Battery height");
        available(samsungSizeBlock, batteryOptions);
        available(samsungOffsetBlock, batteryOptions);
        available(samsungReset, batteryOptions);
        boolean textOptions = batteryOptions && current.samsungPercent() != BarSettings.SamsungPercent.HIDDEN;
        samsungText.setProgress(current.samsungPercentSize());
        samsungTextLabel.setText(samsungTextText(current.samsungPercentSize()));
        samsungTextOffset.setProgress(current.samsungPercentOffset());
        samsungTextOffsetLabel.setText(samsungTextOffsetText(current.samsungPercentOffset()));
        samsungText.setContentDescription("Percentage size");
        samsungTextOffset.setContentDescription("Percentage height");
        available(samsungTextBlock, textOptions);
        available(samsungTextOffsetBlock, textOptions);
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
    private SeekBar fineSlider(LinearLayout parent, int min, int max, IntConsumer changed) {
        SeekBar bar = ui.seekBar();
        bar.setMax(max);
        bar.setMin(min);
        bar.setKeyProgressIncrement(1);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) changed.accept(progress);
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
        row.addView(stepper(bar, -1, "−", "0.1 less", changed), new LinearLayout.LayoutParams(size, size));
        LinearLayout.LayoutParams track = new LinearLayout.LayoutParams(0, -2, 1f);
        track.setMarginStart(ui.dp(4));
        track.setMarginEnd(ui.dp(4));
        row.addView(bar, track);
        row.addView(stepper(bar, 1, "+", "0.1 more", changed), new LinearLayout.LayoutParams(size, size));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = ui.dp(8);
        parent.addView(row, params);
        return bar;
    }

    /** A − or + button for {@link #fineSlider}: steps once on tap, repeats while held. */
    private TextView stepper(SeekBar bar, int direction, String symbol, String description, IntConsumer changed) {
        TextView button = ui.stepButton(symbol, description);
        Runnable step = () -> {
            int next = Math.max(bar.getMin(), Math.min(bar.getMax(), bar.getProgress() + direction));
            if (next == bar.getProgress()) return;
            bar.setProgress(next);
            changed.accept(next);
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

    /** Greys a row out and ignores taps on it while it does not apply. */
    private static void available(View row, boolean value) {
        row.setAlpha(value ? 1f : .38f);
        enable(row, value);
    }

    /** Disabling a layout alone leaves its sliders and buttons working, so it reaches the children. */
    private static void enable(View view, boolean value) {
        view.setEnabled(value);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) enable(group.getChildAt(i), value);
        }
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
