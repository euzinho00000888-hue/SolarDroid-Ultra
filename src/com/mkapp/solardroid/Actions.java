package com.mkapp.solardroid;

import android.app.Activity;
import android.content.Intent;
import android.widget.CheckBox;
import android.widget.EditText;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Exportação para PC e envio para o GitHub, usados na lista e no editor. */
public final class Actions {

    private static String stamp() {
        return new SimpleDateFormat("MMdd-HHmmss", Locale.US).format(new Date());
    }

    public static void exportPc(final Activity a, final File project) {
        if (!Downloads.ensurePermission(a)) return;
        final String name = project.getName();
        try {
            String path = Downloads.save(a, FileUtil.slug(name) + "-PC-" + stamp() + ".zip", "application/zip",
                new Downloads.Writer() {
                    @Override public void write(OutputStream out) throws IOException {
                        Exporter.forPc(project, name, FileUtil.slug(name) + "/", out);
                    }
                });
            Ui.message(a, "Exportado para PC", "Salvo em:\n" + path
                + "\n\nPasse para o computador, extraia e abra o main.lua no Solar2D Simulator "
                + "(no Windows: abrir-no-pc.bat). Para gerar .exe, use File > Build no Simulator.");
        } catch (Exception e) {
            Ui.message(a, "Erro ao exportar", String.valueOf(e.getMessage()));
        }
    }

    public static void github(final Activity a, final File project) {
        if (!Downloads.ensurePermission(a) || !Termux.ensureReady(a)) return;
        final EditText repo = Ui.input(a, "nome-do-repositorio", FileUtil.slug(project.getName()));
        final EditText msg = Ui.input(a, "o que mudou", "Atualização pelo SolarDroid");
        final CheckBox isPublic = new CheckBox(a);
        isPublic.setText("Repositório público (só na criação)");
        isPublic.setTextColor(Ui.TEXT);
        Ui.dialog(a).setTitle("Enviar para o GitHub")
            .setView(Ui.padded(a, repo, msg, isPublic))
            .setPositiveButton("Enviar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    push(a, project, FileUtil.slug(repo.getText().toString().trim()),
                        msg.getText().toString().trim(), isPublic.isChecked());
                }
            })
            .setNeutralButton("Configurar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { Termux.showSetup(a); }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private static void push(Activity a, final File project, String repo, String message, boolean isPublic) {
        try {
            String zip = Downloads.save(a, "envio-" + repo + "-" + stamp() + ".zip", "application/zip",
                new Downloads.Writer() {
                    @Override public void write(OutputStream out) throws IOException {
                        Exporter.forPc(project, project.getName(), "", out);
                    }
                });
            InputStream in = a.getAssets().open("termux/github_push.sh");
            java.io.ByteArrayOutputStream script = new java.io.ByteArrayOutputStream();
            try {
                FileUtil.copy(in, script);
            } finally {
                in.close();
            }
            TerminalLog.append("\n$ enviando " + project.getName() + " para o GitHub...\n");
            if (Termux.run(a, script.toString("UTF-8"), true, 2, zip, repo,
                    message.length() == 0 ? "Atualização" : message, isPublic ? "public" : "private")) {
                a.startActivity(new Intent(a, TerminalActivity.class));
            }
        } catch (Exception e) {
            Ui.message(a, "Erro ao enviar", String.valueOf(e.getMessage()));
        }
    }
}
