package dev.cybr47.iossb.hook;

import android.view.View;
import android.view.ViewGroup;

import dev.cybr47.iossb.core.BarGeometry;
import dev.cybr47.iossb.core.ClassicRow;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

final class NotificationStrip {
    private final ViewGroup source;
    private final ClassicRow row;
    private final Field states, visibleState, hidden, firstState, firstOverflow, showingOverflow;
    private final Method setX, isVisible, isBlocked;
    private final ArrayList<View> eligible = new ArrayList<>();
    private final ArrayList<Object> eligibleStates = new ArrayList<>();
    private final IdentityHashMap<View, Integer> accessibility = new IdentityHashMap<>();
    private boolean moving;

    NotificationStrip(SamsungSymbols symbols, ViewGroup source, ClassicRow row)
            throws ReflectiveOperationException {
        this.source = source;
        this.row = row;
        String iconState = SamsungSymbols.NOTIFICATIONS + "$IconState";
        String viewState = SamsungSymbols.SYS + "statusbar.notification.stack.ViewState";
        states = symbols.field(SamsungSymbols.NOTIFICATIONS, "mIconStates");
        visibleState = symbols.field(iconState, "visibleState");
        hidden = symbols.field(viewState, "hidden");
        firstState = symbols.field(SamsungSymbols.NOTIFICATIONS, "mFirstVisibleIconState");
        firstOverflow = symbols.field(SamsungSymbols.NOTIFICATIONS, "mFirstOverflowIndex");
        showingOverflow = symbols.field(SamsungSymbols.NOTIFICATIONS, "mIsShowingOverflowDot");
        setX = symbols.method(viewState, "setXTranslation", float.class);
        isVisible = symbols.method(SamsungSymbols.STATUS_ICON, "isIconVisible");
        isBlocked = symbols.method(SamsungSymbols.STATUS_ICON, "isIconBlocked");
    }

    ViewGroup source() {
        return source;
    }

    void setMoving(boolean moving) {
        this.moving = moving;
        if (!moving) {
            accessibility.forEach(View::setImportantForAccessibility);
            accessibility.clear();
            eligible.clear();
            eligibleStates.clear();
            row.setNotificationCount(0);
        }
        source.requestLayout();
    }

    void constrain() throws ReflectiveOperationException {
        if (!moving) return;
        Map<?, ?> currentStates = (Map<?, ?>) states.get(source);
        eligible.clear();
        eligibleStates.clear();
        for (int i = 0; i < source.getChildCount(); i++) {
            View view = source.getChildAt(i);
            Object state = currentStates.get(view);
            if (state == null) continue;
            visibleState.setInt(state, 2);
            if (!isVisible.getDeclaringClass().isInstance(view)
                    || !Boolean.TRUE.equals(isVisible.invoke(view)) || Boolean.TRUE.equals(isBlocked.invoke(view))) {
                continue;
            }
            eligible.add(view);
            eligibleStates.add(state);
        }
        BarGeometry.Notifications layout = row.notifications(eligible.size());
        accessibility.keySet().removeIf(view -> view.getParent() != source);
        for (int i = 0; i < eligible.size(); i++) {
            Object state = eligibleStates.get(i);
            View icon = eligible.get(i);
            boolean shown = i < layout.count();
            if (shown) {
                hidden.setBoolean(state, false);
                visibleState.setInt(state, 0);
                float x = i * layout.step() + (layout.step() - icon.getWidth()) / 2f;
                setX.invoke(state, x);
            }
            accessibility.putIfAbsent(icon, icon.getImportantForAccessibility());
            icon.setImportantForAccessibility(shown ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    : View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        firstState.set(source, layout.count() == 0 ? null : eligibleStates.get(0));
        firstOverflow.setInt(source, layout.overflow() ? layout.count() : -1);
        showingOverflow.setBoolean(source, layout.overflow());
        row.setNotificationCount(eligible.size());
    }
}
