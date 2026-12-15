package dev.cybr47.iossb.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;

import dev.cybr47.iossb.core.BarSettings.StatusIcon;
import dev.cybr47.iossb.core.BarState;
import dev.cybr47.iossb.core.IosCluster;
import dev.cybr47.iossb.core.IosGlyphs;
import dev.cybr47.iossb.core.IosSpec;
import dev.cybr47.iossb.core.StatusSymbol;
import dev.cybr47.iossb.core.SymbolDrawable;

/**
 * One status icon as System UI shows it, {@link #ZOOM} times larger. The module's icons come from
 * the same drawing code the bars use. Icons that keep Samsung's artwork are read from System UI
 * on the phone, so no Samsung artwork is part of this app; where that is not possible the icon's
 * initials stand in.
 */
final class IconArt extends View {
    private static final float ZOOM = 1.6f;
    private static final String SYSTEM_UI = "com.android.systemui";
    /** Samsung's drawables can be larger than the bar shows them; they never exceed this, in dp. */
    private static final float MAX_HEIGHT = 17f;

    private final StatusIcon icon;
    private final int color;
    private final float density;
    private final IosGlyphs glyphs = new IosGlyphs();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Drawable drawable;
    private final String label;

    IconArt(Context context, StatusIcon icon, int color) {
        super(context);
        this.icon = icon;
        this.color = color;
        density = getResources().getDisplayMetrics().density * ZOOM;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Drawn by the CPU, for the same smooth edges as in the bar.
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        drawable = icon.isNative() ? nativeIcon(context) : null;
        if (drawable != null) drawable.setTint(color);
        label = switch (icon) {
            case PERCENT -> "87%";
            case CLOCK -> "12:45";
            default -> drawable == null ? initials(icon.label) : "";
        };
        text.setColor(color);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, icon == StatusIcon.CLOCK ? 13.5f : 12.5f,
                getResources().getDisplayMetrics()) * ZOOM);
        text.setTypeface(Typeface.create(IosCluster.SYSTEM_FONT, icon == StatusIcon.PERCENT ? 500 : 600, false));
    }

    private Drawable nativeIcon(Context context) {
        return switch (icon) {
            case BLUETOOTH -> symbol(StatusSymbol.BLUETOOTH_CONNECTED, 14, 14);
            case VPN -> symbol(StatusSymbol.VPN, 17, 17);
            case ALARM -> symbol(StatusSymbol.ALARM, 13, 14);
            case HEADSET -> symbol(StatusSymbol.HEADPHONES, 17, 17);
            case ROTATION -> symbol(StatusSymbol.PORTRAIT_LOCK, 17, 17);
            case HOTSPOT -> samsung(context, "sec_stat_sys_hotspot");
            case SILENT -> samsung(context, "sec_stat_sys_ringer_silent");
            case VIBRATE -> samsung(context, "sec_stat_sys_ringer_vibrate");
            case DO_NOT_DISTURB -> samsung(context, "stat_sys_do_not_disturb_mode");
            case LOCATION -> samsung(context, "stat_sys_location");
            case WORK_PROFILE -> samsung(context, "sec_stat_sys_managed_profile_status");
            case NFC -> samsung(context, "ic_qs_nfc");
            case DATA_SAVER -> samsung(context, "sec_stat_sys_data_saver");
            default -> null;
        };
    }

    /** {@code width} and {@code height}: One UI's size for the icon in dp, which bounds the symbol. */
    private Drawable symbol(StatusSymbol symbol, int width, int height) {
        return new SymbolDrawable(symbol, Math.round(width * density), Math.round(height * density), density);
    }

    private static Drawable samsung(Context context, String name) {
        try {
            var resources = context.getPackageManager().getResourcesForApplication(SYSTEM_UI);
            int id = resources.getIdentifier(name, "drawable", SYSTEM_UI);
            Drawable found = id == 0 ? null : resources.getDrawable(id, null);
            return found == null || found.getIntrinsicWidth() <= 0 || found.getIntrinsicHeight() <= 0
                    ? null : found.mutate();
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            return null;
        }
    }

    private static String initials(String label) {
        StringBuilder result = new StringBuilder();
        for (String word : label.split(" ")) result.append(word.charAt(0));
        return result.length() > 1 ? result.toString() : label.substring(0, Math.min(3, label.length()));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = IosSpec.DP_PER_POINT * density, x = getWidth() / 2f, y = getHeight() / 2f;
        switch (icon) {
            case SIGNAL -> glyphs.signal(canvas, x - IosGlyphs.signalWidth(scale) / 2f, y, scale, color, 4, 0f);
            case WIFI -> glyphs.wifi(canvas, x - IosGlyphs.wifiWidth(scale) / 2f, y, scale, color, 3, false);
            case AIRPLANE -> glyphs.airplane(canvas, x - IosGlyphs.airplaneWidth(scale) / 2f, y, scale, color);
            case BATTERY -> glyphs.battery(canvas, x - IosGlyphs.batteryWidth(scale) / 2f, y, scale, color, BATTERY);
            case NETWORK -> glyphs.network(canvas, "5G", x - IosGlyphs.networkWidth("5G", scale) / 2f, y, scale, color);
            default -> {
                if (drawable == null) {
                    canvas.drawText(label, x - text.measureText(label) / 2f, y - (text.ascent() + text.descent()) / 2f,
                            text);
                    return;
                }
                // Samsung's drawables measure themselves in unzoomed px; the module's are zoomed already.
                float width = drawable.getIntrinsicWidth(), height = drawable.getIntrinsicHeight();
                float size = drawable instanceof SymbolDrawable ? 1f : Math.min(ZOOM, MAX_HEIGHT * density / height);
                int left = Math.round(x - width * size / 2f), top = Math.round(y - height * size / 2f);
                drawable.setBounds(left, top, left + Math.round(width * size), top + Math.round(height * size));
                drawable.draw(canvas);
            }
        }
    }

    private static final BarState.Battery BATTERY = new BarState.Battery(70, false, false);
}
