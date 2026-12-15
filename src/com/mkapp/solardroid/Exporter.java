package com.mkapp.solardroid;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Gera os zips de exportação (PC, GitHub e backup). Java puro. */
public final class Exporter {

    /** Só os arquivos do projeto, como estão. */
    public static void backup(File projectDir, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        try {
            addDir(zip, projectDir, "");
        } finally {
            zip.close();
        }
    }

    /** Projeto pronto para o Solar2D Simulator. prefix = "" (GitHub) ou "Nome/" (PC). */
    public static void forPc(File projectDir, String name, String prefix, OutputStream out) throws IOException {
        forPc(projectDir, name, prefix, out, null);
    }

    /** extras = pares {caminho no zip, conteúdo}, por exemplo o workflow do GitHub Actions. */
    public static void forPc(File projectDir, String name, String prefix, OutputStream out, String[][] extras) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        try {
            addDir(zip, projectDir, prefix);
            if (extras != null) for (String[] e : extras) addText(zip, prefix + e[0], e[1]);
            if (!new File(projectDir, "build.settings").exists()) {
                addText(zip, prefix + "build.settings", buildSettings(projectDir));
            }
            if (!new File(projectDir, "README.md").exists()) {
                addText(zip, prefix + "README.md", readme(name));
            }
            if (!new File(projectDir, ".gitignore").exists()) {
                addText(zip, prefix + ".gitignore", ".DS_Store\nThumbs.db\n*.tmp\n*.apk\ndist/\n");
            }
            if (!new File(projectDir, "abrir-no-pc.bat").exists()) {
                addText(zip, prefix + "abrir-no-pc.bat", windowsLauncher());
            }
        } finally {
            zip.close();
        }
    }

    static String configValue(File projectDir, String key, String fallback) {
        try {
            String text = FileUtil.read(new File(projectDir, "config.lua"));
            int at = text.indexOf("solarDroid");
            if (at < 0) return fallback;
            Matcher m = Pattern.compile("\\b" + key + "\\s*=\\s*[\"']?([A-Za-z0-9_]+)")
                .matcher(text.substring(at));
            return m.find() ? m.group(1).toLowerCase() : fallback;
        } catch (IOException e) {
            return fallback;
        }
    }

    private static String buildSettings(File projectDir) {
        return settingsFor("landscape".equals(configValue(projectDir, "orientation", "portrait")));
    }

    /** build.settings básico (orientação e janela). */
    public static String settingsFor(boolean landscape) {
        String o = landscape ? "landscapeRight" : "portrait";
        String list = landscape ? "\"landscapeRight\", \"landscapeLeft\"" : "\"portrait\"";
        return "settings =\n{\n"
            + "    orientation =\n    {\n"
            + "        default = \"" + o + "\",\n"
            + "        supported = { " + list + " },\n"
            + "    },\n"
            + "    window =\n    {\n"
            + "        defaultMode = \"normal\",\n"
            + "        defaultViewWidth = " + (landscape ? 960 : 540) + ",\n"
            + "        defaultViewHeight = " + (landscape ? 540 : 960) + ",\n"
            + "    },\n"
            + "}\n";
    }

    private static String readme(String name) {
        return "# " + name + "\n\nJogo feito no SolarDroid com Solar2D.\n\n"
            + "## Rodar no PC\n\n"
            + "1. Instale o Solar2D: https://solar2d.com\n"
            + "2. Abra o Solar2D Simulator e escolha o `main.lua` desta pasta\n"
            + "   (no Windows também dá para usar `abrir-no-pc.bat`).\n"
            + "3. Para gerar o executável, use o menu File > Build do Simulator.\n";
    }

    private static String windowsLauncher() {
        return "@echo off\r\n"
            + "set SIM=%ProgramFiles(x86)%\\Corona Labs\\Corona\\Corona Simulator.exe\r\n"
            + "if not exist \"%SIM%\" set SIM=%ProgramFiles%\\Corona Labs\\Corona\\Corona Simulator.exe\r\n"
            + "if not exist \"%SIM%\" (\r\n"
            + "  echo Solar2D nao encontrado. Instale em https://solar2d.com\r\n"
            + "  pause\r\n"
            + "  exit /b 1\r\n"
            + ")\r\n"
            + "start \"\" \"%SIM%\" \"%~dp0main.lua\"\r\n";
    }

    private static void addDir(ZipOutputStream zip, File dir, String prefix) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            if (f.getName().equals(".git") || f.getName().endsWith(".tmp")) continue;
            if (f.isDirectory()) {
                addDir(zip, f, prefix + f.getName() + "/");
            } else {
                add(zip, prefix + f.getName(), FileUtil.readBytes(f));
            }
        }
    }

    private static void addText(ZipOutputStream zip, String name, String text) throws IOException {
        add(zip, name, text.getBytes("UTF-8"));
    }

    private static void add(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
