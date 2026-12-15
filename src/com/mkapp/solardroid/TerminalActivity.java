package com.mkapp.solardroid;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Terminal simples: cada comando roda no Termux e a resposta volta para cá. */
public class TerminalActivity extends Activity {

    private TextView output;
    private ScrollView scroll;
    private EditText input;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = Ui.column(this, Ui.BG);

        LinearLayout top = Ui.bar(this);
        top.addView(Ui.iconButton(this, Icons.BACK, new Runnable() {
            @Override public void run() { finish(); }
        }));
        TextView heading = Ui.text(this, "Terminal (Termux)", 17, Ui.TEXT);
        heading.setPadding(Ui.dp(this, 10), 0, 0, 0);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.add(top, Ui.button(this, Icons.SETTINGS, "Configurar", new Runnable() {
            @Override public void run() { Termux.showSetup(TerminalActivity.this); }
        }), 6);
        Ui.add(top, Ui.button(this, Icons.TRASH, "Limpar", new Runnable() {
            @Override public void run() { TerminalLog.clear(); }
        }), 6);
        root.addView(top);

        output = Ui.text(this, "", 12, Ui.GREEN);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextIsSelectable(true);
        output.setPadding(24, 16, 24, 16);
        scroll = new ScrollView(this);
        scroll.addView(output);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout chips = Ui.bar(this);
        String[] quick = {"ls", "pwd", "git status", "git log --oneline -5", "gh auth status", "gh repo list", "cat ~/solardroid-last-build.txt", "cd ~/solardroid-projects"};
        for (final String cmd : quick) {
            Ui.add(chips, Ui.button(this, cmd, new Runnable() {
                @Override public void run() { execute(cmd); }
            }), 6);
        }
        Ui.add(chips, Ui.button(this, Icons.BRANCH, "Login GitHub", Ui.BLUE, Ui.BG, new Runnable() {
            @Override public void run() {
                if (Termux.ensureReady(TerminalActivity.this)) {
                    Termux.run(TerminalActivity.this, "pkg install -y git gh && gh auth login; read -p 'Enter para fechar'", false, 3);
                }
            }
        }), 6);
        root.addView(Ui.scrollRow(this, chips));

        LinearLayout line = Ui.bar(this);
        input = Ui.input(this, "comando", "");
        input.setTypeface(Typeface.MONOSPACE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int action, KeyEvent event) {
                send();
                return true;
            }
        });
        line.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.add(line, Ui.button(this, Icons.PLAY, "Rodar", Ui.ACCENT, Ui.BG, new Runnable() {
            @Override public void run() { send(); }
        }), 8);
        root.addView(line);
        setContentView(root);
    }

    private void send() {
        String cmd = input.getText().toString().trim();
        if (cmd.length() == 0) return;
        input.setText("");
        execute(cmd);
    }

    private void execute(String cmd) {
        if (!Termux.ensureReady(this)) return;
        TerminalLog.append("\n" + TerminalLog.cwd.replace(Termux.HOME, "~") + " $ " + cmd + "\n");
        Termux.run(this, TerminalLog.SHELL, true, 1, TerminalLog.cwd, cmd);
    }

    @Override
    protected void onResume() {
        super.onResume();
        TerminalLog.setListener(new Runnable() {
            @Override public void run() {
                runOnUiThread(new Runnable() {
                    @Override public void run() { refresh(); }
                });
            }
        });
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        TerminalLog.setListener(null);
    }

    private void refresh() {
        String text = TerminalLog.get();
        output.setText(text.length() > 0 ? text
            : "Os comandos rodam no seu Termux.\nNa primeira vez toque em Configurar.\n"
            + "Comandos que fazem perguntas (nano, gh auth login) precisam ser usados no próprio Termux.\n");
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
        });
    }
}
