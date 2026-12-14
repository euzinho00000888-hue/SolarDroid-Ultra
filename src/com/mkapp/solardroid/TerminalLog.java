package com.mkapp.solardroid;

/** Saída do terminal, guardada enquanto o app estiver aberto. */
public final class TerminalLog {
    private static final int MAX = 60000;
    private static final StringBuilder text = new StringBuilder();
    private static Runnable listener;
    static String cwd = Termux.HOME;

    private static final String CWD_MARK = "__SOLARDROID_CWD__";

    /** Script que entra na pasta atual, roda o comando ($2) e informa a pasta final. */
    static final String SHELL =
        "cd \"$1\" 2>/dev/null || cd \"$HOME\"; eval \"$2\"; code=$?; "
        + "printf '\\n" + CWD_MARK + "%s\\n' \"$PWD\"; exit $code";

    static synchronized void append(String s) {
        text.append(s);
        if (text.length() > MAX) text.delete(0, text.length() - MAX);
        if (listener != null) listener.run();
    }

    static synchronized void deliver(int requestId, String output) {
        int at = output.lastIndexOf(CWD_MARK);
        if (at >= 0) {
            int end = output.indexOf('\n', at);
            if (end < 0) end = output.length();
            cwd = output.substring(at + CWD_MARK.length(), end);
            output = output.substring(0, at) + output.substring(Math.min(end + 1, output.length()));
        }
        append(output.trim() + "\n");
    }

    static synchronized void clear() {
        text.setLength(0);
        if (listener != null) listener.run();
    }

    static synchronized String get() { return text.toString(); }

    static synchronized void setListener(Runnable r) { listener = r; }
}
