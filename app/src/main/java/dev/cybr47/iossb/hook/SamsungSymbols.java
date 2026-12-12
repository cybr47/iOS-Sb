package dev.cybr47.iossb.hook;

import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

final class SamsungSymbols {
    static final String SYS = "com.android.systemui.";
    static final String PHONE = SYS + "statusbar.phone.";
    static final String DARK = SYS + "plugins.DarkIconDispatcher";
    static final String HEADER = SYS + "shade.ShadeHeaderController";
    static final String STATE = SYS + "statusbar.StatusBarStateControllerImpl";
    static final String BATTERY = SYS + "statusbar.policy.BatteryControllerImpl";
    static final String CLOCK = SYS + "statusbar.policy.QSClockIndicatorView";
    static final String WIFI = SYS + "statusbar.pipeline.wifi.data.repository.prod.WifiRepositoryImpl";
    static final String WIFI_ACTIVE = SYS + "statusbar.pipeline.wifi.shared.model.WifiNetworkModel$Active";
    static final String ICON_VIEW = SYS + "statusbar.StatusBarIconView";
    static final String ICON_SHADOW = PHONE + "DoubleShadowStatusBarIconDrawable";
    static final String STATUS_ICON = SYS + "statusbar.StatusIconDisplayable";
    static final String STATUS_ICONS = PHONE + "StatusIconContainer";
    static final String NOTIFICATIONS = PHONE + "NotificationIconContainer";
    static final String TINTED = PHONE + "ui.TintedIconManager";
    static final String CONSTRAINTS = "androidx.constraintlayout.widget.ConstraintLayout$LayoutParams";

    private final ClassLoader loader;

    SamsungSymbols(ClassLoader loader) {
        this.loader = loader;
    }

    Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    Field field(String owner, String name) throws ReflectiveOperationException {
        return field(type(owner), name);
    }

    static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field result = owner.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    Method method(String owner, String name, Class<?>... parameters) throws ReflectiveOperationException {
        Method result = type(owner).getDeclaredMethod(name, parameters);
        result.setAccessible(true);
        return result;
    }

    static View find(View root, String name) {
        int id = root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
        return id == 0 ? null : root.findViewById(id);
    }

    static View require(View root, String name, Class<?> type) {
        View result = find(root, name);
        if (!type.isInstance(result)) throw new IllegalStateException("Expected " + name
                + " to be " + type.getSimpleName());
        return result;
    }
}
