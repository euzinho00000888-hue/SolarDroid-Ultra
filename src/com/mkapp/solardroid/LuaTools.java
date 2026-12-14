package com.mkapp.solardroid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tokenizador e verificador de Lua. Java puro, para poder ser testado no PC. */
public final class LuaTools {

    public static final int KEYWORD = 1, STRING = 2, COMMENT = 3, NUMBER = 4, API = 5, SYMBOL = 6, NAME = 7;

    public static final class Token {
        public final int start, end, type, line;
        public final boolean unterminated;
        Token(int start, int end, int type, int line, boolean unterminated) {
            this.start = start; this.end = end; this.type = type; this.line = line;
            this.unterminated = unterminated;
        }
    }

    public static final class Problem {
        public final int line;
        public final String message;
        Problem(int line, String message) { this.line = line; this.message = message; }
    }

    private static final Set<String> KEYWORDS = new HashSet<String>(Arrays.asList(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "if", "in",
        "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while"));

    private static final Set<String> APIS = new HashSet<String>(Arrays.asList(
        "display", "transition", "timer", "physics", "audio", "graphics", "native", "system",
        "composer", "widget", "network", "easing", "Runtime", "math", "string", "table", "os",
        "io", "print", "printf", "require", "pairs", "ipairs", "tostring", "tonumber", "type"));

    public static List<Token> tokenize(CharSequence s) {
        List<Token> out = new ArrayList<Token>();
        int n = s.length(), i = 0, line = 1;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\n') { line++; i++; continue; }
            if (Character.isWhitespace(c)) { i++; continue; }
            int start = i, startLine = line, type;
            boolean open = false;
            if (c == '-' && i + 1 < n && s.charAt(i + 1) == '-') {
                type = COMMENT;
                int level = longBracket(s, i + 2);
                if (level >= 0) {
                    int end = closeLong(s, i + 4 + level, level);
                    open = end < 0;
                    i = open ? n : end;
                } else {
                    while (i < n && s.charAt(i) != '\n') i++;
                }
            } else if (c == '[' && longBracket(s, i) >= 0) {
                type = STRING;
                int level = longBracket(s, i);
                int end = closeLong(s, i + 2 + level, level);
                open = end < 0;
                i = open ? n : end;
            } else if (c == '"' || c == '\'') {
                type = STRING;
                i++;
                open = true;
                while (i < n && s.charAt(i) != '\n') {
                    char d = s.charAt(i);
                    if (d == '\\') { i += 2; continue; }
                    i++;
                    if (d == c) { open = false; break; }
                }
                i = Math.min(i, n);
            } else if (Character.isDigit(c)) {
                type = NUMBER;
                while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            } else if (Character.isLetter(c) || c == '_') {
                while (i < n && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                String word = s.subSequence(start, i).toString();
                type = KEYWORDS.contains(word) ? KEYWORD : APIS.contains(word) ? API : NAME;
            } else {
                type = SYMBOL;
                i++;
            }
            out.add(new Token(start, i, type, startLine, open));
            for (int k = start; k < i; k++) if (s.charAt(k) == '\n') line++;
        }
        return out;
    }

    /** Se em pos começa um [[ ou [==[, devolve o número de "=", senão -1. */
    private static int longBracket(CharSequence s, int pos) {
        if (pos >= s.length() || s.charAt(pos) != '[') return -1;
        int i = pos + 1;
        while (i < s.length() && s.charAt(i) == '=') i++;
        return i < s.length() && s.charAt(i) == '[' ? i - pos - 1 : -1;
    }

    private static int closeLong(CharSequence s, int from, int level) {
        for (int i = from; i < s.length(); i++) {
            if (s.charAt(i) != ']') continue;
            int j = i + 1, eq = 0;
            while (j < s.length() && s.charAt(j) == '=') { j++; eq++; }
            if (eq == level && j < s.length() && s.charAt(j) == ']') return j + 1;
        }
        return -1;
    }

    /** Confere blocos, parênteses e textos abertos. Devolve null se estiver tudo certo. */
    public static Problem check(CharSequence code) {
        List<String> stack = new ArrayList<String>();
        List<Integer> lines = new ArrayList<Integer>();
        for (Token t : tokenize(code)) {
            if (t.unterminated) {
                return new Problem(t.line, t.type == COMMENT ? "comentário --[[ sem fechar" : "texto sem fechar");
            }
            if (t.type != KEYWORD && t.type != SYMBOL) continue;
            String w = code.subSequence(t.start, t.end).toString();
            if (w.equals("function") || w.equals("if") || w.equals("do") || w.equals("repeat")
                    || w.equals("(") || w.equals("{") || w.equals("[")) {
                stack.add(w);
                lines.add(t.line);
                continue;
            }
            String expected = null;
            if (w.equals(")")) expected = "(";
            else if (w.equals("}")) expected = "{";
            else if (w.equals("]")) expected = "[";
            else if (w.equals("until")) expected = "repeat";
            else if (!w.equals("end")) continue;
            if (stack.isEmpty()) return new Problem(t.line, "'" + w + "' sobrando");
            String top = stack.remove(stack.size() - 1);
            int openLine = lines.remove(lines.size() - 1);
            boolean ok = expected != null ? top.equals(expected)
                : top.equals("function") || top.equals("if") || top.equals("do");
            if (!ok) {
                return new Problem(t.line, "'" + w + "' não combina com '" + top + "' da linha " + openLine);
            }
        }
        if (!stack.isEmpty()) {
            String top = stack.get(stack.size() - 1);
            String close = top.equals("(") ? ")" : top.equals("{") ? "}" : top.equals("[") ? "]"
                : top.equals("repeat") ? "until" : "end";
            return new Problem(lines.get(lines.size() - 1), "'" + top + "' sem '" + close + "'");
        }
        return null;
    }

    private static final Pattern ERROR_LINE = Pattern.compile("([\\w.\\-]+\\.lua):(\\d+):");

    /** Acha o primeiro "arquivo.lua:12:" do último erro do log. Devolve {arquivo, linha} ou null. */
    public static String[] lastErrorLocation(String log) {
        int from = log.lastIndexOf("[ERRO]");
        if (from < 0) return null;
        Matcher m = ERROR_LINE.matcher(log.substring(from));
        return m.find() ? new String[]{m.group(1), m.group(2)} : null;
    }

    /** Indentação para a linha que vem depois de "line". */
    public static String nextIndent(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
        String indent = line.substring(0, i);
        int depth = 0;
        for (Token t : tokenize(line)) {
            if (t.type != KEYWORD && t.type != SYMBOL) continue;
            String w = line.substring(t.start, t.end);
            if (w.equals("function") || w.equals("then") || w.equals("do") || w.equals("repeat")
                    || w.equals("else") || w.equals("{") || w.equals("(")) depth++;
            else if (w.equals("end") || w.equals("until") || w.equals("}") || w.equals(")")
                    || w.equals("elseif")) depth--;
        }
        String t = line.trim();
        if (t.equals("else") || t.startsWith("elseif ")) depth = 1;
        return depth > 0 ? indent + "    " : indent;
    }
}
