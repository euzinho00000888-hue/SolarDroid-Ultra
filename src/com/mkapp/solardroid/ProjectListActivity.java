package com.mkapp.solardroid;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.InputStream;
import java.util.List;

public class ProjectListActivity extends Activity {

    private static final int REQUEST_ZIP = 1003;

    private LinearLayout list;
    private EditText search;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(this));
        LinearLayout root = Ui.column(this, Ui.BG);

        LinearLayout header = Ui.column(this, Ui.BG);
        header.setPadding(Ui.dp(this, 18), Ui.dp(this, 22), Ui.dp(this, 18), Ui.dp(this, 8));
        TextView title = Ui.text(this, "☀ SolarDroid Ultra", 26, Ui.ACCENT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title);
        header.addView(Ui.text(this, "Crie jogos Solar2D no celular", 13, Ui.MUTED));
        search = Ui.input(this, "Procurar projeto...", "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { refresh(); }
        });
        header.addView(search);
        root.addView(header);

        list = Ui.column(this, Ui.BG);
        list.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 14));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout actions = Ui.bar(this);
        Ui.add(actions, Ui.button(this, "+ Novo projeto", Ui.ACCENT, Ui.BG, new Runnable() {
            @Override public void run() { newProject(); }
        }), 0);
        Ui.add(actions, Ui.button(this, "Importar zip", new Runnable() {
            @Override public void run() { pickZip(); }
        }), 8);
        Ui.add(actions, Ui.button(this, "Terminal", new Runnable() {
            @Override public void run() { startActivity(new Intent(ProjectListActivity.this, TerminalActivity.class)); }
        }), 8);
        Ui.add(actions, Ui.button(this, "Cópias", new Runnable() {
            @Override public void run() {
                Backups.show(ProjectListActivity.this, null, new Runnable() {
                    @Override public void run() { refresh(); }
                });
            }
        }), 8);
        root.addView(Ui.scrollRow(this, actions));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        String query = search.getText().toString().trim().toLowerCase();
        List<File> projects = ProjectManager.listProjects(this);
        int shown = 0;
        for (File p : projects) {
            if (query.length() > 0 && !p.getName().toLowerCase().contains(query)) continue;
            list.addView(card(p));
            shown++;
        }
        if (shown == 0) {
            TextView empty = Ui.text(this, projects.isEmpty()
                ? "Nenhum projeto ainda.\nToque em \"+ Novo projeto\" para começar."
                : "Nada encontrado.", 15, Ui.MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 60), 0, 0);
            list.addView(empty);
        }
    }

    private View card(final File project) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        card.setBackground(Ui.round(this, Ui.SURFACE, 14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(p);

        String initial = project.getName().substring(0, project.getName().offsetByCodePoints(0, 1)).toUpperCase();
        TextView badge = Ui.text(this, initial, 20, Ui.BG);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        int[] colors = {Ui.ACCENT, Ui.BLUE, Ui.GREEN, 0xFFC79BFF, Ui.RED};
        badge.setBackground(Ui.round(this, colors[(project.getName().hashCode() & 0x7fffffff) % colors.length], 12));
        card.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));

        LinearLayout info = Ui.column(this, 0);
        info.setPadding(Ui.dp(this, 12), 0, 0, 0);
        info.addView(Ui.text(this, project.getName(), 17, Ui.TEXT));
        info.addView(Ui.text(this, "Editado " + DateUtils.getRelativeTimeSpanString(project.lastModified()), 12, Ui.MUTED));
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(Ui.button(this, "⋮", new Runnable() {
            @Override public void run() { options(project); }
        }));

        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(ProjectListActivity.this, EditorActivity.class)
                    .putExtra("projectName", project.getName()));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                options(project);
                return true;
            }
        });
        return card;
    }

    private void options(final File project) {
        String[] items = {"Rodar", "Exportar para PC", "Enviar para o GitHub", "Compilar APK", "Duplicar", "Renomear", "Excluir"};
        Ui.choose(this, project.getName(), items, new Ui.Action() {
            @Override public void run(int i) {
                if (i == 0) startActivity(new Intent(ProjectListActivity.this, MainActivity.class)
                    .putExtra("projectName", project.getName()));
                else if (i == 1) Actions.exportPc(ProjectListActivity.this, project);
                else if (i == 2) Actions.github(ProjectListActivity.this, project);
                else if (i == 3) BuildApkDialog.show(ProjectListActivity.this, project);
                else if (i == 4) askName("Duplicar", project.getName() + " copia", project, false);
                else if (i == 5) askName("Renomear", project.getName(), project, true);
                else delete(project);
            }
        });
    }

    private void askName(String title, String value, final File project, final boolean rename) {
        Ui.prompt(this, title, "nome", value, new Ui.TextAction() {
            @Override public void run(String name) {
                try {
                    if (!rename) {
                        ProjectManager.duplicate(ProjectListActivity.this, project, name);
                    } else if (!FileUtil.isValidName(name)
                            || ProjectManager.projectExists(ProjectListActivity.this, name)
                            || !project.renameTo(ProjectManager.getProjectDir(ProjectListActivity.this, name))) {
                        Ui.toast(ProjectListActivity.this, "Nome inválido ou já usado");
                    }
                    refresh();
                } catch (Exception e) {
                    Ui.toast(ProjectListActivity.this, "Erro: " + e.getMessage());
                }
            }
        });
    }

    private void delete(final File project) {
        Ui.confirm(this, "Excluir " + project.getName() + "?",
            "Uma cópia fica em \"Cópias\" caso você se arrependa.", "Excluir", new Runnable() {
                @Override public void run() {
                    try {
                        ProjectManager.backup(ProjectListActivity.this, project);
                        FileUtil.delete(project);
                    } catch (Exception e) {
                        Ui.toast(ProjectListActivity.this, "Não consegui guardar a cópia; nada foi apagado");
                    }
                    refresh();
                }
            });
    }

    private void newProject() {
        final EditText name = Ui.input(this, "Nome do projeto", "");
        final RadioGroup templates = new RadioGroup(this);
        for (int i = 0; i < Templates.NAMES.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(i + 1);
            b.setText(Templates.NAMES[i]);
            b.setTextColor(Ui.TEXT);
            templates.addView(b);
        }
        templates.check(1);
        final CheckBox landscape = new CheckBox(this);
        landscape.setText("Tela deitada (paisagem)");
        landscape.setTextColor(Ui.TEXT);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(Ui.padded(this, name, templates, landscape));
        Ui.dialog(this).setTitle("Novo projeto").setView(scroll)
            .setPositiveButton("Criar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String n = name.getText().toString().trim();
                    try {
                        ProjectManager.createProject(ProjectListActivity.this, n,
                            templates.getCheckedRadioButtonId() - 1, landscape.isChecked());
                        startActivity(new Intent(ProjectListActivity.this, EditorActivity.class).putExtra("projectName", n));
                    } catch (Exception e) {
                        Ui.toast(ProjectListActivity.this, e.getMessage());
                    }
                }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private void pickZip() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_ZIP);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (BuildApkDialog.handleResult(this, request, data)) return;
        if (request != REQUEST_ZIP) return;
        final Uri uri = data.getData();
        String name = "Importado";
        Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
        if (c != null) {
            if (c.moveToFirst() && c.getString(0) != null) name = c.getString(0).replaceAll("(?i)\\.zip$", "");
            c.close();
        }
        Ui.prompt(this, "Nome do projeto", "nome", name, new Ui.TextAction() {
            @Override public void run(String n) {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    try {
                        ProjectManager.importZip(ProjectListActivity.this, n, in);
                    } finally {
                        in.close();
                    }
                    refresh();
                } catch (Exception e) {
                    Ui.message(ProjectListActivity.this, "Não foi possível importar", String.valueOf(e.getMessage()));
                }
            }
        });
    }
}
