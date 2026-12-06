package dev.cybr47.iossb.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;

import dev.cybr47.iossb.core.ContinuousCorners;
import dev.cybr47.iossb.core.IosGlyphs;

import java.util.function.IntConsumer;

/** Floating pill-shaped tab bar at the bottom of the settings app. */
final class TabBar extends LinearLayout {
    static final int STATUS_BAR = 0, NOTIFICATIONS = 1;

    private final Tab[] tabs;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private int selected = -1;

    TabBar(Context context, int surface, int accent, int inactive, IntConsumer onSelect) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setWillNotDraw(false);
        int pad = dp(6);
        setPadding(pad, pad, pad, pad);
        fill.setColor(surface);
        setElevation(dp(10));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            }
        });
        tabs = new Tab[] {
                new Tab(context, STATUS_BAR, "Status bar", accent, inactive),
                new Tab(context, NOTIFICATIONS, "Notifications", accent, inactive),
        };
        for (Tab tab : tabs) {
            tab.setOnClickListener(view -> {
                select(tab.index);
                onSelect.accept(tab.index);
            });
            addView(tab, new LayoutParams(dp(76), dp(48)));
        }
    }

    void select(int index) {
        if (selected == index) return;
        selected = index;
        for (Tab tab : tabs) tab.setSelected(tab.index == index);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        shape.reset();
        shape.addRoundRect(0, 0, getWidth(), getHeight(), getHeight() / 2f, getHeight() / 2f, Path.Direction.CW);
        canvas.drawPath(shape, fill);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Tab extends View {
        final int index;
        private final int accent, inactive;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bubble = new Path();
        private final IosGlyphs glyphs = new IosGlyphs();

        Tab(Context context, int index, String label, int accent, int inactive) {
            super(context);
            this.index = index;
            this.accent = accent;
            this.inactive = inactive;
            setContentDescription(label);
            setClickable(true);
            setFocusable(true);
        }

        @Override
        public void setSelected(boolean selected) {
            super.setSelected(selected);
            setStateDescription(selected ? "Selected" : null);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
            if (isSelected()) {
                // Highlight pill behind the active tab.
                paint.setColor(accent);
                paint.setAlpha(40);
                canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
            }
            int color = isSelected() ? accent : inactive;
            float icon = 20 * d;
            if (index == STATUS_BAR) {
                float width = IosGlyphs.wifiWidth(icon * .8f);
                glyphs.wifi(canvas, (w - width) / 2f, h / 2f, icon * .8f, color, 3, false);
            } else {
                // Speech bubble: continuous-corner body with a tail at the lower left.
                float left = (w - icon * 1.1f) / 2f, top = (h - icon) / 2f;
                float right = left + icon * 1.1f, bottom = top + icon * .78f;
                ContinuousCorners.set(bubble, left, top, right, bottom, icon * .36f, icon * .36f,
                        ContinuousCorners.IOS_SMOOTHING);
                bubble.moveTo(left + icon * .2f, bottom - icon * .12f);
                bubble.lineTo(left + icon * .1f, top + icon);
                bubble.lineTo(left + icon * .5f, bottom - icon * .05f);
                bubble.close();
                paint.setColor(color);
                paint.setAlpha(Color.alpha(color));
                canvas.drawPath(bubble, paint);
            }
        }
    }
}
