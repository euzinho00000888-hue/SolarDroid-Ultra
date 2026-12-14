package com.mkapp.solardroid;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Visual do app: cores e peças prontas. */
public final class Ui {

    public static final int BG = 0xFF0F1117, SURFACE = 0xFF181B24, RAISED = 0xFF232836,
        TEXT = 0xFFE8EAF0, MUTED = 0xFF8B93A7, ACCENT = 0xFFFFB454, GREEN = 0xFF7BD88F,
        RED = 0xFFFF6B6B, BLUE = 0xFF6CB6FF;

    public interface Action { void run(int index); }
    public interface TextAction { void run(String text); }

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    public static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    public static TextView button(Context c, String label, int bg, int fg, final Runnable action) {
        TextView b = text(c, label, 13, fg);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(c, 40));
        b.setMinHeight(dp(c, 40));
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), round(c, bg, 10), null));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    public static TextView button(Context c, String label, Runnable action) {
        return button(c, label, RAISED, TEXT, action);
    }

    public static void add(LinearLayout row, View v, int gapDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.leftMargin = dp(row.getContext(), gapDp);
        row.addView(v, p);
    }

    public static LinearLayout column(Context c, int bg) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(bg);
        return l;
    }

    public static LinearLayout bar(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        l.setBackgroundColor(SURFACE);
        return l;
    }

    /** Linha de botões que rola de lado em telas estreitas. */
    public static HorizontalScrollView scrollRow(Context c, LinearLayout row) {
        HorizontalScrollView s = new HorizontalScrollView(c);
        s.setHorizontalScrollBarEnabled(false);
        s.setBackgroundColor(SURFACE);
        s.addView(row);
        return s;
    }

    public static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        return e;
    }

    public static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert);
    }

    public static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show();
    }

    public static void message(Context c, String title, String message) {
        dialog(c).setTitle(title).setMessage(message).setPositiveButton("OK", null).show();
    }

    public static void confirm(Context c, String title, String message, String ok, final Runnable action) {
        dialog(c).setTitle(title).setMessage(message)
            .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) { action.run(); }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    public static void choose(Context c, String title, String[] items, final Action action) {
        dialog(c).setTitle(title).setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) { action.run(which); }
        }).show();
    }

    public static void prompt(Activity a, String title, String hint, String value, final TextAction action) {
        final EditText e = input(a, hint, value);
        dialog(a).setTitle(title).setView(padded(a, e))
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) { action.run(e.getText().toString().trim()); }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    public static LinearLayout padded(Context c, View... views) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 22), dp(c, 8), dp(c, 22), 0);
        for (View v : views) l.addView(v);
        return l;
    }
}
