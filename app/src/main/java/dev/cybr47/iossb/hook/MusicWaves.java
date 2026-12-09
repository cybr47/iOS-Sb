package dev.cybr47.iossb.hook;

import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;

import dev.cybr47.iossb.core.BarSettings;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * "Music card waves": keeps One UI's animated music waves from slowing down the shade.
 *
 * <p>Verified in One UI 9 SystemUI: the music card's background waves ({@code
 * colorfulwave.WaveView}) and its wavy seek bar ({@code colorfulwave.WaveSeekbar}) each run a
 * Choreographer callback that, while {@code isWavePlaying}, calls {@code invalidate()} and posts
 * itself again for the next frame. Every invalidate re-records the card and its ancestors on the
 * main thread, on top of the shade's own per-frame work while it is being pulled down.
 *
 * <p>In {@link BarSettings.MusicWaves#SMOOTH} the callback keeps its native lifetime (it is
 * posted again) but skips the invalidate while the shade or the notification / Quick Settings
 * switch is moving, so the card's last frame is reused; the waves carry on as soon as the motion
 * stops. Motion is read from {@code SecQSImplAnimatorManager}'s expansion and panel transition
 * events, which arrive once per frame of motion. {@link BarSettings.MusicWaves#OFF} stops the
 * callback (the waves hold still) and restarts it when the setting changes back.
 *
 * <p>Compatible with ShadeSwitch: it hooks neither wave callback, and its later builds defer the
 * seek bar wave the same way. These hooks always call through to the transition events, and two
 * deferrals of one frame still post the callback exactly once.
 */
final class MusicWaves {
    private static final String WAVES = SamsungSymbols.SYS + "media.colorfulwave.";
    private static final String SHADE = SamsungSymbols.SYS + "shade.";
    private static final String MANAGER = SamsungSymbols.SYS + "qs.animator.SecQSImplAnimatorManager";
    /** Samsung's PanelTransitionStateChangeEvent state while the panels are switching. */
    private static final int SWITCHING = 2;
    /** Waves stay held this long after the last change of position (several frames). */
    private static final long HOLD_MS = 80;

    private final SystemUiRuntime runtime;
    /** Wave callbacks stopped by "Off", to restart when the waves are turned back on. */
    private final WeakHashMap<Choreographer.FrameCallback, Boolean> stopped = new WeakHashMap<>();
    private Class<?> shadeWindow;
    private float shadePosition, switchPosition;
    private long shadeUntil, switchUntil;

    MusicWaves(SystemUiRuntime runtime) {
        this.runtime = runtime;
    }

    void install() throws ReflectiveOperationException {
        shadeWindow = runtime.symbols.type(SHADE + "NotificationShadeWindowView");
        Class<?> expansion = runtime.symbols.type(SHADE + "ShadeExpansionChangeEvent");
        Class<?> transition = runtime.symbols.type(SHADE + "PanelTransitionStateChangeEvent");
        Field expansionFraction = SamsungSymbols.field(expansion, "fraction");
        Field transitionFraction = SamsungSymbols.field(transition, "fraction");
        Field transitionEnabled = SamsungSymbols.field(transition, "enabled");
        Field transitionState = SamsungSymbols.field(transition, "state");

        // Resolve both wave callbacks before hooking anything, so a mismatch leaves One UI as is.
        Method seekBarFrame = frame("WaveSeekbar");
        Method coverFrame = frame("WaveView");

        runtime.intercept(runtime.symbols.method(MANAGER, "onPanelExpansionChanged", expansion), chain -> {
            float position = expansionFraction.getFloat(chain.getArg(0));
            long now = SystemClock.uptimeMillis();
            if (position > 0f && position < 1f) {
                if (position != shadePosition) shadeUntil = now + HOLD_MS;
            } else {
                shadeUntil = 0;
            }
            shadePosition = position;
            return chain.proceed();
        });
        runtime.intercept(runtime.symbols.method(MANAGER, "onPanelTransitionStateChanged", transition), chain -> {
            Object event = chain.getArg(0);
            float position = transitionFraction.getFloat(event);
            boolean switching = transitionEnabled.getBoolean(event) && transitionState.getInt(event) == SWITCHING;
            if (switching && position > 0f && position < 1f) {
                if (position != switchPosition) switchUntil = SystemClock.uptimeMillis() + HOLD_MS;
                switchPosition = position;
            } else {
                switchUntil = 0;
                switchPosition = 0f;
            }
            return chain.proceed();
        });

        hookFrame(seekBarFrame);
        hookFrame(coverFrame);
    }

    /** The {@code doFrame} of a wave view's callback, checked to have the shape described above. */
    private Method frame(String view) throws ReflectiveOperationException {
        Class<?> type = runtime.symbols.type(WAVES + view);
        Class<?> callback = SamsungSymbols.field(type, "frameCallback").getType();
        if (!Choreographer.FrameCallback.class.isAssignableFrom(callback)
                || SamsungSymbols.field(callback, "this$0").getType() != type
                || SamsungSymbols.field(type, "isWavePlaying").getType() != boolean.class) {
            throw new IllegalStateException("Unexpected " + view + " frame callback");
        }
        Method result = callback.getDeclaredMethod("doFrame", long.class);
        result.setAccessible(true);
        return result;
    }

    private void hookFrame(Method doFrame) throws ReflectiveOperationException {
        Class<?> callbackType = doFrame.getDeclaringClass();
        Field owner = SamsungSymbols.field(callbackType, "this$0");
        Field playing = SamsungSymbols.field(owner.getType(), "isWavePlaying");
        runtime.intercept(doFrame, chain -> {
            BarSettings.MusicWaves mode = mode();
            if (mode == BarSettings.MusicWaves.ALWAYS) return chain.proceed();
            Choreographer.FrameCallback callback = (Choreographer.FrameCallback) chain.getThisObject();
            View view = (View) owner.get(callback);
            if (!playing.getBoolean(view) || view.isPressed()) return chain.proceed();
            if (mode == BarSettings.MusicWaves.OFF) {
                // Not posted again: the waves hold their current frame. isWavePlaying stays set,
                // so One UI does not restart the callback on its own.
                stopped.put(callback, Boolean.TRUE);
                return null;
            }
            if (moving(SystemClock.uptimeMillis()) && shadeWindow.isInstance(view.getRootView())) {
                // Keep the callback alive but leave out this frame's invalidate, so the card's
                // display list is reused while the panel moves.
                Choreographer.getInstance().postFrameCallback(callback);
                return null;
            }
            return chain.proceed();
        });
    }

    /** Restarts waves stopped by "Off" once the setting allows them to move again. */
    void settingsChanged(BarSettings settings) {
        if (stopped.isEmpty() || settings.musicWaves() == BarSettings.MusicWaves.OFF) return;
        Choreographer choreographer = Choreographer.getInstance();
        for (Choreographer.FrameCallback callback : new ArrayList<>(stopped.keySet())) {
            if (callback != null) choreographer.postFrameCallback(callback);
        }
        stopped.clear();
    }

    private boolean moving(long now) {
        return now < shadeUntil || now < switchUntil;
    }

    /** One UI's behaviour until Remote Preferences are connected. */
    private BarSettings.MusicWaves mode() {
        return runtime.configured() ? runtime.settings().musicWaves() : BarSettings.MusicWaves.ALWAYS;
    }
}
