package dev.cybr47.iossb.hook;

import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.ContinuousCorners;

import java.lang.reflect.Field;
import java.util.WeakHashMap;

/**
 * Notification card corners: "Change notification roundness" and iOS continuous corners.
 *
 * <p>Verified in One UI 9 SystemUI:
 * <ul>
 * <li>{@code ExpandableOutlineView.calculateMaxRadius()} reads {@code dimen/notification_corner_radius}
 * (36 dp); roundness 0–1 multiplies it.</li>
 * <li>{@code ExpandableOutlineView.getRoundedRectPath(int, int, int, int, float, float, Path)}
 * builds the path behind both the view outline (shadow, {@code Outline.setPath}) and the
 * content clip ({@code getClipPath}).</li>
 * <li>{@code NotificationBackgroundView.setRadius(float top, float bottom)} feeds the card
 * background, a {@code SeslRecoilDrawable} (LayerDrawable of GradientDrawables) drawn in
 * {@code onDraw}.</li>
 * </ul>
 * The slider scales every radius. For continuous corners the outline path is replaced, and the
 * background is clipped to the same path while drawing; its circular radius is set slightly
 * smaller so only the continuous edge is visible.
 */
final class NotificationCorners {
    private static final String ROW = SamsungSymbols.SYS + "statusbar.notification.row.";
    private static final String BACKGROUND = ROW + "NotificationBackgroundView";
    /** Background radius under the clip; any value up to 1 keeps the circle outside the squircle. */
    private static final float UNDER_CLIP = 0.85f;

    private final SystemUiRuntime runtime;
    private final WeakHashMap<View, float[]> radii = new WeakHashMap<>();
    private final WeakHashMap<Drawable, View> owners = new WeakHashMap<>();
    private final Path clip = new Path();
    private Field background, dontModify;
    private final java.util.Set<String> seen = new java.util.HashSet<>();

    NotificationCorners(SystemUiRuntime runtime) {
        this.runtime = runtime;
    }

    void install() throws ReflectiveOperationException {
        background = runtime.symbols.field(BACKGROUND, "mBackground");
        dontModify = runtime.symbols.field(BACKGROUND, "mDontModifyCorners");

        runtime.intercept(runtime.symbols.method(ROW + "ExpandableOutlineView", "getRoundedRectPath",
                int.class, int.class, int.class, int.class, float.class, float.class, Path.class), chain -> {
            BarSettings settings = active();
            seen("outline path", settings);
            if (settings == null) return chain.proceed();
            float factor = settings.notificationRoundness() / 100f;
            float top = (Float) chain.getArg(4) * factor, bottom = (Float) chain.getArg(5) * factor;
            if (!settings.continuousCorners()) {
                return chain.proceed(new Object[] {chain.getArg(0), chain.getArg(1), chain.getArg(2),
                        chain.getArg(3), top, bottom, chain.getArg(6)});
            }
            ContinuousCorners.set((Path) chain.getArg(6), (Integer) chain.getArg(0), (Integer) chain.getArg(1),
                    (Integer) chain.getArg(2), (Integer) chain.getArg(3), top, bottom,
                    ContinuousCorners.IOS_SMOOTHING);
            return null;
        });

        runtime.intercept(runtime.symbols.method(BACKGROUND, "setRadius", float.class, float.class), chain -> {
            BarSettings settings = active();
            View view = (View) chain.getThisObject();
            seen("background radius", settings);
            if (settings == null) {
                radii.remove(view);
                return chain.proceed();
            }
            float factor = settings.notificationRoundness() / 100f;
            float top = (Float) chain.getArg(0) * factor, bottom = (Float) chain.getArg(1) * factor;
            radii.put(view, new float[] {top, bottom});
            float drawn = settings.continuousCorners() ? UNDER_CLIP : 1f;
            Object result = chain.proceed(new Object[] {top * drawn, bottom * drawn});
            track(view);
            return result;
        });

        runtime.intercept(runtime.symbols.method(BACKGROUND, "updateBackgroundRadii"), chain -> {
            Object result = chain.proceed();
            track((View) chain.getThisObject());
            return result;
        });

        runtime.intercept(runtime.symbols.method("androidx.appcompat.graphics.drawable.SeslRecoilDrawable",
                "draw", Canvas.class), chain -> {
            Drawable drawable = (Drawable) chain.getThisObject();
            View owner = owners.get(drawable);
            if (owner == null) return chain.proceed();
            BarSettings settings = active();
            float[] corners = radii.get(owner);
            if (settings == null || !settings.continuousCorners() || corners == null
                    || dontModify.getBoolean(owner) || background.get(owner) != drawable) {
                return chain.proceed();
            }
            seen("background clip", settings);
            Canvas canvas = (Canvas) chain.getArg(0);
            Rect bounds = drawable.getBounds();
            ContinuousCorners.set(clip, bounds.left, bounds.top, bounds.right, bounds.bottom,
                    corners[0], corners[1], ContinuousCorners.IOS_SMOOTHING);
            int saved = canvas.save();
            try {
                canvas.clipPath(clip);
                return chain.proceed();
            } finally {
                canvas.restoreToCount(saved);
            }
        });
        deoptimizeCallers();
    }

    /**
     * ART had compiled these Samsung methods with the hooked ones inlined, so the hooks never ran
     * (first device test). Deoptimizing the callers routes calls through the hooks again.
     */
    void deoptimizeCallers() {
        String[][] callers = {
                {ROW + "ExpandableOutlineView", "getClipPath"},
                {ROW + "ExpandableOutlineView", "drawChild"},
                {ROW + "ExpandableOutlineView$1", "getOutline"},
                {ROW + "ExpandableNotificationRow", "getCustomClipPath"},
                {ROW + "ActivatableNotificationView", "applyRoundnessAndInvalidate"},
                {ROW + "ExpandableNotificationRow", "applyRoundnessAndInvalidate"},
                {SamsungSymbols.SYS + "statusbar.notification.NotificationTransitionAnimatorController", "applyParams"},
                {BACKGROUND, "onDraw"},
                {BACKGROUND, "setRadius"},
                {BACKGROUND, "setCustomBackground"},
        };
        int done = 0;
        StringBuilder missed = new StringBuilder();
        for (String[] caller : callers) {
            try {
                int count = runtime.deoptimize(caller[0], caller[1]);
                done += count;
                if (count == 0) missed.append(' ').append(caller[1]);
            } catch (ClassNotFoundException | RuntimeException | LinkageError error) {
                missed.append(' ').append(caller[1]).append('!');
            }
        }
        runtime.note("Notification corners: hooks installed, " + done + " callers deoptimized"
                + (missed.length() == 0 ? "" : ", not deoptimized:" + missed));
    }

    /** Logs once per hook when it first runs, so device logs show which paths are live. */
    private void seen(String hook, BarSettings settings) {
        if (seen.add(hook)) {
            runtime.note("Notification corners: " + hook + " hook running ("
                    + (settings == null ? "One UI default" : settings.notificationRoundness() + "%, continuous "
                    + settings.continuousCorners()) + ")");
        }
    }

    /** Remembers which drawable belongs to which card so the draw hook ignores other recoil drawables. */
    private void track(View view) throws IllegalAccessException {
        if (background.get(view) instanceof Drawable drawable) owners.put(drawable, view);
    }

    /** Settings when custom corners apply, otherwise null (One UI's corners untouched). */
    private BarSettings active() {
        if (!runtime.configured()) return null;
        BarSettings settings = runtime.settings();
        return settings.customCorners() ? settings : null;
    }
}
