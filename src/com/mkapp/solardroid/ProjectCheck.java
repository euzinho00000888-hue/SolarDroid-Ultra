package com.mkapp.solardroid;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Verificador de projeto: erros de sintaxe em todos os .lua, imagens e sons que o código usa e não existem,
 * maiúsculas trocadas (o Android diferencia, o Windows não) e módulos que faltam. Java puro.
 */
public final class ProjectCheck {

    public static final class Finding {
        public final boolean error;
        public final String file, message;
        public final int line;
        Finding(boolean error, String file, int line, String message) {
            this.error = error;
            this.file = file;
            this.line = line;
            this.message = message;
        }
        @Override public String toString() {
            return (error ? "erro  " : "aviso ") + file + (line > 0 ? ":" + line : "") + "  " + message;
        }
    }

    private static final Set<String> ASSET_EXT = new HashSet<String>(Arrays.asList(
        "png", "jpg", "jpeg", "gif", "mp3", "ogg", "wav", "m4a", "aac", "ttf", "otf", "json", "txt", "csv", "xml"));
    private static final Set<String> BUILTIN_MODULES = new HashSet<String>(Arrays.asList(
        "physics", "composer", "widget", "json", "lfs", "sqlite3", "socket", "mime", "ltn12", "ssl", "crypto",
        "string", "table", "math", "os", "io", "package", "coroutine", "debug", "bit", "ffi", "jit", "lpeg",
        "dkjson", "ads", "store", "facebook", "network", "audio", "display", "transition", "timer", "native", "system"));

    private ProjectCheck() {}

    private static void walk(File root, File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            if (f.getName().startsWith(".") || f.getName().endsWith(".tmp")) continue;
            if (f.isDirectory()) walk(root, f, out);
            else out.add(f);
        }
    }

    private static String rel(File root, File f) {
        String r = root.toURI().relativize(f.toURI()).getPath();
        return r;
    }

    public static List<Finding> run(File project) {
        List<Finding> out = new ArrayList<Finding>();
        List<File> files = new ArrayList<File>();
        walk(project, project, files);

        Set<String> exact = new HashSet<String>();
        Map<String, String> lower = new HashMap<String, String>();
        for (File f : files) {
            String r = rel(project, f);
            exact.add(r);
            lower.put(r.toLowerCase(Locale.US), r);
        }

        Set<String> declared = new HashSet<String>();
        for (PluginTools.Spec spec : PluginTools.forProject(project)) declared.add(spec.name);

        if (!exact.contains("main.lua")) out.add(new Finding(true, "main.lua", 0, "o projeto não tem main.lua"));
        if (!exact.contains("config.lua")) out.add(new Finding(false, "config.lua", 0, "não existe; o Solar2D usa o tamanho de tela padrão"));

        for (File f : files) {
            String r = rel(project, f);
            if (f.length() > 8L * 1024 * 1024) {
                out.add(new Finding(false, r, 0, "arquivo grande (" + (f.length() / 1024 / 1024) + " MB); deixa o APK pesado"));
            }
            if (!r.endsWith(".lua") || r.startsWith("widget")) continue;
            String code;
            try {
                code = FileUtil.read(f);
            } catch (IOException e) {
                out.add(new Finding(true, r, 0, "não consegui ler"));
                continue;
            }
            LuaTools.Problem p = LuaTools.check(code);
            if (p != null) out.add(new Finding(true, r, p.line, p.message));
            scanReferences(project, r, code, exact, lower, declared, out);
        }
        return out;
    }

    private static void scanReferences(File project, String file, String code, Set<String> exact,
                                       Map<String, String> lower, Set<String> declared, List<Finding> out) {
        String dir = file.contains("/") ? file.substring(0, file.lastIndexOf('/') + 1) : "";
        List<LuaTools.Token> tokens = LuaTools.tokenize(code);
        for (int i = 0; i < tokens.size(); i++) {
            LuaTools.Token t = tokens.get(i);
            if (t.type != LuaTools.STRING || t.unterminated || t.end - t.start < 3) continue;
            String raw = code.substring(t.start, t.end);
            char q = raw.charAt(0);
            if (q != '"' && q != '\'') continue;
            String value = raw.substring(1, raw.length() - 1);
            if (value.contains(" ") && !value.matches(".*\\.[A-Za-z0-9]{2,4}$")) continue;

            int dot = value.lastIndexOf('.');
            if (dot > 0 && ASSET_EXT.contains(value.substring(dot + 1).toLowerCase(Locale.US))
                    && !value.startsWith("http") && !value.contains("://") && !value.startsWith("/")) {
                verify(file, t.line, value, dir, exact, lower, out);
                continue;
            }
            // require("modulo")
            if (i >= 1 && prevIsRequire(code, tokens, i)) checkModule(file, t.line, value, exact, declared, out);
        }
    }

    private static boolean prevIsRequire(String code, List<LuaTools.Token> tokens, int i) {
        for (int k = i - 1; k >= 0 && k >= i - 2; k--) {
            LuaTools.Token p = tokens.get(k);
            String w = code.substring(p.start, p.end);
            if (w.equals("require")) return true;
            if (!w.equals("(")) return false;
        }
        return false;
    }

    private static void verify(String file, int line, String value, String dir, Set<String> exact,
                               Map<String, String> lower, List<Finding> out) {
        // no Solar2D os caminhos são relativos à raiz do projeto
        if (exact.contains(value)) return;
        // imagens podem existir só em versões @2x, @4x... (o Solar2D escolhe pelo imageSuffix do config.lua)
        int dot = value.lastIndexOf('.');
        String base = value.substring(0, dot), ext = value.substring(dot);
        for (String suffix : new String[]{"@2x", "@3x", "@4x", "@1.5x", "@0.5x"}) {
            if (lower.containsKey((base + suffix + ext).toLowerCase(Locale.US))) return;
        }
        String hit = lower.get(value.toLowerCase(Locale.US));
        if (hit != null) {
            out.add(new Finding(true, file, line, "\"" + value + "\" existe como \"" + hit
                + "\" (no Android maiúsculas e minúsculas importam)"));
        } else if (!dir.isEmpty() && exact.contains(dir + value)) {
            out.add(new Finding(false, file, line, "\"" + value + "\" está em " + dir + ": o caminho é relativo à raiz do projeto"));
        } else if (!value.matches(".*\\.(json|txt|csv|xml)$")) {
            // arquivos de dados costumam ser criados em tempo de execução; imagens e sons não
            out.add(new Finding(true, file, line, "\"" + value + "\" não existe no projeto"));
        }
    }

    private static void checkModule(String file, int line, String name, Set<String> exact,
                                    Set<String> declared, List<Finding> out) {
        if (name.startsWith("plugin.")) {
            // plugin nativo: precisa estar no build.settings (ou já vir dentro da IDE)
            if (!declared.contains(name) && !PluginTools.BUNDLED.contains(name)) {
                out.add(new Finding(false, file, line, "require(\"" + name + "\"): declare o plugin em build.settings "
                    + "(settings.plugins) com a url android, senão ele não existe no jogo"));
            }
            return;
        }
        if (BUILTIN_MODULES.contains(name)) return;
        String path = name.replace('.', '/');
        if (exact.contains(path + ".lua") || exact.contains(path + "/init.lua")) return;
        out.add(new Finding(true, file, line, "require(\"" + name + "\"): não achei " + path + ".lua no projeto"));
    }

    /** Resumo pronto para mostrar numa caixa de diálogo. */
    public static String summary(List<Finding> findings, int maxLines) {
        if (findings.isEmpty()) return "Nenhum problema encontrado: sintaxe, imagens, sons e módulos estão certos.";
        int errors = 0;
        for (Finding f : findings) if (f.error) errors++;
        StringBuilder s = new StringBuilder();
        s.append(errors).append(errors == 1 ? " erro, " : " erros, ").append(findings.size() - errors).append(" avisos\n\n");
        int n = 0;
        for (Finding f : findings) {
            if (n++ >= maxLines) {
                s.append("... e mais ").append(findings.size() - maxLines).append("\n");
                break;
            }
            s.append(f).append("\n");
        }
        return s.toString().trim();
    }

    /** Primeiro erro com linha, para o botão "Corrigir com IA". */
    public static String asPrompt(List<Finding> findings) {
        StringBuilder s = new StringBuilder("O verificador do projeto encontrou estes problemas. Corrija todos:\n");
        int n = 0;
        for (Finding f : findings) {
            s.append("- ").append(f).append("\n");
            if (++n >= 30) break;
        }
        return s.toString();
    }
}
