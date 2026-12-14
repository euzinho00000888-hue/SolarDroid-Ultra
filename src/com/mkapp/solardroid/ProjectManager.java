package com.mkapp.solardroid;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.ansca.corona.CoronaEnvironment;

public class ProjectManager {

    private static final int MAX_BACKUPS = 15;

    public static File getProjectsRootDir(Context context) {
        File dir = new File(CoronaEnvironment.getDocumentsDirectory(context), "Projects");
        dir.mkdirs();
        return dir;
    }

    public static File getProjectDir(Context context, String name) {
        return new File(getProjectsRootDir(context), name);
    }

    public static boolean projectExists(Context context, String name) {
        return getProjectDir(context, name).exists();
    }

    private static File newDir(Context context, String name) throws IOException {
        if (!FileUtil.isValidName(name)) throw new IOException("Use letras, números, espaço, ponto, - ou _");
        File dir = getProjectDir(context, name);
        if (dir.exists()) throw new IOException("Já existe um projeto com esse nome");
        if (!dir.mkdirs()) throw new IOException("Não foi possível criar a pasta");
        return dir;
    }

    public static File createProject(Context context, String name, int template, boolean landscape) throws IOException {
        File dir = newDir(context, name);
        FileUtil.write(new File(dir, "main.lua"), Templates.mainLua(template));
        FileUtil.write(new File(dir, "config.lua"), Templates.configLua(landscape));
        return dir;
    }

    public static File importZip(Context context, String name, InputStream zip) throws IOException {
        File dir = newDir(context, name);
        try {
            if (FileUtil.unzip(zip, dir) == 0) throw new IOException("O zip está vazio ou não é um zip");
            if (!new File(dir, "main.lua").exists()) throw new IOException("O zip não tem main.lua");
        } catch (IOException e) {
            FileUtil.delete(dir);
            throw e;
        }
        return dir;
    }

    public static File duplicate(Context context, File source, String name) throws IOException {
        File dir = newDir(context, name);
        FileUtil.copyDir(source, dir);
        return dir;
    }

    public static List<File> listProjects(Context context) {
        File[] dirs = getProjectsRootDir(context).listFiles();
        List<File> result = new ArrayList<File>();
        if (dirs != null) for (File d : dirs) if (d.isDirectory()) result.add(d);
        Collections.sort(result, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        return result;
    }

    private static File backupDir(Context context) {
        File dir = new File(context.getFilesDir(), "backups");
        dir.mkdirs();
        return dir;
    }

    /** Guarda uma cópia do projeto; mantém as 15 mais novas de cada um. */
    public static void backup(Context context, File project) throws IOException {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(new Date());
        File out = new File(backupDir(context), project.getName() + "@" + stamp + ".zip");
        OutputStream os = new FileOutputStream(out);
        try {
            Exporter.backup(project, os);
        } finally {
            os.close();
        }
        List<File> mine = listBackups(context, project.getName());
        for (int i = MAX_BACKUPS; i < mine.size(); i++) mine.get(i).delete();
    }

    /** Mais novas primeiro. name = null lista todas. */
    public static List<File> listBackups(Context context, String name) {
        File[] files = backupDir(context).listFiles();
        List<File> result = new ArrayList<File>();
        if (files == null) return result;
        for (File f : files) {
            if (name == null || f.getName().startsWith(name + "@")) result.add(f);
        }
        Collections.sort(result, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        return result;
    }

    /** Restaura uma cópia (antes guarda o estado atual). */
    public static void restore(Context context, File backup) throws IOException {
        String name = backup.getName().substring(0, backup.getName().lastIndexOf('@'));
        File dir = getProjectDir(context, name);
        File temp = new File(context.getCacheDir(), "restore");
        FileUtil.delete(temp);
        InputStream in = new FileInputStream(backup);
        try {
            FileUtil.unzip(in, temp, false);
        } finally {
            in.close();
        }
        if (dir.exists()) backup(context, dir);
        FileUtil.delete(dir);
        FileUtil.copyDir(temp, dir);
        FileUtil.delete(temp);
    }
}
