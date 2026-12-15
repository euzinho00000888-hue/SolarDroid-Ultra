package com.mkapp.solardroid;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Ajustes do app, separados por categoria: IA, Editor, Compilar para PC, Termux e GitHub, Sobre. */
public class SettingsActivity extends Activity {

    private String category;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(this));
        category = getIntent().getStringExtra("category");
        LinearLayout root = Ui.column(this, Ui.BG);

        LinearLayout top = Ui.bar(this);
        top.addView(Ui.iconButton(this, Icons.BACK, new Runnable() {
            @Override public void run() { finish(); }
        }));
        TextView title = Ui.text(this, titleFor(category), 17, Ui.TEXT);
        title.setPadding(Ui.dp(this, 10), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(top);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 24));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        if ("ai".equals(category)) buildAi();
        else if ("editor".equals(category)) buildEditor();
        else if ("pc".equals(category)) buildPc();
        else if ("termux".equals(category)) buildTermux();
        else if ("about".equals(category)) buildAbout();
        else buildHome();
    }

    private static String titleFor(String c) {
        if ("ai".equals(c)) return "Assistente IA";
        if ("editor".equals(c)) return "Editor";
        if ("pc".equals(c)) return "Compilar para PC";
        if ("termux".equals(c)) return "Termux e GitHub";
        if ("about".equals(c)) return "Sobre";
        return "Ajustes";
    }

    // ---------- peças ----------

    private LinearLayout card() {
        LinearLayout l = Ui.column(this, 0);
        l.setBackground(Ui.round(this, Ui.SURFACE, 14));
        l.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = Ui.dp(this, 10);
        l.setLayoutParams(p);
        return l;
    }

    private TextView hint(String s) {
        TextView t = Ui.text(this, s, 12, Ui.MUTED);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        return t;
    }

    private LinearLayout buttons(View... views) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, Ui.dp(this, 8), 0, 0);
        boolean first = true;
        for (View v : views) {
            Ui.add(row, v, first ? 0 : 8);
            first = false;
        }
        return row;
    }

    private CheckBox check(String label, boolean value, final Ui.Action onChange) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setTextColor(Ui.TEXT);
        c.setChecked(value);
        c.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) { onChange.run(checked ? 1 : 0); }
        });
        return c;
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Ui.toast(this, "Abra no navegador: " + url);
        }
    }

    // ---------- início ----------

    private void buildHome() {
        entry(Icons.SPARK, "Assistente IA", "Chave do OpenRouter, modelo e comportamento", "ai");
        entry(Icons.CODE, "Editor", "Fonte, salvamento automático e cópias", "editor");
        entry(Icons.MONITOR, "Compilar para PC", "GitHub Actions e Termux", "pc");
        entry(Icons.TERMINAL, "Termux e GitHub", "Configurar, entrar na conta, testar", "termux");
        entry(Icons.INFO, "Sobre", "Versão e como tudo funciona", "about");
    }

    private void entry(int icon, String name, String info, final String target) {
        LinearLayout card = card();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.addView(Ui.image(this, icon, Ui.ACCENT, 24));
        LinearLayout texts = Ui.column(this, 0);
        texts.setPadding(Ui.dp(this, 14), 0, 0, 0);
        texts.addView(Ui.text(this, name, 16, Ui.TEXT));
        texts.addView(Ui.text(this, info, 12, Ui.MUTED));
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(Ui.image(this, Icons.CHEVRON_DOWN, Ui.MUTED, 18));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, SettingsActivity.class).putExtra("category", target));
            }
        });
        content.addView(card);
    }

    // ---------- IA ----------

    private void buildAi() {
        content.addView(Ui.sectionTitle(this, "Chave do OpenRouter"));
        LinearLayout key = card();
        key.addView(hint("A IA usa a sua própria chave (BYOK). Ela fica só neste aparelho, nunca entra em zip, cópia de segurança "
            + "ou GitHub, e vai direto para o OpenRouter."));
        final EditText field = Ui.input(this, "sk-or-v1-...", Prefs.aiKey(this));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setTransformationMethod(PasswordTransformationMethod.getInstance());
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { Prefs.setAiKey(SettingsActivity.this, s.toString()); }
        });
        key.addView(field);
        final TextView status = Ui.text(this, Prefs.hasAiKey(this) ? "Chave salva neste aparelho." : "Nenhuma chave salva ainda.", 12, Ui.MUTED);
        status.setPadding(0, Ui.dp(this, 6), 0, 0);
        key.addView(status);
        key.addView(buttons(
            Ui.button(this, Icons.COPY, "Colar", new Runnable() {
                @Override public void run() {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                        CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(SettingsActivity.this);
                        field.setText(t.toString().trim());
                    }
                }
            }),
            Ui.button(this, Icons.CHECK, "Testar", Ui.ACCENT, Ui.BG, new Runnable() {
                @Override public void run() {
                    if (!Prefs.hasAiKey(SettingsActivity.this)) {
                        status.setText("Cole a chave primeiro.");
                        status.setTextColor(Ui.RED);
                        return;
                    }
                    status.setText("Testando...");
                    status.setTextColor(Ui.MUTED);
                    AiClient.testKey(Prefs.aiKey(SettingsActivity.this), new AiClient.TextListener() {
                        @Override public void onResult(boolean ok, String message) {
                            status.setText(message);
                            status.setTextColor(ok ? Ui.GREEN : Ui.RED);
                        }
                    });
                }
            }),
            Ui.button(this, Icons.TRASH, "Apagar", new Runnable() {
                @Override public void run() {
                    field.setText("");
                    status.setText("Chave apagada.");
                    status.setTextColor(Ui.MUTED);
                }
            })));
        key.addView(buttons(Ui.button(this, Icons.KEY, "Criar chave no OpenRouter", new Runnable() {
            @Override public void run() { open("https://openrouter.ai/keys"); }
        })));
        content.addView(key);

        content.addView(Ui.sectionTitle(this, "Modelo"));
        LinearLayout model = card();
        final TextView current = Ui.text(this, Prefs.aiModel(this), 15, Ui.ACCENT);
        current.setTypeface(Typeface.MONOSPACE);
        model.addView(current);
        model.addView(hint("Modelos com final \":free\" não gastam créditos, mas têm limite de uso. "
            + "Para código, prefira um modelo forte; \"openrouter/auto\" deixa o OpenRouter escolher."));
        model.addView(buttons(Ui.button(this, Icons.SPARK, "Escolher modelo", new Runnable() {
            @Override public void run() {
                ModelPicker.show(SettingsActivity.this, new Runnable() {
                    @Override public void run() { current.setText(Prefs.aiModel(SettingsActivity.this)); }
                });
            }
        })));
        content.addView(model);

        content.addView(Ui.sectionTitle(this, "Comportamento"));
        LinearLayout behavior = card();
        final TextView tempLabel = Ui.text(this, "", 13, Ui.TEXT);
        final SeekBar temp = new SeekBar(this);
        temp.setMax(100);
        temp.setProgress(Prefs.aiTemperature(this));
        tempLabel.setText(tempText(temp.getProgress()));
        temp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                Prefs.setAiTemperature(SettingsActivity.this, v);
                tempLabel.setText(tempText(v));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        behavior.addView(tempLabel);
        behavior.addView(temp);
        behavior.addView(hint("Baixo = código mais certinho. Alto = ideias mais variadas."));
        behavior.addView(check("Aplicar os arquivos sozinha (sem tocar em Aplicar)", Prefs.aiAutoApply(this), new Ui.Action() {
            @Override public void run(int v) { Prefs.setAiAutoApply(SettingsActivity.this, v == 1); }
        }));
        behavior.addView(check("Enviar o fim do console junto (ajuda a corrigir erros)", Prefs.aiSendConsole(this), new Ui.Action() {
            @Override public void run(int v) { Prefs.setAiSendConsole(SettingsActivity.this, v == 1); }
        }));
        content.addView(behavior);

        content.addView(Ui.sectionTitle(this, "Instruções extras"));
        LinearLayout extra = card();
        final EditText extraField = Ui.input(this, "ex.: sempre comente o código em português", Prefs.aiExtra(this));
        extraField.setSingleLine(false);
        extraField.setMinLines(3);
        extraField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        extraField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { Prefs.setAiExtra(SettingsActivity.this, s.toString()); }
        });
        extra.addView(extraField);
        extra.addView(hint("Entram em toda conversa. Os arquivos de texto do projeto aberto são enviados ao modelo escolhido."));
        content.addView(extra);
    }

    private static String tempText(int v) {
        return "Criatividade: " + (v / 100) + "," + String.format(java.util.Locale.US, "%02d", v % 100);
    }

    // ---------- editor ----------

    private void buildEditor() {
        content.addView(Ui.sectionTitle(this, "Texto"));
        LinearLayout font = card();
        final TextView label = Ui.text(this, "Tamanho da letra: " + Prefs.fontSize(this), 14, Ui.TEXT);
        SeekBar bar = new SeekBar(this);
        bar.setMax(17);
        bar.setProgress(Prefs.fontSize(this) - 9);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                Prefs.setFontSize(SettingsActivity.this, v + 9);
                label.setText("Tamanho da letra: " + (v + 9));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        font.addView(label);
        font.addView(bar);
        content.addView(font);

        content.addView(Ui.sectionTitle(this, "Salvamento"));
        LinearLayout save = card();
        final String[] names = {"Rápido (0,5 s)", "Normal (1,5 s)", "Calmo (3 s)", "Lento (5 s)"};
        final int[] values = {500, 1500, 3000, 5000};
        final TextView auto = Ui.text(this, "", 14, Ui.TEXT);
        auto.setText("Salvar depois de parar de digitar: " + nameFor(values, names, Prefs.autosaveMs(this)));
        save.addView(auto);
        save.addView(buttons(Ui.button(this, Icons.SAVE, "Mudar", new Runnable() {
            @Override public void run() {
                Ui.choose(SettingsActivity.this, "Salvar depois de parar de digitar", names, new Ui.Action() {
                    @Override public void run(int i) {
                        Prefs.setAutosaveMs(SettingsActivity.this, values[i]);
                        auto.setText("Salvar depois de parar de digitar: " + names[i]);
                    }
                });
            }
        })));
        save.addView(check("Guardar uma cópia do projeto toda vez que tocar em Rodar", Prefs.backupBeforeRun(this), new Ui.Action() {
            @Override public void run(int v) { Prefs.setBackupBeforeRun(SettingsActivity.this, v == 1); }
        }));
        save.addView(hint("As cópias ficam em \"Cópias\" na lista de projetos (as 15 mais novas de cada projeto)."));
        content.addView(save);
    }

    private static String nameFor(int[] values, String[] names, int v) {
        for (int i = 0; i < values.length; i++) if (values[i] == v) return names[i];
        return v + " ms";
    }

    // ---------- PC ----------

    private void buildPc() {
        content.addView(Ui.sectionTitle(this, "Como funciona"));
        LinearLayout how = card();
        how.addView(hint("O app envia o projeto para um repositório seu no GitHub pelo Termux. O GitHub Actions instala o Solar2D "
            + "num computador Windows dele, compila o jogo e guarda o resultado. O Termux espera terminar e baixa o zip "
            + "para a pasta Download/SolarDroid.\n\nUse em: menu do projeto > Compilar para PC."));
        content.addView(how);

        content.addView(Ui.sectionTitle(this, "Repositório"));
        LinearLayout repo = card();
        final EditText suffix = Ui.input(this, "sufixo do repositório (opcional), ex.: -pc", Prefs.pcRepoSuffix(this));
        suffix.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { Prefs.setPcRepoSuffix(SettingsActivity.this, s.toString()); }
        });
        repo.addView(suffix);
        repo.addView(hint("O nome padrão é o nome do projeto. Com o sufixo \"-pc\", o jogo \"nave\" vai para o repositório \"nave-pc\"."));
        repo.addView(check("Criar repositórios públicos (o Actions é grátis sem limite em público)", Prefs.pcPublic(this), new Ui.Action() {
            @Override public void run(int v) { Prefs.setPcPublic(SettingsActivity.this, v == 1); }
        }));
        repo.addView(check("Manter o Termux aberto no fim, para eu ler o resultado", Prefs.pcKeepOpen(this), new Ui.Action() {
            @Override public void run(int v) { Prefs.setPcKeepOpen(SettingsActivity.this, v == 1); }
        }));
        content.addView(repo);

        content.addView(Ui.sectionTitle(this, "Preparar"));
        LinearLayout prep = card();
        prep.addView(hint("Uma vez só: instalar git e gh no Termux e entrar na sua conta do GitHub."));
        prep.addView(buttons(
            Ui.button(this, Icons.TERMINAL, "Instalar e entrar", Ui.ACCENT, Ui.BG, new Runnable() {
                @Override public void run() { loginGithub(); }
            }),
            Ui.button(this, Icons.CHECK, "Testar", new Runnable() {
                @Override public void run() { testTermux(); }
            })));
        content.addView(prep);
    }

    // ---------- Termux ----------

    private void buildTermux() {
        content.addView(Ui.sectionTitle(this, "Configuração"));
        LinearLayout setup = card();
        setup.addView(hint("1. Instale o Termux pelo F-Droid ou pelo GitHub (a versão da Play Store é antiga).\n"
            + "2. Toque em Configurar e cole o comando no Termux.\n"
            + "3. Permita que o SolarDroid use o Termux quando o Android pedir."));
        setup.addView(buttons(
            Ui.button(this, Icons.SETTINGS, "Configurar", Ui.ACCENT, Ui.BG, new Runnable() {
                @Override public void run() { Termux.showSetup(SettingsActivity.this); }
            }),
            Ui.button(this, Icons.TERMINAL, "Abrir Termux", new Runnable() {
                @Override public void run() { Termux.open(SettingsActivity.this); }
            })));
        content.addView(setup);

        content.addView(Ui.sectionTitle(this, "GitHub"));
        LinearLayout gh = card();
        gh.addView(hint("Entre na sua conta pelo código que aparece no Termux. O escopo \"workflow\" é necessário para o build de PC."));
        gh.addView(buttons(
            Ui.button(this, Icons.BRANCH, "Entrar no GitHub", new Runnable() {
                @Override public void run() { loginGithub(); }
            }),
            Ui.button(this, Icons.CHECK, "Testar tudo", new Runnable() {
                @Override public void run() { testTermux(); }
            })));
        content.addView(gh);

        content.addView(Ui.sectionTitle(this, "Terminal"));
        LinearLayout term = card();
        term.addView(hint("Rode comandos do Termux sem sair do app."));
        term.addView(buttons(Ui.button(this, Icons.TERMINAL, "Abrir terminal", new Runnable() {
            @Override public void run() { startActivity(new Intent(SettingsActivity.this, TerminalActivity.class)); }
        })));
        content.addView(term);
    }

    private void loginGithub() {
        if (!Termux.ensureReady(this)) return;
        Termux.run(this, "pkg install -y git gh unzip && gh auth login -h github.com -p https -w -s workflow "
            + "&& gh auth setup-git; echo; read -p 'Pronto. Aperte Enter para fechar'", false, 3);
    }

    private void testTermux() {
        if (!Termux.ensureReady(this)) return;
        String script = "for t in git gh unzip; do if command -v $t >/dev/null 2>&1; then echo \"ok: $t\"; else echo \"falta: $t (pkg install $t)\"; fi; done; "
            + "if gh auth status >/dev/null 2>&1; then echo 'ok: logado no GitHub'; "
            + "if gh auth status 2>&1 | grep -q workflow; then echo 'ok: escopo workflow'; else echo 'falta: escopo workflow (gh auth refresh -h github.com -s workflow)'; fi; "
            + "else echo 'falta: login (gh auth login)'; fi; "
            + "if [ -d \"$HOME/storage/downloads\" ]; then echo 'ok: acesso a Download'; else echo 'falta: termux-setup-storage'; fi";
        TerminalLog.append("\n$ testando o Termux...\n");
        if (Termux.run(this, script, true, 4)) startActivity(new Intent(this, TerminalActivity.class));
    }

    // ---------- sobre ----------

    private void buildAbout() {
        LinearLayout c = card();
        c.addView(Ui.text(this, "SolarDroid Ultra", 18, Ui.ACCENT));
        c.addView(hint("Versão 3.0. IDE de jogos Solar2D que roda no Android, baseada no SolarDroid de Nandazdev2 (MIT)."));
        content.addView(c);
        LinearLayout t = card();
        t.addView(Ui.text(this, "O que tem aqui", 15, Ui.TEXT));
        t.addView(hint("Assistente IA com a sua chave do OpenRouter, que lê o projeto e escreve os arquivos.\n"
            + "Compilar para PC pelo GitHub Actions, controlado pelo Termux.\n"
            + "Verificador de projeto, compartilhar zip, cópias de segurança e APK dos jogos."));
        content.addView(t);
    }
}
