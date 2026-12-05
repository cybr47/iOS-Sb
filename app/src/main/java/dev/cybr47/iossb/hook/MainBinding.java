package dev.cybr47.iossb.hook;

import android.graphics.Color;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

final class MainBinding extends RowBinding {
    private final RelativeLayout contents;
    private final ViewGroup originalParent;
    private final View area, start, end;
    private final TextView clock;
    private final View[] chips;
    private final ViewGroup.LayoutParams originalParams;
    private final int originalIndex;
    private final Object dispatcher, darkReceiver;
    private final Method addDark, removeDark, inAreas;
    private final Rect inkBounds = new Rect();
    private final ArrayList<Rect> tintAreas = new ArrayList<>();
    private int tint = Color.WHITE, defaultTint = Color.WHITE;
    private boolean moved, darkRegistered;
    private float originalTransitionAlpha;
    final NotificationStrip notifications;

    MainBinding(SystemUiRuntime runtime, ViewGroup root, Object dispatcher)
            throws ReflectiveOperationException {
        super(runtime, root, false);
        contents = (RelativeLayout) SamsungSymbols.require(root, "status_bar_contents", RelativeLayout.class);
        area = SamsungSymbols.require(root, "notification_icon_area", ViewGroup.class);
        ViewGroup nativeIcons = (ViewGroup) SamsungSymbols.require(area, "notificationIcons",
                runtime.symbols.type(SamsungSymbols.NOTIFICATIONS));
        notifications = new NotificationStrip(runtime.symbols, nativeIcons, row);
        if (!(area.getParent() instanceof ViewGroup parent)) throw new IllegalStateException("Missing notification parent");
        originalParent = parent;
        originalIndex = parent.indexOfChild(area);
        originalParams = area.getLayoutParams();
        start = SamsungSymbols.require(root, "status_bar_start_side_except_heads_up", View.class);
        end = SamsungSymbols.require(root, "status_bar_end_side_content", View.class);
        clock = (TextView) SamsungSymbols.require(root, "clock", runtime.symbols.type(SamsungSymbols.CLOCK));
        hideWhenActive(clock);
        // One UI 9 renders its battery as a Compose view that StatusBarRoot adds to system_icons at
        // runtime, next to the GONE legacy BatteryMeterView. Hiding the container covers both,
        // along with statusIcons, whose drawables the row copies.
        hideWhenActive(SamsungSymbols.require(root, "system_icons", ViewGroup.class));
        hideWhenActive(SamsungSymbols.find(root, "carrier_logo_container"));
        hideWhenActive(SamsungSymbols.find(root, "operator_name_frame"));
        chips = new View[] {
                SamsungSymbols.find(root, "ongoing_activity_chip_primary"),
                SamsungSymbols.find(root, "ongoing_activity_chip_secondary"),
                SamsungSymbols.find(root, "samsung_status_bar_chips_container"),
                SamsungSymbols.find(root, "samsung_ongoing_activity_chip_container"),
                SamsungSymbols.find(root, "knox_status_bar_custom_text_container")
        };
        this.dispatcher = dispatcher;
        Class<?> receiverType = runtime.symbols.type(SamsungSymbols.DARK + "$DarkReceiver");
        addDark = runtime.symbols.method(SamsungSymbols.DARK, "addDarkReceiver", receiverType);
        removeDark = runtime.symbols.method(SamsungSymbols.DARK, "removeDarkReceiver", receiverType);
        inAreas = runtime.symbols.method(SamsungSymbols.DARK, "isInAreas", Collection.class, Rect.class);
        defaultTint = runtime.symbols.field(SamsungSymbols.DARK, "DEFAULT_ICON_TINT").getInt(null);
        darkReceiver = Proxy.newProxyInstance(receiverType.getClassLoader(), new Class<?>[] {receiverType},
                (proxy, method, args) -> switch (method.getName()) {
                    // onDarkChanged(areas, intensity, tint)
                    case "onDarkChanged" -> {
                        receiveTint((List<?>) args[0], (Integer) args[2]);
                        yield null;
                    }
                    // onDarkChangedWithContrast(areas, tint, contrastTint): args[2] is the
                    // inverse colour, which painted the row black on dark backgrounds.
                    case "onDarkChangedWithContrast" -> {
                        receiveTint((List<?>) args[0], (Integer) args[1]);
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "ClassicStatusBarDarkReceiver";
                    default -> null;
                });
        row.setInk(this::ink);
        row.setTypeface(clock.getTypeface());
        runtime.setTypeface(clock.getTypeface());
    }

    @Override
    void attach() throws ReflectiveOperationException {
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        contents.addView(row, params);
        super.attach();
        addDark.invoke(dispatcher, darkReceiver);
        darkRegistered = true;
    }

    @Override
    void close() throws ReflectiveOperationException {
        try {
            if (darkRegistered) removeDark.invoke(dispatcher, darkReceiver);
        } finally {
            super.close();
        }
    }

    @Override
    void collectAvoidance(Rect bounds) {
        bounds.setEmpty();
        for (View chip : chips) unionVisible(bounds, chip);
    }

    @Override
    boolean onActive() {
        // Samsung's clock follows Settings > Display > Font style, so mirror its typeface.
        row.setTypeface(clock.getTypeface());
        runtime.setTypeface(clock.getTypeface());
        float startAlpha = start.isShown() ? start.getAlpha() : 0f;
        row.showGroups(startAlpha, end.isShown() ? end.getAlpha() : 0f,
                area.getVisibility() == View.VISIBLE ? area.getAlpha() : 0f);
        if (moved) {
            float transitionAlpha = originalTransitionAlpha * startAlpha;
            if (area.getTransitionAlpha() != transitionAlpha) area.setTransitionAlpha(transitionAlpha);
            return false;
        }
        // Moving the wrapper keeps the native icon container, binder and animation states intact.
        originalTransitionAlpha = area.getTransitionAlpha();
        originalParent.removeView(area);
        moved = true;
        row.addView(area, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        row.setNativeNotificationArea(area);
        notifications.setMoving(true);
        return true;
    }

    @Override
    boolean onRestored() {
        if (!moved) return false;
        moved = false;
        area.setTransitionAlpha(originalTransitionAlpha);
        notifications.setMoving(false);
        row.setNativeNotificationArea(null);
        if (area.getParent() == row) row.removeView(area);
        if (area.getParent() == null) {
            originalParent.addView(area, Math.min(originalIndex, originalParent.getChildCount()), originalParams);
        }
        return true;
    }

    private void receiveTint(List<?> areas, int next) {
        boolean areasChanged = !tintAreas.equals(areas);
        if (tint == next && !areasChanged) return;
        tint = next;
        if (areasChanged) {
            tintAreas.clear();
            for (Object area : areas) if (area instanceof Rect rect) tintAreas.add(new Rect(rect));
        }
        row.invalidate();
    }

    private int ink(int left, int right) {
        if (tintAreas.isEmpty()) return tint;
        row.getLocationOnScreen(other);
        inkBounds.set(other[0] + left, other[1], other[0] + right, other[1] + row.getHeight());
        try {
            return Boolean.TRUE.equals(inAreas.invoke(null, tintAreas, inkBounds)) ? tint : defaultTint;
        } catch (ReflectiveOperationException error) {
            runtime.problem("Unable to apply the regional status bar tint", error);
            return tint;
        }
    }
}
