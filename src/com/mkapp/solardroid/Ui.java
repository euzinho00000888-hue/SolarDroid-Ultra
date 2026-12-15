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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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

    // ---------- ícones ----------

    /** Botão só com ícone (40 dp). */
    public static ImageView iconButton(Context c, int icon, int bg, int fg, final Runnable action) {
        ImageView b = new ImageView(c);
        b.setImageDrawable(Icons.of(c, icon, fg, 20));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setMinimumWidth(dp(c, 40));
        b.setMinimumHeight(dp(c, 40));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), round(c, bg, 10), null));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        return b;
    }

    public static ImageView iconButton(Context c, int icon, Runnable action) {
        return iconButton(c, icon, RAISED, TEXT, action);
    }

    /** Botão com ícone e texto. */
    public static TextView button(Context c, int icon, String label, int bg, int fg, Runnable action) {
        TextView b = button(c, label, bg, fg, action);
        withIcon(b, icon, fg, 18);
        return b;
    }

    public static TextView button(Context c, int icon, String label, Runnable action) {
        return button(c, icon, label, RAISED, TEXT, action);
    }

    /** Coloca um ícone à esquerda do texto. */
    public static TextView withIcon(TextView t, int icon, int color, int sizeDp) {
        Context c = t.getContext();
        t.setCompoundDrawables(Icons.of(c, icon, color, sizeDp), null, null, null);
        t.setCompoundDrawablePadding(dp(c, 8));
        return t;
    }

    public static ImageView image(Context c, int icon, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(Icons.of(c, icon, color, sizeDp));
        return v;
    }

    // ---------- menu em categorias ----------

    public static final class Item {
        final int icon;
        final String label;
        final Runnable action;
        public Item(int icon, String label, Runnable action) {
            this.icon = icon;
            this.label = label;
            this.action = action;
        }
    }

    public static final class Section {
        final String title;
        final Item[] items;
        public Section(String title, Item... items) {
            this.title = title;
            this.items = items;
        }
    }

    /** Lista de opções separadas por categoria, cada uma com seu ícone. */
    public static void menu(Context c, String title, Section... sections) {
        final android.app.AlertDialog[] holder = new android.app.AlertDialog[1];
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 8), dp(c, 4), dp(c, 8), dp(c, 8));
        for (Section sec : sections) {
            TextView head = text(c, sec.title.toUpperCase(), 11, ACCENT);
            head.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            head.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 4));
            box.addView(head);
            for (final Item it : sec.items) {
                TextView row = text(c, it.label, 15, TEXT);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinHeight(dp(c, 46));
                row.setPadding(dp(c, 14), 0, dp(c, 14), 0);
                withIcon(row, it.icon, MUTED, 20);
                row.setCompoundDrawablePadding(dp(c, 14));
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, null));
                row.setClickable(true);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        it.action.run();
                    }
                });
                box.addView(row);
            }
        }
        ScrollView scroll = new ScrollView(c);
        scroll.addView(box);
        holder[0] = dialog(c).setTitle(title).setView(scroll).setNegativeButton("Fechar", null).create();
        holder[0].show();
    }

    /** Título de seção dentro de uma tela. */
    public static TextView sectionTitle(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 11, ACCENT);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(dp(c, 4), dp(c, 18), 0, dp(c, 6));
        return t;
    }
}
