package dev.cybr47.iossb.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;

import dev.cybr47.iossb.core.IosGlyphs;

import java.util.function.IntConsumer;

/**
 * Floating bottom tab bar in the style of One UI 8's floating navigation: a pill on the card
 * colour with a hairline outline, and a tone-on-tone highlight that slides between tabs.
 */
final class TabBar extends LinearLayout {
    static final int STATUS_BAR = 0, ONEBAT = 1, NOTIFICATIONS = 2;

    private final OneUi ui;
    private final Tab[] tabs;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pill = new RectF();
    private int selected = -1;
    private float highlightPosition = -1;
    private ValueAnimator animator;

    TabBar(OneUi ui, IntConsumer onSelect) {
        super(ui.context);
        this.ui = ui;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setWillNotDraw(false);
        int pad = ui.dp(5);
        setPadding(pad, pad, pad, pad);
        fill.setColor(ui.dark ? 0xff252528 : ui.card);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1, ui.dp(.5f)));
        stroke.setColor(ui.dark ? 0x33fcfcff : 0x14010102);
        highlight.setColor(ui.toneOnTone);
        setElevation(ui.dp(8));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            }
        });
        tabs = new Tab[] {
                new Tab(ui, STATUS_BAR, "Status bar"),
                new Tab(ui, ONEBAT, "OneBat"),
                new Tab(ui, NOTIFICATIONS, "Notifications"),
        };
        for (Tab tab : tabs) {
            tab.setOnClickListener(view -> {
                select(tab.index);
                onSelect.accept(tab.index);
            });
            addView(tab, new LayoutParams(ui.dp(104), ui.dp(54)));
        }
    }

    void select(int index) {
        if (selected == index) return;
        selected = index;
        for (Tab tab : tabs) tab.setSelected(tab.index == index);
        if (animator != null) animator.cancel();
        if (highlightPosition < 0 || !isLaidOut()) {
            highlightPosition = index;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(highlightPosition, index);
        animator.setDuration(300);
        animator.setInterpolator(OneUi.EASE);
        animator.addUpdateListener(a -> {
            highlightPosition = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float h = getHeight(), r = h / 2f, half = stroke.getStrokeWidth() / 2f;
        canvas.drawRoundRect(0, 0, getWidth(), h, r, r, fill);
        canvas.drawRoundRect(half, half, getWidth() - half, h - half, r - half, r - half, stroke);
        if (highlightPosition >= 0 && tabs.length > 0) {
            View first = tabs[0];
            float left = first.getLeft() + first.getWidth() * highlightPosition;
            pill.set(left, first.getTop(), left + first.getWidth(), first.getBottom());
            float pr = pill.height() / 2f;
            canvas.drawRoundRect(pill, pr, pr, highlight);
        }
    }

    private static final class Tab extends View {
        final int index;
        private final OneUi ui;
        private final String label;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bell = new Path();
        private final IosGlyphs glyphs = new IosGlyphs();

        Tab(OneUi ui, int index, String label) {
            super(ui.context);
            this.ui = ui;
            this.index = index;
            this.label = label;
            setContentDescription(label);
            // Drawn by the CPU, for smooth icon edges; only drawn again when the selection changes.
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            setClickable(true);
            setFocusable(true);
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11.5f,
                    getResources().getDisplayMetrics()));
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
            int color = isSelected() ? ui.text : ui.secondary;
            float icon = 20 * d, iconCenter = h * .4f;
            if (index == STATUS_BAR) {
                // The fan is 16 dp tall and 22 dp wide, the visual weight of the 20 dp bell.
                float scale = IosGlyphs.wifiScale(icon * .8f);
                glyphs.wifi(canvas, (w - IosGlyphs.wifiWidth(scale)) / 2f, iconCenter, scale, color, 3, false);
            } else if (index == ONEBAT) {
                drawBattery(canvas, w / 2f, iconCenter, icon, color);
            } else {
                drawBell(canvas, w / 2f, iconCenter, icon, color);
            }
            labelPaint.setColor(color);
            labelPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, isSelected() ? 600 : 400, false));
            canvas.drawText(label, w / 2f, h - 9 * d, labelPaint);
        }

        /** A standing battery: outlined body, a small cap and a fill rising from the bottom. */
        private void drawBattery(Canvas canvas, float cx, float cy, float size, int color) {
            float bodyW = size * .52f, bodyH = size * .88f, stroke = size * .1f;
            float left = cx - bodyW / 2f, top = cy - size / 2f + size * .12f;
            paint.setColor(color);
            canvas.drawRoundRect(cx - bodyW * .22f, cy - size / 2f, cx + bodyW * .22f, top + stroke,
                    stroke / 2f, stroke / 2f, paint);
            bell.reset();
            bell.addRoundRect(left, top, left + bodyW, top + bodyH, size * .14f, size * .14f, Path.Direction.CW);
            bell.addRoundRect(left + stroke, top + stroke, left + bodyW - stroke, top + bodyH - stroke,
                    size * .08f, size * .08f, Path.Direction.CCW);
            canvas.drawPath(bell, paint);
            float inset = stroke * 1.9f;
            canvas.drawRoundRect(left + inset, top + bodyH * .45f, left + bodyW - inset, top + bodyH - inset,
                    size * .04f, size * .04f, paint);
        }

        /**
         * iOS-style filled bell (SF Symbols "bell.fill"): domed body with straight flanks that
         * flare into a rounded rim, a nub on top and a half-round clapper under the rim.
         */
        private void drawBell(Canvas canvas, float cx, float cy, float size, int color) {
            float s = size, top = cy - s * .5f;
            float l = cx - s * .5f;
            bell.reset();
            // Nub.
            bell.addCircle(cx, top + s * .07f, s * .075f, Path.Direction.CW);
            // Body, traced clockwise from the crown.
            bell.moveTo(cx, top + s * .1f);
            bell.cubicTo(l + s * .74f, top + s * .1f, l + s * .82f, top + s * .26f, l + s * .82f, top + s * .44f);
            bell.lineTo(l + s * .82f, top + s * .6f);
            bell.cubicTo(l + s * .82f, top + s * .67f, l + s * .88f, top + s * .71f, l + s * .93f, top + s * .75f);
            bell.cubicTo(l + s * .97f, top + s * .78f, l + s * .96f, top + s * .82f, l + s * .9f, top + s * .82f);
            bell.lineTo(l + s * .1f, top + s * .82f);
            bell.cubicTo(l + s * .04f, top + s * .82f, l + s * .03f, top + s * .78f, l + s * .07f, top + s * .75f);
            bell.cubicTo(l + s * .12f, top + s * .71f, l + s * .18f, top + s * .67f, l + s * .18f, top + s * .6f);
            bell.lineTo(l + s * .18f, top + s * .44f);
            bell.cubicTo(l + s * .18f, top + s * .26f, l + s * .26f, top + s * .1f, cx, top + s * .1f);
            bell.close();
            // Clapper: lower half of a disc just under the rim.
            float cr = s * .13f, clapperTop = top + s * .86f;
            bell.moveTo(cx - cr, clapperTop);
            bell.lineTo(cx + cr, clapperTop);
            bell.arcTo(cx - cr, clapperTop - cr, cx + cr, clapperTop + cr, 0, 180, false);
            bell.close();
            paint.setColor(color);
            canvas.drawPath(bell, paint);
        }
    }
}
