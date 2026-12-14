package com.mkapp.solardroid;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Conversa com o Termux pelo intent RUN_COMMAND. */
public final class Termux {

    public static final String PACKAGE = "com.termux";
    private static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String PREFIX = "/data/data/com.termux/files/usr";
    public static final String HOME = "/data/data/com.termux/files/home";

    public static final String SETUP =
        "mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties "
        + "&& termux-reload-settings && termux-setup-storage";

    public static boolean isInstalled(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Devolve true se já dá para mandar comandos; senão mostra o que falta. */
    public static boolean ensureReady(final Activity a) {
        if (!isInstalled(a)) {
            Ui.message(a, "Termux não encontrado",
                "Instale o Termux pelo F-Droid ou pelo GitHub (a versão da Play Store é antiga).");
            return false;
        }
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{PERMISSION}, 8);
            Ui.toast(a, "Permita o SolarDroid usar o Termux e toque de novo. Se não aparecer o pedido: "
                + "Configurações > Apps > SolarDroid > Permissões.");
            return false;
        }
        return true;
    }

    public static void showSetup(final Activity a) {
        Ui.confirm(a, "Configurar o Termux (uma vez só)",
            "Cole este comando no Termux e aperte Enter:\n\n" + SETUP, "Copiar e abrir Termux",
            new Runnable() {
                @Override public void run() {
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("termux", SETUP));
                    open(a);
                }
            });
    }

    public static void open(Activity a) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(PACKAGE);
        if (i != null) a.startActivity(i);
        else Ui.toast(a, "Termux não instalado");
    }

    /**
     * Roda "bash -c script args...". Em segundo plano o resultado volta pelo TermuxResultReceiver;
     * em primeiro plano abre uma sessão visível (para comandos interativos, como gh auth login).
     */
    public static boolean run(Activity a, String script, boolean background, int requestId, String... args) {
        String[] full = new String[3 + args.length];
        full[0] = "-c";
        full[1] = script;
        full[2] = "solardroid";
        System.arraycopy(args, 0, full, 3, args.length);

        Intent intent = new Intent("com.termux.RUN_COMMAND");
        intent.setClassName(PACKAGE, "com.termux.app.RunCommandService");
        intent.putExtra("com.termux.RUN_COMMAND_PATH", PREFIX + "/bin/bash");
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", full);
        intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", HOME);
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", background);
        intent.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0");
        if (background) {
            Intent result = new Intent(a, TermuxResultReceiver.class).putExtra("requestId", requestId);
            int flags = PendingIntent.FLAG_ONE_SHOT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0); // MUTABLE
            intent.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT",
                PendingIntent.getBroadcast(a, (int) System.nanoTime(), result, flags));
        }
        try {
            // o RunCommandService entra em primeiro plano sozinho; no Android 8+ isso é necessário
            if (Build.VERSION.SDK_INT >= 26) a.startForegroundService(intent);
            else a.startService(intent);
            if (!background) open(a);
            return true;
        } catch (Exception e) {
            Ui.message(a, "O Termux não aceitou o comando",
                e.getMessage() + "\n\nAbra o Termux uma vez e confira a configuração (botão Configurar).");
            return false;
        }
    }
}
