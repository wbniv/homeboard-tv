package com.gathin.tvhome;

import android.view.View;
import android.widget.LinearLayout;
import java.util.List;

/**
 * The buttons under a panel on the TV. A few short ones share one row equally; otherwise each is as wide as its words and the
 * next row starts when one is full, so no label is cut (docs/plans/2026-12-19-prefer-homeboard-pairing/tv-phones.html).
 */
final class PanelButtons {
    private PanelButtons() { }

    static void add(LinearLayout panel, List<? extends View> buttons, int width, int height, int padding, int gap) {
        boolean equal = buttons.size() <= 4;
        int unlimited = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        for (View button : buttons) {
            button.setPadding(padding, button.getPaddingTop(), padding, button.getPaddingBottom());
            button.measure(unlimited, unlimited);
            if (button.getMeasuredWidth() > width / buttons.size()) equal = false;
        }
        LinearLayout row = null;
        int used = 0;
        for (View button : buttons) {
            int wide = Math.min(button.getMeasuredWidth(), width);
            if (row == null || !equal && used + wide > width) {
                LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, -2);
                if (row != null) line.topMargin = gap;
                row = new LinearLayout(panel.getContext()); panel.addView(row, line); used = 0;
            }
            LinearLayout.LayoutParams place = equal ? new LinearLayout.LayoutParams(0, height, 1) : new LinearLayout.LayoutParams(wide, height);
            if (!equal) place.setMarginEnd(gap);
            row.addView(button, place); used += wide + gap;
        }
    }
}
