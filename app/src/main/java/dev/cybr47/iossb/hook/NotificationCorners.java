package dev.cybr47.iossb.hook;

import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.ContinuousCorners;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
 * <li>Under {@code NotiRune.NOTI_STYLE_ENR_WINDOW_BLUR} (on by default in One UI 9) the card
 * you actually see is the background view's own {@code View} background, a framework
 * {@code BackgroundBlurDrawable}: it fills the tint through {@code mRectPath} and hands a
 * rounded blur region to SurfaceFlinger. Its radius is independent of {@code setRadius}, which
 * is why earlier builds only reshaped the white pressed overlay ({@code SeslRecoilDrawable}).</li>
 * </ul>
 * The slider scales every radius. For continuous corners the outline path is replaced, and the
 * background is clipped to the same path while drawing; its circular radius is set slightly
 * smaller so only the continuous edge is visible. The blur's tint is drawn through the same
 * continuous path; its blur region can only be circular, so it uses {@link #BLUR_INSIDE} times
 * the radius, the smallest circular corner that stays inside the continuous one.
 */
final class NotificationCorners {
    private static final String ROW = SamsungSymbols.SYS + "statusbar.notification.row.";
    private static final String BACKGROUND = ROW + "NotificationBackgroundView";
    /** Background radius under the clip; any value up to 1 keeps the circle outside the squircle. */
    private static final float UNDER_CLIP = 0.85f;
    private static final String MEDIA_CORNERS = SamsungSymbols.SYS + "media.QSMediaCornerRoundedView";
    private final Path mediaClip = new Path();
    private static final String BLUR = "com.android.internal.graphics.drawable.BackgroundBlurDrawable";
    /**
     * Circular radius, relative to the continuous radius, whose rounded rectangle lies inside
     * the 60%-smoothed continuous one (solved numerically: 1.5600).
     */
    static final float BLUR_INSIDE = 1.56f;

    private final SystemUiRuntime runtime;
    private final WeakHashMap<View, float[]> radii = new WeakHashMap<>();
    private final WeakHashMap<Drawable, View> owners = new WeakHashMap<>();
    private final Path clip = new Path();
    private Field background, dontModify, blurPath, blurRadii;
    private Class<?> blurType;
    private Method blurSetRadii;
    /** Blur drawable to the notification background view it belongs to. */
    private final WeakHashMap<Drawable, View> blurOwners = new WeakHashMap<>();
    /** One UI's own blur radii (8 floats), kept so they can be restored when corners are reset. */
    private final WeakHashMap<Drawable, float[]> blurOriginal = new WeakHashMap<>();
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
        installBlur();
        try {
            installMedia();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            runtime.problem("Unable to hook the music card corners", error);
        }
        deoptimizeCallers();
    }

    /**
     * The music card (Samsung's media player, in the shade as a notification row and in Quick
     * Settings) sits inside {@code QSMediaCornerRoundedView}. Its {@code draw} clips everything
     * to {@code addRoundRect(mRect, mRadius)}, with {@code mRadius} read once from a dimen, so
     * none of the notification hooks reach it. While custom corners are on, this clips to the
     * scaled radius (continuous when enabled) instead and lets Samsung's draw skip its own clip.
     */
    private void installMedia() throws ReflectiveOperationException {
        Class<?> type = runtime.symbols.type(MEDIA_CORNERS);
        Field round = SamsungSymbols.field(type, "mIsCornerRound");
        Field radius = SamsungSymbols.field(type, "mRadius");
        Field height = SamsungSymbols.field(type, "mHeight");
        Field rect = SamsungSymbols.field(type, "mRect");
        runtime.intercept(type.getDeclaredMethod("draw", Canvas.class), chain -> {
            View view = (View) chain.getThisObject();
            BarSettings settings = active();
            if (settings == null || !round.getBoolean(view)) return chain.proceed();
            seen("music card clip", settings);
            // Same area Samsung clips: its clip bounds once set, otherwise the whole view.
            android.graphics.RectF area = (android.graphics.RectF) rect.get(view);
            float left = 0, top = 0, right = view.getWidth(), bottom = view.getHeight();
            if (height.getInt(view) != 0 && area.height() != 0) {
                left = area.left;
                top = area.top;
                right = area.right;
                bottom = area.bottom;
            }
            float r = radius.getInt(view) * settings.notificationRoundness() / 100f;
            if (settings.continuousCorners()) {
                ContinuousCorners.set(mediaClip, left, top, right, bottom, r, r, ContinuousCorners.IOS_SMOOTHING);
            } else {
                mediaClip.reset();
                mediaClip.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW);
            }
            Canvas canvas = (Canvas) chain.getArg(0);
            int saved = canvas.save();
            round.setBoolean(view, false);
            try {
                canvas.clipPath(mediaClip);
                return chain.proceed();
            } finally {
                round.setBoolean(view, true);
                canvas.restoreToCount(saved);
            }
        });
    }

    /**
     * Drives the radius of the blur behind each card. {@code NotificationBackgroundView.onDraw}
     * positions the blur ({@code setBounds}), so it is the point where the card's radii are
     * known and the blur can follow them. Samsung's own {@code setCornerRadius} calls on a
     * tracked blur are redirected to the same radii.
     */
    private void installBlur() throws ReflectiveOperationException {
        blurType = runtime.symbols.type(BLUR);
        blurPath = SamsungSymbols.field(blurType, "mRectPath");
        blurSetRadii = blurType.getDeclaredMethod("setCornerRadius", float.class, float.class, float.class,
                float.class, float.class, float.class, float.class, float.class);
        blurSetRadii.setAccessible(true);
        // Same order as the 8-argument setCornerRadius: TL, TR, BL, BR as x/y pairs.
        String[] names = {"mCornerRadiusTLX", "mCornerRadiusTLY", "mCornerRadiusTRX", "mCornerRadiusTRY",
                "mCornerRadiusBLX", "mCornerRadiusBLY", "mCornerRadiusBRX", "mCornerRadiusBRY"};
        Field[] radiusFields = new Field[names.length];
        for (int i = 0; i < names.length; i++) radiusFields[i] = SamsungSymbols.field(blurType, names[i]);
        blurFields = radiusFields;

        runtime.intercept(runtime.symbols.method(BACKGROUND, "onDraw", Canvas.class), chain -> {
            Object result = chain.proceed();
            View view = (View) chain.getThisObject();
            Drawable blur = view.getBackground();
            if (blur != null && blurType.isInstance(blur)) {
                blurOwners.put(blur, view);
                seen("blur radius", active());
                applyBlur(blur);
            }
            return result;
        });

        for (Method setter : blurType.getDeclaredMethods()) {
            if (!setter.getName().equals("setCornerRadius")) continue;
            int count = setter.getParameterCount();
            runtime.intercept(setter, chain -> {
                Drawable blur = (Drawable) chain.getThisObject();
                float[] target = !settingBlur && blurOwners.containsKey(blur) ? blurTarget(blur) : null;
                if (target == null) return chain.proceed();
                // Remember what One UI asked for, in setter order, before overriding it.
                float[] asked = new float[8];
                for (int i = 0; i < 8; i++) {
                    asked[i] = (Float) chain.getArg(count == 1 ? 0 : count == 4 ? i / 2 : i);
                }
                blurOriginal.put(blur, asked);
                Object[] args;
                if (count == 1) {
                    args = new Object[] {target[0]};
                } else if (count == 4) {
                    args = new Object[] {target[0], target[2], target[4], target[6]};
                } else {
                    args = new Object[8];
                    for (int i = 0; i < 8; i++) args[i] = target[i];
                }
                // The 1- and 4-argument setters call the 8-argument one; let that pass through.
                settingBlur = true;
                try {
                    return chain.proceed(args);
                } finally {
                    settingBlur = false;
                }
            });
        }

        runtime.intercept(blurType.getDeclaredMethod("draw", Canvas.class), chain -> {
            Drawable blur = (Drawable) chain.getThisObject();
            View owner = blurOwners.get(blur);
            BarSettings settings = owner == null ? null : active();
            float[] corners = owner == null ? null : radii.get(owner);
            if (settings == null || !settings.continuousCorners() || corners == null) return chain.proceed();
            seen("blur clip", settings);
            // The tint is filled through mRectPath; give it the continuous outline.
            Rect bounds = blur.getBounds();
            Path path = (Path) blurPath.get(blur);
            ContinuousCorners.set(path, bounds.left, bounds.top, bounds.right, bounds.bottom,
                    corners[0], corners[1], ContinuousCorners.IOS_SMOOTHING);
            return chain.proceed();
        });
    }

    private Field[] blurFields;
    /** True while the module itself sets a blur radius, so the setter hook lets it through. */
    private boolean settingBlur;

    /**
     * Radii the blur should have now (8 values: TL, TR, BL, BR as x/y pairs, the setter's
     * order), or null to leave One UI's values.
     */
    private float[] blurTarget(Drawable blur) {
        View owner = blurOwners.get(blur);
        BarSettings settings = active();
        float[] corners = owner == null ? null : radii.get(owner);
        if (settings == null || corners == null) return null;
        float top = corners[0], bottom = corners[1];
        if (settings.continuousCorners()) {
            Rect bounds = blur.getBounds();
            float budget = Math.min(bounds.width(), bounds.height()) / 2f;
            top = Math.min(top * BLUR_INSIDE, budget);
            bottom = Math.min(bottom * BLUR_INSIDE, budget);
        }
        return new float[] {top, top, top, top, bottom, bottom, bottom, bottom};
    }

    /** Pushes the card's radii to its blur, or restores One UI's once custom corners are off. */
    private void applyBlur(Drawable blur) throws ReflectiveOperationException {
        float[] target = blurTarget(blur);
        if (target == null) {
            float[] original = blurOriginal.remove(blur);
            if (original != null) setBlurRadii(blur, original);
            return;
        }
        float[] current = new float[8];
        for (int i = 0; i < 8; i++) current[i] = blurFields[i].getFloat(blur);
        if (java.util.Arrays.equals(current, target)) return;
        blurOriginal.putIfAbsent(blur, current);
        setBlurRadii(blur, target);
    }

    private void setBlurRadii(Drawable blur, float[] radii) throws ReflectiveOperationException {
        settingBlur = true;
        try {
            blurSetRadii.invoke(blur, radii[0], radii[1], radii[2], radii[3], radii[4], radii[5], radii[6], radii[7]);
        } finally {
            settingBlur = false;
        }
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
