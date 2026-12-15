package com.mkapp.solardroid;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes do app, guardados só neste aparelho (a chave da IA nunca entra em zip, cópia ou GitHub). */
public final class Prefs {

    public static final String DEFAULT_MODEL = "openrouter/auto";

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("solardroid_settings", Context.MODE_PRIVATE);
    }

    // ---------- IA ----------

    public static String aiKey(Context c) { return sp(c).getString("ai_key", "").trim(); }
    public static void setAiKey(Context c, String v) { sp(c).edit().putString("ai_key", v.trim()).apply(); }

    public static String aiModel(Context c) {
        String m = sp(c).getString("ai_model", DEFAULT_MODEL).trim();
        return m.length() == 0 ? DEFAULT_MODEL : m;
    }
    public static void setAiModel(Context c, String v) { sp(c).edit().putString("ai_model", v.trim()).apply(); }

    /** 0 a 100 (vira 0,0 a 1,0). */
    public static int aiTemperature(Context c) { return sp(c).getInt("ai_temp", 30); }
    public static void setAiTemperature(Context c, int v) { sp(c).edit().putInt("ai_temp", Math.max(0, Math.min(100, v))).apply(); }

    public static boolean aiAutoApply(Context c) { return sp(c).getBoolean("ai_auto_apply", false); }
    public static void setAiAutoApply(Context c, boolean v) { sp(c).edit().putBoolean("ai_auto_apply", v).apply(); }

    public static boolean aiSendConsole(Context c) { return sp(c).getBoolean("ai_send_console", true); }
    public static void setAiSendConsole(Context c, boolean v) { sp(c).edit().putBoolean("ai_send_console", v).apply(); }

    public static String aiExtra(Context c) { return sp(c).getString("ai_extra", ""); }
    public static void setAiExtra(Context c, String v) { sp(c).edit().putString("ai_extra", v).apply(); }

    public static boolean hasAiKey(Context c) { return aiKey(c).length() > 10; }

    // ---------- Editor ----------

    public static int fontSize(Context c) { return c.getSharedPreferences("ui", 0).getInt("fontSize", 14); }
    public static void setFontSize(Context c, int v) {
        c.getSharedPreferences("ui", 0).edit().putInt("fontSize", Math.max(9, Math.min(26, v))).apply();
    }

    /** Atraso do salvamento automático, em milissegundos. */
    public static int autosaveMs(Context c) { return sp(c).getInt("autosave_ms", 1500); }
    public static void setAutosaveMs(Context c, int v) { sp(c).edit().putInt("autosave_ms", v).apply(); }

    public static boolean backupBeforeRun(Context c) { return sp(c).getBoolean("backup_before_run", false); }
    public static void setBackupBeforeRun(Context c, boolean v) { sp(c).edit().putBoolean("backup_before_run", v).apply(); }

    // ---------- Compilar para PC ----------

    public static boolean pcPublic(Context c) { return sp(c).getBoolean("pc_public", false); }
    public static void setPcPublic(Context c, boolean v) { sp(c).edit().putBoolean("pc_public", v).apply(); }

    public static boolean pcKeepOpen(Context c) { return sp(c).getBoolean("pc_keep_open", true); }
    public static void setPcKeepOpen(Context c, boolean v) { sp(c).edit().putBoolean("pc_keep_open", v).apply(); }

    /** Sufixo do repositório de compilação, ex.: meu-jogo + "-pc". Vazio usa só o nome do projeto. */
    public static String pcRepoSuffix(Context c) { return sp(c).getString("pc_suffix", ""); }
    public static void setPcRepoSuffix(Context c, String v) { sp(c).edit().putString("pc_suffix", v.trim()).apply(); }
}
