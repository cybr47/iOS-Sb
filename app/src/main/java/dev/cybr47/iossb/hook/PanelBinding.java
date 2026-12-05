package dev.cybr47.iossb.hook;

import android.graphics.Color;
import android.graphics.Rect;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;

import dev.cybr47.iossb.core.ClassicRow;

import java.lang.reflect.Field;

/**
 * Shared Quick Settings / notification shade status bar.
 *
 * <p>The header is a {@code NoRemeasureMotionLayout}. Children that are missing from its
 * MotionScene constraint sets are measured to zero by MotionLayout, which is why a row added as
 * a normal child never appeared. The row is therefore hosted in the header's {@link
 * android.view.ViewGroupOverlay}: it is drawn with the header (alpha, expansion and clipping
 * included) but is sized and positioned here, without taking part in the MotionLayout pass or
 * in touch handling.
 *
 * <p>On the Galaxy S25 the header sits below the camera cutout, so system icons are centred
 * across the full width. If a configuration ever places the row beside the cutout vertically,
 * the cutout gap is reserved as in the main bar.
 */
final class PanelBinding extends RowBinding {
    private final View anchor, privacy, privacyChip;
    private final Field color;
    private final Object manager;
    private final int fallbackHeight;
    private final Rect cut = new Rect();
    private boolean overlaid;
    private int tint;

    PanelBinding(SystemUiRuntime runtime, ViewGroup root, Object controller)
            throws ReflectiveOperationException {
        super(runtime, root, true);
        if (!root.getClass().getName().equals(SamsungSymbols.SYS + "util.NoRemeasureMotionLayout")) {
            throw new IllegalStateException("Unrecognized shared shade header");
        }
        anchor = SamsungSymbols.require(root, "shade_header_system_icons", ViewGroup.class);
        privacy = SamsungSymbols.require(root, "privacy_container", ViewGroup.class);
        privacyChip = SamsungSymbols.find(privacy, "privacy_chip") != null
                ? SamsungSymbols.find(privacy, "privacy_chip") : ((ViewGroup) privacy).getChildAt(0);
        hideWhenActive(SamsungSymbols.require(root, "carrier_group", View.class));
        // Holds statusIcons, the legacy battery and Samsung's Compose battery added in onInit.
        hideWhenActive(anchor);
        hideWhenActive(SamsungSymbols.find(root, "battery_chip_container"));

        Field extension = runtime.symbols.field(SamsungSymbols.HEADER, "samsungExt");
        Object lazy = extension.get(controller);
        Object samsung = runtime.symbols.method("dagger.Lazy", "get").invoke(lazy);
        Object composeBattery = runtime.symbols.field(SamsungSymbols.SYS
                + "shade.SamsungShadeHeaderControllerExt", "batteryComposeView").get(samsung);
        if (composeBattery instanceof View view) hideWhenActive(view);

        manager = runtime.symbols.field(SamsungSymbols.HEADER, "iconManager").get(controller);
        color = runtime.symbols.field(SamsungSymbols.TINTED, "mColor");
        tint = manager == null ? Color.WHITE : color.getInt(manager);
        row.setInk((left, right) -> tint);

        int res = root.getResources().getIdentifier("shade_header_system_icons_height", "dimen",
                root.getContext().getPackageName());
        fallbackHeight = res == 0 ? row.dp(26) : root.getResources().getDimensionPixelSize(res);
    }

    @Override
    void attach() throws ReflectiveOperationException {
        root.getOverlay().add(row);
        overlaid = true;
        super.attach();
    }

    @Override
    void close() throws ReflectiveOperationException {
        try {
            super.close();
        } finally {
            if (overlaid) {
                overlaid = false;
                root.getOverlay().remove(row);
            }
        }
    }

    boolean hasManager(Object receiver) {
        return receiver == manager;
    }

    void refreshTint() throws ReflectiveOperationException {
        if (manager == null) return;
        int newTint = color.getInt(manager);
        if (newTint == tint) return;
        tint = newTint;
        row.invalidate();
    }

    @Override
    boolean prepare() {
        int width = root.getWidth();
        if (width <= 0) return false;
        int height = anchor.getHeight() > 0 ? anchor.getHeight() : fallbackHeight;
        float centre = anchor.getHeight() > 0
                ? anchor.getTop() + anchor.getTranslationY() + anchor.getHeight() / 2f
                : root.getPaddingTop() + height / 2f;
        int top = Math.round(centre - height / 2f);
        if (row.getLeft() != 0 || row.getTop() != top || row.getWidth() != width || row.getHeight() != height) {
            row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            row.layout(0, top, width, top + height);
        }
        row.setTypeface(runtime.typeface());
        return true;
    }

    @Override
    void locate(int[] out) {
        // Overlay children have no parent chain to the window, so offset from the header.
        root.getLocationInWindow(out);
        out[0] += row.getLeft();
        out[1] += row.getTop();
    }

    @Override
    boolean setEdges(Rect blocker) {
        int width = row.getWidth(), margin = row.dp(3);
        int left = Math.max(row.dp(1), root.getPaddingLeft());
        int right = width - Math.max(row.dp(1), root.getPaddingRight());
        int cutLeft = width / 2, cutRight = width / 2;

        WindowInsets insets = root.getRootWindowInsets();
        DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
        if (cutout != null && !cutout.getBoundingRectTop().isEmpty()) {
            cut.set(cutout.getBoundingRectTop());
            root.getLocationOnScreen(other);
            int rowLeft = other[0] + row.getLeft();
            int rowTop = other[1] + row.getTop();
            // Only reserve the camera gap when the row actually shares rows of pixels with it.
            if (cut.bottom > rowTop && cut.top < rowTop + row.getHeight()) {
                cutLeft = Math.max(left, cut.left - rowLeft - margin);
                cutRight = Math.min(right, cut.right - rowLeft + margin);
            }
        }
        if (!blocker.isEmpty() && blocker.left >= width / 2) {
            right = Math.min(right, blocker.left - margin);
        }
        if (right <= left) return false;
        cutLeft = Math.min(Math.max(cutLeft, left), right);
        cutRight = Math.min(Math.max(cutRight, cutLeft), right);
        row.setEdges(new ClassicRow.Edges(left, cutLeft, cutRight, right, 0, 0));
        return true;
    }

    @Override
    void collectAvoidance(Rect bounds) {
        bounds.setEmpty();
        if (privacyChip != null && privacyChip.isShown()) unionVisible(bounds, privacy);
    }

    @Override
    boolean panel() {
        return true;
    }
}
