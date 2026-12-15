package dev.cybr47.iossb.hook;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.IosCluster;
import dev.cybr47.iossb.core.SamsungBatteryView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Shared work for the home bar and the Quick Settings header. Both keep Samsung's own layout:
 * the module only
 * <ul>
 * <li>asks Samsung's StatusIconContainer to ignore the "wifi", "mobile" and "airplane" slots (the same
 * mechanism One UI uses for privacy icons), so every other system icon stays where One UI
 * puts it;</li>
 * <li>inserts one {@link IosCluster} right after that container, before the battery;</li>
 * <li>sets Samsung's Compose battery GONE so the iOS battery replaces it without leaving a gap;</li>
 * <li>shows iOS drawings in place of a fixed list of One UI's own icons, and applies the size and
 * position chosen for them and for the icons that keep Samsung's artwork, see {@link SystemIcons}.</li>
 * </ul>
 * Everything is undone when the module is switched off or the view is detached.
 *
 * <p>With the iOS status bar off and "Enable old Samsung battery icon" on, only the battery is
 * replaced: Samsung's Compose battery is set GONE the same way, and a {@link SamsungBatteryView}
 * (One UI 6's standing battery) is shown in its place. Every other icon stays One UI's.
 */
abstract class Binding implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    static final String COMPOSE_VIEW = "androidx.compose.ui.platform.ComposeView";

    final SystemUiRuntime runtime;
    final ViewGroup root;
    final LinearLayout host;
    final ViewGroup statusIcons;
    final IosCluster cluster;
    /** One UI 6's standing battery, shown instead of Samsung's while the iOS bar is off. */
    final SamsungBatteryView samsung;
    private final Method addIgnored, removeIgnored;
    private final String[] slots;
    private final SystemIcons systemIcons;
    private final Map<View, Integer> hiddenBatteries = new IdentityHashMap<>();
    private final ArrayList<Faded> faded = new ArrayList<>();
    private final Map<ViewGroup, boolean[]> unclipped = new IdentityHashMap<>();
    /** Whether this is the panel header, which has its own icon sizes, offsets and gaps. */
    private final boolean panel;
    private ViewTreeObserver observer;
    private boolean active, samsungActive, failed;

    Binding(SystemUiRuntime runtime, ViewGroup root, LinearLayout host, ViewGroup statusIcons, boolean panel)
            throws ReflectiveOperationException {
        this.runtime = runtime;
        this.root = root;
        this.host = host;
        this.statusIcons = statusIcons;
        this.panel = panel;
        if (statusIcons.getParent() != host) throw new IllegalStateException("statusIcons moved");
        addIgnored = runtime.symbols.method(SamsungSymbols.STATUS_ICONS, "addIgnoredSlot", String.class);
        removeIgnored = runtime.symbols.method(SamsungSymbols.STATUS_ICONS, "removeIgnoredSlot", String.class);
        slots = new String[] {slot(root, "status_bar_wifi", "wifi"), slot(root, "status_bar_mobile", "mobile"),
                slot(root, "status_bar_airplane", "airplane")};
        systemIcons = SystemIcons.create(runtime, statusIcons, panel);
        cluster = new IosCluster(root.getContext(), panel);
        cluster.setId(View.generateViewId());
        cluster.setVisibility(View.GONE);
        samsung = new SamsungBatteryView(root.getContext());
        samsung.setId(View.generateViewId());
        samsung.setVisibility(View.GONE);
    }

    /** The framework's name for an icon slot, or the name Android has always used. */
    static String slot(View view, String name, String fallback) {
        int id = view.getResources().getIdentifier(name, "string", "android");
        return id == 0 ? fallback : view.getResources().getString(id);
    }

    /** Views made transparent while active, restored afterwards. */
    final void fade(View view) {
        if (view != null) faded.add(new Faded(view));
    }

    void attach() throws ReflectiveOperationException {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        params.gravity = android.view.Gravity.CENTER_VERTICAL;
        // Extend the cluster past the icon strip by the largest vertical offset in both
        // directions. Negative margins leave One UI's layout untouched: the strip keeps its
        // height and the icons stay centred on it until an offset moves them.
        int room = Math.round(BarSettings.MAX_OFFSET * root.getResources().getDisplayMetrics().density);
        params.topMargin = -room;
        params.bottomMargin = -room;
        host.addView(cluster, host.indexOfChild(statusIcons) + 1, params);
        LinearLayout.LayoutParams batteryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        batteryParams.gravity = android.view.Gravity.CENTER_VERTICAL;
        // Room for a larger or moved battery, as for the cluster; the bar keeps its height.
        batteryParams.topMargin = -room;
        batteryParams.bottomMargin = -room;
        host.addView(samsung, host.indexOfChild(cluster) + 1, batteryParams);
        root.addOnAttachStateChangeListener(this);
        observer = root.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
    }

    /** Applies settings and state; called on every change. */
    final void update() {
        if (failed) return;
        try {
            boolean wanted = runtime.enabled() && runtime.state() != null;
            boolean samsungWanted = !wanted && runtime.samsungBattery() && runtime.state() != null;
            if (!samsungWanted && samsungActive) deactivateSamsung();
            if (wanted && !active) activate();
            else if (!wanted && active) deactivate();
            if (samsungWanted && !samsungActive) activateSamsung();
            if (samsungActive) {
                samsung.setContent(runtime.settings(), runtime.state().battery());
                samsung.setTypeface(runtime.typeface());
                refreshTint();
                unclip(runtime.settings().samsungOverflows());
            }
            if (active) {
                cluster.setContent(runtime.settings(), runtime.state());
                cluster.setTypeface(runtime.typeface());
                applyLeading();
                if (systemIcons != null) systemIcons.settingsChanged();
                unclip(runtime.settings().overflows(panel));
                onUpdate();
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            fail(error);
        }
    }

    private void activate() throws ReflectiveOperationException {
        active = true;
        for (String slot : slots) addIgnored.invoke(statusIcons, slot);
        statusIcons.requestLayout();
        cluster.setVisibility(View.VISIBLE);
        for (Faded item : faded) item.hide();
        hideBatteries();
        onActivate();
    }

    private void activateSamsung() {
        samsungActive = true;
        samsung.setVisibility(View.VISIBLE);
        hideBatteries();
    }

    private void deactivateSamsung() {
        samsungActive = false;
        samsung.setVisibility(View.GONE);
        showBatteries();
        unclip(false);
    }

    /** Puts back Samsung's batteries hidden by either mode, unless One UI changed them since. */
    private void showBatteries() {
        hiddenBatteries.forEach((view, visibility) -> {
            if (view.getVisibility() == View.GONE) view.setVisibility(visibility);
        });
        hiddenBatteries.clear();
    }

    /** Applies the current icon colour to the module's views. */
    void refreshTint() throws ReflectiveOperationException {}

    /** The view whose position decides the home bar's tint. */
    final View tinted() {
        return samsungActive ? samsung : cluster;
    }

    final void setTint(int tint) {
        cluster.setTint(tint);
        samsung.setTint(tint);
    }

    private void deactivate() throws ReflectiveOperationException {
        active = false;
        try {
            for (String slot : slots) removeIgnored.invoke(statusIcons, slot);
            statusIcons.requestLayout();
        } finally {
            if (systemIcons != null) systemIcons.restore();
            unclip(false);
            cluster.setVisibility(View.GONE);
            for (Faded item : faded) item.restore();
            showBatteries();
            onDeactivate();
        }
    }

    /**
     * Samsung adds its Compose battery at runtime and may rebuild it, so this is re-checked
     * before each frame. Returns true when something had to be hidden.
     */
    private boolean hideBatteries() {
        boolean changed = false;
        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            if (child == cluster || child == samsung || child == statusIcons || !isBattery(child)) continue;
            if (child.getVisibility() != View.GONE) {
                hiddenBatteries.putIfAbsent(child, child.getVisibility());
                child.setVisibility(View.GONE);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Space between One UI's system icons and the iOS group, from the first icon's gap slider.
     * A start margin, so a negative value pulls the group closer than stock.
     */
    private void applyLeading() {
        if (!(cluster.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params)) return;
        int shift = cluster.leadingShift();
        if (params.getMarginStart() == shift && params.leftMargin == shift) return;
        params.setMarginStart(shift);
        params.leftMargin = shift;
        cluster.setLayoutParams(params);
    }

    /**
     * An icon that is moved or enlarged can leave its view and the strip, so the strip and the
     * containers up to the bar's root stop clipping their children. Stock clipping comes back
     * once every icon fits again, or when the module is switched off.
     */
    private void unclip(boolean wanted) {
        if (wanted && unclipped.isEmpty()) {
            unclipFrom(statusIcons);
            ViewGroup extra = clipStart();
            if (extra != null) unclipFrom(extra);
            root.invalidate();
        } else if (!wanted && !unclipped.isEmpty()) {
            unclipped.forEach((group, clip) -> {
                group.setClipChildren(clip[0]);
                group.setClipToPadding(clip[1]);
            });
            unclipped.clear();
            root.invalidate();
        }
    }

    /** Stops {@code start} and its parents up to the bar's root from clipping their children. */
    private void unclipFrom(ViewGroup start) {
        for (ViewGroup group = start; group != null; ) {
            if (!unclipped.containsKey(group)) {
                unclipped.put(group, new boolean[] {group.getClipChildren(), group.getClipToPadding()});
                group.setClipChildren(false);
                group.setClipToPadding(false);
            }
            if (group == root || !(group.getParent() instanceof ViewGroup parent)) break;
            group = parent;
        }
    }

    /** Another container whose children can be moved vertically (the home clock's), or null. */
    ViewGroup clipStart() {
        return null;
    }

    boolean isBattery(View child) {
        String name = child.getClass().getName();
        return name.equals(COMPOSE_VIEW) || name.endsWith(".BatteryMeterView");
    }

    @Override
    public final boolean onPreDraw() {
        if (failed) return true;
        if (samsungActive && !active) {
            // Skip a frame that would still show Samsung's battery; the next pass lays it out.
            return !hideBatteries();
        }
        if (!active) return true;
        try {
            boolean changed = hideBatteries();
            changed |= onFrame();
            if (systemIcons != null) systemIcons.apply();
            // Skip a frame that would still show Samsung's battery; the next pass lays it out.
            return !changed;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            fail(error);
            return true;
        }
    }

    final void fail(Throwable error) {
        if (failed) return;
        failed = true;
        try {
            if (samsungActive) deactivateSamsung();
            if (active) deactivate();
        } catch (ReflectiveOperationException | RuntimeException error2) {
            error.addSuppressed(error2);
        } finally {
            runtime.problem("Restored Samsung's status icons after an error", error);
        }
    }

    void close() throws ReflectiveOperationException {
        try {
            if (samsungActive) deactivateSamsung();
            if (active) deactivate();
        } finally {
            if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
            root.removeOnAttachStateChangeListener(this);
            if (cluster.getParent() == host) host.removeView(cluster);
            if (samsung.getParent() == host) host.removeView(samsung);
        }
    }

    @Override public final void onViewAttachedToWindow(View view) {}

    @Override
    public final void onViewDetachedFromWindow(View view) {
        runtime.detach(this);
    }

    void onActivate() throws ReflectiveOperationException {}
    void onDeactivate() throws ReflectiveOperationException {}
    void onUpdate() throws ReflectiveOperationException {}
    boolean onFrame() throws ReflectiveOperationException { return false; }

    private static final class Faded {
        final View view;
        float alpha;
        boolean hidden;

        Faded(View view) {
            this.view = view;
        }

        void hide() {
            if (hidden) return;
            alpha = view.getTransitionAlpha();
            view.setTransitionAlpha(0f);
            hidden = true;
        }

        void restore() {
            if (!hidden) return;
            view.setTransitionAlpha(alpha);
            hidden = false;
        }
    }
}
