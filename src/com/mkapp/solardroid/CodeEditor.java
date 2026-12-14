package com.mkapp.solardroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.widget.EditText;

import java.util.ArrayList;
import java.util.List;

/** Editor com números de linha, cores de sintaxe, recuo automático e desfazer/refazer. */
public class CodeEditor extends EditText {

    private static final int MAX_HIGHLIGHT = 80000, MAX_HISTORY = 300;

    private static final class Edit {
        final int start;
        String before, after;
        long time;
        Edit(int start, String before, String after) {
            this.start = start; this.before = before; this.after = after;
            this.time = System.currentTimeMillis();
        }
    }

    private final Paint gutterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect clip = new Rect();
    private final List<Edit> undo = new ArrayList<Edit>(), redo = new ArrayList<Edit>();
    private boolean internal, lua = true, dirty;
    private Runnable onChange;
    private int gutter;

    private final Runnable highlighter = new Runnable() {
        @Override public void run() { highlight(); }
    };

    public CodeEditor(Context c) {
        super(c);
        setTypeface(Typeface.MONOSPACE);
        setTextSize(14);
        setTextColor(Ui.TEXT);
        setBackgroundColor(Ui.BG);
        setGravity(Gravity.TOP | Gravity.START);
        setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        setHorizontallyScrolling(true);
        gutter = Ui.dp(c, 46);
        setPadding(gutter, Ui.dp(c, 8), Ui.dp(c, 16), Ui.dp(c, 80));

        addTextChangedListener(new TextWatcher() {
            private String before = "";
            private boolean newline;

            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                before = s.subSequence(start, start + count).toString();
            }

            @Override public void onTextChanged(CharSequence s, int start, int b, int count) {
                String added = s.subSequence(start, start + count).toString();
                newline = !internal && added.equals("\n") && b == 0;
                if (!internal) record(start, before, added);
            }

            @Override public void afterTextChanged(Editable s) {
                if (newline) {
                    newline = false;
                    indent(s);
                }
                removeCallbacks(highlighter);
                postDelayed(highlighter, 250);
                if (!internal) {
                    dirty = true;
                    if (onChange != null) onChange.run();
                }
            }
        });
    }

    public void setOnCodeChange(Runnable r) { onChange = r; }
    public boolean isDirty() { return dirty; }
    public void markSaved() { dirty = false; }

    public void open(String text, boolean isLua) {
        lua = isLua;
        internal = true;
        setText(text);
        internal = false;
        undo.clear();
        redo.clear();
        dirty = false;
        highlight();
    }

    private void indent(Editable s) {
        int cursor = getSelectionStart();
        if (cursor <= 0 || s.charAt(cursor - 1) != '\n') return;
        int lineStart = cursor - 1;
        while (lineStart > 0 && s.charAt(lineStart - 1) != '\n') lineStart--;
        String spaces = LuaTools.nextIndent(s.subSequence(lineStart, cursor - 1).toString());
        if (spaces.length() > 0) s.insert(cursor, spaces);
    }

    private void record(int start, String before, String after) {
        redo.clear();
        Edit last = undo.isEmpty() ? null : undo.get(undo.size() - 1);
        // junta letras digitadas em sequência num passo só
        if (last != null && before.length() == 0 && after.length() == 1 && !after.equals("\n")
                && last.before.length() == 0 && start == last.start + last.after.length()
                && System.currentTimeMillis() - last.time < 800) {
            last.after += after;
            last.time = System.currentTimeMillis();
            return;
        }
        undo.add(new Edit(start, before, after));
        if (undo.size() > MAX_HISTORY) undo.remove(0);
    }

    public void undo() { step(undo, redo, true); }
    public void redo() { step(redo, undo, false); }

    private void step(List<Edit> from, List<Edit> to, boolean reverse) {
        if (from.isEmpty()) return;
        Edit e = from.remove(from.size() - 1);
        String remove = reverse ? e.after : e.before, insert = reverse ? e.before : e.after;
        internal = true;
        getText().replace(e.start, e.start + remove.length(), insert);
        internal = false;
        setSelection(e.start + insert.length());
        to.add(e);
        dirty = true;
        if (onChange != null) onChange.run();
    }

    public void insert(String s) {
        int a = Math.max(0, getSelectionStart()), b = Math.max(0, getSelectionEnd());
        getText().replace(Math.min(a, b), Math.max(a, b), s);
    }

    public void goToLine(int line) {
        String text = getText().toString();
        int pos = 0;
        for (int i = 1; i < line; i++) {
            int next = text.indexOf('\n', pos);
            if (next < 0) break;
            pos = next + 1;
        }
        int end = text.indexOf('\n', pos);
        requestFocus();
        setSelection(pos, end < 0 ? text.length() : end);
        bringPointIntoView(pos);
    }

    /** Procura a partir do cursor, dando a volta no arquivo. */
    public boolean findNext(String query) {
        if (query.length() == 0) return false;
        String text = getText().toString().toLowerCase(), q = query.toLowerCase();
        int at = text.indexOf(q, getSelectionEnd());
        if (at < 0) at = text.indexOf(q);
        if (at < 0) return false;
        requestFocus();
        setSelection(at, at + q.length());
        bringPointIntoView(at);
        return true;
    }

    public int replaceAll(String query, String replacement) {
        if (query.length() == 0) return 0;
        String text = getText().toString();
        int count = 0;
        for (int at = text.indexOf(query); at >= 0; at = text.indexOf(query, at + query.length())) count++;
        if (count > 0) getText().replace(0, getText().length(), text.replace(query, replacement));
        return count;
    }

    private void highlight() {
        Editable s = getText();
        for (ForegroundColorSpan span : s.getSpans(0, s.length(), ForegroundColorSpan.class)) s.removeSpan(span);
        if (!lua || s.length() > MAX_HIGHLIGHT) return;
        for (LuaTools.Token t : LuaTools.tokenize(s)) {
            int color;
            switch (t.type) {
                case LuaTools.KEYWORD: color = 0xFFFF7AB6; break;
                case LuaTools.STRING: color = Ui.GREEN; break;
                case LuaTools.COMMENT: color = 0xFF687086; break;
                case LuaTools.NUMBER: color = Ui.ACCENT; break;
                case LuaTools.API: color = Ui.BLUE; break;
                default: continue;
            }
            s.setSpan(new ForegroundColorSpan(color), t.start, t.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Layout layout = getLayout();
        if (layout == null || !canvas.getClipBounds(clip)) return;
        float x = getScrollX();
        gutterPaint.setColor(Ui.SURFACE);
        canvas.drawRect(x, clip.top, x + gutter - Ui.dp(getContext(), 6), clip.bottom, gutterPaint);
        gutterPaint.setColor(Ui.MUTED);
        gutterPaint.setTextSize(getTextSize() * 0.75f);
        gutterPaint.setTextAlign(Paint.Align.RIGHT);
        int top = Math.max(0, clip.top - getTotalPaddingTop());
        int first = layout.getLineForVertical(top);
        int last = layout.getLineForVertical(clip.bottom - getTotalPaddingTop());
        for (int i = first; i <= last; i++) {
            canvas.drawText(String.valueOf(i + 1), x + gutter - Ui.dp(getContext(), 11),
                layout.getLineBaseline(i) + getTotalPaddingTop(), gutterPaint);
        }
    }
}
