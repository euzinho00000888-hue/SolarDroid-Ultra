package com.mkapp.solardroid;

import android.app.Activity;
import java.io.File;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public final class Backups {

    /** name = null mostra as cópias de todos os projetos (inclusive os excluídos). */
    public static void show(final Activity a, String name, final Runnable after) {
        final List<File> list = ProjectManager.listBackups(a, name);
        if (list.isEmpty()) {
            Ui.toast(a, "Nenhuma cópia de segurança ainda");
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < labels.length; i++) {
            File f = list.get(i);
            labels[i] = f.getName().substring(0, f.getName().lastIndexOf('@')) + " — "
                + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(new Date(f.lastModified()));
        }
        Ui.choose(a, "Restaurar cópia", labels, new Ui.Action() {
            @Override public void run(final int i) {
                Ui.confirm(a, "Restaurar?", "O estado atual também será guardado antes.", "Restaurar", new Runnable() {
                    @Override public void run() {
                        try {
                            ProjectManager.restore(a, list.get(i));
                            after.run();
                            Ui.toast(a, "Restaurado");
                        } catch (Exception e) {
                            Ui.message(a, "Erro", String.valueOf(e.getMessage()));
                        }
                    }
                });
            }
        });
    }
}
