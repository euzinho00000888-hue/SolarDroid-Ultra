package com.mkapp.solardroid;

import android.app.Activity;
import android.content.Intent;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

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

    // ---------- compilar para PC (GitHub Actions + Termux) ----------

    private static String asset(Activity a, String path) throws IOException {
        InputStream in = a.getAssets().open(path);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            FileUtil.copy(in, out);
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    public static void buildPc(final Activity a, final File project) {
        if (!Downloads.ensurePermission(a) || !Termux.ensureReady(a)) return;
        final EditText repo = Ui.input(a, "nome-do-repositorio", FileUtil.slug(project.getName()) + Prefs.pcRepoSuffix(a));
        final EditText msg = Ui.input(a, "o que mudou", "Compilar para PC");
        final CheckBox isPublic = new CheckBox(a);
        isPublic.setText("Repositório público (só na criação)");
        isPublic.setTextColor(Ui.TEXT);
        isPublic.setChecked(Prefs.pcPublic(a));
        TextView info = Ui.text(a, "O Termux envia o projeto para o seu GitHub, o Actions compila no Windows dele e o resultado "
            + "volta para Download/SolarDroid. Demora de 5 a 15 minutos. Em repositório privado, o Windows gasta 2 minutos "
            + "da cota grátis por minuto de uso.", 12, Ui.MUTED);
        info.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
        Ui.dialog(a).setTitle("Compilar para PC (Windows)")
            .setView(Ui.padded(a, info, repo, msg, isPublic))
            .setPositiveButton("Compilar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    Prefs.setPcPublic(a, isPublic.isChecked());
                    startPcBuild(a, project, FileUtil.slug(repo.getText().toString().trim()),
                        msg.getText().toString().trim(), isPublic.isChecked());
                }
            })
            .setNeutralButton("Ver builds", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    pcStatus(a, FileUtil.slug(repo.getText().toString().trim()));
                }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private static void startPcBuild(Activity a, final File project, String repo, String message, boolean isPublic) {
        try {
            final String[][] extras = {
                {".github/workflows/solardroid-pc.yml", asset(a, "pc/pc-build.yml")},
                {".solardroid/build-windows.ps1", asset(a, "pc/build-windows.ps1")},
            };
            String zip = Downloads.save(a, "pc-" + repo + "-" + stamp() + ".zip", "application/zip",
                new Downloads.Writer() {
                    @Override public void write(OutputStream out) throws IOException {
                        Exporter.forPc(project, project.getName(), "", out, extras);
                    }
                });
            String script = asset(a, "termux/build_pc.sh");
            TerminalLog.append("\n$ compilando " + project.getName() + " para PC no GitHub Actions...\n");
            Termux.run(a, script, false, 5, zip, repo, message.length() == 0 ? "Compilar para PC" : message,
                isPublic ? "public" : "private", Prefs.pcKeepOpen(a) ? "1" : "0");
        } catch (Exception e) {
            Ui.message(a, "Erro ao compilar", String.valueOf(e.getMessage()));
        }
    }

    /** Mostra no terminal do app as últimas compilações do repositório e o resultado do último build. */
    public static void pcStatus(Activity a, String repo) {
        if (!Termux.ensureReady(a)) return;
        String script = "echo '--- último build deste aparelho ---'; cat \"$HOME/solardroid-last-build.txt\" 2>/dev/null || echo 'nenhum ainda'; "
            + "echo; echo '--- execuções no GitHub ---'; "
            + "cd \"$HOME/solardroid-projects/$1\" 2>/dev/null && gh run list --workflow solardroid-pc.yml --limit 5 "
            + "|| echo 'este projeto ainda não foi enviado'";
        TerminalLog.append("\n$ builds de PC de " + repo + "\n");
        if (Termux.run(a, script, true, 6, repo)) a.startActivity(new Intent(a, TerminalActivity.class));
    }

    // ---------- compartilhar ----------

    /** Abre a folha de compartilhar do Android com o projeto em zip. */
    public static void share(final Activity a, final File project) {
        try {
            File dir = new File(a.getCacheDir(), "share");
            FileUtil.delete(dir);
            dir.mkdirs();
            File zip = new File(dir, FileUtil.slug(project.getName()) + ".zip");
            OutputStream os = new java.io.FileOutputStream(zip);
            try {
                Exporter.backup(project, os);
            } finally {
                os.close();
            }
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/zip");
            send.putExtra(Intent.EXTRA_STREAM, ApkProvider.uriFor(a, zip));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(send, "Compartilhar " + project.getName()));
        } catch (Exception e) {
            Ui.message(a, "Erro ao compartilhar", String.valueOf(e.getMessage()));
        }
    }
}
