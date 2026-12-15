package com.mkapp.solardroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Ícones próprios do SolarDroid, desenhados em código (traço de 2 unidades numa grade 24x24).
 * Não usam emoji nem fontes: ficam iguais em qualquer aparelho e aceitam qualquer cor.
 */
public final class Icons {

    public static final int MENU = 1, MORE = 2, PLAY = 3, STOP = 4, UNDO = 5, REDO = 6, SEARCH = 7,
        CODE = 8, PALETTE = 9, LINE = 10, ZOOM_IN = 11, ZOOM_OUT = 12, FOLDER = 13, FILE = 14,
        CHECK = 15, WARN = 16, CHEVRON_DOWN = 17, CHEVRON_UP = 18, CLOSE = 19, PLUS = 20,
        IMPORT = 21, COPY = 22, TRASH = 23, SEND = 24, SPARK = 25, SUN = 26, TERMINAL = 27,
        SETTINGS = 28, MONITOR = 29, BRANCH = 30, PHONE = 31, SAVE = 32, HISTORY = 33, SHARE = 34,
        BACK = 35, KEY = 36, BUG = 37, CHECKLIST = 38, BOX = 39, INFO = 40, EDIT = 41, GAMEPAD = 42;

    private Icons() {}

    /** Ícone pronto para usar em ImageView ou em setCompoundDrawables. */
    public static Drawable of(Context c, int icon, int color, int sizeDp) {
        int px = Ui.dp(c, sizeDp);
        IconDrawable d = new IconDrawable(icon, color, px);
        d.setBounds(0, 0, px, px);
        return d;
    }

    private static final class IconDrawable extends Drawable {
        private final int icon, size;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final int color;

        IconDrawable(int icon, int color, int size) {
            this.icon = icon;
            this.color = color;
            this.size = size;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        // ---------- peças ----------

        private void stroke() { paint.setStyle(Paint.Style.STROKE); }
        private void fill() { paint.setStyle(Paint.Style.FILL); }

        private void line(Canvas c, float x1, float y1, float x2, float y2) {
            stroke();
            c.drawLine(x1, y1, x2, y2, paint);
        }

        private void poly(Canvas c, boolean closed, float... p) {
            path.reset();
            path.moveTo(p[0], p[1]);
            for (int i = 2; i + 1 < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
            if (closed) path.close();
            stroke();
            c.drawPath(path, paint);
        }

        private void circle(Canvas c, float x, float y, float r, boolean filled) {
            if (filled) fill(); else stroke();
            c.drawCircle(x, y, r, paint);
        }

        private void rrect(Canvas c, float l, float t, float r, float b, float radius) {
            rect.set(l, t, r, b);
            stroke();
            c.drawRoundRect(rect, radius, radius, paint);
        }

        // ---------- desenho ----------

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0) return;
            float s = b.width() / 24f;
            c.save();
            c.translate(b.left, b.top);
            c.scale(s, s);
            paint.setColor(color);
            paint.setStrokeWidth(2f);
            shape(c);
            c.restore();
        }

        private void shape(Canvas c) {
            switch (icon) {
                case MENU:
                    line(c, 4, 6, 20, 6); line(c, 4, 12, 20, 12); line(c, 4, 18, 20, 18);
                    break;
                case MORE:
                    circle(c, 12, 5, 1.8f, true); circle(c, 12, 12, 1.8f, true); circle(c, 12, 19, 1.8f, true);
                    break;
                case PLAY:
                    path.reset(); path.moveTo(7, 4.5f); path.lineTo(19.5f, 12); path.lineTo(7, 19.5f); path.close();
                    fill(); c.drawPath(path, paint);
                    break;
                case STOP:
                    rect.set(6, 6, 18, 18); fill(); c.drawRoundRect(rect, 2, 2, paint);
                    break;
                case UNDO:
                case REDO:
                    if (icon == REDO) { c.save(); c.scale(-1, 1, 12, 12); }
                    poly(c, false, 9, 6, 4, 11, 9, 16);
                    path.reset(); path.moveTo(4, 11); path.lineTo(13, 11); path.cubicTo(17.5f, 11, 20, 13.5f, 20, 17.5f);
                    stroke(); c.drawPath(path, paint);
                    if (icon == REDO) c.restore();
                    break;
                case SEARCH:
                    circle(c, 10.5f, 10.5f, 6.5f, false); line(c, 15.5f, 15.5f, 20.5f, 20.5f);
                    break;
                case ZOOM_IN:
                case ZOOM_OUT:
                    circle(c, 10.5f, 10.5f, 6.5f, false); line(c, 15.5f, 15.5f, 20.5f, 20.5f);
                    line(c, 7.5f, 10.5f, 13.5f, 10.5f);
                    if (icon == ZOOM_IN) line(c, 10.5f, 7.5f, 10.5f, 13.5f);
                    break;
                case CODE:
                    poly(c, false, 9, 7, 4, 12, 9, 17); poly(c, false, 15, 7, 20, 12, 15, 17);
                    break;
                case PALETTE:
                    circle(c, 12, 12, 8.5f, false);
                    circle(c, 8.5f, 10.5f, 1.4f, true); circle(c, 12, 7.8f, 1.4f, true);
                    circle(c, 15.7f, 10.5f, 1.4f, true); circle(c, 9.5f, 15.5f, 1.4f, true);
                    break;
                case LINE:
                    line(c, 9.5f, 4, 7.5f, 20); line(c, 16.5f, 4, 14.5f, 20);
                    line(c, 4, 9, 20, 9); line(c, 4, 15, 20, 15);
                    break;
                case FOLDER:
                    poly(c, true, 3, 6, 9.5f, 6, 11.5f, 8.5f, 21, 8.5f, 21, 19, 3, 19);
                    break;
                case FILE:
                    poly(c, true, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21);
                    poly(c, false, 14, 3, 14, 8, 19, 8);
                    break;
                case CHECK:
                    poly(c, false, 4, 12.5f, 9.5f, 18, 20, 6.5f);
                    break;
                case WARN:
                    poly(c, true, 12, 3.5f, 21.5f, 20, 2.5f, 20);
                    line(c, 12, 10, 12, 14.5f); circle(c, 12, 17.2f, 1.1f, true);
                    break;
                case CHEVRON_DOWN:
                    poly(c, false, 6, 9, 12, 15, 18, 9);
                    break;
                case CHEVRON_UP:
                    poly(c, false, 6, 15, 12, 9, 18, 15);
                    break;
                case CLOSE:
                    line(c, 6, 6, 18, 18); line(c, 18, 6, 6, 18);
                    break;
                case PLUS:
                    line(c, 12, 5, 12, 19); line(c, 5, 12, 19, 12);
                    break;
                case IMPORT:
                    line(c, 12, 4, 12, 15); poly(c, false, 7.5f, 10.5f, 12, 15, 16.5f, 10.5f);
                    poly(c, false, 4, 16, 4, 20, 20, 20, 20, 16);
                    break;
                case COPY:
                    rrect(c, 9, 9, 20, 20, 2.5f);
                    poly(c, false, 15, 9, 15, 5.5f, 5.5f, 5.5f, 5.5f, 15, 9, 15);
                    break;
                case TRASH:
                    line(c, 4, 7, 20, 7); poly(c, false, 9, 7, 9, 4, 15, 4, 15, 7);
                    poly(c, false, 6, 7, 7, 20, 17, 20, 18, 7);
                    line(c, 10, 11, 10, 16); line(c, 14, 11, 14, 16);
                    break;
                case SEND:
                    poly(c, true, 21, 3, 3, 10.5f, 11, 13, 13.5f, 21);
                    line(c, 11, 13, 21, 3);
                    break;
                case SPARK:
                    path.reset();
                    path.moveTo(11, 3.5f); path.quadTo(11.8f, 10.2f, 18.5f, 11.5f);
                    path.quadTo(11.8f, 12.8f, 11, 19.5f); path.quadTo(10.2f, 12.8f, 3.5f, 11.5f);
                    path.quadTo(10.2f, 10.2f, 11, 3.5f); path.close();
                    fill(); c.drawPath(path, paint);
                    path.reset();
                    path.moveTo(18.5f, 15); path.quadTo(18.9f, 18.1f, 21.5f, 18.5f);
                    path.quadTo(18.9f, 18.9f, 18.5f, 22); path.quadTo(18.1f, 18.9f, 15.5f, 18.5f);
                    path.quadTo(18.1f, 18.1f, 18.5f, 15); path.close();
                    c.drawPath(path, paint);
                    break;
                case SUN:
                    circle(c, 12, 12, 4.2f, true);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI / 4 * i;
                        float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
                        line(c, 12 + cx * 7.4f, 12 + cy * 7.4f, 12 + cx * 10.2f, 12 + cy * 10.2f);
                    }
                    break;
                case TERMINAL:
                    rrect(c, 3, 5, 21, 19, 2.5f);
                    poly(c, false, 7, 9.5f, 10.5f, 12, 7, 14.5f); line(c, 12.5f, 15, 17, 15);
                    break;
                case SETTINGS:
                    line(c, 4, 6, 6.8f, 6); circle(c, 9, 6, 2.2f, false); line(c, 11.2f, 6, 20, 6);
                    line(c, 4, 12, 12.8f, 12); circle(c, 15, 12, 2.2f, false); line(c, 17.2f, 12, 20, 12);
                    line(c, 4, 18, 5.8f, 18); circle(c, 8, 18, 2.2f, false); line(c, 10.2f, 18, 20, 18);
                    break;
                case MONITOR:
                    rrect(c, 3, 4, 21, 16, 2); line(c, 12, 16, 12, 20); line(c, 8, 20, 16, 20);
                    break;
                case BRANCH:
                    circle(c, 7, 5.5f, 2.2f, false); circle(c, 7, 18.5f, 2.2f, false); circle(c, 17, 9, 2.2f, false);
                    line(c, 7, 7.7f, 7, 16.3f);
                    path.reset(); path.moveTo(17, 11.2f); path.cubicTo(17, 15, 7, 12.5f, 7, 16.3f);
                    stroke(); c.drawPath(path, paint);
                    break;
                case PHONE:
                    rrect(c, 7, 2.5f, 17, 21.5f, 2.5f); line(c, 10.5f, 18.5f, 13.5f, 18.5f);
                    break;
                case SAVE:
                    poly(c, true, 4, 4, 17, 4, 20, 7, 20, 20, 4, 20);
                    poly(c, false, 8, 4, 8, 9, 15, 9, 15, 4); poly(c, false, 7.5f, 20, 7.5f, 14, 16.5f, 14, 16.5f, 20);
                    break;
                case HISTORY:
                    circle(c, 12, 12, 8.5f, false); poly(c, false, 12, 7, 12, 12, 15.5f, 14);
                    break;
                case SHARE:
                    circle(c, 6, 12, 2.5f, false); circle(c, 18, 6, 2.5f, false); circle(c, 18, 18, 2.5f, false);
                    line(c, 8.2f, 10.8f, 15.8f, 7.2f); line(c, 8.2f, 13.2f, 15.8f, 16.8f);
                    break;
                case BACK:
                    poly(c, false, 11, 5, 4, 12, 11, 19); line(c, 4, 12, 20, 12);
                    break;
                case KEY:
                    circle(c, 8, 12, 4.2f, false); line(c, 12.2f, 12, 21, 12);
                    line(c, 17.5f, 12, 17.5f, 15.5f); line(c, 20.5f, 12, 20.5f, 14.5f);
                    break;
                case BUG:
                    rrect(c, 8, 8, 16, 20, 4);
                    line(c, 8, 12, 4.5f, 10.5f); line(c, 16, 12, 19.5f, 10.5f);
                    line(c, 8, 15.5f, 4, 15.5f); line(c, 16, 15.5f, 20, 15.5f);
                    line(c, 8.5f, 19, 5.5f, 21.5f); line(c, 15.5f, 19, 18.5f, 21.5f);
                    poly(c, false, 9.5f, 8, 9.5f, 5.5f, 14.5f, 5.5f, 14.5f, 8);
                    break;
                case CHECKLIST:
                    poly(c, false, 4, 6, 5.8f, 7.8f, 8.8f, 4.5f); line(c, 12, 6, 20, 6);
                    poly(c, false, 4, 13, 5.8f, 14.8f, 8.8f, 11.5f); line(c, 12, 13, 20, 13);
                    circle(c, 6.4f, 19.5f, 1.2f, true); line(c, 12, 19.5f, 17, 19.5f);
                    break;
                case BOX:
                    poly(c, true, 12, 3, 20.5f, 7.5f, 20.5f, 16.5f, 12, 21, 3.5f, 16.5f, 3.5f, 7.5f);
                    poly(c, false, 3.5f, 7.5f, 12, 12, 20.5f, 7.5f); line(c, 12, 12, 12, 21);
                    break;
                case INFO:
                    circle(c, 12, 12, 8.5f, false); line(c, 12, 11, 12, 16.5f); circle(c, 12, 7.8f, 1.1f, true);
                    break;
                case EDIT:
                    poly(c, true, 15, 5, 19, 9, 8, 20, 4, 20, 4, 16);
                    line(c, 13, 7, 17, 11);
                    break;
                case GAMEPAD:
                    rrect(c, 3, 7.5f, 21, 17.5f, 5);
                    line(c, 8, 10.5f, 8, 14.5f); line(c, 6, 12.5f, 10, 12.5f);
                    circle(c, 15.5f, 11.2f, 1.1f, true); circle(c, 18, 13.8f, 1.1f, true);
                    break;
                default:
                    circle(c, 12, 12, 8, false);
            }
        }
    }
}
