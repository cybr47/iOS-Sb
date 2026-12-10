package dev.cybr47.iossb.hook;

import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.ContinuousCorners;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Notification and music card corners: "Notification roundness", "Music card roundness" and iOS
 * continuous corners.
 *
 * <p>Verified in One UI 9 SystemUI:
 * <ul>
 * <li>{@code ExpandableOutlineView.getRoundedRectPath(int, int, int, int, float, float, Path)}
 * builds the path behind both the view outline (shadow) and the content clip.</li>
 * <li>{@code NotificationBackgroundView.setRadius(float top, float bottom)} feeds the card
 * background, a {@code SeslRecoilDrawable} (the white pressed overlay), whose layers take
 * {@code mCornerRadii} in {@code updateBackgroundRadii}.</li>
 * <li>Under {@code NotiRune.NOTI_STYLE_ENR_WINDOW_BLUR} the card you see is the background
 * view's own {@code View} background, a framework {@code BackgroundBlurDrawable}: it fills the
 * tint through {@code mRectPath} and hands a rounded blur region to SurfaceFlinger. Its radius
 * is independent of {@code setRadius}.</li>
 * <li>The music card in the shade is a notification row whose background view has
 * {@code mediaPadding} set (1 px), so it takes the music card radius instead.</li>
 * <li>Inside, the player sits in {@code QSMediaCornerRoundedView}, whose {@code draw} clips to
 * {@code addRoundRect(mRect, mRadius)} when {@code mIsCornerRound} (Quick Settings), and whose
 * full-size layers may carry their own rounded shape drawables.</li>
 * </ul>
 * Everything here runs inside draw passes, so the hooks keep per-view state, rebuild paths only
 * when their inputs change and allocate nothing per frame. Settings changes re-apply the radii
 * through {@link #settingsChanged}, so no restart is needed.
 */
final class NotificationCorners {
    private static final String ROW = SamsungSymbols.SYS + "statusbar.notification.row.";
    private static final String BACKGROUND = ROW + "NotificationBackgroundView";
    private static final String MEDIA_CORNERS = SamsungSymbols.SYS + "media.QSMediaCornerRoundedView";
    private static final String BLUR = "com.android.internal.graphics.drawable.BackgroundBlurDrawable";
    /** Background radius under the clip; any value up to 1 keeps the circle outside the squircle. */
    private static final float UNDER_CLIP = 0.85f;
    /** Layers at least this share of the music card's size are treated as the card's own shape. */
    private static final float FULL_SIZE = 0.8f;

    private final SystemUiRuntime runtime;
    /** Notification background view to its corner state. */
    private final WeakHashMap<View, Card> cards = new WeakHashMap<>();
    /** Blur drawable to the background view it belongs to. */
    private final WeakHashMap<Drawable, View> blurOwners = new WeakHashMap<>();
    /** One UI's own blur radii (8 floats), restored when corners are reset. */
    private final WeakHashMap<Drawable, float[]> blurOriginal = new WeakHashMap<>();
    private final WeakHashMap<View, MediaCard> media = new WeakHashMap<>();
    /** Notification guts (the settings view of a long press or swipe) to their shape state. */
    private final WeakHashMap<View, Guts> guts = new WeakHashMap<>();

    private Field background, dontModify, mediaPadding, backgroundNormal;
    private Class<?> backgroundType;
    private Method setRadius;
    private Class<?> blurType;
    private Field blurPath;
    private Field[] blurFields;
    private Method blurSetRadii;
    /**
     * SmoothClip: {@code ExpandableOutlineView.drawChild} clips a row's content with {@code
     * canvas.clipPath}, which hardware rendering does without anti-aliasing. Only the music card
     * fills its corners with content (the album art), so only there the clip's stair-stepped
     * edge shows, larger with a larger radius. For the music row, the child is drawn into a layer
     * with that clip widened to a rectangle, then the area outside the rounded shape is erased
     * with an anti-aliased paint. The row being drawn, and the shape its clip asked for.
     */
    private View maskRow;
    private final Path mask = new Path();
    private boolean maskCaptured;
    private final Object[] clipArgs = new Object[1];
    private static final Paint MASK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    static {
        MASK_PAINT.setBlendMode(BlendMode.DST_OUT);
    }

    /** True while the module itself sets a blur radius, so the setter hook lets it through. */
    private boolean settingBlur;
    /** Bumped on every corner settings change; music cards rescan their layers when it moves. */
    private int generation;

    NotificationCorners(SystemUiRuntime runtime) {
        this.runtime = runtime;
    }

    void install() throws ReflectiveOperationException {
        backgroundType = runtime.symbols.type(BACKGROUND);
        background = runtime.symbols.field(BACKGROUND, "mBackground");
        dontModify = runtime.symbols.field(BACKGROUND, "mDontModifyCorners");
        mediaPadding = runtime.symbols.field(BACKGROUND, "mediaPadding");
        backgroundNormal = runtime.symbols.field(ROW + "ActivatableNotificationView", "mBackgroundNormal");
        setRadius = runtime.symbols.method(BACKGROUND, "setRadius", float.class, float.class);

        runtime.intercept(runtime.symbols.method(ROW + "ExpandableOutlineView", "getRoundedRectPath",
                int.class, int.class, int.class, int.class, float.class, float.class, Path.class), chain -> {
            BarSettings settings = settings();
            Object row = chain.getThisObject();
            float factor = settings == null ? -1 : factor(settings, isMediaRow(row));
            Path path = (Path) chain.getArg(6);
            int left = (Integer) chain.getArg(0), top = (Integer) chain.getArg(1);
            int right = (Integer) chain.getArg(2), bottom = (Integer) chain.getArg(3);
            if (factor < 0) {
                chain.proceed();
            } else if (!settings.continuousCorners()) {
                chain.proceed(new Object[] {left, top, right, bottom, (Float) chain.getArg(4) * factor,
                        (Float) chain.getArg(5) * factor, path});
            } else {
                ContinuousCorners.set(path, left, top, right, bottom, (Float) chain.getArg(4) * factor,
                        (Float) chain.getArg(5) * factor, ContinuousCorners.IOS_SMOOTHING);
            }
            if (row == maskRow) {
                // drawChild of the music row: keep the rounded shape for the anti-aliased mask and
                // let Samsung's hard-edged clipPath cut only the rectangle.
                mask.set(path);
                mask.setFillType(Path.FillType.INVERSE_WINDING);
                maskCaptured = true;
                path.rewind();
                path.addRect(left, top, right, bottom, Path.Direction.CW);
            }
            return null;
        });

        // The shade's music card: see SmoothClip.
        Method needsClipping = runtime.symbols.method(ROW + "ExpandableOutlineView", "childNeedsClipping",
                View.class);
        runtime.intercept(runtime.symbols.method(ROW + "ExpandableOutlineView", "drawChild", Canvas.class,
                View.class, long.class), chain -> {
            View row = (View) chain.getThisObject();
            if (maskRow != null || settings() == null || !isMediaRow(row)) return chain.proceed();
            clipArgs[0] = chain.getArg(1);
            if (!Boolean.TRUE.equals(needsClipping.invoke(row, clipArgs))) return chain.proceed();
            Canvas canvas = (Canvas) chain.getArg(0);
            int saved = canvas.saveLayer(0, 0, row.getWidth(), row.getHeight(), null);
            maskRow = row;
            maskCaptured = false;
            Object result;
            try {
                result = chain.proceed();
            } finally {
                maskRow = null;
                clipArgs[0] = null;
            }
            if (maskCaptured) canvas.drawPath(mask, MASK_PAINT);
            canvas.restoreToCount(saved);
            return result;
        });

        runtime.intercept(setRadius, chain -> {
            View view = (View) chain.getThisObject();
            Card card = cards.get(view);
            if (card == null) {
                card = new Card();
                cards.put(view, card);
            }
            card.askedTop = (Float) chain.getArg(0);
            card.askedBottom = (Float) chain.getArg(1);
            BarSettings settings = settings();
            float factor = settings == null ? -1 : factor(settings, mediaPadding.getInt(view) > 0);
            if (factor < 0) {
                card.custom = false;
                return chain.proceed();
            }
            card.custom = true;
            card.continuous = settings.continuousCorners();
            card.top = card.askedTop * factor;
            card.bottom = card.askedBottom * factor;
            float drawn = card.continuous ? UNDER_CLIP : 1f;
            return chain.proceed(new Object[] {card.top * drawn, card.bottom * drawn});
        });

        runtime.intercept(runtime.symbols.method("androidx.appcompat.graphics.drawable.SeslRecoilDrawable",
                "draw", Canvas.class), chain -> {
            Drawable drawable = (Drawable) chain.getThisObject();
            // One UI sets the background view as the pressed layer's callback whenever it installs
            // one (setCustomBackground), including paths compiled inline that no hook sees, so the
            // owner is always found and the layer always gets the card's shape.
            View owner = drawable.getCallback() instanceof View view && backgroundType.isInstance(view)
                    ? view : null;
            Card card = owner == null ? null : cards.get(owner);
            if (card == null || !card.custom || !card.continuous
                    || dontModify.getBoolean(owner) || background.get(owner) != drawable) {
                return chain.proceed();
            }
            Canvas canvas = (Canvas) chain.getArg(0);
            Rect bounds = drawable.getBounds();
            Path clip = card.overlay.get(bounds.left, bounds.top, bounds.right, bounds.bottom,
                    card.top, card.bottom, true);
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
        try {
            installGuts();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            runtime.problem("Unable to hook the notification settings view corners", error);
        }
        deoptimizeCallers();
    }

    /**
     * Re-applies corners after a settings change: Samsung only recomputes radii on its own
     * events, so without this the cards would keep their old shape until they are rebuilt.
     */
    void settingsChanged(BarSettings before, BarSettings after) {
        if (before != null && after != null && before.notificationRoundness() == after.notificationRoundness()
                && before.mediaRoundness() == after.mediaRoundness()
                && before.continuousCorners() == after.continuousCorners()) {
            return;
        }
        generation++;
        for (Map.Entry<View, Card> entry : new ArrayList<>(cards.entrySet())) {
            View view = entry.getKey();
            Card card = entry.getValue();
            if (view == null || Float.isNaN(card.askedTop)) continue;
            try {
                setRadius.invoke(view, card.askedTop, card.askedBottom);
            } catch (ReflectiveOperationException | RuntimeException error) {
                runtime.problem("Unable to refresh notification corners", error);
                return;
            }
            view.invalidate();
            ViewParent parent = view.getParent();
            if (parent instanceof View row) {
                row.invalidateOutline();
                row.invalidate();
            }
        }
        for (View view : new ArrayList<>(media.keySet())) {
            if (view != null) view.invalidate();
        }
        for (View view : new ArrayList<>(guts.keySet())) {
            if (view != null) view.invalidate();
        }
    }

    /**
     * The settings view a notification turns into (long press, or the gear after a half swipe).
     * {@code NotificationGuts.onDraw} draws its {@code mBackground}, and its content ({@code
     * SecNotificationAppInfo} and the like) has the same rounded drawable as its own background.
     * Neither follows the card radius, and the row's outline does not clip them, so both get the
     * radii of the card underneath: the same row's background view, as {@code setRadius} left it.
     * With continuous corners the circular radius stays within a pixel of the card's outline.
     */
    private void installGuts() throws ReflectiveOperationException {
        Class<?> type = runtime.symbols.type(ROW + "NotificationGuts");
        Field gutsBackground = SamsungSymbols.field(type, "mBackground");
        runtime.intercept(type.getDeclaredMethod("onDraw", Canvas.class), chain -> {
            View view = (View) chain.getThisObject();
            Object row = view.getParent();
            Object normal = backgroundNormal.getDeclaringClass().isInstance(row) ? backgroundNormal.get(row) : null;
            Card card = normal instanceof View cardView ? cards.get(cardView) : null;
            Guts shape = guts.get(view);
            if (card == null || !card.custom) {
                if (shape != null) shape.restore();
                return chain.proceed();
            }
            if (shape == null) {
                shape = new Guts();
                guts.put(view, shape);
            }
            shape.sync(view, (Drawable) gutsBackground.get(view), card.top, card.bottom);
            return chain.proceed();
        });
    }

    /**
     * The music card's player view. In Quick Settings Samsung clips it to {@code mRadius}; this
     * clips to the scaled radius (continuous when enabled) instead and lets Samsung's draw skip
     * its own clip. In the shade the row's outline does the clipping. In both, full-size rounded
     * shape layers inside the card are scaled too, so they cannot keep the stock radius.
     */
    private void installMedia() throws ReflectiveOperationException {
        Class<?> type = runtime.symbols.type(MEDIA_CORNERS);
        Field round = SamsungSymbols.field(type, "mIsCornerRound");
        Field radius = SamsungSymbols.field(type, "mRadius");
        Field height = SamsungSymbols.field(type, "mHeight");
        Field rect = SamsungSymbols.field(type, "mRect");
        runtime.intercept(type.getDeclaredMethod("draw", Canvas.class), chain -> {
            View view = (View) chain.getThisObject();
            BarSettings settings = settings();
            MediaCard card = media.get(view);
            if (settings == null || !settings.customMediaCorners()) {
                if (card != null) card.restore();
                return chain.proceed();
            }
            if (card == null) {
                card = new MediaCard();
                media.put(view, card);
            }
            float factor = settings.mediaRoundness() / 100f;
            card.sync(view, factor, generation);
            if (!round.getBoolean(view)) return chain.proceed();
            // Same area Samsung clips: its clip bounds once set, otherwise the whole view.
            RectF area = (RectF) rect.get(view);
            float left = 0, top = 0, right = view.getWidth(), bottom = view.getHeight();
            if (height.getInt(view) != 0 && area.height() != 0) {
                left = area.left;
                top = area.top;
                right = area.right;
                bottom = area.bottom;
            }
            float r = radius.getInt(view) * factor;
            Path clip = card.clip.get(left, top, right, bottom, r, r, settings.continuousCorners());
            clip.setFillType(Path.FillType.INVERSE_WINDING);
            Canvas canvas = (Canvas) chain.getArg(0);
            // A layer erased outside the shape with an anti-aliased paint, not clipPath, whose
            // edge is not anti-aliased (see SmoothClip).
            int saved = canvas.saveLayer(left, top, right, bottom, null);
            round.setBoolean(view, false);
            try {
                Object result = chain.proceed();
                canvas.drawPath(clip, MASK_PAINT);
                return result;
            } finally {
                round.setBoolean(view, true);
                canvas.restoreToCount(saved);
            }
        });
    }

    /**
     * Drives the radius of the blur behind each card. {@code NotificationBackgroundView.onDraw}
     * positions the blur, so it is where the card's radii are known and the blur can follow
     * them; the radii are only pushed when they differ from what was last applied. Samsung's own
     * {@code setCornerRadius} calls on a tracked blur are redirected to the same radii.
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
        blurFields = new Field[names.length];
        for (int i = 0; i < names.length; i++) blurFields[i] = SamsungSymbols.field(blurType, names[i]);

        runtime.intercept(runtime.symbols.method(BACKGROUND, "onDraw", Canvas.class), chain -> {
            Object result = chain.proceed();
            View view = (View) chain.getThisObject();
            Drawable blur = view.getBackground();
            if (blur != null && blurType.isInstance(blur)) {
                if (blurOwners.get(blur) != view) blurOwners.put(blur, view);
                syncBlur(blur, cards.get(view));
            }
            return result;
        });

        for (Method setter : blurType.getDeclaredMethods()) {
            if (!setter.getName().equals("setCornerRadius")) continue;
            int count = setter.getParameterCount();
            runtime.intercept(setter, chain -> {
                if (settingBlur) return chain.proceed();
                Drawable blur = (Drawable) chain.getThisObject();
                View owner = blurOwners.get(blur);
                Card card = owner == null ? null : cards.get(owner);
                if (card == null || !card.custom) return chain.proceed();
                // Remember what One UI asked for, in setter order, before overriding it.
                float[] asked = new float[8];
                for (int i = 0; i < 8; i++) {
                    asked[i] = (Float) chain.getArg(count == 1 ? 0 : count == 4 ? i / 2 : i);
                }
                blurOriginal.put(blur, asked);
                card.blur = null;
                syncBlur(blur, card);
                return null;
            });
        }

        runtime.intercept(blurType.getDeclaredMethod("draw", Canvas.class), chain -> {
            Drawable blur = (Drawable) chain.getThisObject();
            View owner = blurOwners.get(blur);
            Card card = owner == null ? null : cards.get(owner);
            if (card == null || !card.custom || !card.continuous) return chain.proceed();
            // The tint is filled through mRectPath; give it the continuous outline.
            Rect bounds = blur.getBounds();
            ((Path) blurPath.get(blur)).set(card.tint.get(bounds.left, bounds.top, bounds.right, bounds.bottom,
                    card.top, card.bottom, true));
            return chain.proceed();
        });
    }

    /**
     * Pushes the card's radii to its blur, or restores One UI's once custom corners are off.
     *
     * <p>One UI re-applies each row's blur through {@code View.semSetBlurInfo} (on long press,
     * highlight and heads-up changes, among others), which can replace the blur or reset its
     * radius inside framework code no hook sees. So every draw compares the blur's actual top and
     * bottom radius (two field reads, no allocation) with the card's and re-applies on mismatch.
     */
    private void syncBlur(Drawable blur, Card card) throws ReflectiveOperationException {
        if (card == null || !card.custom) {
            float[] original = blurOriginal.remove(blur);
            if (original != null) {
                setBlurRadii(blur, original[0], original[1], original[2], original[3],
                        original[4], original[5], original[6], original[7]);
            }
            if (card != null) card.blur = null;
            return;
        }
        // Continuous corners too: the blur region can only be a circular rounded rectangle, and
        // the one with the same radius stays within about 1% of that radius of the 60%-smoothed
        // outline on both sides (under a pixel), so the blur, its tint and the pressed layer
        // line up. A rounder blur kept inside the outline left unblurred crescents at the corners.
        float top = card.top, bottom = card.bottom;
        float actualTop = blurFields[0].getFloat(blur), actualBottom = blurFields[4].getFloat(blur);
        if (card.blur == blur && actualTop == top && actualBottom == bottom) return;
        // Anything other than what was last applied to this blur came from One UI: keep it to restore.
        if (card.blur != blur || actualTop != card.blurTop || actualBottom != card.blurBottom
                || !blurOriginal.containsKey(blur)) {
            float[] original = new float[8];
            for (int i = 0; i < 8; i++) original[i] = blurFields[i].getFloat(blur);
            blurOriginal.put(blur, original);
        }
        setBlurRadii(blur, top, top, top, top, bottom, bottom, bottom, bottom);
        card.blur = blur;
        card.blurTop = top;
        card.blurBottom = bottom;
    }

    private void setBlurRadii(Drawable blur, float tlx, float tly, float trx, float try_, float blx, float bly,
                              float brx, float bry) throws ReflectiveOperationException {
        settingBlur = true;
        try {
            blurSetRadii.invoke(blur, tlx, tly, trx, try_, blx, bly, brx, bry);
        } finally {
            settingBlur = false;
        }
    }

    /**
     * ART had compiled these Samsung methods with the hooked ones inlined, so the hooks never ran
     * (first device test). Deoptimizing the callers routes calls through the hooks again.
     */
    private void deoptimizeCallers() {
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
        for (String[] caller : callers) {
            try {
                runtime.deoptimize(caller[0], caller[1]);
            } catch (ClassNotFoundException | RuntimeException | LinkageError ignored) {
                // A missing caller only means that path keeps One UI's corners.
            }
        }
    }

    /** True for the shade's music card row (its background view is inset by {@code mediaPadding}). */
    private boolean isMediaRow(Object view) throws IllegalAccessException {
        if (!backgroundNormal.getDeclaringClass().isInstance(view)) return false;
        Object normal = backgroundNormal.get(view);
        return normal != null && mediaPadding.getInt(normal) > 0;
    }

    /** Radius multiplier for a card, or -1 to leave One UI's corners. */
    private static float factor(BarSettings settings, boolean media) {
        if (media) return settings.customMediaCorners() ? settings.mediaRoundness() / 100f : -1;
        return settings.customCorners() ? settings.notificationRoundness() / 100f : -1;
    }

    /** The user's settings once Remote Preferences are connected, otherwise null (One UI's corners). */
    private BarSettings settings() {
        return runtime.configured() ? runtime.settings() : null;
    }

    /** Corner state of one notification background view. */
    private static final class Card {
        float askedTop = Float.NaN, askedBottom = Float.NaN, top, bottom, blurTop, blurBottom;
        boolean custom, continuous;
        /** The blur the radii were last applied to; null forces the next sync. */
        Drawable blur;
        final CornerPath overlay = new CornerPath(), tint = new CornerPath();
    }

    /** A rounded rectangle path rebuilt only when its inputs change. */
    private static final class CornerPath {
        private final Path path = new Path();
        private float left, top, right, bottom, topRadius, bottomRadius;
        private boolean continuous, valid;

        Path get(float left, float top, float right, float bottom, float topRadius, float bottomRadius,
                 boolean continuous) {
            if (valid && left == this.left && top == this.top && right == this.right && bottom == this.bottom
                    && topRadius == this.topRadius && bottomRadius == this.bottomRadius
                    && continuous == this.continuous) {
                return path;
            }
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.topRadius = topRadius;
            this.bottomRadius = bottomRadius;
            this.continuous = continuous;
            valid = true;
            if (continuous) {
                ContinuousCorners.set(path, left, top, right, bottom, topRadius, bottomRadius,
                        ContinuousCorners.IOS_SMOOTHING);
            } else {
                path.reset();
                float t = Math.max(0, topRadius), b = Math.max(0, bottomRadius);
                RADII[0] = RADII[1] = RADII[2] = RADII[3] = t;
                RADII[4] = RADII[5] = RADII[6] = RADII[7] = b;
                path.addRoundRect(left, top, right, bottom, RADII, Path.Direction.CW);
            }
            return path;
        }

        // Main thread only.
        private static final float[] RADII = new float[8];
    }

    /**
     * Shape state of one notification guts view: the rounded drawables of the guts and of its
     * full-size content, with One UI's radii to restore. Radii are only set when the card's radii
     * or one of the drawables changed, so a draw pass does no work in the steady state.
     */
    private static final class Guts {
        private final WeakHashMap<GradientDrawable, float[]> shapes = new WeakHashMap<>();
        /** The guts background and its children's backgrounds as last seen. */
        private final ArrayList<Drawable> seen = new ArrayList<>();
        private float top = Float.NaN, bottom = Float.NaN;

        void sync(View view, Drawable background, float top, float bottom) {
            if (top == this.top && bottom == this.bottom && unchanged(view, background)) return;
            this.top = top;
            this.bottom = bottom;
            seen.clear();
            seen.add(background);
            set(background);
            if (view instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    Drawable drawable = child.getBackground();
                    seen.add(drawable);
                    if (child.getWidth() >= view.getWidth() * FULL_SIZE) set(drawable);
                }
            }
        }

        private boolean unchanged(View view, Drawable background) {
            int count = view instanceof ViewGroup group ? group.getChildCount() : 0;
            if (seen.size() != count + 1 || seen.get(0) != background) return false;
            for (int i = 0; i < count; i++) {
                if (((ViewGroup) view).getChildAt(i).getBackground() != seen.get(i + 1)) return false;
            }
            return true;
        }

        private void set(Drawable drawable) {
            if (drawable instanceof GradientDrawable shape) {
                if (!shapes.containsKey(shape)) {
                    shape.mutate();
                    float[] radii = shape.getCornerRadii();
                    float[] original = radii != null ? radii : new float[] {shape.getCornerRadius()};
                    boolean rounded = false;
                    for (float value : original) rounded |= value > 0;
                    if (!rounded) return;
                    shapes.put(shape, original);
                }
                shape.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
            } else if (drawable instanceof LayerDrawable layer) {
                for (int i = 0; i < layer.getNumberOfLayers(); i++) set(layer.getDrawable(i));
            } else if (drawable instanceof DrawableWrapper wrapper) {
                set(wrapper.getDrawable());
            } else if (drawable instanceof DrawableContainer container) {
                set(container.getCurrent());
            }
        }

        /** Puts One UI's radii back once custom corners are off. */
        void restore() {
            if (shapes.isEmpty()) return;
            for (Map.Entry<GradientDrawable, float[]> entry : shapes.entrySet()) {
                if (entry.getKey() != null) MediaCard.apply(entry.getKey(), entry.getValue(), 1f);
            }
            shapes.clear();
            seen.clear();
            top = bottom = Float.NaN;
        }
    }

    /**
     * Music card state: its clip path, and the full-size rounded shape layers inside it whose
     * radius was scaled (with One UI's values, to restore them).
     */
    private static final class MediaCard {
        final CornerPath clip = new CornerPath();
        private final WeakHashMap<GradientDrawable, float[]> shapes = new WeakHashMap<>();
        /** Views scanned last time and the backgrounds they had, to notice a replaced layer. */
        private final ArrayList<View> layers = new ArrayList<>();
        private final ArrayList<Drawable> layerBackgrounds = new ArrayList<>();
        private int generation = -1, width, height;
        private float factor = 1f;

        /** Rescans and scales the layers when settings, size or a layer's background changed. */
        void sync(View root, float factor, int generation) {
            if (generation == this.generation && root.getWidth() == width && root.getHeight() == height
                    && layersUnchanged()) {
                return;
            }
            this.generation = generation;
            this.factor = factor;
            width = root.getWidth();
            height = root.getHeight();
            layers.clear();
            layerBackgrounds.clear();
            if (width > 0 && height > 0 && root instanceof ViewGroup group) scan(group);
        }

        private boolean layersUnchanged() {
            for (int i = 0; i < layers.size(); i++) {
                if (layers.get(i).getBackground() != layerBackgrounds.get(i)) return false;
            }
            return true;
        }

        private void scan(ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getWidth() < width * FULL_SIZE || child.getHeight() < height * FULL_SIZE) continue;
                layers.add(child);
                layerBackgrounds.add(child.getBackground());
                scale(child.getBackground());
                scale(child.getForeground());
                if (child instanceof ViewGroup inner) scan(inner);
            }
        }

        private void scale(Drawable drawable) {
            if (drawable == null) return;
            if (drawable instanceof GradientDrawable shape) {
                float[] original = shapes.get(shape);
                if (original == null) {
                    shape.mutate();
                    float[] radii = shape.getCornerRadii();
                    original = radii != null ? radii : new float[] {shape.getCornerRadius()};
                    boolean rounded = false;
                    for (float value : original) rounded |= value > 0;
                    if (!rounded) return;
                    shapes.put(shape, original);
                }
                apply(shape, original, factor);
            } else if (drawable instanceof LayerDrawable layer) {
                for (int i = 0; i < layer.getNumberOfLayers(); i++) scale(layer.getDrawable(i));
            } else if (drawable instanceof DrawableWrapper wrapper) {
                scale(wrapper.getDrawable());
            } else if (drawable instanceof DrawableContainer container) {
                scale(container.getCurrent());
            }
        }

        /** Puts every scaled layer back to One UI's radius. */
        void restore() {
            if (shapes.isEmpty() && generation == -1) return;
            for (Map.Entry<GradientDrawable, float[]> entry : shapes.entrySet()) {
                if (entry.getKey() != null) apply(entry.getKey(), entry.getValue(), 1f);
            }
            shapes.clear();
            layers.clear();
            layerBackgrounds.clear();
            generation = -1;
        }

        private static void apply(GradientDrawable shape, float[] original, float factor) {
            if (original.length == 1) {
                shape.setCornerRadius(original[0] * factor);
                return;
            }
            float[] radii = new float[original.length];
            for (int i = 0; i < radii.length; i++) radii[i] = original[i] * factor;
            shape.setCornerRadii(radii);
        }
    }
}
