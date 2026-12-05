package dev.cybr47.iossb.hook;

import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

final class PanelBinding extends RowBinding {
    private final View anchor, privacy, privacyChip;
    private final ViewGroup.LayoutParams params;
    private final Field color;
    private final Object manager;
    private int tint;

    PanelBinding(SystemUiRuntime runtime, ViewGroup root, Object controller)
            throws ReflectiveOperationException {
        super(runtime, root, true);
        if (!root.getClass().getName().equals(SamsungSymbols.SYS + "util.NoRemeasureMotionLayout")) {
            throw new IllegalStateException("Unrecognized shared shade header");
        }
        anchor = SamsungSymbols.require(root, "shade_header_system_icons", ViewGroup.class);
        privacy = SamsungSymbols.require(root, "privacy_container", ViewGroup.class);
        privacyChip = SamsungSymbols.find(privacy, "privacy_chip") != null
                ? SamsungSymbols.find(privacy, "privacy_chip") : ((ViewGroup) privacy).getChildAt(0);
        hideWhenActive(SamsungSymbols.require(root, "carrier_group", View.class));
        hideWhenActive(SamsungSymbols.find(root, "batteryRemainingIcon"));
        hideWhenActive(SamsungSymbols.find(root, "battery_chip_container"));

        Field extension = runtime.symbols.field(SamsungSymbols.HEADER, "samsungExt");
        Object lazy = extension.get(controller);
        Object samsung = runtime.symbols.method("dagger.Lazy", "get").invoke(lazy);
        Object composeBattery = runtime.symbols.field(SamsungSymbols.SYS
                + "shade.SamsungShadeHeaderControllerExt", "batteryComposeView").get(samsung);
        if (composeBattery instanceof View view) hideWhenActive(view);

        manager = runtime.symbols.field(SamsungSymbols.HEADER, "iconManager").get(controller);
        color = runtime.symbols.field(SamsungSymbols.TINTED, "mColor");
        tint = manager == null ? Color.WHITE : color.getInt(manager);
        row.setInk((left, right) -> tint);

        Class<?> constraints = runtime.symbols.type(SamsungSymbols.CONSTRAINTS);
        Constructor<?> constructor = constraints.getConstructor(int.class, int.class);
        int res = root.getResources().getIdentifier("shade_header_system_icons_height", "dimen",
                root.getContext().getPackageName());
        int height = res == 0 ? row.dp(26) : root.getResources().getDimensionPixelSize(res);
        params = (ViewGroup.LayoutParams) constructor.newInstance(ViewGroup.LayoutParams.MATCH_PARENT, height);
        SamsungSymbols.field(constraints, "leftToLeft").setInt(params, 0);
        SamsungSymbols.field(constraints, "rightToRight").setInt(params, 0);
        SamsungSymbols.field(constraints, "topToTop").setInt(params, 0);
    }

    @Override
    void attach() throws ReflectiveOperationException {
        root.addView(row, params);
        super.attach();
    }

    boolean hasManager(Object receiver) {
        return receiver == manager;
    }

    void refreshTint() throws ReflectiveOperationException {
        if (manager == null) return;
        int newTint = color.getInt(manager);
        if (newTint == tint) return;
        tint = newTint;
        row.invalidate();
    }

    @Override
    void position() {
        if (anchor.getHeight() <= 0) return;
        float target = anchor.getY() + (anchor.getHeight() - row.getHeight()) / 2f - row.getTop();
        if (target != row.getTranslationY()) row.setTranslationY(target);
    }

    @Override
    void collectAvoidance(Rect bounds) {
        bounds.setEmpty();
        if (privacyChip != null && privacyChip.isShown()) unionVisible(bounds, privacy);
    }

    @Override
    boolean panel() {
        return true;
    }
}
