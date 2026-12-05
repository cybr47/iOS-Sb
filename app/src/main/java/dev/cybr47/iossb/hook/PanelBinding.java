package dev.cybr47.iossb.hook;

import android.graphics.Color;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.lang.reflect.Field;

/**
 * Shared Quick Settings / notification shade header ({@code combined_qs_header}).
 *
 * <p>Left and middle are left empty (Samsung's carrier group is made transparent). The right
 * side keeps One UI's arrangement inside {@code hover_system_icons_container}; only the Wi-Fi,
 * mobile and battery icons are swapped for the iOS cluster, which always shows the mobile
 * signal and Wi-Fi side by side regardless of the home bar's smart connectivity.
 */
final class PanelBinding extends Binding {
    private final Field color;
    private final Object manager;

    PanelBinding(SystemUiRuntime runtime, ViewGroup header, Object controller) throws ReflectiveOperationException {
        super(runtime, header,
                (LinearLayout) SamsungSymbols.require(header, "hover_system_icons_container", LinearLayout.class),
                (ViewGroup) SamsungSymbols.require(header, "statusIcons",
                        runtime.symbols.type(SamsungSymbols.STATUS_ICONS)), true);
        fade(SamsungSymbols.find(header, "carrier_group"));
        manager = runtime.symbols.field(SamsungSymbols.HEADER, "iconManager").get(controller);
        color = runtime.symbols.field(SamsungSymbols.TINTED, "mColor");
        cluster.setTint(manager == null ? Color.WHITE : color.getInt(manager));
    }

    boolean hasManager(Object receiver) {
        return receiver != null && receiver == manager;
    }

    void refreshTint() throws ReflectiveOperationException {
        if (manager != null) cluster.setTint(color.getInt(manager));
    }

    @Override
    void onUpdate() throws ReflectiveOperationException {
        refreshTint();
    }
}
