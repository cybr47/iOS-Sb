package dev.cybr47.iossb.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Checkable;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;

/**
 * One UI look for the settings app, built on framework widgets. Colours and sizes follow
 * Samsung's SESL tokens (tribalfs/sesl-androidx): 26 dp rounded list cards, 13 sp bold
 * subheaders, 17 sp list titles, the 32 x 20 dp switch, the 3 dp seek bar track that
 * thickens while dragged, and 26 dp popup menus.
 */
final class OneUi {
    /** SESL basic_token_primary_50, the One UI blue in both themes. */
    static final int PRIMARY = 0xff387aff;
    /** One UI's standard easing (sesl "sine in out 80"). */
    static final PathInterpolator EASE = new PathInterpolator(.33f, 0f, .2f, 1f);

    final Context context;
    final boolean dark;
    /** Window colour behind cards (sesl_round_and_bgcolor). */
    final int page;
    /** List card colour (sesl_background_color). */
    final int card;
    /** Fill of a group set into a card, such as the controls of a picked icon. */
    final int inset;
    /** Popup menu colour (basic_token_sys_surface_bright). */
    final int popup;
    final int text, secondary, accent, divider, trackOff, thumb, toneOnTone, ripple;

    OneUi(Context context, boolean dark) {
        this.context = context;
        this.dark = dark;
        page = dark ? 0xff010102 : 0xfff3f3f5;
        card = dark ? 0xff17171a : 0xfffcfcff;
        inset = dark ? 0xff252528 : 0xfff3f3f5;
        popup = dark ? 0xff252528 : 0xfffcfcff;
        text = dark ? 0xfffcfcff : 0xff010102;
        secondary = dark ? 0xffa3a3a7 : 0xff848487;
        accent = PRIMARY;
        divider = dark ? 0xff3a3a3d : 0xffe4e4e7;
        trackOff = dark ? 0xff636368 : 0xffa3a3a7;
        thumb = 0xfffcfcff;
        toneOnTone = dark ? 0x26fcfcff : 0x1a17171a;
        ripple = dark ? 0x33ffffff : 0x1a000000;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    TextView text(CharSequence value, float sp, int color, int weight) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        return view;
    }

    GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    /** Pressed-state ripple bounded by the row; cards clip it to their rounded corners. */
    Drawable rowRipple() {
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, rounded(0xff000000, 0));
    }

    /**
     * Round tone-on-tone step button (One UI's stepper style) showing {@code symbol}, used
     * beside fine-step sliders.
     */
    TextView stepButton(String symbol, String description) {
        TextView button = text(symbol, 22, accent, 500);
        button.setGravity(android.view.Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.OVAL);
        fill.setColor(toneOnTone);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xff000000);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), fill, mask));
        return button;
    }

    // ---- Page structure ----------------------------------------------------------------------

    /** Bold 13 sp list subheader above a card (Widget.AppCompat.TextView.ListSeparator). */
    TextView subheader(String label) {
        TextView view = text(label, 13, secondary, 700);
        view.setAccessibilityHeading(true);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(dp(20), dp(16), dp(20), dp(8));
        return view;
    }

    /** Rounded list card with hairline dividers between its rows. */
    LinearLayout card() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(this.card, 26));
        card.setClipToOutline(true);
        GradientDrawable line = new GradientDrawable();
        line.setColor(divider);
        line.setSize(0, Math.max(1, dp(.5f)));
        card.setDividerDrawable(new InsetDrawable(line, dp(20), 0, dp(20), 0));
        card.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        return card;
    }

    /** Help text under a card, aligned with the row text (Preference.Caption). */
    TextView caption(String value) {
        TextView view = text(value, 13, secondary, 400);
        view.setPadding(dp(20), dp(10), dp(20), 0);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private LinearLayout rowLayout() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(20), dp(14), dp(20), dp(14));
        // Seek bar thumbs reach into the padding at either end of their track.
        row.setClipToPadding(false);
        return row;
    }

    /** List title, 17 sp (sesl_list_primary_text_size). */
    TextView title(String value) {
        return text(value, 17, text, 400);
    }

    /** List summary, 14 sp in the secondary colour. */
    TextView summary(String value) {
        TextView view = text(value, 14, secondary, 400);
        view.setPadding(0, dp(2), 0, 0);
        return view;
    }

    /** Tappable row that runs an action, like a One UI preference without a widget. */
    View action(String label, Runnable action) {
        LinearLayout row = rowLayout();
        row.addView(title(label));
        row.setBackground(rowRipple());
        row.setFocusable(true);
        row.setClickable(true);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        row.setOnClickListener(view -> action.run());
        return row;
    }

    /** Non-interactive block with optional heading, for value read-outs and sliders. */
    LinearLayout block(String heading) {
        LinearLayout row = rowLayout();
        if (heading != null) row.addView(title(heading));
        return row;
    }

    // ---- Switch ------------------------------------------------------------------------------

    SwitchRow switchRow(String label, String summary, Consumer<Boolean> changed) {
        return new SwitchRow(this, label, summary, changed);
    }

    /** Whole-row switch preference: tapping anywhere toggles the One UI switch at the end. */
    static final class SwitchRow extends LinearLayout implements Checkable {
        private final Toggle toggle;
        private final Consumer<Boolean> changed;
        private boolean checked;

        SwitchRow(OneUi ui, String label, String summary, Consumer<Boolean> changed) {
            super(ui.context);
            this.changed = changed;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(ui.dp(60));
            setPadding(ui.dp(20), ui.dp(14), ui.dp(20), ui.dp(14));
            setBackground(ui.rowRipple());
            setFocusable(true);
            setClickable(true);
            LinearLayout texts = new LinearLayout(ui.context);
            texts.setOrientation(VERTICAL);
            texts.addView(ui.title(label));
            if (summary != null) texts.addView(ui.summary(summary));
            LayoutParams textParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            textParams.setMarginEnd(ui.dp(16));
            addView(texts, textParams);
            toggle = new Toggle(ui);
            addView(toggle, new LayoutParams(ui.dp(32), ui.dp(20)));
            setOnClickListener(view -> {
                setChecked(!checked);
                changed.accept(checked);
            });
        }

        @Override
        public void setChecked(boolean value) {
            if (checked == value) return;
            checked = value;
            toggle.animateTo(value, isLaidOut() && isShown());
            refreshDrawableState();
        }

        @Override
        public boolean isChecked() {
            return checked;
        }

        @Override
        public void toggle() {
            setChecked(!checked);
        }

        @SuppressWarnings("deprecation")
        private static void setLegacyChecked(AccessibilityNodeInfo info, boolean checked) {
            info.setChecked(checked);
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return Switch.class.getName();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            if (android.os.Build.VERSION.SDK_INT >= 36) {
                info.setChecked(checked ? AccessibilityNodeInfo.CHECKED_STATE_TRUE
                        : AccessibilityNodeInfo.CHECKED_STATE_FALSE);
            } else {
                setLegacyChecked(info, checked);
            }
        }
    }

    /** SESL switch: 32 x 20 dp pill track, 16 dp thumb, track colour cross-fades on toggle. */
    private static final class Toggle extends View {
        private final OneUi ui;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float position;
        private ValueAnimator animator;

        Toggle(OneUi ui) {
            super(ui.context);
            this.ui = ui;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setDuplicateParentStateEnabled(true);
        }

        void animateTo(boolean on, boolean animate) {
            if (animator != null) animator.cancel();
            float target = on ? 1f : 0f;
            if (!animate) {
                position = target;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(position, target);
            animator.setDuration(250);
            animator.setInterpolator(EASE);
            animator.addUpdateListener(a -> {
                position = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            paint.setColor(blend(ui.trackOff, ui.accent, position));
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            float inset = ui.dp(2), radius = r - inset;
            float cx = r + (w - 2 * r) * position;
            paint.setColor(ui.thumb);
            canvas.drawCircle(cx, r, radius, paint);
        }
    }

    static int blend(int from, int to, float t) {
        int a = Math.round(((from >>> 24) & 255) * (1 - t) + ((to >>> 24) & 255) * t);
        int r = Math.round(((from >> 16) & 255) * (1 - t) + ((to >> 16) & 255) * t);
        int g = Math.round(((from >> 8) & 255) * (1 - t) + ((to >> 8) & 255) * t);
        int b = Math.round((from & 255) * (1 - t) + (to & 255) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    // ---- Seek bar ----------------------------------------------------------------------------

    /**
     * SESL standard seek bar: a 3 dp track that grows to 13 dp while dragged, and a 13 dp ring
     * thumb with a 2 dp blue stroke.
     */
    SeekBar seekBar() {
        SeekBar bar = new SeekBar(context);
        int thin = dp(3), thick = dp(13);
        GradientDrawable background = new GradientDrawable();
        background.setColor(toneOnTone);
        background.setCornerRadius(dp(20));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(accent);
        fill.setCornerRadius(dp(20));
        LayerDrawable track = new LayerDrawable(new Drawable[] {
                background, new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        bar.setProgressDrawable(track);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(card);
        ring.setStroke(dp(2), accent);
        ring.setSize(dp(13), dp(13));
        bar.setThumb(ring);
        bar.setSplitTrack(false);
        bar.setBackground(null);
        bar.setMinHeight(thin);
        bar.setMaxHeight(thin);
        bar.setMinimumHeight(dp(36));
        bar.setPadding(dp(8), 0, dp(8), 0);
        bar.setThumbOffset(dp(6.5f));
        bar.setOnTouchListener(new View.OnTouchListener() {
            private ValueAnimator animator;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) animate(thick);
                else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) animate(thin);
                return false;
            }

            private void animate(int target) {
                if (animator != null) animator.cancel();
                animator = ValueAnimator.ofInt(bar.getMaxHeight(), target);
                animator.setDuration(target == thick ? 100 : 300);
                animator.setInterpolator(EASE);
                animator.addUpdateListener(a -> {
                    int height = (int) a.getAnimatedValue();
                    bar.setMinHeight(height);
                    bar.setMaxHeight(height);
                });
                animator.start();
            }
        });
        return bar;
    }

    // ---- Dropdown ----------------------------------------------------------------------------

    /**
     * One UI dropdown preference: title with the current value in blue underneath. Tapping it
     * opens a rounded popup menu with the checked entry in blue.
     */
    Spinner dropdown(String label, String[] entries) {
        Spinner spinner = new Spinner(context, Spinner.MODE_DROPDOWN);
        spinner.setBackground(rowRipple());
        spinner.setPadding(0, 0, 0, 0);
        spinner.setPopupBackgroundDrawable(rounded(popup, 26));
        spinner.setDropDownVerticalOffset(dp(4));
        spinner.setDropDownHorizontalOffset(dp(12));
        spinner.setDropDownWidth(ViewGroup.LayoutParams.WRAP_CONTENT);
        spinner.setContentDescription(label);
        spinner.setAdapter(new ArrayAdapter<>(context, 0, entries) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout row = rowLayout();
                row.addView(title(label));
                TextView value = summary(entries[position]);
                value.setTextColor(accent);
                row.addView(value);
                return row;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                boolean checked = position == spinner.getSelectedItemPosition();
                TextView item = text(entries[position], 17, checked ? accent : text, checked ? 600 : 400);
                item.setMinWidth(dp(168));
                item.setMinHeight(dp(52));
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(24), dp(12), dp(24), dp(12));
                item.setBackground(rowRipple());
                return item;
            }
        });
        return spinner;
    }
}
