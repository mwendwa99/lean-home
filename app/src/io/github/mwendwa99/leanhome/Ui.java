package io.github.mwendwa99.leanhome;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The look of Lean Home's own screens (settings, Add apps): dark, with rounded buttons that turn white in focus. */
final class Ui {
    private Ui() {}

    static final int BG = Color.rgb(0x0B, 0x0D, 0x12), CARD = Color.rgb(0x1E, 0x24, 0x31);
    static final int TEXT = Color.rgb(0xE6, 0xEA, 0xF0), DIM = Color.rgb(0x8A, 0x94, 0xA3);

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Fonts.semibold(c) : Fonts.regular(c));
        return t;
    }

    /** A rounded button: dark at rest, white with dark text when the remote's focus is on it. */
    static Button button(Context c, String label, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(Fonts.semibold(c));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setPadding(dp(c, 28), dp(c, 12), dp(c, 28), dp(c, 12));
        b.setMinWidth(dp(c, 180));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, round(c, Color.WHITE));
        bg.addState(new int[] {}, round(c, CARD));
        b.setBackground(bg);
        b.setTextColor(new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {-android.R.attr.state_enabled}, {}},
                new int[] {BG, DIM, TEXT}));
        b.setOnClickListener(click);
        b.setFocusable(true);
        return b;
    }

    private static GradientDrawable round(Context c, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, 14));
        return d;
    }

    static LinearLayout.LayoutParams spaced(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = top;
        return p;
    }

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
