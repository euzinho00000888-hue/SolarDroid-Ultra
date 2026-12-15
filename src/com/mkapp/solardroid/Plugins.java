package com.mkapp.solardroid;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.os.Build;

import com.naef.jnlua.LuaState;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipException;

/**
 * Plugins nativos (libplugin.NOME.so) declarados em settings.plugins do build.settings.
 *
 * - Ao rodar: baixa o .tgz (uma vez), separa o .so da arquitetura do aparelho e põe o caminho no package.cpath.
 * - Ao compilar o APK: o ApkBuilder copia os .so para lib/ABI/ dentro do APK.
 *
 * Código nativo roda com os mesmos poderes do app, então cada url precisa ser aprovada uma vez.
 */
public final class Plugins {

    public interface Done {
        void run(List<PluginTools.Installed> plugins);
    }

    private static final long MAX_DOWNLOAD = 150L * 1024 * 1024;
    private static final long MAX_UNPACKED = 300L * 1024 * 1024;

    /** Pasta com os .so do projeto que está rodando no preview (null = nenhum). */
    private static volatile File runDir;

    private Plugins() {}

    // ------------------------------------------------------------------ cache e confiança

    private static File root(Context c) {
        return new File(c.getFilesDir(), "plugins");
    }

    private static File dirFor(Context c, PluginTools.Spec spec) {
        return new File(root(c), FileUtil.slug(spec.name) + "-" + sha1(spec.url).substring(0, 10));
    }

    private static String sha1(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x & 0xFF));
            return b.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Set<String> trusted(Context c) {
        return new HashSet<String>(c.getSharedPreferences("plugins", 0).getStringSet("trusted", new HashSet<String>()));
    }

    private static void trust(Context c, List<PluginTools.Spec> specs) {
        Set<String> all = trusted(c);
        for (PluginTools.Spec s : specs) all.add(s.url);
        c.getSharedPreferences("plugins", 0).edit().putStringSet("trusted", all).apply();
    }

    // ------------------------------------------------------------------ baixar

    /**
     * Garante que os plugins do projeto estão baixados e devolve as bibliotecas de cada um (na tela, no
     * fim). Sem plugins declarados, devolve uma lista vazia na hora. A primeira vez que uma url aparece,
     * pergunta se pode baixar.
     */
    public static void prepare(final Activity a, File project, final Done done) {
        final List<PluginTools.Spec> specs = PluginTools.downloadable(PluginTools.forProject(project));
        if (specs.isEmpty()) {
            done.run(new ArrayList<PluginTools.Installed>());
            return;
        }
        for (PluginTools.Spec s : specs) {
            String problem = s.problem();
            if (problem != null) {
                Ui.message(a, "Plugin inválido no build.settings", s.name + ": " + problem);
                return;
            }
        }
        final List<PluginTools.Spec> unknown = new ArrayList<PluginTools.Spec>();
        Set<String> ok = trusted(a);
        for (PluginTools.Spec s : specs) if (!ok.contains(s.url)) unknown.add(s);
        if (unknown.isEmpty()) {
            download(a, specs, done);
            return;
        }
        StringBuilder msg = new StringBuilder("Este projeto quer baixar código nativo (.so) e executá-lo no app:\n\n");
        for (PluginTools.Spec s : unknown) msg.append("• ").append(s.name).append("\n  ").append(s.url).append("\n");
        msg.append("\nUm plugin pode acessar tudo que o app acessa. Continue só se você confia na origem.");
        Ui.confirm(a, "Baixar plugins nativos?", msg.toString(), "Baixar e confiar", new Runnable() {
            @Override public void run() {
                trust(a, unknown);
                download(a, specs, done);
            }
        });
    }

    private static void download(final Activity a, final List<PluginTools.Spec> specs, final Done done) {
        final ProgressDialog progress = new ProgressDialog(a);
        progress.setTitle("Plugins nativos");
        progress.setMessage("Verificando...");
        progress.setCancelable(false);
        progress.show();
        new Thread(new Runnable() {
            @Override public void run() {
                final List<PluginTools.Installed> result = new ArrayList<PluginTools.Installed>();
                try {
                    ApkBuilder.ProgressListener say = new ApkBuilder.ProgressListener() {
                        @Override public void onProgress(final String m) {
                            a.runOnUiThread(new Runnable() {
                                @Override public void run() { progress.setMessage(m); }
                            });
                        }
                    };
                    for (PluginTools.Spec s : specs) {
                        PluginTools.Installed in = ensure(a, s, say);
                        for (String w : in.warnings) ConsoleLog.add("[plugin] " + s.name + ": " + w);
                        result.add(in);
                    }
                    a.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            progress.dismiss();
                            if (!a.isFinishing()) done.run(result);
                        }
                    });
                } catch (final Exception e) {
                    ConsoleLog.add("[plugin] erro: " + e.getMessage());
                    a.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            progress.dismiss();
                            if (!a.isFinishing()) Ui.message(a, "Erro nos plugins nativos", String.valueOf(e.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private static PluginTools.Installed ensure(Context c, PluginTools.Spec spec, ApkBuilder.ProgressListener say) throws IOException {
        File dir = dirFor(c, spec);
        if (!new File(dir, ".ok").isFile()) {
            say.onProgress("Baixando " + spec.name + "...");
            fetch(spec, dir);
            ConsoleLog.add("[plugin] " + spec.name + " baixado de " + spec.url);
        }
        PluginTools.Installed in = PluginTools.scan(spec, dir);
        if (in.byAbi.isEmpty()) {
            FileUtil.delete(dir);
            throw new IOException(spec.name + ": nenhuma biblioteca .so no cache; tente de novo");
        }
        return in;
    }

    private static void fetch(PluginTools.Spec spec, File dir) throws IOException {
        FileUtil.delete(dir);
        dir.mkdirs();
        HttpURLConnection con = (HttpURLConnection) new URL(spec.url).openConnection();
        con.setConnectTimeout(20000);
        con.setReadTimeout(30000);
        con.setRequestProperty("User-Agent", "SolarDroid-Ultra");
        try {
            int code = con.getResponseCode();
            if (code != 200) throw new IOException(spec.name + ": o servidor respondeu HTTP " + code + " para a url do plugin");
            if (!"https".equals(con.getURL().getProtocol())) throw new IOException(spec.name + ": a url redirecionou para fora de https");
            InputStream in = new Limited(con.getInputStream(), MAX_DOWNLOAD);
            PluginTools.Installed got;
            try {
                got = PluginTools.extractTgz(spec, in, dir, MAX_UNPACKED);
            } catch (ZipException e) {
                throw new IOException(spec.name + ": o arquivo baixado não é um .tgz (confira a url)");
            } finally {
                in.close();
            }
            if (got.byAbi.isEmpty()) throw new IOException(spec.name + ": o pacote não tem nenhuma biblioteca .so");
            FileUtil.write(new File(dir, ".ok"), spec.url);
        } catch (IOException e) {
            FileUtil.delete(dir);
            throw e;
        } finally {
            con.disconnect();
        }
    }

    private static final class Limited extends FilterInputStream {
        private long left;
        Limited(InputStream in, long max) { super(in); left = max; }
        @Override public int read() throws IOException {
            int b = super.read();
            if (b >= 0 && --left < 0) throw new IOException("Download grande demais");
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) {
                left -= n;
                if (left < 0) throw new IOException("Download grande demais");
            }
            return n;
        }
    }

    // ------------------------------------------------------------------ preview (rodar dentro da IDE)

    /** Baixa os plugins, deixa os .so no caminho do Lua e só então chama launch (que abre o jogo). */
    public static void runPreview(final Activity a, File project, final Runnable launch) {
        prepare(a, project, new Done() {
            @Override public void run(List<PluginTools.Installed> plugins) {
                try {
                    useForPreview(a, plugins);
                } catch (Exception e) {
                    Ui.message(a, "Plugins nativos", String.valueOf(e.getMessage()));
                    return;
                }
                launch.run();
            }
        });
    }

    private static void useForPreview(Context c, List<PluginTools.Installed> plugins) throws IOException {
        File dir = new File(c.getFilesDir(), "plugin-run");
        FileUtil.delete(dir);
        runDir = null;
        if (plugins.isEmpty()) return;

        boolean is64 = Build.VERSION.SDK_INT >= 23
            ? android.os.Process.is64Bit() : c.getApplicationInfo().nativeLibraryDir.contains("64");
        String[] candidates = is64 ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        String abi = null;
        for (String cand : candidates) {
            boolean all = true;
            for (PluginTools.Installed p : plugins) if (!p.byAbi.containsKey(cand)) all = false;
            if (all) { abi = cand; break; }
        }
        if (abi == null) {
            StringBuilder why = new StringBuilder("Este aparelho roda o app como " + (candidates.length > 0 ? candidates[0] : "?")
                + ", e falta biblioteca para isso:\n");
            for (PluginTools.Installed p : plugins) why.append("• ").append(p.spec.name).append(": só tem ").append(p.byAbi.keySet()).append("\n");
            throw new IOException(why.toString().trim());
        }

        dir.mkdirs();
        List<File> deps = new ArrayList<File>();
        for (PluginTools.Installed p : plugins) {
            for (File so : p.byAbi.get(abi)) {
                File copy = new File(dir, so.getName());
                InputStream in = new FileInputStream(so);
                OutputStream out = new FileOutputStream(copy);
                try {
                    FileUtil.copy(in, out);
                } finally {
                    in.close();
                    out.close();
                }
                copy.setReadOnly();
                if (!copy.getName().startsWith("libplugin.")) deps.add(copy);
            }
        }
        // bibliotecas de apoio (não são plugins) precisam estar carregadas antes do plugin que depende delas
        for (int pass = 0; pass < 2; pass++) {
            for (File d : deps) {
                try {
                    System.load(d.getAbsolutePath());
                } catch (Throwable ignored) {
                    // já carregada, ou depende de outra que ainda não foi
                }
            }
        }
        runDir = dir;
        ConsoleLog.add("[plugin] preview com " + plugins.size() + " plugin(s) nativo(s) (" + abi + ")");
    }

    /** Chamado quando o Lua do jogo nasce: põe a pasta dos plugins na frente do package.cpath. */
    public static void applyCpath(LuaState L) {
        File d = runDir;
        if (d == null || L == null) return;
        L.getGlobal("package");
        L.getField(-1, "cpath");
        String old = L.toString(-1);
        L.pop(1);
        L.pushString(d.getAbsolutePath() + "/lib?.so;" + (old == null ? "" : old));
        L.setField(-2, "cpath");
        L.pop(1);
    }

    // ------------------------------------------------------------------ tela "Plugins nativos"

    public static void showManager(final Activity a, final File project) {
        final List<PluginTools.Spec> declared = PluginTools.forProject(project);
        if (declared.isEmpty()) {
            final boolean canCreate = !new File(project, "build.settings").exists();
            android.app.AlertDialog.Builder b = Ui.dialog(a).setTitle("Plugins nativos")
                .setMessage("Nenhum plugin declarado. No build.settings do projeto:\n\n"
                    + "settings =\n{\n    plugins =\n    {\n        [\"plugin.nome\"] =\n        {\n"
                    + "            publisherId = \"com.autor\",\n            supportedPlatforms =\n            {\n"
                    + "                android = { url = \"https://.../plugin.nome-android.tgz\" },\n"
                    + "            },\n        },\n    },\n}\n\n"
                    + "O app baixa o .tgz, usa o libplugin.nome.so ao rodar e o põe dentro do APK ao compilar.")
                .setNegativeButton("Fechar", null);
            if (canCreate) {
                b.setPositiveButton("Criar build.settings", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            boolean land = "landscape".equals(Exporter.configValue(project, "orientation", "portrait"));
                            FileUtil.write(new File(project, "build.settings"), PluginTools.starterSettings(land));
                            Ui.toast(a, "build.settings criado. Abra-o no editor e tire os \"--\" do bloco plugins.");
                        } catch (IOException e) {
                            Ui.toast(a, "Não consegui criar: " + e.getMessage());
                        }
                    }
                });
            }
            b.show();
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (PluginTools.Spec s : declared) {
            sb.append("• ").append(s.name).append("\n  ");
            String problem = s.problem();
            if (PluginTools.BUNDLED.contains(s.name)) {
                sb.append("já vem dentro do app");
            } else if (s.url == null) {
                sb.append("sem supportedPlatforms.android.url (ignorado)");
            } else if (problem != null) {
                sb.append("inválido: ").append(problem);
            } else {
                File dir = dirFor(a, s);
                if (new File(dir, ".ok").isFile()) {
                    PluginTools.Installed in = PluginTools.scan(s, dir);
                    sb.append("baixado (").append(in.byAbi.keySet().toString().replaceAll("[\\[\\]]", "")).append(")");
                } else {
                    sb.append("ainda não baixado");
                }
                sb.append(trusted(a).contains(s.url) ? ", url aprovada" : ", url ainda não aprovada");
            }
            sb.append("\n");
        }
        Ui.dialog(a).setTitle("Plugins nativos").setMessage(sb.toString().trim())
            .setPositiveButton("Baixar agora", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    prepare(a, project, new Done() {
                        @Override public void run(List<PluginTools.Installed> plugins) {
                            Ui.toast(a, plugins.isEmpty() ? "Nada para baixar" : "Plugins prontos: " + plugins.size());
                        }
                    });
                }
            })
            .setNeutralButton("Limpar cache", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    FileUtil.delete(root(a));
                    Ui.toast(a, "Cache de plugins apagado");
                }
            })
            .setNegativeButton("Fechar", null).show();
    }
}
