package dev.cybr47.iossb.ui;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import dev.cybr47.iossb.core.BarSettings.StatusIcon;

import java.util.List;
import java.util.function.Consumer;

/**
 * Three-column grid of status icons: each cell shows the icon above its name. The controls of the
 * selected icon open directly below its row, so they are next to the icon they change.
 */
final class IconPicker extends LinearLayout {
    private static final int COLUMNS = 3;

    private final OneUi ui;
    private final List<StatusIcon> icons;
    private final Cell[] cells;
    private final LinearLayout[] rows;

    /** @param heading title above the grid, or null for none */
    IconPicker(OneUi ui, String heading, List<StatusIcon> icons, Consumer<StatusIcon> picked) {
        super(ui.context);
        this.ui = ui;
        this.icons = icons;
        setOrientation(VERTICAL);
        setPadding(ui.dp(8), ui.dp(heading == null ? 8 : 14), ui.dp(8), ui.dp(8));
        if (heading != null) {
            TextView title = ui.title(heading);
            title.setAccessibilityHeading(true);
            title.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(8));
            addView(title);
        }
        cells = new Cell[icons.size()];
        rows = new LinearLayout[(icons.size() + COLUMNS - 1) / COLUMNS];
        for (int row = 0; row < rows.length; row++) {
            rows[row] = new LinearLayout(ui.context);
            // Cells of a row share the height of the tallest, so two-line names stay aligned.
            rows[row].setBaselineAligned(false);
            for (int column = 0; column < COLUMNS; column++) {
                int index = row * COLUMNS + column;
                View cell;
                if (index < icons.size()) {
                    StatusIcon icon = icons.get(index);
                    cell = cells[index] = new Cell(ui, icon);
                    cell.setOnClickListener(view -> picked.accept(icon));
                } else {
                    cell = new View(ui.context);
                }
                LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                int margin = ui.dp(3);
                params.setMargins(margin, margin, margin, margin);
                rows[row].addView(cell, params);
            }
            addView(rows[row], new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

    /**
     * Marks {@code selected} and puts {@code controls} under its row. Returns that row, or null
     * when the icon is not in this grid.
     */
    View select(StatusIcon selected, View controls) {
        for (Cell cell : cells) cell.setSelected(cell.icon == selected);
        int index = icons.indexOf(selected);
        if (index < 0) return null;
        View row = rows[index / COLUMNS];
        if (controls.getParent() != this || indexOfChild(controls) != indexOfChild(row) + 1) {
            if (controls.getParent() instanceof LinearLayout parent) parent.removeView(controls);
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(6));
            addView(controls, indexOfChild(row) + 1, params);
        }
        return row;
    }

    /** One icon with its name; the selected one has a blue outline and name on a light blue fill. */
    private static final class Cell extends LinearLayout {
        final StatusIcon icon;
        private final OneUi ui;
        private final TextView name;
        private final GradientDrawable fill;

        Cell(OneUi ui, StatusIcon icon) {
            super(ui.context);
            this.ui = ui;
            this.icon = icon;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setMinimumHeight(ui.dp(88));
            setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(10));
            fill = ui.rounded(0, 18);
            setBackground(new RippleDrawable(ColorStateList.valueOf(ui.ripple), fill, ui.rounded(0xff000000, 18)));
            setClickable(true);
            setFocusable(true);
            setContentDescription(icon.label);
            addView(new IconArt(ui.context, icon, ui.text), new LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(32)));
            name = ui.text(icon.label, 13, ui.text, 400);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.topMargin = ui.dp(6);
            addView(name, params);
        }

        @Override
        public void setSelected(boolean selected) {
            if (selected == isSelected()) return;
            super.setSelected(selected);
            fill.setColor(selected ? ui.accent & 0xffffff | (ui.dark ? 0x33000000 : 0x1a000000) : 0);
            fill.setStroke(selected ? ui.dp(1.5f) : 0, ui.accent);
            name.setTextColor(selected ? ui.accent : ui.text);
            name.setTypeface(Typeface.create(Typeface.SANS_SERIF, selected ? 600 : 400, false));
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName(Button.class.getName());
        }
    }
}
