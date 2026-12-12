package dev.cybr47.iossb.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.util.SparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import dev.cybr47.iossb.core.StatusSymbol;
import dev.cybr47.iossb.core.SymbolDrawable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Shows iOS drawings in some of One UI's own status icon views. It adds no hooks: One UI still
 * creates, orders, shows, hides and describes every icon, and this only changes the drawable an
 * icon view currently holds.
 *
 * <p>Rules that keep it safe:
 * <ul>
 * <li>An icon is touched only when its view is exactly One UI's {@code StatusBarIconView} and its
 * {@code StatusBarIcon} names one of the SystemUI drawables listed in {@link StatusSymbol}.
 * Everything else, including hotspot, sound mode, Do Not Disturb, location and the privacy
 * indicators, is left as it is.</li>
 * <li>The replacement has the same size as Samsung's drawable, so nothing is laid out again.</li>
 * <li>Samsung's drawable is kept and put back when the module is switched off, the bar goes away
 * or anything fails. A failing icon is given up on its own; the others stay.</li>
 * </ul>
 *
 * <p>{@link #apply} runs in the bar's existing pre-draw callback, because One UI replaces an
 * icon's drawable without any layout pass. For an icon that has not changed it is one map lookup
 * and one comparison, with no allocation and no reflection.
 */
final class SystemIcons {
    private final SystemUiRuntime runtime;
    private final ViewGroup container;
    private final Class<?> iconView;
    private final Field statusBarIcon, icon;
    /** The header draws a separate blurred shadow under each icon; null in the home bar. */
    private final Shadow shadow;
    private final String systemUi;
    private final SparseArray<StatusSymbol> symbols = new SparseArray<>();
    private final Set<StatusSymbol> failed = EnumSet.noneOf(StatusSymbol.class);
    private final IdentityHashMap<ImageView, Slot> slots = new IdentityHashMap<>();
    private boolean stopped;

    /** What an icon view held when it was last looked at. */
    private static final class Slot {
        /** The drawable left in the view: ours, or Samsung's when there is no counterpart. */
        Drawable current;
        /** Samsung's drawable while ours is shown, otherwise null. */
        Drawable original;
    }

    /** Null when this SystemUI does not have the expected classes; One UI's icons then stay. */
    static SystemIcons create(SystemUiRuntime runtime, ViewGroup container, boolean header) {
        try {
            SystemIcons icons = new SystemIcons(runtime, container, header);
            return icons.symbols.size() == 0 ? null : icons;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            runtime.problem("Keeping One UI's system icons", error);
            return null;
        }
    }

    private SystemIcons(SystemUiRuntime runtime, ViewGroup container, boolean header)
            throws ReflectiveOperationException {
        this.runtime = runtime;
        this.container = container;
        iconView = runtime.symbols.type(SamsungSymbols.ICON_VIEW);
        if (!ImageView.class.isAssignableFrom(iconView)) throw new ClassCastException(iconView.getName());
        statusBarIcon = runtime.symbols.field(SamsungSymbols.ICON_VIEW, "mIcon");
        icon = SamsungSymbols.field(statusBarIcon.getType(), "icon");
        if (icon.getType() != Icon.class) throw new ClassCastException(icon.getType().getName());
        shadow = header ? new Shadow(runtime.symbols) : null;
        systemUi = container.getContext().getPackageName();
        Resources resources = container.getResources();
        for (StatusSymbol symbol : StatusSymbol.values()) {
            for (String name : symbol.resources()) {
                int id = resources.getIdentifier(name, "drawable", systemUi);
                if (id != 0) symbols.put(id, symbol);
            }
        }
    }

    /** Runs before each frame of the bar. An unexpected error ends only this feature. */
    void apply() {
        if (stopped) return;
        try {
            check();
        } catch (RuntimeException | LinkageError error) {
            stopped = true;
            restore();
            runtime.problem("Keeping One UI's system icons", error);
        }
    }

    private void check() {
        int count = container.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            if (child.getClass() != iconView || child.getVisibility() != View.VISIBLE) continue;
            ImageView view = (ImageView) child;
            Slot slot = slots.get(view);
            if (slot == null || slot.current != view.getDrawable()) changed(view, slot);
        }
    }

    /** One UI gave {@code view} another drawable. */
    private void changed(ImageView view, Slot slot) {
        if (slot == null) {
            forgetRemoved();
            slots.put(view, slot = new Slot());
        }
        Drawable original = view.getDrawable();
        slot.current = original;
        slot.original = null;
        if (original == null) return;
        StatusSymbol symbol = null;
        try {
            symbol = symbol(view);
            if (symbol == null || failed.contains(symbol)) return;
            int width = original.getIntrinsicWidth(), height = original.getIntrinsicHeight();
            if (width <= 0 || height <= 0) return;
            SymbolDrawable replacement = new SymbolDrawable(symbol, width, height,
                    view.getResources().getDisplayMetrics().density);
            slot.original = original;
            slot.current = replacement;
            view.setImageDrawable(replacement);
            if (shadow != null) shadow.follow(view, replacement.copy());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (symbol != null) failed.add(symbol);
            restore(view, slot);
            runtime.problem("Keeping One UI's icon for " + symbol, error);
        }
    }

    /** The counterpart of the icon a view shows, or null. Only reads Samsung's objects. */
    private StatusSymbol symbol(ImageView view) throws IllegalAccessException {
        Object holder = statusBarIcon.get(view);
        if (holder == null || !(icon.get(holder) instanceof Icon source)
                || source.getType() != Icon.TYPE_RESOURCE || !systemUi.equals(source.getResPackage())) {
            return null;
        }
        return symbols.get(source.getResId());
    }

    /** Puts every Samsung drawable back. */
    void restore() {
        for (Map.Entry<ImageView, Slot> entry : slots.entrySet()) restore(entry.getKey(), entry.getValue());
        slots.clear();
    }

    private void restore(ImageView view, Slot slot) {
        Drawable original = slot.original;
        if (original == null) return;
        try {
            // Anything else in the view is newer than the swap and already Samsung's own.
            if (view.getDrawable() == slot.current) {
                view.setImageDrawable(original);
                if (shadow != null) shadow.follow(view, original);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            runtime.problem("Unable to restore One UI's icon", error);
        }
        slot.current = original;
        slot.original = null;
    }

    /** Icon views One UI took out of the bar get their drawable back and are no longer held. */
    private void forgetRemoved() {
        for (Iterator<Map.Entry<ImageView, Slot>> it = slots.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<ImageView, Slot> entry = it.next();
            if (entry.getKey().getParent() == container) continue;
            restore(entry.getKey(), entry.getValue());
            it.remove();
        }
    }

    /**
     * {@code StatusBarIconView} builds its shadow from the drawable it had when One UI set the
     * icon or laid the view out. After a swap it is built again the same way, so the shadow has
     * the shape of the icon above it.
     */
    private static final class Shadow {
        private final Field drawable, shadowOnly;
        private final Constructor<?> constructor;

        Shadow(SamsungSymbols symbols) throws ReflectiveOperationException {
            drawable = symbols.field(SamsungSymbols.ICON_VIEW, "mDoubleShadowIconDrawable");
            shadowOnly = symbols.field(SamsungSymbols.ICON_SHADOW, "drawShadowOnly");
            constructor = symbols.type(SamsungSymbols.ICON_SHADOW)
                    .getDeclaredConstructor(Drawable.class, Context.class, int.class, int.class);
            constructor.setAccessible(true);
        }

        void follow(ImageView view, Drawable shape) throws ReflectiveOperationException {
            if (drawable.get(view) == null) return;
            Object value = constructor.newInstance(shape, view.getContext(), view.getWidth(), view.getHeight());
            shadowOnly.setBoolean(value, true);
            drawable.set(view, value);
            view.invalidate();
        }
    }
}
