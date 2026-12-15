package com.mkapp.solardroid;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Regras da conversa com a IA: prompt do sistema, resumo do projeto e leitura dos arquivos que a IA devolve.
 * Java puro (sem Android), por isso é testado no PC.
 *
 * Formato que a IA usa para entregar arquivos (sempre o arquivo inteiro):
 *   @@@FILE caminho/arquivo.lua
 *   ...conteúdo...
 *   @@@END
 */
public final class AiProtocol {

    public static final String FILE_START = "@@@FILE ";
    public static final String FILE_END = "@@@END";

    static final int MAX_FILES = 30;
    static final int MAX_FILE_CHARS = 400000;
    private static final Set<String> TEXT_EXT = new HashSet<String>(Arrays.asList(
        "lua", "json", "txt", "md", "settings", "csv", "xml"));

    private AiProtocol() {}

    /** Uma mensagem da conversa. role = "user" ou "assistant". */
    public static final class Msg {
        public final String role, content;
        public Msg(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    /** Um arquivo proposto pela IA. */
    public static final class Change {
        public final String path, content;
        public Change(String path, String content) {
            this.path = path;
            this.content = content;
        }
        public int lines() {
            int n = 1;
            for (int i = 0; i < content.length(); i++) if (content.charAt(i) == '\n') n++;
            return content.endsWith("\n") ? n - 1 : n;
        }
    }

    // ---------- prompt ----------

    public static String systemPrompt(String extra) {
        StringBuilder s = new StringBuilder();
        s.append("Você é o assistente do SolarDroid, uma IDE de Solar2D (Corona SDK) que roda no Android. ")
         .append("Você cria e altera jogos e apps em Lua para o Solar2D, dentro do projeto aberto pelo usuário.\n\n")
         .append("COMO ENTREGAR ARQUIVOS\n")
         .append("Para criar ou alterar um arquivo, escreva o arquivo COMPLETO neste formato exato, sem cercas de markdown (```) dentro dele:\n")
         .append(FILE_START).append("main.lua\n(conteúdo completo)\n").append(FILE_END).append("\n")
         .append("- Sempre o arquivo inteiro. Nunca trechos, nunca \"o resto continua igual\".\n")
         .append("- Só arquivos de texto: .lua .json .txt .md .settings .csv .xml. Caminhos relativos ao projeto, sem \"..\".\n")
         .append("- Não crie nem cite imagens ou sons que não existam na lista de arquivos do projeto. ")
         .append("Desenhe com display.newRect, newRoundedRect, newCircle, newPolygon, newLine, newText e newSnapshot.\n")
         .append("- Mantenha o config.lua do projeto como está, a menos que o pedido seja mudar tela, orientação ou resolução.\n\n")
         .append("REGRAS DO SOLAR2D\n")
         .append("- Lua 5.1: sem goto, sem // e sem operadores de bits. Use `local` em tudo que puder.\n")
         .append("- Mobile primeiro: toque e arrastar; coordenadas com display.contentWidth, display.contentHeight, ")
         .append("display.contentCenterX e display.contentCenterY.\n")
         .append("- Não use plugins externos nem serviços que exijam conta (anúncios, loja, analytics).\n")
         .append("- Ao trocar de cena ou reiniciar, remova listeners, timers e transitions (timer.cancel, transition.cancel, removeEventListener).\n")
         .append("- Use physics, composer, widget, audio e transition somente quando o jogo precisar.\n")
         .append("- Para depurar, use print(): a saída aparece no console da IDE.\n\n")
         .append("COMO RESPONDER\n")
         .append("- Responda no idioma do usuário (português do Brasil por padrão), curto e direto.\n")
         .append("- Primeiro os arquivos, depois 2 a 4 linhas dizendo o que mudou e como testar.\n")
         .append("- Se o console tiver um erro, corrija a causa e explique em uma frase.\n")
         .append("- Se faltar informação, escolha o mais razoável e diga qual foi a escolha.\n")
         .append("- Se o usuário só perguntar algo, responda sem enviar arquivos.\n")
         .append("- Nunca peça nem escreva chaves de API ou senhas.\n");
        if (extra != null && extra.trim().length() > 0) {
            s.append("\nINSTRUÇÕES EXTRAS DO USUÁRIO\n").append(extra.trim()).append("\n");
        }
        return s.toString();
    }

    // ---------- resumo do projeto ----------

    private static String ext(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.US);
    }

    /** Arquivos da biblioteca widget que o app copia sozinho: a IA não precisa lê-los. */
    private static boolean noise(String rel) {
        String n = rel.toLowerCase(Locale.US);
        return n.startsWith("widget") || n.contains("/widget") || n.endsWith(".tmp") || n.startsWith(".git");
    }

    private static void collect(File root, File dir, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            String rel = root.toURI().relativize(f.toURI()).getPath();
            if (rel.endsWith("/")) rel = rel.substring(0, rel.length() - 1);
            if (noise(rel)) continue;
            if (f.isDirectory()) collect(root, f, out);
            else out.add(rel);
        }
    }

    /** Lista de arquivos, conteúdo dos textos (até o limite) e o fim do console. */
    public static String projectContext(File projectDir, String openFile, String consoleTail, int budget) {
        List<String> all = new ArrayList<String>();
        collect(projectDir, projectDir, all);
        final String open = openFile == null ? "" : openFile;
        Collections.sort(all, new Comparator<String>() {
            @Override public int compare(String a, String b) {
                return Integer.compare(rank(a, open), rank(b, open)) != 0
                    ? Integer.compare(rank(a, open), rank(b, open)) : a.compareTo(b);
            }
        });
        StringBuilder s = new StringBuilder();
        s.append("PROJETO ABERTO: ").append(projectDir.getName()).append("\n");
        s.append("ARQUIVOS (").append(all.size()).append("):\n");
        for (String rel : all) {
            File f = new File(projectDir, rel);
            s.append("- ").append(rel).append(" (").append(f.length()).append(" bytes)\n");
        }
        if (open.length() > 0) s.append("Arquivo aberto no editor agora: ").append(open).append("\n");
        int used = s.length();
        StringBuilder body = new StringBuilder();
        List<String> skipped = new ArrayList<String>();
        for (String rel : all) {
            File f = new File(projectDir, rel);
            if (!TEXT_EXT.contains(ext(rel))) continue;
            if (f.length() > 80000) { skipped.add(rel + " (grande demais)"); continue; }
            String text;
            try {
                text = FileUtil.read(f);
            } catch (IOException e) {
                continue;
            }
            String block = "\n=== " + rel + " ===\n" + text + (text.endsWith("\n") ? "" : "\n") + "=== fim de " + rel + " ===\n";
            if (used + body.length() + block.length() > budget) { skipped.add(rel + " (sem espaço)"); continue; }
            body.append(block);
        }
        s.append(body);
        if (!skipped.isEmpty()) s.append("\nNÃO ENVIADOS: ").append(skipped).append("\n");
        if (consoleTail != null && consoleTail.trim().length() > 0) {
            String tail = consoleTail.trim();
            if (tail.length() > 3000) tail = tail.substring(tail.length() - 3000);
            s.append("\nFIM DO CONSOLE DA ÚLTIMA EXECUÇÃO:\n").append(tail).append("\n");
        }
        return s.toString();
    }

    private static int rank(String rel, String open) {
        if (rel.equals("main.lua")) return 0;
        if (rel.equals(open)) return 1;
        if (rel.equals("config.lua") || rel.equals("build.settings")) return 2;
        return ext(rel).equals("lua") ? 3 : 4;
    }

    /** Mantém as mensagens mais recentes que cabem no limite de caracteres (a última sempre fica). */
    public static List<Msg> trim(List<Msg> history, int budget) {
        List<Msg> kept = new ArrayList<Msg>();
        int total = 0;
        for (int i = history.size() - 1; i >= 0; i--) {
            Msg m = history.get(i);
            int cost = m.content.length();
            if (!kept.isEmpty() && total + cost > budget) break;
            kept.add(0, m);
            total += cost;
        }
        while (kept.size() > 1 && !"user".equals(kept.get(0).role)) kept.remove(0);
        return kept;
    }

    // ---------- leitura da resposta ----------

    private static boolean isFence(String line) {
        return line.trim().startsWith("```");
    }

    /** Arquivos completos da resposta. Um arquivo cortado no meio (sem @@@END) é ignorado. */
    public static List<Change> parse(String reply) {
        List<Change> out = new ArrayList<Change>();
        if (reply == null) return out;
        String[] lines = reply.replace("\r\n", "\n").split("\n", -1);
        String path = null;
        List<String> body = new ArrayList<String>();
        for (String line : lines) {
            if (path == null) {
                if (line.startsWith(FILE_START)) {
                    path = cleanPath(line.substring(FILE_START.length()));
                    body.clear();
                }
            } else if (line.trim().equals(FILE_END)) {
                out.add(new Change(path, join(body)));
                path = null;
            } else {
                body.add(line);
            }
        }
        return out;
    }

    private static String cleanPath(String raw) {
        String p = raw.trim();
        while (p.length() > 1 && (p.startsWith("`") || p.startsWith("\"") || p.startsWith("'"))) p = p.substring(1);
        while (p.length() > 1 && (p.endsWith("`") || p.endsWith("\"") || p.endsWith("'"))) p = p.substring(0, p.length() - 1);
        return p.replace('\\', '/').trim();
    }

    private static String join(List<String> body) {
        int from = 0, to = body.size();
        if (from < to && isFence(body.get(from))) from++;
        if (to > from && isFence(body.get(to - 1))) to--;
        StringBuilder s = new StringBuilder();
        for (int i = from; i < to; i++) s.append(body.get(i)).append('\n');
        return s.toString();
    }

    /**
     * Texto para mostrar na conversa: cada arquivo vira uma linha curta. Funciona também com a resposta
     * ainda chegando (arquivo aberto, sem @@@END).
     */
    public static String display(String raw) {
        if (raw == null) return "";
        String[] lines = raw.replace("\r\n", "\n").split("\n", -1);
        StringBuilder s = new StringBuilder();
        String path = null;
        int count = 0;
        for (String line : lines) {
            if (path == null) {
                if (line.startsWith(FILE_START)) {
                    path = cleanPath(line.substring(FILE_START.length()));
                    count = 0;
                } else {
                    s.append(line).append('\n');
                }
            } else if (line.trim().equals(FILE_END)) {
                s.append("[arquivo ").append(path).append(", ").append(count).append(" linhas]\n");
                path = null;
            } else {
                count++;
            }
        }
        if (path != null) s.append("[escrevendo ").append(path).append(", ").append(count).append(" linhas...]\n");
        return s.toString().replaceAll("\n{3,}", "\n\n").trim();
    }

    // ---------- aplicar ----------

    /** Devolve null se o arquivo pode ser gravado, ou o motivo da recusa. */
    public static String refuse(File projectDir, Change c) {
        String p = c.path;
        if (p.length() == 0 || p.length() > 120) return "nome de arquivo inválido";
        if (p.startsWith("/") || p.startsWith(".") || p.contains("/.") || p.contains("..")) return "caminho não permitido: " + p;
        if (!p.matches("[\\p{L}\\p{N} _.\\-/]+")) return "caracteres não permitidos em " + p;
        if (!TEXT_EXT.contains(ext(p))) return "só arquivos de texto (.lua, .json, .txt, .md, .settings, .csv, .xml): " + p;
        if (c.content.length() > MAX_FILE_CHARS) return p + " é grande demais";
        try {
            FileUtil.inside(projectDir, p);
        } catch (IOException e) {
            return "caminho não permitido: " + p;
        }
        return null;
    }

    /** Resultado de aplicar: linhas "ok ..." ou "recusado ...". Quem chama guarda a cópia de segurança antes. */
    public static List<String> apply(File projectDir, List<Change> changes) {
        List<String> report = new ArrayList<String>();
        int done = 0;
        for (Change c : changes) {
            String why = refuse(projectDir, c);
            if (why == null && done >= MAX_FILES) why = "arquivos demais de uma vez";
            if (why != null) {
                report.add("recusado: " + why);
                continue;
            }
            try {
                File f = FileUtil.inside(projectDir, c.path);
                boolean existed = f.exists();
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                FileUtil.write(f, c.content);
                report.add((existed ? "alterado: " : "criado: ") + c.path);
                done++;
            } catch (IOException e) {
                report.add("erro em " + c.path + ": " + e.getMessage());
            }
        }
        return report;
    }

    /** O arquivo já existe com o mesmo texto? */
    public static boolean sameAsDisk(File projectDir, Change c) {
        try {
            File f = FileUtil.inside(projectDir, c.path);
            return f.isFile() && FileUtil.read(f).equals(c.content);
        } catch (IOException e) {
            return false;
        }
    }

    /** Nome do projeto sem caracteres que atrapalhem um nome de arquivo (para guardar a conversa). */
    public static String chatName(String projectName) {
        return FileUtil.slug(projectName);
    }
}
