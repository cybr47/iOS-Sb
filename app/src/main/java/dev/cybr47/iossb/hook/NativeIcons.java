package dev.cybr47.iossb.hook;

import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import dev.cybr47.iossb.core.ClassicRow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Set;

final class NativeIcons implements ClassicRow.Icons {
    private static final Set<String> CONNECTIVITY = Set.of("wifi", "mobile", "mobile2",
            "mobile_1", "mobile_2", "volte", "vowifi", "ims_volte", "ims_vowifi",
            "mobile_data", "network_speed", "bt_tether", "bluetooth_tether", "ethernet");
    private static final Set<String> CRITICAL = Set.of("airplane", "vpn", "secure_wifi", "location",
            "microphone", "camera", "screen_record", "screenrecord", "sensors_off",
            "satellite", "emergency", "knox_vpn", "managed_profile", "cast");
    private static final Comparator<Entry> PRIORITY = Comparator.comparing(Entry::critical).reversed();

    private final ViewGroup source;
    private final boolean panel;
    private final Class<?> iconType, mobileType, wifiType;
    private final Field ignoredSlots;
    private final Method getSlot, isVisible, isBlocked;
    private final ArrayList<Entry> ordered = new ArrayList<>();
    private final ArrayList<Entry> scratch = new ArrayList<>();
    private final IdentityHashMap<View, Entry> seen = new IdentityHashMap<>();

    NativeIcons(SamsungSymbols symbols, ViewGroup source, boolean panel)
            throws ReflectiveOperationException {
        this.source = source;
        this.panel = panel;
        iconType = symbols.type(SamsungSymbols.STATUS_ICON);
        mobileType = symbols.type(SamsungSymbols.SYS + "statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView");
        wifiType = symbols.type(SamsungSymbols.SYS + "statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView");
        ignoredSlots = symbols.field(SamsungSymbols.STATUS_ICONS, "mIgnoredSlots");
        getSlot = symbols.method(SamsungSymbols.STATUS_ICON, "getSlot");
        isVisible = symbols.method(SamsungSymbols.STATUS_ICON, "isIconVisible");
        isBlocked = symbols.method(SamsungSymbols.STATUS_ICON, "isIconBlocked");
    }

    ViewGroup source() {
        return source;
    }

    boolean refresh(boolean showStockAirplane) throws ReflectiveOperationException {
        Set<?> ignored = (Set<?>) ignoredSlots.get(source);
        scratch.clear();
        for (int index = 0; index < source.getChildCount(); index++) {
            View view = source.getChildAt(index);
            if (!iconType.isInstance(view) || mobileType.isInstance(view) || wifiType.isInstance(view)) continue;
            String slot = (String) getSlot.invoke(view);
            if (slot == null || ignored.contains(slot) || CONNECTIVITY.contains(slot)) continue;
            if (slot.equals("airplane") && !showStockAirplane) continue;
            boolean critical = CRITICAL.contains(slot);
            if ((!panel && !critical) || !Boolean.TRUE.equals(isVisible.invoke(view))
                    || Boolean.TRUE.equals(isBlocked.invoke(view))) continue;
            Drawable original = imageOf(view);
            Entry entry = seen.get(view);
            if (entry == null || entry.original != original) {
                Drawable.ConstantState originalState = original == null ? null : original.getConstantState();
                Drawable copy = originalState == null ? null
                        : originalState.newDrawable(view.getResources()).mutate();
                if (copy != null) {
                    copy.setLevel(original.getLevel());
                    copy.setState(original.getState());
                }
                entry = new Entry(view, original, copy, critical);
                seen.put(view, entry);
            }
            scratch.add(entry);
        }
        seen.keySet().removeIf(view -> view.getParent() != source);
        scratch.sort(PRIORITY);
        if (scratch.equals(ordered)) return false;
        ordered.clear();
        ordered.addAll(scratch);
        return true;
    }

    @Override
    public int count() {
        return ordered.size();
    }

    @Override
    public void draw(int index, Canvas canvas, float centerX, float centerY, int size, int tint) {
        Entry icon = ordered.get(index);
        if (icon.copy != null) {
            int width = Math.max(1, icon.copy.getIntrinsicWidth());
            int height = Math.max(1, icon.copy.getIntrinsicHeight());
            float scale = size / (float) Math.max(width, height);
            int drawWidth = Math.max(1, Math.round(width * scale));
            int drawHeight = Math.max(1, Math.round(height * scale));
            int x = Math.round(centerX - drawWidth / 2f), y = Math.round(centerY - drawHeight / 2f);
            icon.copy.setBounds(x, y, x + drawWidth, y + drawHeight);
            if (icon.tint != tint) {
                icon.tint = tint;
                icon.copy.setTint(tint);
            }
            icon.copy.draw(canvas);
            return;
        }
        View view = icon.view;
        if (view.getWidth() == 0 || view.getHeight() == 0) return;
        int saved = canvas.save();
        float scale = size / (float) Math.max(view.getWidth(), view.getHeight());
        try {
            canvas.translate(centerX, centerY);
            canvas.scale(scale, scale);
            canvas.translate(-view.getWidth() / 2f, -view.getHeight() / 2f);
            view.draw(canvas);
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    private static Drawable imageOf(View view) {
        if (view instanceof ImageView image) return image.getDrawable();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE) continue;
                Drawable drawable = imageOf(child);
                if (drawable != null) return drawable;
            }
        }
        return null;
    }

    private static final class Entry {
        final View view;
        final Drawable original;
        final Drawable copy;
        final boolean critical;
        int tint;

        Entry(View view, Drawable original, Drawable copy, boolean critical) {
            this.view = view;
            this.original = original;
            this.copy = copy;
            this.critical = critical;
        }

        boolean critical() {
            return critical;
        }
    }
}
