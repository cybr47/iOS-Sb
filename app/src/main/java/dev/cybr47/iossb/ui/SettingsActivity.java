package dev.cybr47.iossb.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;

import java.util.function.IntConsumer;

public final class SettingsActivity extends Activity {
    private SettingsConnection connection;
    private PreviewBar home, panel;
    private Switch enabled, networkType;
    private Spinner percent;
    private SeekBar iconScale, clockGap;
    private TextView status, iconLabel, gapLabel;
    private ScrollView scroll, notificationScroll;
    private TabBar tabBar;
    private NotificationPreview notificationPreview;
    private SeekBar roundness;
    private Switch continuous;
    private TextView roundnessLabel;
    private int tab = TabBar.STATUS_BAR;
    private BarSettings.StatusIcon selectedIcon = BarSettings.StatusIcon.SIGNAL;
    private boolean iconMenuReady;
    private boolean applying;
    private boolean dark;
    private int pageColor, surfaceColor, textColor, secondaryColor, accentColor;
    private int scenario, previewBattery;
    private final Runnable changed = this::render;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        connection = ((SettingsApplication) getApplication()).settings();
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        pageColor = dark ? 0xff11131a : 0xfff2f4fa;
        surfaceColor = dark ? 0xff1c202d : Color.WHITE;
        textColor = dark ? 0xffeef0f9 : 0xff182034;
        secondaryColor = dark ? 0xffb2bdd8 : 0xff505e80;
        accentColor = dark ? 0xffb5c5ff : 0xff344c9e;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(pageColor);
        scroll = pageScroll();
        LinearLayout page = column();
        page.setPadding(dp(16), dp(18), dp(16), dp(22));
        scroll.addView(page);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        notificationScroll = pageScroll();
        LinearLayout notifications = column();
        notifications.setPadding(dp(16), dp(18), dp(16), dp(22));
        notificationScroll.addView(notifications);
        root.addView(notificationScroll, new FrameLayout.LayoutParams(-1, -1));

        tabBar = new TabBar(this, dark ? 0xf2262a36 : 0xf7ffffff, accentColor, secondaryColor, this::showTab);
        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(tabBar, barParams);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // Leave room for the floating bar below the last setting.
            for (ScrollView each : new ScrollView[] {scroll, notificationScroll}) {
                each.setPadding(safe.left, safe.top, safe.right, safe.bottom + dp(84));
            }
            barParams.bottomMargin = safe.bottom + dp(14);
            tabBar.setLayoutParams(barParams);
            return insets;
        });
        setContentView(root);
        buildNotificationsPage(notifications);
        if (savedInstanceState != null) tab = savedInstanceState.getInt("tab", TabBar.STATUS_BAR);
        showTab(tab);

        TextView title = text("Classic Status Bar", 28, textColor, true);
        title.setAccessibilityHeading(true);
        page.addView(title);
        status = text("", 13, secondaryColor, false);
        add(page, status, 6);

        LinearLayout previews = section(page, "Live previews");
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

        LinearLayout general = section(page, "General");
        enabled = toggle(general, "Enable iOS status bar", checked ->
                save(connection.settings().withEnabled(checked)));
        percent = dropdown(general, "Battery percentage", new String[]{
                "Show only in Quick Settings", "Show everywhere", "Hide everywhere"
        }, position -> save(connection.settings()
                .withBatteryPercent(BarSettings.BatteryPercent.values()[position])));

        LinearLayout network = section(page, "Mobile network");
        add(network, text("The status bar hides the mobile signal while Wi-Fi is connected. "
                + "Quick Settings always shows both.", 14, secondaryColor, false), 4);
        networkType = toggle(network, "Show 4G / 5G on mobile data", checked ->
                save(connection.settings().withNetworkType(checked)));

        LinearLayout resize = section(page, "Resize status icons");
        add(resize, text("Pick an icon, then drag the slider to resize it from 50% to 150%. "
                + "Both bars and the previews use the same size.", 14, secondaryColor, false), 4);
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
            scroll.post(() -> {
                android.graphics.Rect area = new android.graphics.Rect();
                iconLabel.getDrawingRect(area);
                scroll.offsetDescendantRectToMyCoords(iconLabel, area);
                scroll.smoothScrollTo(0, Math.max(0, area.top - dp(96)));
            });
        });
        iconLabel = text("", 14, textColor, true);
        add(resize, iconLabel, 12);
        iconScale = slider(resize, "Icon size", BarSettings.MIN_SCALE, BarSettings.MAX_SCALE, 5, value -> {
            iconLabel.setText(scaleText(selectedIcon, value));
            save(connection.settings().withScale(selectedIcon, value));
        });
        iconScale.setFocusable(true);
        button(resize, "Reset this icon to 100%", () -> {
            save(connection.settings().withScale(selectedIcon, BarSettings.DEFAULT_SCALE));
            showIconScale();
        });
        button(resize, "Reset all icon sizes", () -> {
            BarSettings next = connection.settings();
            for (BarSettings.StatusIcon icon : BarSettings.StatusIcon.values()) {
                next = next.withScale(icon, BarSettings.DEFAULT_SCALE);
            }
            save(next);
            showIconScale();
        });

        LinearLayout clockSection = section(page, "Clock");
        gapLabel = text("", 14, textColor, true);
        add(clockSection, gapLabel, 4);
        clockGap = slider(clockSection, "Gap between clock and notification icons",
                BarSettings.MIN_CLOCK_GAP, BarSettings.MAX_CLOCK_GAP, 1, value -> {
                    gapLabel.setText(gapText(value));
                    save(connection.settings().withClockGap(value));
                });

        LinearLayout recovery = section(page, "Recovery");
        button(recovery, "Reset settings to defaults", () -> {
            connection.save(BarSettings.DEFAULT);
            render();
            Toast.makeText(this, "Default settings restored", Toast.LENGTH_SHORT).show();
        });
        add(recovery, text("Turn off the iOS status bar to restore Samsung's icons. "
                + "After installing, updating, or disabling the module in LSPosed Manager, restart System UI or reboot.",
                14, secondaryColor, false), 5);
        add(recovery, text("Signal and battery icons: Iconify by Mahmud0808 (iOS signal pack, iOS 15 battery), GPL-3.0.",
                13, secondaryColor, false), 8);
        if (Build.VERSION.SDK_INT != 37 || !"SM-S931B".equals(Build.MODEL)) {
            add(recovery, text("System UI hooks target the Galaxy S25 SM-S931B running One UI 9 on Android 17.",
                    14, secondaryColor, false), 8);
        }
        render();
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

    private ScrollView pageScroll() {
        ScrollView view = new ScrollView(this);
        view.setFillViewport(true);
        view.setClipToPadding(false);
        return view;
    }

    private void showTab(int index) {
        tab = index;
        tabBar.select(index);
        scroll.setVisibility(index == TabBar.STATUS_BAR ? View.VISIBLE : View.GONE);
        notificationScroll.setVisibility(index == TabBar.NOTIFICATIONS ? View.VISIBLE : View.GONE);
    }

    private void buildNotificationsPage(LinearLayout page) {
        TextView title = text("Notifications", 28, textColor, true);
        title.setAccessibilityHeading(true);
        page.addView(title);
        add(page, text("Styling for notification cards in the shade, on the lock screen and in pop-ups. "
                + "These options work even when the iOS status bar is turned off.", 13, secondaryColor, false), 6);

        LinearLayout shape = section(page, "Notification shape");
        notificationPreview = new NotificationPreview(this, dark);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, dp(228));
        previewParams.topMargin = dp(10);
        shape.addView(notificationPreview, previewParams);

        add(shape, text("Change notification roundness", 15, textColor, true), 16);
        roundnessLabel = text("", 14, secondaryColor, false);
        add(shape, roundnessLabel, 2);
        roundness = slider(shape, "Change notification roundness", 0, 100, 1, value -> {
            roundnessLabel.setText(roundnessText(value));
            save(connection.settings().withNotificationRoundness(value));
        });
        continuous = toggle(shape, "iOS continuous corners", checked ->
                save(connection.settings().withContinuousCorners(checked)));
        add(shape, text("Eases each corner into the straight edges, like iOS, so there is no visible "
                + "seam where the curve meets the flat side.", 13, secondaryColor, false), 2);
        button(shape, "Reset notification shape", () -> {
            save(connection.settings().withNotificationRoundness(BarSettings.DEFAULT_ROUNDNESS)
                    .withContinuousCorners(true));
            render();
        });
        add(shape, text("Cards already on screen update the next time they move or the shade reopens.",
                13, secondaryColor, false), 8);
    }

    private static String roundnessText(int value) {
        float dp = NotificationPreview.ONE_UI_MAX_RADIUS_DP * value / 100f;
        return value + "% · " + Math.round(dp) + " dp corner radius"
                + (value == BarSettings.DEFAULT_ROUNDNESS ? " (One UI maximum)" : "");
    }

    private void save(BarSettings next) {
        if (applying || next.equals(connection.settings())) return;
        connection.save(next);
        updatePreviews();
    }

    private static String scaleText(BarSettings.StatusIcon icon, int value) {
        return icon.label + " size: " + value + "%" + (value == BarSettings.DEFAULT_SCALE ? " (default)" : "");
    }

    private void showIconScale() {
        int value = connection.settings().scale(selectedIcon);
        boolean wasApplying = applying;
        applying = true;
        iconScale.setProgress((value - BarSettings.MIN_SCALE) / 5);
        applying = wasApplying;
        iconScale.setContentDescription(selectedIcon.label + " size");
        iconLabel.setText(scaleText(selectedIcon, value));
    }

    private static String gapText(int value) {
        return "Clock to notifications gap: " + value + " dp"
                + (value == BarSettings.DEFAULT_CLOCK_GAP ? " (default)" : "");
    }

    private void render() {
        if (clockGap == null) return;
        BarSettings current = connection.settings();
        applying = true;
        status.setText(connection.status());
        enabled.setChecked(current.enabled());
        percent.setSelection(current.batteryPercent().ordinal());
        networkType.setChecked(current.networkType());
        showIconScale();
        roundness.setProgress(current.notificationRoundness());
        roundnessLabel.setText(roundnessText(current.notificationRoundness()));
        continuous.setChecked(current.continuousCorners());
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

    private PreviewBar preview(LinearLayout parent, String name, boolean isPanel) {
        add(parent, text(name, 14, textColor, true), 10);
        int background = dark ? 0xffe9edff : 0xff212840;
        PreviewBar bar = new PreviewBar(this, isPanel, dark ? 0xff182138 : 0xfff2f5ff);
        bar.setBackground(shape(background, 10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(40));
        params.topMargin = dp(5);
        parent.addView(bar, params);
        return bar;
    }

    private SeekBar slider(LinearLayout parent, String description, int min, int max, int step,
                           IntConsumer changed) {
        SeekBar bar = new SeekBar(this);
        bar.setMax((max - min) / step);
        bar.setContentDescription(description);
        bar.setMinimumHeight(dp(40));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) changed.accept(min + progress * step);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        add(parent, bar, 2);
        return bar;
    }

    private LinearLayout section(LinearLayout page, String label) {
        TextView heading = text(label, 17, accentColor, true);
        heading.setAccessibilityHeading(true);
        add(page, heading, 22);
        LinearLayout card = column();
        card.setBackground(shape(surfaceColor, 15));
        card.setPadding(dp(12), dp(10), dp(12), dp(12));
        add(page, card, 8);
        return card;
    }

    private Switch toggle(LinearLayout parent, String label, java.util.function.Consumer<Boolean> selected) {
        Switch control = new Switch(this);
        control.setText(label);
        control.setTextColor(textColor);
        control.setTextSize(15);
        control.setMinHeight(dp(48));
        control.setOnCheckedChangeListener((view, checked) -> selected.accept(checked));
        add(parent, control, 3);
        return control;
    }

    private Spinner dropdown(LinearLayout parent, String label, String[] entries, IntConsumer selected) {
        Spinner control = new Spinner(this, Spinner.MODE_DROPDOWN);
        control.setId(View.generateViewId());
        TextView title = text(label, 14, textColor, true);
        title.setLabelFor(control.getId());
        add(parent, title, 11);
        ArrayAdapter<String> items = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, entries);
        items.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        control.setAdapter(items);
        control.setContentDescription(label);
        control.setMinimumHeight(dp(42));
        control.setGravity(Gravity.CENTER_VERTICAL);
        control.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View item, int position, long id) {
                selected.accept(position);
            }
        });
        add(parent, control, 0);
        return control;
    }

    private void button(LinearLayout parent, String label, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setTextColor(accentColor);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setOnClickListener(view -> action.run());
        add(parent, button, 2);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(topDp);
        parent.addView(child, layout);
    }

    private TextView text(String value, int size, int color, boolean emphasis) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(Typeface.DEFAULT, emphasis ? 650 : 400, false));
        return view;
    }

    private GradientDrawable shape(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
