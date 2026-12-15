package com.mkapp.solardroid;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

public class EditorActivity extends Activity {

    private static final int REQUEST_IMPORT = 1001;

    private File projectDir, currentFile;
    private String projectName;
    private CodeEditor editor;
    private TextView title, status, consoleView;
    private ScrollView consoleScroll;
    private LinearLayout sideMenu, fileList, consolePanel;
    private boolean loaded;
    private long diskStamp;

    private final Runnable autosave = new Runnable() {
        @Override public void run() { save(); }
    };
    private final Runnable checker = new Runnable() {
        @Override public void run() { showStatus(); }
    };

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

        FrameLayout stack = new FrameLayout(this);
        stack.addView(buildMain(), new FrameLayout.LayoutParams(-1, -1));
        sideMenu = buildSideMenu();
        sideMenu.setVisibility(View.GONE);
        sideMenu.setElevation(Ui.dp(this, 16));
        stack.addView(sideMenu, new FrameLayout.LayoutParams(Ui.dp(this, 290), -1));
        setContentView(stack);

        File main = new File(projectDir, "main.lua");
        String last = state != null ? state.getString("file") : null;
        openFile(last != null && new File(last).isFile() ? new File(last) : main);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (currentFile != null) out.putString("file", currentFile.getAbsolutePath());
    }

    private TextView tool(String label, final Runnable action) {
        return Ui.button(this, label, action);
    }

    private TextView tool(int icon, String label, final Runnable action) {
        return Ui.button(this, icon, label, action);
    }

    private LinearLayout buildMain() {
        LinearLayout root = Ui.column(this, Ui.BG);

        LinearLayout top = Ui.bar(this);
        top.addView(Ui.iconButton(this, Icons.MENU, new Runnable() {
            @Override public void run() { toggleMenu(); }
        }));
        title = Ui.text(this, "", 14, Ui.TEXT);
        title.setSingleLine(true);
        title.setPadding(Ui.dp(this, 10), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.add(top, Ui.iconButton(this, Icons.SPARK, Ui.RAISED, Ui.ACCENT, new Runnable() {
            @Override public void run() { openAi(null); }
        }), 6);
        Ui.add(top, Ui.iconButton(this, Icons.MORE, new Runnable() {
            @Override public void run() { showMore(); }
        }), 6);
        Ui.add(top, Ui.button(this, Icons.PLAY, "Rodar", Ui.ACCENT, Ui.BG, new Runnable() {
            @Override public void run() { runProject(); }
        }), 6);
        root.addView(top);

        LinearLayout tools = Ui.bar(this);
        Ui.add(tools, Ui.iconButton(this, Icons.UNDO, new Runnable() { @Override public void run() { editor.undo(); } }), 0);
        Ui.add(tools, Ui.iconButton(this, Icons.REDO, new Runnable() { @Override public void run() { editor.redo(); } }), 6);
        Ui.add(tools, tool(Icons.SEARCH, "Buscar", new Runnable() { @Override public void run() { showSearch(); } }), 6);
        Ui.add(tools, tool(Icons.CODE, "Trechos", new Runnable() { @Override public void run() { showSnippets(); } }), 6);
        Ui.add(tools, tool(Icons.PALETTE, "Cor", new Runnable() { @Override public void run() { showColorPicker(); } }), 6);
        Ui.add(tools, tool(Icons.LINE, "Ir p/ linha", new Runnable() { @Override public void run() { askLine(); } }), 6);
        Ui.add(tools, Ui.iconButton(this, Icons.ZOOM_OUT, new Runnable() { @Override public void run() { zoom(-1); } }), 6);
        Ui.add(tools, Ui.iconButton(this, Icons.ZOOM_IN, new Runnable() { @Override public void run() { zoom(1); } }), 6);
        root.addView(Ui.scrollRow(this, tools));

        editor = new CodeEditor(this);
        editor.setTextSize(Prefs.fontSize(this));
        editor.setOnCodeChange(new Runnable() {
            @Override public void run() {
                editor.removeCallbacks(autosave);
                editor.postDelayed(autosave, Prefs.autosaveMs(EditorActivity.this));
                editor.removeCallbacks(checker);
                editor.postDelayed(checker, 700);
            }
        });
        root.addView(editor, new LinearLayout.LayoutParams(-1, 0, 2f));

        status = Ui.text(this, "", 12, Ui.MUTED);
        status.setBackgroundColor(Ui.SURFACE);
        status.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        root.addView(status);

        LinearLayout keys = Ui.bar(this);
        String[] symbols = {"Tab", "(", ")", "\"", "=", ",", ".", ":", "{", "}", "[", "]", "+", "-", "*", "/", "<", ">", "~", "#", "_", "'"};
        for (final String s : symbols) {
            Ui.add(keys, tool(s, new Runnable() {
                @Override public void run() { editor.insert(s.equals("Tab") ? "    " : s); }
            }), 4);
        }
        root.addView(Ui.scrollRow(this, keys));

        LinearLayout bar = Ui.bar(this);
        bar.addView(tool(Icons.TERMINAL, "Console", new Runnable() {
            @Override public void run() {
                boolean show = consolePanel.getVisibility() != View.VISIBLE;
                consolePanel.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        }));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        Ui.add(bar, tool(Icons.BUG, "Ver erro", new Runnable() { @Override public void run() { goToError(); } }), 6);
        Ui.add(bar, Ui.button(this, Icons.SPARK, "Corrigir com IA", Ui.RAISED, Ui.ACCENT, new Runnable() {
            @Override public void run() {
                openAi("Rodei o jogo e deu erro (veja o console). Corrija.");
            }
        }), 6);
        Ui.add(bar, Ui.iconButton(this, Icons.COPY, new Runnable() {
            @Override public void run() {
                ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("console", ConsoleLog.getAll()));
                Ui.toast(EditorActivity.this, "Log copiado");
            }
        }), 6);
        Ui.add(bar, Ui.iconButton(this, Icons.TRASH, new Runnable() {
            @Override public void run() {
                ConsoleLog.clear();
                refreshConsole();
            }
        }), 6);
        root.addView(bar);

        consolePanel = Ui.column(this, 0xFF090A0E);
        consoleView = Ui.text(this, "", 11, Ui.GREEN);
        consoleView.setTypeface(Typeface.MONOSPACE);
        consoleView.setTextIsSelectable(true);
        consoleView.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        consoleScroll = new ScrollView(this);
        consoleScroll.addView(consoleView);
        consolePanel.addView(consoleScroll);
        root.addView(consolePanel, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    private void showMore() {
        save();
        Ui.menu(this, projectName,
            new Ui.Section("Inteligência artificial",
                new Ui.Item(Icons.SPARK, "Conversar com a IA", new Runnable() {
                    @Override public void run() { openAi(null); }
                }),
                new Ui.Item(Icons.BUG, "Corrigir o erro do console", new Runnable() {
                    @Override public void run() { openAi("Rodei o jogo e deu erro (veja o console). Corrija."); }
                })),
            new Ui.Section("Compilar",
                new Ui.Item(Icons.MONITOR, "Compilar para PC (GitHub Actions)", new Runnable() {
                    @Override public void run() { Actions.buildPc(EditorActivity.this, projectDir); }
                }),
                new Ui.Item(Icons.PHONE, "Compilar APK", new Runnable() {
                    @Override public void run() { BuildApkDialog.show(EditorActivity.this, projectDir); }
                }),
                new Ui.Item(Icons.BOX, "Plugins nativos (.so)", new Runnable() {
                    @Override public void run() { Plugins.showManager(EditorActivity.this, projectDir); }
                }),
                new Ui.Item(Icons.BOX, "Exportar para PC (zip do projeto)", new Runnable() {
                    @Override public void run() { Actions.exportPc(EditorActivity.this, projectDir); }
                })),
            new Ui.Section("Projeto",
                new Ui.Item(Icons.CHECKLIST, "Verificar projeto", new Runnable() {
                    @Override public void run() { showCheck(); }
                }),
                new Ui.Item(Icons.SAVE, "Salvar cópia de segurança", new Runnable() {
                    @Override public void run() { makeBackup(); }
                }),
                new Ui.Item(Icons.HISTORY, "Restaurar cópia", new Runnable() {
                    @Override public void run() { showBackups(); }
                }),
                new Ui.Item(Icons.SHARE, "Compartilhar projeto (zip)", new Runnable() {
                    @Override public void run() { Actions.share(EditorActivity.this, projectDir); }
                })),
            new Ui.Section("GitHub e Termux",
                new Ui.Item(Icons.BRANCH, "Enviar para o GitHub", new Runnable() {
                    @Override public void run() { Actions.github(EditorActivity.this, projectDir); }
                }),
                new Ui.Item(Icons.TERMINAL, "Terminal", new Runnable() {
                    @Override public void run() { startActivity(new Intent(EditorActivity.this, TerminalActivity.class)); }
                })),
            new Ui.Section("Ajustes",
                new Ui.Item(Icons.SETTINGS, "Ajustes do app", new Runnable() {
                    @Override public void run() { startActivity(new Intent(EditorActivity.this, SettingsActivity.class)); }
                })));
    }

    private void openAi(String prompt) {
        save();
        String rel = "";
        if (currentFile != null && currentFile.getPath().startsWith(projectDir.getPath() + File.separator)) {
            rel = currentFile.getPath().substring(projectDir.getPath().length() + 1);
        }
        Intent i = new Intent(this, AiChatActivity.class).putExtra("projectName", projectName).putExtra("openFile", rel);
        if (prompt != null) i.putExtra("autoPrompt", prompt);
        startActivity(i);
    }

    private void showCheck() {
        final java.util.List<ProjectCheck.Finding> found = ProjectCheck.run(projectDir);
        android.app.AlertDialog.Builder b = Ui.dialog(this).setTitle("Verificar projeto")
            .setMessage(ProjectCheck.summary(found, 25))
            .setNegativeButton("Fechar", null);
        if (!found.isEmpty()) {
            b.setPositiveButton("Corrigir com IA", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    openAi(ProjectCheck.asPrompt(found));
                }
            });
        }
        b.show();
    }

    private void makeBackup() {
        try {
            ProjectManager.backup(this, projectDir);
            Ui.toast(this, "Cópia guardada");
        } catch (Exception e) {
            Ui.toast(this, "Erro: " + e.getMessage());
        }
    }

    private void showBackups() {
        Backups.show(this, projectName, new Runnable() {
            @Override public void run() {
                openFile(new File(projectDir, "main.lua"), false);
                refreshFiles();
            }
        });
    }

    private void showSearch() {
        final EditText find = Ui.input(this, "procurar", "");
        final EditText replace = Ui.input(this, "trocar por (opcional)", "");
        final android.app.AlertDialog d = Ui.dialog(this).setTitle("Buscar e trocar")
            .setView(Ui.padded(this, find, replace))
            .setPositiveButton("Próximo", null)
            .setNeutralButton("Trocar tudo", null)
            .setNegativeButton("Fechar", null).create();
        d.show();
        d.getButton(-1).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!editor.findNext(find.getText().toString())) Ui.toast(EditorActivity.this, "Não achei");
            }
        });
        d.getButton(-3).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int n = editor.replaceAll(find.getText().toString(), replace.getText().toString());
                Ui.toast(EditorActivity.this, n + " troca(s)");
            }
        });
    }

    private void showSnippets() {
        String[] names = new String[Templates.SNIPPETS.length];
        for (int i = 0; i < names.length; i++) names[i] = Templates.SNIPPETS[i][0];
        Ui.choose(this, "Inserir trecho", names, new Ui.Action() {
            @Override public void run(int i) { editor.insert(Templates.SNIPPETS[i][1]); }
        });
    }

    private void showColorPicker() {
        final int[] rgb = {255, 180, 84};
        final TextView preview = Ui.text(this, "", 14, Color.BLACK);
        preview.setGravity(Gravity.CENTER);
        preview.setMinHeight(Ui.dp(this, 70));
        final Runnable update = new Runnable() {
            @Override public void run() {
                preview.setBackgroundColor(Color.rgb(rgb[0], rgb[1], rgb[2]));
                preview.setText(luaColor(rgb));
                preview.setTextColor(rgb[0] + rgb[1] * 2 + rgb[2] > 500 ? Color.BLACK : Color.WHITE);
            }
        };
        LinearLayout box = Ui.padded(this, preview);
        for (int i = 0; i < 3; i++) {
            final int channel = i;
            SeekBar bar = new SeekBar(this);
            bar.setMax(255);
            bar.setProgress(rgb[i]);
            bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int value, boolean user) {
                    rgb[channel] = value;
                    update.run();
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(bar);
        }
        update.run();
        Ui.dialog(this).setTitle("Cor").setView(box)
            .setPositiveButton("Inserir", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { editor.insert(luaColor(rgb)); }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private static String luaColor(int[] c) {
        return String.format(Locale.US, "%.2f, %.2f, %.2f", c[0] / 255f, c[1] / 255f, c[2] / 255f);
    }

    private void askLine() {
        Ui.prompt(this, "Ir para a linha", "número", "", new Ui.TextAction() {
            @Override public void run(String t) {
                if (t.matches("\\d{1,6}")) editor.goToLine(Integer.parseInt(t));
            }
        });
    }

    private void zoom(int delta) {
        int size = Math.max(9, Math.min(26, Prefs.fontSize(this) + delta));
        Prefs.setFontSize(this, size);
        editor.setTextSize(size);
    }

    private void goToError() {
        String[] at = LuaTools.lastErrorLocation(ConsoleLog.getAll());
        if (at == null) {
            Ui.toast(this, "Nenhum erro com número de linha no console");
            return;
        }
        File f = new File(projectDir, at[0]);
        if (!f.isFile()) {
            Ui.toast(this, "O erro é em " + at[0] + ", que não está na raiz do projeto");
            return;
        }
        if (!f.equals(currentFile)) openFile(f);
        editor.goToLine(Integer.parseInt(at[1]));
    }

    private void showStatus() {
        if (currentFile == null) return;
        LuaTools.Problem p = currentFile.getName().endsWith(".lua") ? LuaTools.check(editor.getText()) : null;
        status.setText(p == null ? currentFile.getName() : "linha " + p.line + ": " + p.message);
        status.setTextColor(p == null ? Ui.MUTED : Ui.RED);
        Ui.withIcon(status, p == null ? Icons.CHECK : Icons.WARN, p == null ? Ui.GREEN : Ui.RED, 14);
    }

    // ---------- arquivos ----------

    private LinearLayout buildSideMenu() {
        LinearLayout menu = Ui.column(this, Ui.SURFACE);
        menu.setClickable(true);
        LinearLayout top = Ui.bar(this);
        top.addView(Ui.text(this, "Arquivos", 15, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.add(top, Ui.iconButton(this, Icons.FILE, new Runnable() { @Override public void run() { newEntry(false); } }), 4);
        Ui.add(top, Ui.iconButton(this, Icons.FOLDER, new Runnable() { @Override public void run() { newEntry(true); } }), 4);
        Ui.add(top, Ui.iconButton(this, Icons.IMPORT, new Runnable() { @Override public void run() { pickFiles(); } }), 4);
        menu.addView(top);
        fileList = Ui.column(this, Ui.SURFACE);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fileList);
        menu.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return menu;
    }

    private void toggleMenu() {
        boolean show = sideMenu.getVisibility() != View.VISIBLE;
        if (show) refreshFiles();
        sideMenu.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void refreshFiles() {
        fileList.removeAllViews();
        addFiles(projectDir, 0);
    }

    private void addFiles(File dir, int depth) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        for (final File f : files) {
            TextView item = Ui.text(this, f.getName(), 14, f.equals(currentFile) ? Ui.ACCENT : Ui.TEXT);
            Ui.withIcon(item, f.isDirectory() ? Icons.FOLDER : Icons.FILE, f.equals(currentFile) ? Ui.ACCENT : Ui.MUTED, 18);
            item.setPadding(Ui.dp(this, 14 + depth * 18), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (f.isDirectory()) return;
                    if (isText(f)) {
                        openFile(f);
                        toggleMenu();
                    } else {
                        Ui.toast(EditorActivity.this, f.getName() + " não é um arquivo de texto");
                    }
                }
            });
            item.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    fileOptions(f);
                    return true;
                }
            });
            fileList.addView(item);
            if (f.isDirectory()) addFiles(f, depth + 1);
        }
    }

    private static boolean isText(File f) {
        String n = f.getName().toLowerCase(Locale.US);
        return n.endsWith(".lua") || n.endsWith(".txt") || n.endsWith(".json") || n.endsWith(".xml")
            || n.endsWith(".md") || n.endsWith(".settings") || n.endsWith(".csv");
    }

    private void fileOptions(final File f) {
        Ui.choose(this, f.getName(), new String[]{"Renomear", "Excluir"}, new Ui.Action() {
            @Override public void run(int i) {
                if (i == 0) {
                    Ui.prompt(EditorActivity.this, "Novo nome", "nome", f.getName(), new Ui.TextAction() {
                        @Override public void run(String name) { rename(f, name); }
                    });
                } else {
                    Ui.confirm(EditorActivity.this, "Excluir " + f.getName() + "?",
                        "Antes de apagar, uma cópia do projeto é guardada.", "Excluir", new Runnable() {
                            @Override public void run() { delete(f); }
                        });
                }
            }
        });
    }

    private boolean isOpenOrContainsOpen(File f) {
        return currentFile != null && (currentFile.equals(f)
            || currentFile.getPath().startsWith(f.getPath() + File.separator));
    }

    private void rename(File f, String name) {
        if (!FileUtil.isValidName(name)) {
            Ui.toast(this, "Nome inválido");
            return;
        }
        File target = new File(f.getParentFile(), name);
        save();
        boolean wasOpen = isOpenOrContainsOpen(f);
        if (target.exists() || !f.renameTo(target)) {
            Ui.toast(this, "Não foi possível renomear");
            return;
        }
        if (wasOpen) openFile(target.isFile() ? target : new File(projectDir, "main.lua"), false);
        refreshFiles();
    }

    private void delete(File f) {
        save();
        try {
            ProjectManager.backup(this, projectDir);
        } catch (Exception e) {
            Ui.toast(this, "Não consegui guardar a cópia; nada foi apagado");
            return;
        }
        boolean wasOpen = isOpenOrContainsOpen(f);
        FileUtil.delete(f);
        if (wasOpen) openFile(new File(projectDir, "main.lua"), false);
        refreshFiles();
    }

    private void newEntry(final boolean folder) {
        Ui.prompt(this, folder ? "Nova pasta" : "Novo arquivo", folder ? "nome_da_pasta" : "arquivo.lua", "",
            new Ui.TextAction() {
                @Override public void run(String name) {
                    try {
                        if (name.length() == 0) return;
                        File f = FileUtil.inside(projectDir, name);
                        if (folder) {
                            f.mkdirs();
                        } else {
                            f.getParentFile().mkdirs();
                            if (!f.createNewFile()) Ui.toast(EditorActivity.this, "Esse arquivo já existe");
                        }
                        refreshFiles();
                    } catch (Exception e) {
                        Ui.toast(EditorActivity.this, "Erro: " + e.getMessage());
                    }
                }
            });
    }

    private void pickFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (BuildApkDialog.handleResult(this, request, data)) return;
        if (request != REQUEST_IMPORT) return;
        int count = 0;
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) if (importFile(clip.getItemAt(i).getUri())) count++;
        } else if (data.getData() != null && importFile(data.getData())) {
            count = 1;
        }
        Ui.toast(this, count + " arquivo(s) importado(s)");
        refreshFiles();
    }

    private boolean importFile(Uri uri) {
        String name = null;
        try {
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int column = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && column >= 0) name = c.getString(column);
                c.close();
            }
            if (name == null) name = uri.getLastPathSegment();
            name = new File(name).getName();
            File dest = FileUtil.inside(projectDir, name);
            if (dest.equals(currentFile)) {
                Ui.toast(this, name + " está aberto; feche antes de substituir");
                return false;
            }
            InputStream in = getContentResolver().openInputStream(uri);
            OutputStream out = new FileOutputStream(dest);
            try {
                FileUtil.copy(in, out);
            } finally {
                in.close();
                out.close();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openFile(File f) {
        openFile(f, true);
    }

    private void openFile(File f, boolean saveCurrent) {
        if (saveCurrent) save();
        editor.removeCallbacks(autosave);
        currentFile = f;
        try {
            editor.open(f.exists() ? FileUtil.read(f) : "", f.getName().endsWith(".lua") || f.getName().endsWith(".settings"));
            loaded = true;
            diskStamp = f.lastModified();
        } catch (Exception e) {
            // sem isso, o salvamento automático gravaria um arquivo vazio por cima
            loaded = false;
            editor.open("", false);
            Ui.toast(this, "Não consegui abrir " + f.getName() + ": " + e.getMessage());
        }
        title.setText(projectName + " / " + f.getName());
        showStatus();
    }

    /** Só grava quando houve mudança. */
    private void save() {
        if (!loaded || currentFile == null || !editor.isDirty()) return;
        try {
            FileUtil.write(currentFile, editor.getText().toString());
            editor.markSaved();
            diskStamp = currentFile.lastModified();
            projectDir.setLastModified(System.currentTimeMillis());
        } catch (Exception e) {
            Ui.toast(this, "Erro ao salvar: " + e.getMessage());
        }
    }

    private void runProject() {
        save();
        if (Prefs.backupBeforeRun(this)) {
            try {
                ProjectManager.backup(this, projectDir);
            } catch (Exception ignored) {
                // a cópia é um extra; rodar não depende dela
            }
        }
        LuaTools.Problem p = null;
        try {
            p = LuaTools.check(FileUtil.read(new File(projectDir, "main.lua")));
        } catch (Exception e) {
            Ui.toast(this, "O projeto não tem main.lua");
            return;
        }
        final Intent intent = new Intent(this, MainActivity.class).putExtra("projectName", projectName);
        if (p == null) {
            launchPreview(intent);
        } else {
            Ui.confirm(this, "Possível erro no main.lua", "Linha " + p.line + ": " + p.message, "Rodar assim mesmo",
                new Runnable() {
                    @Override public void run() { launchPreview(intent); }
                });
        }
    }

    /** Baixa os plugins nativos do build.settings (se houver) e abre o jogo. */
    private void launchPreview(final Intent intent) {
        Plugins.runPreview(this, projectDir, new Runnable() {
            @Override public void run() { startActivity(intent); }
        });
    }

    private void refreshConsole() {
        consoleView.setText(ConsoleLog.getAll());
        consoleScroll.post(new Runnable() {
            @Override public void run() { consoleScroll.fullScroll(View.FOCUS_DOWN); }
        });
    }

    @Override
    public void onBackPressed() {
        if (sideMenu.getVisibility() == View.VISIBLE) toggleMenu();
        else super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (consoleView != null) refreshConsole();
        reloadIfChangedOutside();
    }

    /** A IA (ou uma restauração) pode ter mudado arquivos enquanto o editor estava em segundo plano. */
    private void reloadIfChangedOutside() {
        if (currentFile == null || !loaded || editor == null || editor.isDirty()) return;
        if (!currentFile.isFile()) {
            openFile(new File(projectDir, "main.lua"), false);
        } else if (currentFile.lastModified() != diskStamp) {
            openFile(currentFile, false);
        }
        if (sideMenu != null && sideMenu.getVisibility() == View.VISIBLE) refreshFiles();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (editor != null) save();
    }
}
