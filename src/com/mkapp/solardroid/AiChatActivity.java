package com.mkapp.solardroid;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Conversa com a IA do projeto aberto: ela lê o projeto e devolve arquivos prontos para aplicar. */
public class AiChatActivity extends Activity {

    private static final int HISTORY_CHARS = 30000;
    private static final int CONTEXT_CHARS = 45000;

    private String projectName;
    private File projectDir;
    private String openFile = "";
    private final List<AiProtocol.Msg> messages = new ArrayList<AiProtocol.Msg>();

    private LinearLayout chat, banner;
    private ScrollView scroll;
    private EditText input;
    private ImageView sendButton;
    private TextView modelLabel;

    private AiClient.Call call;
    private TextView streamBubble;
    private final StringBuilder streamBuffer = new StringBuilder();
    private File lastBackup;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(this));
        projectName = getIntent().getStringExtra("projectName");
        if (projectName == null) {
            finish();
            return;
        }
        projectDir = ProjectManager.getProjectDir(this, projectName);
        String f = getIntent().getStringExtra("openFile");
        if (f != null) openFile = f;

        LinearLayout root = Ui.column(this, Ui.BG);

        LinearLayout top = Ui.bar(this);
        top.addView(Ui.iconButton(this, Icons.BACK, new Runnable() {
            @Override public void run() { finish(); }
        }));
        LinearLayout titles = Ui.column(this, 0);
        titles.setPadding(Ui.dp(this, 10), 0, 0, 0);
        TextView title = Ui.text(this, "Assistente IA", 16, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titles.addView(title);
        titles.addView(Ui.text(this, projectName, 11, Ui.MUTED));
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        modelLabel = Ui.button(this, Icons.SPARK, "", Ui.RAISED, Ui.ACCENT, new Runnable() {
            @Override public void run() { pickModel(); }
        });
        modelLabel.setMaxWidth(Ui.dp(this, 150));
        modelLabel.setSingleLine(true);
        modelLabel.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        Ui.add(top, modelLabel, 6);
        Ui.add(top, Ui.iconButton(this, Icons.MORE, new Runnable() {
            @Override public void run() { showMenu(); }
        }), 6);
        root.addView(top);

        banner = Ui.column(this, 0xFF2A2214);
        banner.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        banner.addView(Ui.text(this, "Falta a sua chave do OpenRouter.", 14, Ui.ACCENT));
        banner.addView(Ui.text(this, "A IA usa a sua própria chave (BYOK). Crie uma em openrouter.ai/keys e cole nos ajustes.",
            12, Ui.MUTED));
        LinearLayout bannerRow = new LinearLayout(this);
        bannerRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        Ui.add(bannerRow, Ui.button(this, Icons.KEY, "Configurar chave", Ui.ACCENT, Ui.BG, new Runnable() {
            @Override public void run() { openAiSettings(); }
        }), 0);
        banner.addView(bannerRow);
        root.addView(banner);

        chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        chat.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        scroll = new ScrollView(this);
        scroll.addView(chat);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout chips = Ui.bar(this);
        addChip(chips, Icons.BUG, "Corrigir erro do console", "Rodei o jogo e deu erro (veja o console). Corrija.", true);
        addChip(chips, Icons.INFO, "Explicar o projeto", "Explique como este projeto funciona, arquivo por arquivo, em poucas linhas.", true);
        addChip(chips, Icons.GAMEPAD, "Menu e game over", "Adicione uma tela de menu inicial e uma tela de game over com botão de jogar de novo.", false);
        addChip(chips, Icons.SPARK, "Melhorar o visual", "Deixe o visual mais bonito usando só formas e textos do Solar2D, com animações suaves.", false);
        addChip(chips, Icons.SAVE, "Salvar recorde", "Adicione pontuação e salve o recorde no aparelho.", false);
        root.addView(Ui.scrollRow(this, chips));

        LinearLayout line = Ui.bar(this);
        input = new EditText(this);
        input.setHint("Descreva o jogo ou a mudança...");
        input.setHintTextColor(Ui.MUTED);
        input.setTextColor(Ui.TEXT);
        input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        line.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        sendButton = Ui.iconButton(this, Icons.SEND, Ui.ACCENT, Ui.BG, new Runnable() {
            @Override public void run() { onSendClicked(); }
        });
        Ui.add(line, sendButton, 8);
        root.addView(line);

        setContentView(root);
        loadHistory();
        for (AiProtocol.Msg m : messages) render(m);
        if (messages.isEmpty()) welcome();

        String auto = getIntent().getStringExtra("autoPrompt");
        if (auto != null && state == null && Prefs.hasAiKey(this)) send(auto);
        else if (auto != null && state == null) input.setText(auto);
    }

    @Override
    protected void onResume() {
        super.onResume();
        banner.setVisibility(Prefs.hasAiKey(this) ? View.GONE : View.VISIBLE);
        String m = Prefs.aiModel(this);
        modelLabel.setText(m.substring(m.indexOf('/') + 1));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (call != null) call.cancel();
    }

    // ---------- menu e atalhos ----------

    private void addChip(LinearLayout row, int icon, String label, final String prompt, final boolean sendNow) {
        Ui.add(row, Ui.button(this, icon, label, new Runnable() {
            @Override public void run() {
                if (sendNow) send(prompt);
                else {
                    input.setText(prompt);
                    input.setSelection(prompt.length());
                    input.requestFocus();
                }
            }
        }), 6);
    }

    private void showMenu() {
        Ui.menu(this, "Assistente IA",
            new Ui.Section("Conversa",
                new Ui.Item(Icons.COPY, "Copiar a última resposta", new Runnable() {
                    @Override public void run() { copyLast(); }
                }),
                new Ui.Item(Icons.TRASH, "Limpar conversa", new Runnable() {
                    @Override public void run() { clearChat(); }
                })),
            new Ui.Section("Ajustes",
                new Ui.Item(Icons.SPARK, "Trocar modelo", new Runnable() {
                    @Override public void run() { pickModel(); }
                }),
                new Ui.Item(Icons.SETTINGS, "Ajustes da IA", new Runnable() {
                    @Override public void run() { openAiSettings(); }
                })));
    }

    private void openAiSettings() {
        startActivity(new Intent(this, SettingsActivity.class).putExtra("category", "ai"));
    }

    private void pickModel() {
        ModelPicker.show(this, new Runnable() {
            @Override public void run() { onResume(); }
        });
    }

    private void copyLast() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).role.equals("assistant")) {
                ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("ia", messages.get(i).content));
                Ui.toast(this, "Resposta copiada");
                return;
            }
        }
        Ui.toast(this, "Ainda não há resposta");
    }

    private void clearChat() {
        Ui.confirm(this, "Limpar a conversa?", "Os arquivos do projeto não mudam.", "Limpar", new Runnable() {
            @Override public void run() {
                if (call != null) call.cancel();
                finishStream();
                messages.clear();
                saveHistory();
                chat.removeAllViews();
                welcome();
            }
        });
    }

    private void welcome() {
        bubble(false, "Oi! Eu leio o seu projeto e escrevo o código por você.\n\n"
            + "Diga o que quer, por exemplo: \"faça um jogo de nave que atira em meteoros\". "
            + "Eu devolvo os arquivos prontos e você toca em Aplicar. Antes de aplicar, uma cópia do projeto é guardada, "
            + "então dá para desfazer.");
    }

    // ---------- histórico ----------

    private File historyFile() {
        File dir = new File(getFilesDir(), "ai-chats");
        dir.mkdirs();
        return new File(dir, AiProtocol.chatName(projectName) + ".json");
    }

    private void loadHistory() {
        try {
            File f = historyFile();
            if (!f.isFile()) return;
            JSONArray a = new JSONArray(FileUtil.read(f));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                messages.add(new AiProtocol.Msg(o.getString("r"), o.getString("c")));
            }
        } catch (Exception e) {
            messages.clear();
        }
    }

    private void saveHistory() {
        try {
            JSONArray a = new JSONArray();
            int from = Math.max(0, messages.size() - 60);
            for (int i = from; i < messages.size(); i++) {
                a.put(new JSONObject().put("r", messages.get(i).role).put("c", messages.get(i).content));
            }
            FileUtil.write(historyFile(), a.toString());
        } catch (Exception ignored) {
            // histórico é só conforto; falhar aqui não pode atrapalhar a conversa
        }
    }

    // ---------- bolhas ----------

    private TextView bubble(boolean user, String text) {
        TextView t = Ui.text(this, text, 14, Ui.TEXT);
        t.setTextIsSelectable(true);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        t.setBackground(Ui.round(this, user ? 0xFF343B52 : Ui.SURFACE, 14));
        t.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.92f));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = user ? Gravity.END : Gravity.START;
        p.bottomMargin = Ui.dp(this, 8);
        chat.addView(t, p);
        scrollDown();
        return t;
    }

    private void note(String text, int color) {
        TextView t = Ui.text(this, text, 12, color);
        t.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 8));
        chat.addView(t);
        scrollDown();
    }

    private void scrollDown() {
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void render(AiProtocol.Msg m) {
        if (m.role.equals("user")) {
            bubble(true, m.content);
        } else {
            renderAssistant(m.content, false);
        }
    }

    private void renderAssistant(String raw, boolean fresh) {
        String shown = AiProtocol.display(raw);
        if (shown.length() > 0) bubble(false, shown);
        final List<AiProtocol.Change> changes = AiProtocol.parse(raw);
        if (changes.isEmpty()) return;
        if (fresh && Prefs.aiAutoApply(this)) {
            applyChanges(changes, false);
            return;
        }
        chat.addView(changesCard(changes));
        scrollDown();
    }

    private View changesCard(final List<AiProtocol.Change> changes) {
        LinearLayout card = Ui.column(this, 0);
        card.setBackground(Ui.round(this, Ui.RAISED, 14));
        card.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(cp);

        TextView head = Ui.text(this, changes.size() == 1 ? "1 arquivo proposto" : changes.size() + " arquivos propostos", 13, Ui.ACCENT);
        head.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(head);

        boolean anyNew = false;
        for (final AiProtocol.Change c : changes) {
            boolean same = AiProtocol.sameAsDisk(projectDir, c);
            boolean exists = false;
            try {
                exists = FileUtil.inside(projectDir, c.path).exists();
            } catch (Exception ignored) {
                // caminho inválido: aparece como recusado ao aplicar
            }
            if (!same) anyNew = true;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 6), 0, 0);
            TextView name = Ui.text(this, c.path + "\n" + (same ? "já está assim no projeto" : (exists ? "altera" : "novo")) + ", "
                + c.lines() + " linhas", 13, Ui.TEXT);
            Ui.withIcon(name, Icons.FILE, same ? Ui.GREEN : Ui.MUTED, 18);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            Ui.add(row, Ui.button(this, "Ver", new Runnable() {
                @Override public void run() { viewChange(c); }
            }), 6);
            card.addView(row);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, Ui.dp(this, 10), 0, 0);
        if (anyNew) {
            Ui.add(actions, Ui.button(this, Icons.CHECK, "Aplicar", Ui.ACCENT, Ui.BG, new Runnable() {
                @Override public void run() { applyChanges(changes, false); }
            }), 0);
            Ui.add(actions, Ui.button(this, Icons.PLAY, "Aplicar e rodar", new Runnable() {
                @Override public void run() { applyChanges(changes, true); }
            }), 8);
        } else {
            Ui.add(actions, Ui.button(this, Icons.PLAY, "Rodar", new Runnable() {
                @Override public void run() { runProject(); }
            }), 0);
        }
        card.addView(actions);
        return card;
    }

    private void viewChange(AiProtocol.Change c) {
        String text = c.content.length() > 30000 ? c.content.substring(0, 30000) + "\n... (cortado na tela)" : c.content;
        TextView t = Ui.text(this, text, 11, Ui.GREEN);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        Ui.dialog(this).setTitle(c.path).setView(s).setPositiveButton("Fechar", null).show();
    }

    // ---------- aplicar ----------

    private void applyChanges(List<AiProtocol.Change> changes, boolean run) {
        try {
            ProjectManager.backup(this, projectDir);
            List<File> backups = ProjectManager.listBackups(this, projectName);
            lastBackup = backups.isEmpty() ? null : backups.get(0);
        } catch (Exception e) {
            Ui.message(this, "Nada foi aplicado", "Não consegui guardar a cópia de segurança: " + e.getMessage());
            return;
        }
        List<String> report = AiProtocol.apply(projectDir, changes);
        projectDir.setLastModified(System.currentTimeMillis());
        setResult(RESULT_OK);
        StringBuilder sb = new StringBuilder();
        boolean problem = false;
        for (String r : report) {
            sb.append(r).append('\n');
            if (!r.startsWith("criado") && !r.startsWith("alterado")) problem = true;
        }
        note(sb.toString().trim(), problem ? Ui.RED : Ui.GREEN);

        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 10));
        if (lastBackup != null) {
            final File undoFrom = lastBackup;
            Ui.add(row, Ui.button(this, Icons.HISTORY, "Desfazer", new Runnable() {
                @Override public void run() { undo(undoFrom); }
            }), 0);
        }
        Ui.add(row, Ui.button(this, Icons.PLAY, "Rodar", new Runnable() {
            @Override public void run() { runProject(); }
        }), 8);
        chat.addView(row);
        scrollDown();
        if (run && !problem) runProject();
    }

    private void undo(final File backup) {
        Ui.confirm(this, "Desfazer?", "O projeto volta para o estado de antes da última aplicação.", "Desfazer", new Runnable() {
            @Override public void run() {
                try {
                    ProjectManager.restore(AiChatActivity.this, backup);
                    setResult(RESULT_OK);
                    note("Projeto restaurado.", Ui.MUTED);
                } catch (Exception e) {
                    Ui.toast(AiChatActivity.this, "Não consegui desfazer: " + e.getMessage());
                }
            }
        });
    }

    private void runProject() {
        Plugins.runPreview(this, ProjectManager.getProjectDir(this, projectName), new Runnable() {
            @Override public void run() {
                startActivity(new Intent(AiChatActivity.this, MainActivity.class).putExtra("projectName", projectName));
            }
        });
    }

    // ---------- envio ----------

    private void onSendClicked() {
        if (call != null) {
            stop();
            return;
        }
        String text = input.getText().toString().trim();
        if (text.length() == 0) return;
        input.setText("");
        send(text);
    }

    private void send(String text) {
        if (call != null) return;
        if (!Prefs.hasAiKey(this)) {
            Ui.toast(this, "Cole a sua chave do OpenRouter nos ajustes");
            openAiSettings();
            input.setText(text);
            return;
        }
        AiProtocol.Msg m = new AiProtocol.Msg("user", text);
        messages.add(m);
        render(m);
        saveHistory();
        request();
    }

    private void request() {
        String console = Prefs.aiSendConsole(this) ? ConsoleLog.getAll() : "";
        String system = AiProtocol.systemPrompt(Prefs.aiExtra(this)) + "\n"
            + AiProtocol.projectContext(projectDir, openFile, console, CONTEXT_CHARS);
        List<AiProtocol.Msg> history = AiProtocol.trim(messages, HISTORY_CHARS);

        streamBuffer.setLength(0);
        streamBubble = bubble(false, "Pensando...");
        setSending(true);
        call = AiClient.chat(Prefs.aiKey(this), Prefs.aiModel(this), Prefs.aiTemperature(this), system, history,
            new AiClient.ChatListener() {
                @Override public void onToken(String piece) {
                    streamBuffer.append(piece);
                    if (streamBubble != null) {
                        String shown = AiProtocol.display(streamBuffer.toString());
                        streamBubble.setText(shown.length() > 0 ? shown : "Pensando...");
                        scrollDown();
                    }
                }
                @Override public void onDone(String full) {
                    removeStreamBubble();
                    finishStream();
                    AiProtocol.Msg reply = new AiProtocol.Msg("assistant", full);
                    messages.add(reply);
                    saveHistory();
                    renderAssistant(full, true);
                }
                @Override public void onError(String message) {
                    String partial = streamBuffer.toString();
                    removeStreamBubble();
                    finishStream();
                    if (partial.trim().length() > 0) {
                        // guarda o que chegou, para o usuário não perder o texto
                        messages.add(new AiProtocol.Msg("assistant", partial));
                        saveHistory();
                        bubble(false, AiProtocol.display(partial));
                    }
                    bubble(false, message).setTextColor(Ui.RED);
                    addRetry();
                }
            });
    }

    private void addRetry() {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 10));
        Ui.add(row, Ui.button(this, Icons.PLAY, "Tentar de novo", new Runnable() {
            @Override public void run() {
                if (call != null) return;
                if (!messages.isEmpty() && messages.get(messages.size() - 1).role.equals("assistant")) {
                    // resposta parcial: pede para continuar do ponto em que parou
                    AiProtocol.Msg m = new AiProtocol.Msg("user",
                        "A resposta foi cortada. Refaça a resposta completa, com os arquivos inteiros.");
                    messages.add(m);
                    render(m);
                }
                request();
            }
        }), 0);
        chat.addView(row);
        scrollDown();
    }

    private void stop() {
        if (call != null) call.cancel();
        String partial = streamBuffer.toString();
        removeStreamBubble();
        finishStream();
        if (partial.trim().length() > 0) {
            messages.add(new AiProtocol.Msg("assistant", partial));
            saveHistory();
            bubble(false, AiProtocol.display(partial));
            note("Interrompido. Arquivos cortados no meio não são aplicados.", Ui.MUTED);
        } else {
            note("Interrompido.", Ui.MUTED);
        }
    }

    private void removeStreamBubble() {
        if (streamBubble != null) {
            chat.removeView(streamBubble);
            streamBubble = null;
        }
    }

    private void finishStream() {
        call = null;
        streamBubble = null;
        setSending(false);
    }

    private void setSending(boolean sending) {
        sendButton.setImageDrawable(Icons.of(this, sending ? Icons.STOP : Icons.SEND, Ui.BG, 20));
    }
}
