package com.mkapp.solardroid;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.EditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class BuildApkDialog {

    private static final int REQUEST_SAVE = 2002;
    private static File pendingApk;

    public static void show(final Activity a, final File projectDir) {
        final SharedPreferences prefs = a.getSharedPreferences("build", 0);
        final String key = projectDir.getName();
        String suffix = FileUtil.slug(key).toLowerCase().replaceAll("[^a-z0-9]", "");
        final EditText name = Ui.input(a, "Nome do app", prefs.getString(key + ".name", key));
        final EditText pkg = Ui.input(a, "com.exemplo.jogo",
            prefs.getString(key + ".package", "com.solardroid.jogo" + suffix));
        final EditText version = Ui.input(a, "Versão", prefs.getString(key + ".version", "1.0"));
        Ui.dialog(a).setTitle("Compilar APK")
            .setView(Ui.padded(a, Ui.text(a, "Nome do app", 12, Ui.MUTED), name,
                Ui.text(a, "Pacote", 12, Ui.MUTED), pkg,
                Ui.text(a, "Versão (ícone: coloque um icon.png no projeto)", 12, Ui.MUTED), version))
            .setPositiveButton("Compilar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String n = name.getText().toString().trim();
                    String p = pkg.getText().toString().trim();
                    String v = version.getText().toString().trim();
                    if (n.length() == 0 || v.length() == 0) {
                        Ui.toast(a, "Preencha todos os campos");
                    } else if (!p.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")) {
                        Ui.toast(a, "Pacote inválido (ex: com.exemplo.jogo)");
                    } else {
                        int code = prefs.getInt(key + ".code", 0) + 1;
                        prefs.edit().putString(key + ".name", n).putString(key + ".package", p)
                            .putString(key + ".version", v).putInt(key + ".code", code).apply();
                        start(a, projectDir, p, n, v, code);
                    }
                }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private static void start(final Activity a, final File dir, final String pkg, final String name,
                              final String version, final int code) {
        // plugins nativos do build.settings são baixados (e aprovados) antes de compilar
        Plugins.prepare(a, dir, new Plugins.Done() {
            @Override public void run(java.util.List<PluginTools.Installed> plugins) {
                build(a, dir, pkg, name, version, code, plugins);
            }
        });
    }

    private static void build(final Activity a, final File dir, final String pkg, final String name,
                              final String version, final int code, final java.util.List<PluginTools.Installed> plugins) {
        final ProgressDialog progress = new ProgressDialog(a);
        progress.setTitle("Compilando APK...");
        progress.setMessage("Iniciando...");
        progress.setCancelable(false);
        progress.show();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    ApkBuilder builder = new ApkBuilder(a.getApplicationContext());
                    builder.setProgressListener(new ApkBuilder.ProgressListener() {
                        @Override public void onProgress(final String message) {
                            a.runOnUiThread(new Runnable() {
                                @Override public void run() { progress.setMessage(message); }
                            });
                        }
                    });
                    final File apk = builder.buildApk(dir, pkg, name, version, code, plugins);
                    a.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            progress.dismiss();
                            done(a, apk);
                        }
                    });
                } catch (final Exception e) {
                    a.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            progress.dismiss();
                            Ui.message(a, "Erro no build", String.valueOf(e.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private static void done(final Activity a, final File apk) {
        Ui.dialog(a).setTitle("APK pronto!")
            .setMessage(apk.getName() + " (" + (apk.length() / 1024 / 1024) + " MB)")
            .setPositiveButton("Instalar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { install(a, apk); }
            })
            .setNeutralButton("Salvar como...", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    pendingApk = apk;
                    a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/vnd.android.package-archive")
                        .putExtra(Intent.EXTRA_TITLE, apk.getName()), REQUEST_SAVE);
                }
            })
            .setNegativeButton("Fechar", null).show();
    }

    public static boolean handleResult(Activity a, int request, Intent data) {
        if (request != REQUEST_SAVE) return false;
        try {
            InputStream in = new FileInputStream(pendingApk);
            OutputStream out = a.getContentResolver().openOutputStream(data.getData());
            try {
                FileUtil.copy(in, out);
            } finally {
                in.close();
                out.close();
            }
            Ui.toast(a, "APK salvo");
        } catch (Exception e) {
            Ui.toast(a, "Erro ao salvar: " + e.getMessage());
        }
        return true;
    }

    private static void install(Activity a, File apk) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.getPackageName())));
                Ui.toast(a, "Permita instalar apps e compile de novo");
                return;
            }
            Uri uri = Build.VERSION.SDK_INT >= 24 ? ApkProvider.uriFor(a, apk) : Uri.fromFile(apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(i);
        } catch (Exception e) {
            Ui.message(a, "Não foi possível instalar", e.getMessage() + "\nUse \"Salvar como...\".");
        }
    }
}
