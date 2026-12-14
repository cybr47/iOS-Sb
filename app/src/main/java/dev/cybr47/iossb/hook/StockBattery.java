package dev.cybr47.iossb.hook;

import android.graphics.Canvas;

import dev.cybr47.iossb.core.BatteryPill;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Gives One UI's own battery a seamless pill shape while the iOS status bar is off.
 *
 * <p>Verified in One UI 9 SystemUI: the home bar, the lock screen and the Quick Settings header
 * all show {@code SamsungBatteryComposeView}. One lambda draws it: first the pill, when its
 * boolean {@code f$0} is set, then the charging or warning icon, then the number. Everything it
 * needs is in {@code BatteryLayoutState}. While this is active the pill is drawn here, from the
 * same size, level and colours, and Samsung's code runs with {@code f$0} cleared, so the icon and
 * the number stay exactly as Samsung draws them. A battery shown without a pill is not touched.
 *
 * <p>This runs only when the battery itself is drawn, and only reads values. If anything in it
 * does not match, Samsung's battery stays.
 */
final class StockBattery {
    private static final String STATE = SamsungSymbols.SYS + "battery.BatteryLayoutState";
    private static final String DRAWING = SamsungSymbols.SYS
            + "battery.view.SamsungBatteryComposeViewKt$$ExternalSyntheticLambda";
    private static final String COMPOSE = "androidx.compose.";
    /** One UI shows the pill as full from here, and without a charged part up to {@link #EMPTY}. */
    private static final int FULL = 96, EMPTY = 4;
    /** The charged part's share while One UI shows a fixed low level. */
    private static final float FIXED = .15f;

    private final SystemUiRuntime runtime;
    private Field pill, layout, frame, background, gauge, level, fixed, full, rtl, nativeCanvas;
    private Method size, context, canvas;
    private Method newState, getValue, setValue;
    /** Compose state holding whether the pill is wanted, so a change redraws visible batteries. */
    private Object shown;
    private boolean failed, redrawFailed;

    StockBattery(SystemUiRuntime runtime) {
        this.runtime = runtime;
    }

    void install() throws ReflectiveOperationException {
        SamsungSymbols symbols = runtime.symbols;
        Class<?> state = symbols.type(STATE);
        frame = symbols.field(STATE, "frameColor");
        background = symbols.field(STATE, "backgroundColor");
        gauge = symbols.field(STATE, "gaugeColor");
        level = symbols.field(STATE, "displayLevel");
        fixed = symbols.field(STATE, "isFixedPercent");
        full = symbols.field(STATE, "isFull");
        rtl = symbols.field(STATE, "isRtl");

        String graphics = COMPOSE + "ui.graphics.";
        Class<?> scope = symbols.type(graphics + "drawscope.DrawScope");
        // Compose adds a hash to the name of methods that return its packed size.
        for (Method method : scope.getMethods()) {
            if (method.getName().startsWith("getSize-") && method.getReturnType() == long.class
                    && method.getParameterCount() == 0) size = method;
        }
        if (size == null) throw new NoSuchMethodException("DrawScope.getSize");
        context = scope.getMethod("getDrawContext");
        context.setAccessible(true);
        canvas = context.getReturnType().getMethod("getCanvas");
        canvas.setAccessible(true);
        nativeCanvas = symbols.field(graphics + "AndroidCanvas", "internalCanvas");

        Method draw = drawing(symbols, state);
        runtime.intercept(draw, chain -> {
            Object drawing = chain.getThisObject();
            if (failed || !wanted() || !pill.getBoolean(drawing)) return chain.proceed();
            try {
                drawPill(chain.getArg(0), layout.get(drawing));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                failed = true;
                runtime.problem("Samsung's battery shape stays", error);
                return chain.proceed();
            }
            pill.setBoolean(drawing, false);
            try {
                return chain.proceed();
            } finally {
                pill.setBoolean(drawing, true);
            }
        });

        try {
            newState = symbols.method(COMPOSE + "runtime.SnapshotStateKt", "mutableStateOf$default", Object.class);
            getValue = symbols.method(COMPOSE + "runtime.State", "getValue");
            setValue = symbols.method(COMPOSE + "runtime.MutableState", "setValue", Object.class);
        } catch (ReflectiveOperationException | LinkageError error) {
            redrawFailed(error);
        }
    }

    /** The lambda that holds the layout state and draws; its number depends on Samsung's build. */
    private Method drawing(SamsungSymbols symbols, Class<?> state) throws ReflectiveOperationException {
        for (int i = 0; i < 8; i++) {
            Class<?> type;
            try {
                type = symbols.type(DRAWING + i);
            } catch (ClassNotFoundException missing) {
                break;
            }
            Field flag = null, values = null;
            int flags = 0;
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == state) values = field;
                if (field.getType() == boolean.class) {
                    flag = field;
                    flags++;
                }
            }
            if (values == null || flags != 1) continue;
            Method invoke;
            try {
                invoke = type.getDeclaredMethod("invoke", Object.class);
            } catch (NoSuchMethodException other) {
                continue;
            }
            flag.setAccessible(true);
            values.setAccessible(true);
            pill = flag;
            layout = values;
            return invoke;
        }
        throw new NoSuchMethodException("Samsung battery drawing");
    }

    private void drawPill(Object scope, Object state) throws ReflectiveOperationException {
        long packed = (long) size.invoke(scope);
        int width = Math.round(Float.intBitsToFloat((int) (packed >> 32)));
        int height = Math.round(Float.intBitsToFloat((int) packed));
        int below = frame.getInt(state), percent = level.getInt(state);
        // The order and limits of Samsung's three layers: frame, uncharged part, charged part.
        int filled = percent <= EMPTY ? 0 : fixed.getBoolean(state) ? Math.round(width * FIXED)
                : percent >= FULL ? width : Math.round(width * percent / 100f);
        int rest = percent <= EMPTY || full.getBoolean(state) ? below : BatteryPill.in(background.getInt(state), below);
        Canvas target = (Canvas) nativeCanvas.get(canvas.invoke(context.invoke(scope)));
        BatteryPill.draw(target, width, height, filled, rtl.getBoolean(state),
                BatteryPill.over(gauge.getInt(state), below), rest);
    }

    /** Main thread, after the settings changed. */
    void settingsChanged() {
        if (shown == null || redrawFailed) return;
        try {
            setValue.invoke(shown, active());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            redrawFailed(error);
        }
    }

    private boolean active() {
        return runtime.configured() && !runtime.settings().enabled();
    }

    /**
     * Compose keeps a drawing until a state it read changes. Reading one here lets the switch in
     * the app update a battery that is on screen, instead of at the next change of level or colour.
     */
    private boolean wanted() {
        if (!redrawFailed) {
            try {
                if (shown == null) shown = newState.invoke(null, active());
                getValue.invoke(shown);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                redrawFailed(error);
            }
        }
        return active();
    }

    private void redrawFailed(Throwable error) {
        redrawFailed = true;
        runtime.problem("Battery shape changes only with the battery level", error);
    }
}
