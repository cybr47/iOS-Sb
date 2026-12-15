package dev.cybr47.iossb.hook;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.cybr47.iossb.core.BarSettings;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Home screen and in-app status bar.
 *
 * <p>Left: Samsung's own clock, then its notification icons with an iOS-like gap between them.
 * Right: One UI's system icons where it places them, then the iOS cluster (mobile signal with
 * smart connectivity, Wi-Fi, percentage and battery).
 */
final class HomeBinding extends Binding {
    private final View clockContainer;
    private final TextView clock;
    private final Object dispatcher, receiver;
    private final Method addDark, removeDark, inAreas;
    private final int defaultTint;
    private final ArrayList<Rect> areas = new ArrayList<>();
    private int darkTint = Color.WHITE;
    private int originalGap = Integer.MIN_VALUE;
    private Typeface clockFace;
    /**
     * Clock text size (px) as One UI set it, the size the module last applied, and the clock's
     * own vertical translation; -1 / NaN while the clock is untouched.
     */
    private float clockStockSize = -1, clockAppliedSize = -1, clockStockShift = Float.NaN;
    private boolean registered;
    /** The tint depends on where the cluster sits, so it is re-checked when it moves. */
    private final View.OnLayoutChangeListener moved = (view, left, top, right, bottom,
            oldLeft, oldTop, oldRight, oldBottom) -> {
        if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) applyTint();
    };

    HomeBinding(SystemUiRuntime runtime, ViewGroup root, Object dispatcher) throws ReflectiveOperationException {
        super(runtime, root,
                (LinearLayout) SamsungSymbols.require(root, "system_icons", LinearLayout.class),
                (ViewGroup) SamsungSymbols.require(root, "statusIcons",
                        runtime.symbols.type(SamsungSymbols.STATUS_ICONS)), false);
        clockContainer = SamsungSymbols.require(root, "left_clock_container", LinearLayout.class);
        clock = (TextView) SamsungSymbols.require(root, "clock", TextView.class);
        this.dispatcher = dispatcher;
        Class<?> receiverType = runtime.symbols.type(SamsungSymbols.DARK + "$DarkReceiver");
        addDark = runtime.symbols.method(SamsungSymbols.DARK, "addDarkReceiver", receiverType);
        removeDark = runtime.symbols.method(SamsungSymbols.DARK, "removeDarkReceiver", receiverType);
        inAreas = runtime.symbols.method(SamsungSymbols.DARK, "isInAreas", Collection.class, View.class);
        defaultTint = runtime.symbols.field(SamsungSymbols.DARK, "DEFAULT_ICON_TINT").getInt(null);
        receiver = Proxy.newProxyInstance(receiverType.getClassLoader(), new Class<?>[] {receiverType},
                (proxy, method, args) -> switch (method.getName()) {
                    // onDarkChanged(ArrayList areas, float intensity, int tint)
                    case "onDarkChanged" -> {
                        dark((List<?>) args[0], (Integer) args[2]);
                        yield null;
                    }
                    // onDarkChangedWithContrast(ArrayList areas, int tint, int contrastTint)
                    case "onDarkChangedWithContrast" -> {
                        dark((List<?>) args[0], (Integer) args[1]);
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "IosStatusBarDarkReceiver";
                    default -> null;
                });
        runtime.setTypeface(clock.getTypeface());
    }

    @Override
    void attach() throws ReflectiveOperationException {
        super.attach();
        addDark.invoke(dispatcher, receiver);
        registered = true;
        cluster.addOnLayoutChangeListener(moved);
        samsung.addOnLayoutChangeListener(moved);
    }

    @Override
    void close() throws ReflectiveOperationException {
        cluster.removeOnLayoutChangeListener(moved);
        samsung.removeOnLayoutChangeListener(moved);
        try {
            if (registered) removeDark.invoke(dispatcher, receiver);
            registered = false;
        } finally {
            super.close();
        }
    }

    private void dark(List<?> next, int tint) {
        areas.clear();
        if (next != null) for (Object area : next) if (area instanceof Rect rect) areas.add(new Rect(rect));
        darkTint = tint;
        applyTint();
    }

    private void applyTint() {
        try {
            boolean inside = areas.isEmpty() || Boolean.TRUE.equals(inAreas.invoke(null, areas, tinted()));
            setTint(inside ? darkTint : defaultTint);
        } catch (ReflectiveOperationException | RuntimeException error) {
            runtime.problem("Unable to apply the status bar tint", error);
            setTint(darkTint);
        }
    }

    @Override
    void refreshTint() {
        applyTint();
    }

    @Override
    void onActivate() {
        applyGap();
        applyClock();
    }

    @Override
    ViewGroup clipStart() {
        return clock.getParent() instanceof ViewGroup parent ? parent : null;
    }

    /**
     * "Resize status icons" for the clock: size scales the text size, so the clock's width and
     * the notification icons after it follow; height is a vertical translation, positive up.
     * Only this bar's clock is changed, never the Quick Settings or shade clock. One UI can set
     * a new text size (font or display size changes); a size other than the one applied here is
     * taken as its new stock size. Runs before each frame, so it only compares two floats unless
     * something changed.
     */
    private void applyClock() {
        BarSettings settings = runtime.settings();
        float size = clock.getTextSize();
        if (size != clockAppliedSize) clockStockSize = size;
        float target = clockStockSize * settings.factor(BarSettings.StatusIcon.CLOCK, false);
        if (target != size) clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, target);
        clockAppliedSize = clock.getTextSize();
        if (Float.isNaN(clockStockShift)) clockStockShift = clock.getTranslationY();
        float shift = clockStockShift - settings.offset(BarSettings.StatusIcon.CLOCK, false)
                * root.getResources().getDisplayMetrics().density;
        if (clock.getTranslationY() != shift) clock.setTranslationY(shift);
    }

    private void restoreClock() {
        if (clockStockSize > 0 && clock.getTextSize() == clockAppliedSize) {
            clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, clockStockSize);
        }
        if (!Float.isNaN(clockStockShift)) clock.setTranslationY(clockStockShift);
        clockStockSize = clockAppliedSize = -1;
        clockStockShift = Float.NaN;
    }

    @Override
    void onDeactivate() {
        restoreClock();
        if (originalGap == Integer.MIN_VALUE) return;
        if (clockContainer.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params) {
            params.setMarginEnd(originalGap);
            clockContainer.setLayoutParams(params);
        }
        originalGap = Integer.MIN_VALUE;
    }

    @Override
    void onUpdate() {
        applyGap();
        applyClock();
        applyTint();
    }

    /**
     * Runs before every frame of the status bar, so it only compares cached values: the clock's
     * typeface (Samsung swaps it on font changes), the clock gap, size and height, which Samsung
     * can reset.
     */
    @Override
    boolean onFrame() {
        Typeface face = clock.getTypeface();
        if (face != clockFace) {
            clockFace = face;
            runtime.setTypeface(face);
            cluster.setTypeface(face);
        }
        // Never skip frames for the gap: if Samsung keeps resetting it, the bar must still draw.
        applyGap();
        applyClock();
        return false;
    }

    /** Sets the clock container's end margin, which is what separates it from the notifications. */
    private void applyGap() {
        if (!(clockContainer.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params)) return;
        int gap = Math.round(runtime.settings().clockGap() * root.getResources().getDisplayMetrics().density);
        if (params.getMarginEnd() == gap) return;
        if (originalGap == Integer.MIN_VALUE) originalGap = params.getMarginEnd();
        params.setMarginEnd(gap);
        clockContainer.setLayoutParams(params);
    }
}
