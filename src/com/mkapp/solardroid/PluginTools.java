package com.mkapp.solardroid;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * Plugins nativos do Solar2D (libplugin.NOME.so), no formato do build.settings:
 *
 *   settings = { plugins = { ["plugin.s3d"] = { publisherId = "...",
 *       supportedPlatforms = { android = { url = "https://.../plugin.s3d-android.tgz" } } } } }
 *
 * Esta classe só lê o build.settings, abre o .tgz e descobre a arquitetura (ABI) de cada .so.
 * Download, confiança e integração com o app ficam em Plugins.java. Java puro, testável no PC.
 */
public final class PluginTools {

    /** Um plugin declarado em settings.plugins. url é null quando não há android.url (ex.: plugin embutido). */
    public static final class Spec {
        public final String name, publisherId, url;
        public Spec(String name, String publisherId, String url) {
            this.name = name;
            this.publisherId = publisherId;
            this.url = url;
        }
        /** Motivo pelo qual não dá para baixar, ou null se está tudo certo. */
        public String problem() {
            if (!name.matches("[A-Za-z0-9_.\\-]{1,80}")) return "nome inválido: " + name;
            if (url == null) return "sem supportedPlatforms.android.url";
            if (!url.startsWith("https://")) return "a url precisa começar com https://";
            return null;
        }
    }

    /** Plugin já baixado: as bibliotecas por arquitetura. */
    public static final class Installed {
        public final Spec spec;
        public final Map<String, List<File>> byAbi = new TreeMap<String, List<File>>();
        public final List<String> warnings = new ArrayList<String>();
        public Installed(Spec spec) { this.spec = spec; }
    }

    public static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64", "x86"};

    /** Plugins que já vêm dentro da IDE e dos APKs (libplugin.NOME.so em lib/ABI). */
    public static final Set<String> BUNDLED = new HashSet<String>(Arrays.asList(
        "plugin.memoryBitmap", "plugin.impack", "plugin.zip", "plugin.nanosvg", "plugin.utf8"));

    private PluginTools() {}

    // ------------------------------------------------------------------ build.settings

    /** Lê build.settings do projeto. Lista vazia se não existir ou não tiver settings.plugins. */
    public static List<Spec> forProject(File projectDir) {
        File f = new File(projectDir, "build.settings");
        if (!f.isFile()) return new ArrayList<Spec>();
        try {
            return parseSettings(FileUtil.read(f));
        } catch (IOException e) {
            return new ArrayList<Spec>();
        }
    }

    /** Só os que têm url para baixar. */
    public static List<Spec> downloadable(List<Spec> all) {
        List<Spec> out = new ArrayList<Spec>();
        for (Spec s : all) if (s.url != null && !BUNDLED.contains(s.name)) out.add(s);
        return out;
    }

    @SuppressWarnings("unchecked")
    public static List<Spec> parseSettings(String text) {
        List<Spec> out = new ArrayList<Spec>();
        Map<String, Object> settings = findSettings(text);
        if (settings == null) return out;
        Object plugins = settings.get("plugins");
        if (!(plugins instanceof Map)) return out;
        for (Map.Entry<String, Object> e : ((Map<String, Object>) plugins).entrySet()) {
            if (e.getKey().startsWith("#") || !(e.getValue() instanceof Map)) continue;
            Map<String, Object> p = (Map<String, Object>) e.getValue();
            String publisher = p.get("publisherId") instanceof String ? (String) p.get("publisherId") : "";
            String url = null;
            Object sp = p.get("supportedPlatforms");
            if (sp instanceof Map && ((Map<String, Object>) sp).get("android") instanceof Map) {
                Object u = ((Map<String, Object>) ((Map<String, Object>) sp).get("android")).get("url");
                if (u instanceof String && ((String) u).trim().length() > 0) url = ((String) u).trim();
            }
            out.add(new Spec(e.getKey(), publisher, url));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> findSettings(String text) {
        Reader r = new Reader(text);
        while (r.i < r.s.length()) {
            r.skip();
            if (r.i >= r.s.length()) break;
            char c = r.s.charAt(r.i);
            if (c == '"' || c == '\'') {
                r.quoted();
            } else if (Character.isLetter(c) || c == '_') {
                int j = r.i;
                while (j < r.s.length() && (Character.isLetterOrDigit(r.s.charAt(j)) || r.s.charAt(j) == '_')) j++;
                String word = r.s.substring(r.i, j);
                r.i = j;
                r.skip();
                if (word.equals("settings") && r.i < r.s.length() && r.s.charAt(r.i) == '='
                        && !(r.i + 1 < r.s.length() && r.s.charAt(r.i + 1) == '=')) {
                    r.i++;
                    r.skip();
                    if (r.i < r.s.length() && r.s.charAt(r.i) == '{') return r.table();
                }
            } else {
                r.i++;
            }
        }
        return null;
    }

    /** Leitor mínimo de tabelas Lua: textos, números ignorados, tabelas aninhadas, comentários. */
    private static final class Reader {
        final String s;
        int i;
        Reader(String s) { this.s = s; }

        /** Nível de um colchete longo ([[, [=[ ...) em pos, ou -1. */
        int longLevel(int pos) {
            if (pos >= s.length() || s.charAt(pos) != '[') return -1;
            int n = 0, k = pos + 1;
            while (k < s.length() && s.charAt(k) == '=') { n++; k++; }
            return k < s.length() && s.charAt(k) == '[' ? n : -1;
        }

        String closer(int level) {
            StringBuilder b = new StringBuilder("]");
            for (int k = 0; k < level; k++) b.append('=');
            return b.append(']').toString();
        }

        void skip() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isWhitespace(c)) {
                    i++;
                } else if (s.startsWith("--", i)) {
                    i += 2;
                    int lv = longLevel(i);
                    if (lv >= 0) {
                        int end = s.indexOf(closer(lv), i);
                        i = end < 0 ? s.length() : end + lv + 2;
                    } else {
                        while (i < s.length() && s.charAt(i) != '\n') i++;
                    }
                } else {
                    break;
                }
            }
        }

        String quoted() {
            char q = s.charAt(i++);
            StringBuilder b = new StringBuilder();
            while (i < s.length() && s.charAt(i) != q) {
                char c = s.charAt(i++);
                if (c == '\\' && i < s.length()) {
                    char n = s.charAt(i++);
                    b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
                } else if (c == '\n') {
                    break; // texto não fechado: para na quebra de linha
                } else {
                    b.append(c);
                }
            }
            if (i < s.length() && s.charAt(i) == q) i++;
            return b.toString();
        }

        String longString() {
            int lv = longLevel(i);
            int start = i + lv + 2;
            int end = s.indexOf(closer(lv), start);
            String v = s.substring(start, end < 0 ? s.length() : end);
            i = end < 0 ? s.length() : end + lv + 2;
            return v.startsWith("\n") ? v.substring(1) : v;
        }

        /** Pula uma expressão qualquer até a vírgula, ponto e vírgula ou chave que fecha. */
        void skipExpr() {
            int depth = 0;
            while (i < s.length()) {
                skip();
                if (i >= s.length()) break;
                char c = s.charAt(i);
                if (c == '"' || c == '\'') { quoted(); continue; }
                if (c == '{') { table(); continue; }
                if (c == '(') depth++;
                else if (c == ')') depth--;
                else if (depth <= 0 && (c == ',' || c == ';' || c == '}')) return;
                i++;
            }
        }

        Object value() {
            skip();
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            if (c == '{') return table();
            if (c == '"' || c == '\'') return quoted();
            if (longLevel(i) >= 0) return longString();
            skipExpr();
            return null;
        }

        Map<String, Object> table() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            i++; // {
            int position = 1;
            while (true) {
                skip();
                if (i >= s.length()) return m;
                char c = s.charAt(i);
                if (c == '}') { i++; return m; }
                if (c == ',' || c == ';') { i++; continue; }
                String key = null;
                if (c == '[' && longLevel(i) < 0) {
                    i++;
                    Object k = value();
                    skip();
                    if (i < s.length() && s.charAt(i) == ']') i++;
                    skip();
                    if (i < s.length() && s.charAt(i) == '=') i++;
                    key = k instanceof String ? (String) k : "#key";
                } else if (Character.isLetter(c) || c == '_') {
                    int save = i, j = i;
                    while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                    String id = s.substring(i, j);
                    i = j;
                    skip();
                    if (i < s.length() && s.charAt(i) == '=' && !(i + 1 < s.length() && s.charAt(i + 1) == '=')) {
                        i++;
                        key = id;
                    } else {
                        i = save;
                    }
                }
                Object v = value();
                skip();
                if (i < s.length() && s.charAt(i) != ',' && s.charAt(i) != ';' && s.charAt(i) != '}') {
                    skipExpr(); // algo como "a" .. "b": não é um texto simples
                    v = null;
                }
                if (key == null) key = "#" + (position++);
                m.put(key, v);
            }
        }
    }

    // ------------------------------------------------------------------ .tgz

    /** Descobre a arquitetura pelo cabeçalho ELF, ou null se não for um .so conhecido. */
    public static String abiOfElf(byte[] b) {
        if (b == null || b.length < 20 || b[0] != 0x7F || b[1] != 'E' || b[2] != 'L' || b[3] != 'F') return null;
        boolean little = b[5] == 1;
        int machine = little ? (b[18] & 0xFF) | ((b[19] & 0xFF) << 8) : ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
        switch (machine) {
            case 0xB7: return "arm64-v8a";
            case 0x28: return "armeabi-v7a";
            case 0x3E: return "x86_64";
            case 0x03: return "x86";
            default: return null;
        }
    }

    /**
     * Abre o .tgz de um plugin e grava cada libXXX.so em dest/ABI/libXXX.so. A ABI vem do cabeçalho ELF
     * (ou da pasta, se o cabeçalho não ajudar). Nada além de .so é gravado; nomes de pasta do arquivo
     * nunca são usados como caminho. maxBytes limita o total descompactado.
     */
    public static Installed extractTgz(Spec spec, InputStream raw, File dest, long maxBytes) throws IOException {
        Installed result = new Installed(spec);
        GZIPInputStream in = new GZIPInputStream(raw, 65536);
        byte[] h = new byte[512];
        String nextName = null;
        long total = 0;
        boolean sawJar = false;
        while (readFully(in, h, 512) == 512) {
            if (isZero(h)) break;
            String name = text(h, 0, 100);
            boolean ustar = text(h, 257, 5).equals("ustar");
            if (ustar && text(h, 345, 155).length() > 0) name = text(h, 345, 155) + "/" + name;
            if ((h[124] & 0x80) != 0) throw new IOException("Arquivo grande demais dentro do .tgz");
            long size = octal(h, 124, 12);
            char type = (char) (h[156] & 0xFF);
            long padded = (size + 511) / 512 * 512;

            if (type == 'L' || type == 'x' || type == 'g') {
                if (size > 65536) throw new IOException("Cabeçalho do .tgz grande demais");
                byte[] meta = new byte[(int) padded];
                if (readFully(in, meta, meta.length) != meta.length) throw new IOException(".tgz cortado");
                if (type == 'L') nextName = text(meta, 0, (int) size);
                else if (type == 'x') {
                    String p = paxPath(new String(meta, 0, (int) size, "UTF-8"));
                    if (p != null) nextName = p;
                }
                continue;
            }
            if (nextName != null) { name = nextName; nextName = null; }

            boolean regular = type == '0' || type == 0;
            String base = name.substring(name.lastIndexOf('/') + 1);
            if (regular && base.startsWith("lib") && base.endsWith(".so")) {
                if (!base.matches("[A-Za-z0-9_.+\\-]{4,120}")) throw new IOException("Nome de biblioteca inválido: " + base);
                total += size;
                if (total > maxBytes) throw new IOException("O plugin é grande demais");
                byte[] data = new byte[(int) size];
                if (readFully(in, data, data.length) != data.length) throw new IOException(".tgz cortado");
                skipFully(in, padded - size);
                String abi = abiOfElf(data);
                if (abi == null) abi = abiFromPath(name);
                if (abi == null) {
                    result.warnings.add(base + ": não sei a arquitetura, ignorado");
                    continue;
                }
                File dir = new File(dest, abi);
                dir.mkdirs();
                File out = new File(dir, base);
                OutputStream os = new FileOutputStream(out);
                try { os.write(data); } finally { os.close(); }
                List<File> list = result.byAbi.get(abi);
                if (list == null) { list = new ArrayList<File>(); result.byAbi.put(abi, list); }
                if (!list.contains(out)) list.add(out);
            } else {
                if (regular && base.endsWith(".jar")) sawJar = true;
                skipFully(in, padded);
            }
        }
        in.close();
        if (sawJar) {
            result.warnings.add("o pacote tem .jar (código Java): só as bibliotecas nativas (.so) são usadas");
        }
        return result;
    }

    /** Relê um plugin já extraído em dir (dir/ABI/*.so). */
    public static Installed scan(Spec spec, File dir) {
        Installed result = new Installed(spec);
        for (String abi : ABIS) {
            File[] libs = new File(dir, abi).listFiles();
            if (libs == null) continue;
            Arrays.sort(libs);
            List<File> list = new ArrayList<File>();
            for (File f : libs) if (f.isFile() && f.getName().endsWith(".so")) list.add(f);
            if (!list.isEmpty()) result.byAbi.put(abi, list);
        }
        return result;
    }

    /** ABIs que o APK pode ter: as do modelo que TODOS os plugins também trazem. */
    public static List<String> commonAbis(Collection<String> templateAbis, List<Installed> plugins) {
        List<String> out = new ArrayList<String>();
        for (String abi : ABIS) {
            if (!templateAbis.contains(abi)) continue;
            boolean all = true;
            for (Installed p : plugins) if (!p.byAbi.containsKey(abi)) all = false;
            if (all) out.add(abi);
        }
        return out;
    }

    /** Modelo de build.settings com a seção de plugins comentada (dentro de settings). */
    public static String starterSettings(boolean landscape) {
        String base = Exporter.settingsFor(landscape);
        String block =
              "\n    -- Plugins nativos (.so): tire os \"--\", ajuste e rode. O SolarDroid baixa o plugin\n"
            + "    -- ao rodar e ao compilar o APK.\n"
            + "    -- plugins =\n"
            + "    -- {\n"
            + "    --     [\"plugin.s3d\"] =\n"
            + "    --     {\n"
            + "    --         publisherId = \"com.kan98\",\n"
            + "    --         supportedPlatforms =\n"
            + "    --         {\n"
            + "    --             android = { url = \"https://github.com/kan6868/solar3d/releases/download/v0.12.1/plugin.s3d-android.tgz\" },\n"
            + "    --         },\n"
            + "    --     },\n"
            + "    -- },\n";
        return base.substring(0, base.lastIndexOf('}')) + block + "}\n";
    }

    // ------------------------------------------------------------------ tar

    private static String abiFromPath(String path) {
        for (String part : path.split("/")) {
            for (String abi : ABIS) if (abi.equals(part)) return abi;
        }
        return null;
    }

    private static String paxPath(String pax) {
        // registros "TAMANHO chave=valor\n"
        for (String line : pax.split("\n")) {
            int sp = line.indexOf(' ');
            if (sp > 0 && line.startsWith("path=", sp + 1)) return line.substring(sp + 6);
        }
        return null;
    }

    private static boolean isZero(byte[] b) {
        for (byte x : b) if (x != 0) return false;
        return true;
    }

    private static String text(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && end < b.length && b[end] != 0) end++;
        try {
            return new String(b, off, end - off, "UTF-8").trim();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long octal(byte[] b, int off, int len) {
        long v = 0;
        for (int k = off; k < off + len; k++) {
            int c = b[k];
            if (c >= '0' && c <= '7') v = v * 8 + (c - '0');
            else if (v > 0 || c == 0 || c == ' ') { if (v > 0) break; }
        }
        return v;
    }

    private static int readFully(InputStream in, byte[] b, int len) throws IOException {
        int got = 0;
        while (got < len) {
            int n = in.read(b, got, len - got);
            if (n < 0) break;
            got += n;
        }
        return got;
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        byte[] sink = new byte[8192];
        while (n > 0) {
            int r = in.read(sink, 0, (int) Math.min(sink.length, n));
            if (r < 0) throw new IOException(".tgz cortado");
            n -= r;
        }
    }

    /** Só para os testes: monta um .tgz com os arquivos dados (nome, conteúdo). */
    public static byte[] makeTgz(String[] names, byte[][] contents) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(bos);
        for (int n = 0; n < names.length; n++) {
            byte[] h = new byte[512];
            byte[] nm = names[n].getBytes("UTF-8");
            System.arraycopy(nm, 0, h, 0, Math.min(100, nm.length));
            System.arraycopy(String.format("%07o", 0644).getBytes(), 0, h, 100, 7);
            System.arraycopy(String.format("%011o", contents[n].length).getBytes(), 0, h, 124, 11);
            h[156] = '0';
            System.arraycopy("ustar".getBytes(), 0, h, 257, 5);
            Arrays.fill(h, 148, 156, (byte) ' ');
            long sum = 0;
            for (byte x : h) sum += (x & 0xFF);
            System.arraycopy(String.format("%06o", sum).getBytes(), 0, h, 148, 6);
            h[154] = 0;
            h[155] = ' ';
            gz.write(h);
            gz.write(contents[n]);
            gz.write(new byte[(512 - contents[n].length % 512) % 512]);
        }
        gz.write(new byte[1024]);
        gz.close();
        return bos.toByteArray();
    }
}
