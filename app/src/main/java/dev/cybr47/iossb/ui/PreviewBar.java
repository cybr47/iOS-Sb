package dev.cybr47.iossb.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;
import dev.cybr47.iossb.core.IosCluster;

/**
 * Settings preview of one bar. The right side is the real {@link IosCluster} used in System UI;
 * the clock and notification icons on the home preview are stand-ins for Samsung's own views.
 */
final class PreviewBar extends LinearLayout {
    private final boolean panel;
    private final IosCluster cluster;
    private final TextView clock;
    private final View notifications, gap;
    private final Paint camera = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    PreviewBar(Context context, boolean panel, int ink) {
        super(context);
        this.panel = panel;
        density = getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(12), 0, dp(12), 0);
        setWillNotDraw(false);
        camera.setColor(0xff000000);

        clock = new TextView(context);
        clock.setText("12:59");
        clock.setTextSize(14);
        clock.setTextColor(ink);
        clock.setTypeface(Typeface.create(IosCluster.SYSTEM_FONT, 600, false));
        clock.setIncludeFontPadding(false);
        gap = new View(context);
        notifications = new NotificationDots(context, ink);
        if (!panel) {
            addView(clock, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            addView(gap, new LayoutParams(0, 1));
            addView(notifications, new LayoutParams(dp(40), dp(14)));
        }
        addView(new View(context), new LayoutParams(0, 1, 1f));
        cluster = new IosCluster(context, panel);
        cluster.setTint(ink);
        addView(cluster, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
    }

    void setContent(BarSettings settings, BarState state) {
        cluster.setContent(settings, state);
        if (panel) {
            setAlpha(settings.enabled() ? 1f : .4f);
            return;
        }
        // Same as the hook: the clock's text size and a vertical shift, positive up.
        clock.setTextSize(14 * settings.factor(BarSettings.StatusIcon.CLOCK));
        clock.setTranslationY(-settings.offset(BarSettings.StatusIcon.CLOCK) * density);
        LayoutParams params = (LayoutParams) gap.getLayoutParams();
        int width = Math.round(settings.clockGap() * density);
        if (params.width != width) {
            params.width = width;
            gap.setLayoutParams(params);
        }
        setAlpha(settings.enabled() ? 1f : .4f);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        // Galaxy S25 punch-hole. The panel header sits below it, so only the home bar shows it.
        if (!panel) canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, dp(5), camera);
    }

    private int dp(float value) {
        return Math.round(value * density);
    }

    /** Three neutral notification icon placeholders. */
    private static final class NotificationDots extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        NotificationDots(Context context, int ink) {
            super(context);
            paint.setColor(ink);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f * context.getResources().getDisplayMetrics().density);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = getHeight() * .8f, step = getHeight() + getHeight() * .1f, y = getHeight() / 2f;
            for (int i = 0; i < 3; i++) {
                float x = i * step + size / 2f + 1;
                canvas.drawRoundRect(x - size / 2f, y - size / 2f, x + size / 2f, y + size / 2f,
                        size / 4f, size / 4f, paint);
            }
        }
    }
}
