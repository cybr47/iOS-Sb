package dev.cybr47.iossb.ui;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * One UI's sub-tabs inside a card: a rounded track with one pill per tab, the selected one filled
 * and in bold. Tapping a tab reports its index.
 */
final class SegmentedTabs extends LinearLayout {
    private final OneUi ui;
    private final TextView[] tabs;
    private final GradientDrawable[] fills;
    private int selected = -1;

    SegmentedTabs(OneUi ui, String[] labels, IntConsumer picked) {
        super(ui.context);
        this.ui = ui;
        int pad = ui.dp(3);
        setPadding(pad, pad, pad, pad);
        setBackground(ui.rounded(ui.inset, 22));
        tabs = new TextView[labels.length];
        fills = new GradientDrawable[labels.length];
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView tab = ui.text(labels[i], 15, ui.secondary, 500);
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(ui.dp(40));
            tab.setPadding(ui.dp(8), 0, ui.dp(8), 0);
            fills[i] = ui.rounded(0, 19);
            tab.setBackground(new RippleDrawable(ColorStateList.valueOf(ui.ripple), fills[i],
                    ui.rounded(0xff000000, 19)));
            tab.setClickable(true);
            tab.setFocusable(true);
            tab.setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(android.view.View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName("android.widget.TabWidget$Tab");
                    info.setSelected(index == selected);
                    info.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(
                            0, 1, index, 1, false, index == selected));
                }
            });
            tab.setOnClickListener(view -> {
                if (index == selected) return;
                select(index);
                picked.accept(index);
            });
            tabs[i] = tab;
            addView(tab, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    /** Shows {@code index} as the selected tab, without reporting it. */
    void select(int index) {
        if (index == selected) return;
        selected = index;
        for (int i = 0; i < tabs.length; i++) {
            boolean on = i == index;
            fills[i].setColor(on ? (ui.dark ? 0xff3a3a3d : 0xffffffff) : 0);
            tabs[i].setTextColor(on ? ui.text : ui.secondary);
            tabs[i].setTypeface(Typeface.create(Typeface.SANS_SERIF, on ? 600 : 500, false));
            tabs[i].setSelected(on);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(1, tabs.length, false));
    }
}
