package dev.cybr47.iossb.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;
import dev.cybr47.iossb.core.ClassicRow;

import java.time.LocalTime;
import java.util.function.IntConsumer;

public final class SettingsActivity extends Activity {
    private SettingsConnection connection;
    private ClassicRow home, panel;
    private final PreviewIcons notifications = new PreviewIcons(false, 5);
    private final PreviewIcons systemIcons = new PreviewIcons(true, 4);
    private Switch enabled, amPm, panelCarrier, panelWifi;
    private Spinner percent, clock;
    private EditText carrier;
    private TextView status, networkLabel;
    private SeekBar networkScale;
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

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(pageColor);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        LinearLayout page = column();
        page.setPadding(dp(16), dp(18), dp(16), dp(22));
        scroll.addView(page);
        setContentView(scroll);

        TextView title = text("Classic Status Bar", 28, textColor, true);
        title.setAccessibilityHeading(true);
        page.addView(title);
        status = text("", 13, secondaryColor, false);
        add(page, status, 6);

        LinearLayout previews = section(page, "Live previews");
        preview(previews, "Main status bar", false);
        preview(previews, "Quick Settings and notifications", true);
        dropdown(previews, "Preview connection", new String[]{
                "Wi-Fi", "4G", "5G", "Mobile data off", "Wi-Fi without internet", "Airplane mode",
                "Airplane mode with Wi-Fi", "No SIM", "Emergency calls only"
        }, position -> {
            scenario = position;
            updatePreviews();
        });
        dropdown(previews, "Preview battery", new String[]{
                "100%", "1% · Low battery", "39% · Charging", "62% · Power saving"
        }, position -> {
            previewBattery = position;
            updatePreviews();
        });
        dropdown(previews, "Preview notifications", new String[]{
                "More than three", "Three", "Two", "One", "None"
        }, position -> {
            notifications.setCount(position == 0 ? 5 : 4 - position);
            updatePreviews();
        });

        LinearLayout general = section(page, "General");
        enabled = toggle(general, "Enable custom status bar", ignored -> saveControls());
        add(general, text("Custom carrier name", 14, textColor, true), 12);
        carrier = new EditText(this);
        carrier.setSingleLine(true);
        carrier.setHint("Use device carrier");
        carrier.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1024)});
        carrier.setTextColor(textColor);
        carrier.setHintTextColor(secondaryColor);
        carrier.setTextSize(15);
        carrier.setContentDescription("Custom carrier name");
        carrier.setSelectAllOnFocus(false);
        general.addView(carrier, new LinearLayout.LayoutParams(-1, -2));
        carrier.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                if (!applying) save(value.toString());
            }
        });
        button(general, "Use device carrier", () -> save(null));
        button(general, "Hide carrier name", () -> save(""));
        percent = dropdown(general, "Battery percentage", new String[]{
                "Show only in Quick Settings", "Show everywhere", "Hide everywhere"
        }, ignored -> saveControls());

        networkLabel = text("", 14, textColor, true);
        add(general, networkLabel, 12);
        networkScale = new SeekBar(this);
        // 50% to 150% in 5% steps.
        networkScale.setMax((BarSettings.MAX_NETWORK_SCALE - BarSettings.MIN_NETWORK_SCALE) / 5);
        networkScale.setContentDescription("Network type size");
        networkScale.setMinimumHeight(dp(40));
        networkScale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                networkLabel.setText(networkText(scaleOf(progress)));
                if (fromUser) saveControls();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        add(general, networkScale, 2);
        button(general, "Reset network type size", () -> {
            networkScale.setProgress(progressOf(BarSettings.DEFAULT_NETWORK_SCALE));
            saveControls();
        });

        LinearLayout clockSection = section(page, "Clock");
        clock = dropdown(clockSection, "Time format", new String[]{
                "Follow system", "12-hour", "24-hour"
        }, ignored -> saveControls());
        amPm = toggle(clockSection, "Show AM/PM", ignored -> saveControls());

        LinearLayout shade = section(page, "Quick Settings and notifications");
        panelCarrier = toggle(shade, "Show carrier name in panel", ignored -> saveControls());
        panelWifi = toggle(shade, "Keep mobile signal icon in panel when connected to Wi-Fi",
                ignored -> saveControls());

        LinearLayout recovery = section(page, "Recovery");
        button(recovery, "Reset settings to defaults", () -> {
            connection.save(BarSettings.DEFAULT);
            render();
            Toast.makeText(this, "Default settings restored", Toast.LENGTH_SHORT).show();
        });
        add(recovery, text("Turn off the custom status bar to restore Samsung’s layout. "
                + "After installing, updating, or disabling the module in LSPosed Manager, restart System UI or reboot.",
                14, secondaryColor, false), 5);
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
        getContentResolver().registerContentObserver(Settings.System.getUriFor(Settings.System.TIME_12_24),
                false, timeObserver);
        render();
    }

    @Override
    protected void onStop() {
        getContentResolver().unregisterContentObserver(timeObserver);
        connection.removeListener(changed);
        super.onStop();
    }

    private final ContentObserver timeObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) { render(); }
    };

    private void saveControls() {
        if (!applying && panelWifi != null) save(connection.settings().customCarrier());
    }

    private void save(String custom) {
        if (panelWifi == null || applying) return;
        connection.save(new BarSettings(enabled.isChecked(), custom,
                BarSettings.BatteryPercent.values()[percent.getSelectedItemPosition()],
                BarSettings.ClockFormat.values()[clock.getSelectedItemPosition()], amPm.isChecked(),
                panelCarrier.isChecked(), panelWifi.isChecked(), scaleOf(networkScale.getProgress())));
    }

    private static int scaleOf(int progress) {
        return BarSettings.MIN_NETWORK_SCALE + progress * 5;
    }

    private static int progressOf(int scale) {
        return Math.round((scale - BarSettings.MIN_NETWORK_SCALE) / 5f);
    }

    private static String networkText(int scale) {
        return "4G / 5G size: " + scale + "%" + (scale == BarSettings.DEFAULT_NETWORK_SCALE ? " (default)" : "");
    }

    private void render() {
        if (panelWifi == null) return;
        BarSettings current = connection.settings();
        applying = true;
        status.setText(connection.status());
        enabled.setChecked(current.enabled());
        String carrierValue = current.customCarrier() == null ? "" : current.customCarrier();
        if (!carrier.getText().toString().equals(carrierValue)) carrier.setText(carrierValue);
        carrier.setHint(current.customCarrier() == null ? "Use device carrier" : "Carrier hidden");
        percent.setSelection(current.batteryPercent().ordinal());
        clock.setSelection(current.clockFormat().ordinal());
        amPm.setChecked(current.amPm());
        amPm.setEnabled(!current.clockFormat().is24Hour(DateFormat.is24HourFormat(this)));
        panelCarrier.setChecked(current.panelCarrier());
        panelWifi.setChecked(current.panelCellularOnWifi());
        networkScale.setProgress(progressOf(current.networkScale()));
        networkLabel.setText(networkText(current.networkScale()));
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
        BarState.Radio radio = new BarState.Radio("Jio", service, 3,
                scenario == 0 || scenario == 4 || scenario == 6 ? 2 : -1,
                scenario == 4, scenario == 1 || scenario == 2, scenario == 2 ? "5G" : "4G");
        BarState.Battery battery = switch (previewBattery) {
            case 1 -> new BarState.Battery(1, false, false);
            case 2 -> new BarState.Battery(39, true, false);
            case 3 -> new BarState.Battery(62, false, true);
            default -> new BarState.Battery(100, false, false);
        };
        BarState snapshot = new BarState(radio, battery, LocalTime.of(12, 59), DateFormat.is24HourFormat(this));
        BarSettings current = connection.settings();
        home.setContent(current, snapshot);
        panel.setContent(current, snapshot);
        home.setAlpha(current.enabled() ? 1f : .4f);
        panel.setAlpha(current.enabled() ? 1f : .4f);
        home.invalidate();
        panel.invalidate();
    }

    private void preview(LinearLayout parent, String name, boolean isPanel) {
        add(parent, text(name, 14, textColor, true), 10);
        ClassicRow row = new ClassicRow(this, isPanel, true);
        int background = dark ? 0xffe9edff : 0xff212840;
        row.setInk((left, right) -> dark ? 0xff182138 : 0xfff2f5ff);
        row.setBackground(shape(background, 10));
        row.setIcons(isPanel ? systemIcons : null, isPanel ? null : notifications);
        row.setActive(true);
        if (isPanel) panel = row;
        else home = row;
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(40));
        params.topMargin = dp(5);
        parent.addView(row, params);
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

    private Switch toggle(LinearLayout parent, String label, IntConsumer selected) {
        Switch control = new Switch(this);
        control.setText(label);
        control.setTextColor(textColor);
        control.setTextSize(15);
        control.setMinHeight(dp(48));
        control.setOnCheckedChangeListener((view, checked) -> selected.accept(checked ? 1 : 0));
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
