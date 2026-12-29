// Zeepy Browser for Android, by Zeepy
package io.github.epp977ool.zeepy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small pieces every screen is made of. */
final class Ui {
    static final int BACK = 0xff15171c, BAR = 0xff1b1e25, CARD = 0xff262a33, TEXT = 0xffeceae4, DIM = 0xff9a9ca3;
    static final int[] COLOURS = {0xffffb454, 0xff7ab8ff, 0xff7edb93, 0xffff9ecf, 0xffc3a5ff, 0xffff8a7a};

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(Context c, int colour, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(c, r));
        return d;
    }

    static void press(View v, int colour, float r) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), colour == 0 ? null : round(v.getContext(), colour, r), round(v.getContext(), Color.WHITE, r)));
    }

    static TextView text(Context c, String s, float size, int colour) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(colour);
        return t;
    }

    static TextView button(Context c, String s, int back, int fore, Runnable go) {
        TextView t = text(c, s, 15, fore);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        press(t, back, 12);
        t.setOnClickListener(v -> go.run());
        return t;
    }

    /** A square symbol button, at least 48 dp so it is easy to hit. */
    static TextView icon(Context c, String s, String says, Runnable go) {
        TextView t = text(c, s, 20, TEXT);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(c, 48));
        t.setMinHeight(dp(c, 48));
        t.setContentDescription(says);
        press(t, 0, 24);
        t.setOnClickListener(v -> go.run());
        return t;
    }

    static TextView line(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams size(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }

    static LinearLayout.LayoutParams wide(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, top);
        return p;
    }

    static void ask(Activity a, String title, String body, String yes, Runnable go) {
        new AlertDialog.Builder(a).setTitle(title).setMessage(body).setPositiveButton(yes, (d, w) -> go.run()).setNegativeButton("Cancel", null).show();
    }

    private Ui() {}
}
