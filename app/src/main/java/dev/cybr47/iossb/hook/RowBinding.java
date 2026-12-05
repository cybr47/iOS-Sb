package dev.cybr47.iossb.hook;

import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;

import dev.cybr47.iossb.core.ClassicRow;

import java.util.ArrayList;

abstract class RowBinding implements ViewTreeObserver.OnPreDrawListener,
        View.OnAttachStateChangeListener {
    final SystemUiRuntime runtime;
    final ViewGroup root;
    final ClassicRow row;
    final NativeIcons icons;
    final int[] location = new int[2];
    final int[] other = new int[2];

    private final ArrayList<HiddenView> hiddenViews = new ArrayList<>();
    private final Rect avoidance = new Rect();
    private boolean suppressed;
    private boolean failed;
    private ViewTreeObserver observer;

    RowBinding(SystemUiRuntime runtime, ViewGroup root, boolean panel)
            throws ReflectiveOperationException {
        this.runtime = runtime;
        this.root = root;
        row = new ClassicRow(root.getContext(), panel, false);
        row.setId(View.generateViewId());
        ViewGroup source = (ViewGroup) SamsungSymbols.require(root, "statusIcons",
                runtime.symbols.type(SamsungSymbols.STATUS_ICONS));
        icons = new NativeIcons(runtime.symbols, source, panel);
        row.setIcons(icons, null);
        hideWhenActive(source);
    }

    final void hideWhenActive(View view) {
        if (view != null) hiddenViews.add(new HiddenView(view));
    }

    void attach() throws ReflectiveOperationException {
        root.addOnAttachStateChangeListener(this);
        observer = root.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
    }

    void render() {
        if (failed || runtime.state() == null) return;
        row.setContent(runtime.settings(), runtime.state());
        if (!runtime.enabled()) restore();
        row.invalidate();
    }

    final void iconsChanged() throws ReflectiveOperationException {
        if (!runtime.enabled() || runtime.state() == null) return;
        if (icons.refresh(runtime.state().radio().air() && runtime.state().radio().wifi())) {
            row.iconsChanged();
        } else {
            row.invalidate();
        }
    }

    @Override
    public final boolean onPreDraw() {
        if (failed) return true;
        try {
            boolean requested = runtime.enabled() && runtime.onUnlockedShade() && root.isShown()
                    && root.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
            if (!requested || !prepare() || row.getWidth() == 0) {
                restore();
                return true;
            }
            locate(location);
            collectAvoidance(avoidance);
            if (!setEdges(avoidance) || !row.fits()) {
                return !restore();
            }
            position();
            boolean moved = onActive();
            if (!suppressed) {
                suppressed = true;
                for (HiddenView item : hiddenViews) item.hide();
            }
            row.setActive(true);
            return !moved;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            fail(error);
            return true;
        }
    }

    final boolean restore() {
        row.setActive(false);
        if (suppressed) {
            for (HiddenView item : hiddenViews) item.restore();
            suppressed = false;
        }
        return onRestored();
    }

    final void fail(Throwable error) {
        if (failed) return;
        failed = true;
        try {
            restore();
        } finally {
            if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
            runtime.problem("Restored the Samsung bar after a view mismatch", error);
        }
    }

    void close() throws ReflectiveOperationException {
        restore();
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
        root.removeOnAttachStateChangeListener(this);
        if (row.getParent() instanceof ViewGroup group) group.removeView(row);
    }

    @Override
    public final void onViewAttachedToWindow(View view) {}

    @Override
    public final void onViewDetachedFromWindow(View view) {
        runtime.detach(root);
    }

    /** Gives subclasses a chance to size a row that is not laid out by its parent. */
    boolean prepare() { return true; }

    /** Window position of the row's left/top edge. */
    void locate(int[] out) {
        row.getLocationInWindow(out);
    }

    boolean onActive() throws ReflectiveOperationException { return false; }
    boolean onRestored() { return false; }
    void position() {}
    abstract void collectAvoidance(Rect bounds);

    final void unionVisible(Rect bounds, View target) {
        if (target == null || !target.isShown() || target.getAlpha() <= .02f
                || target.getWidth() <= 0 || target.getHeight() <= 0) return;
        target.getLocationInWindow(other);
        bounds.union(other[0] - location[0], other[1] - location[1],
                other[0] - location[0] + target.getWidth(), other[1] - location[1] + target.getHeight());
    }

    boolean setEdges(Rect blocker) {
        WindowInsets insets = row.getRootWindowInsets();
        DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
        int rowLeft = location[0];
        if (cutout == null || cutout.getBoundingRectTop().isEmpty()) {
            Display display = row.getDisplay();
            if (display == null) return false;
            cutout = display.getCutout();
            if (cutout == null || cutout.getBoundingRectTop().isEmpty()) return false;
            row.getLocationOnScreen(other);
            rowLeft = other[0];
        }
        Rect cut = cutout.getBoundingRectTop();
        int width = row.getWidth(), margin = row.dp(3);
        int cutLeft = cut.left - rowLeft - margin;
        int cutRight = cut.right - rowLeft + margin;
        if (cutLeft < width / 4 || cutRight > width * 3 / 4) return false;
        int left = Math.max(row.dp(1), cutout.getSafeInsetLeft() - rowLeft + margin);
        int right = width - Math.max(row.dp(1), cutout.getSafeInsetRight());
        int chipStart = 0, chipEnd = 0;
        if (!blocker.isEmpty()) {
            chipStart = blocker.left;
            chipEnd = blocker.right;
            if (chipStart >= cutRight && panel()) {
                right = Math.min(right, chipStart - margin);
                chipStart = chipEnd = 0;
            }
        }
        row.setEdges(new ClassicRow.Edges(left, cutLeft, cutRight, right, chipStart, chipEnd));
        return true;
    }

    boolean panel() { return false; }

    private static final class HiddenView {
        final View view;
        boolean hidden;
        float alpha;
        int accessibility;

        HiddenView(View view) {
            this.view = view;
        }

        void hide() {
            alpha = view.getTransitionAlpha();
            accessibility = view.getImportantForAccessibility();
            hidden = true;
            view.setTransitionAlpha(0f);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        void restore() {
            if (!hidden) return;
            hidden = false;
            view.setTransitionAlpha(alpha);
            view.setImportantForAccessibility(accessibility);
        }
    }
}
