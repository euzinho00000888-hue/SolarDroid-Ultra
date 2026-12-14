package com.mkapp.solardroid;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Operações de arquivo. Java puro. */
public final class FileUtil {

    private static final long MAX_UNZIP_BYTES = 300L * 1024 * 1024;

    public static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
    }

    public static byte[] readBytes(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(in, out);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    public static String read(File f) throws IOException {
        return new String(readBytes(f), "UTF-8");
    }

    /** Grava num temporário e renomeia, para não perder o arquivo se o app fechar no meio. */
    public static void write(File f, String text) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(text.getBytes("UTF-8"));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmp.renameTo(f)) throw new IOException("Não foi possível salvar " + f.getName());
    }

    public static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File child : children) delete(child);
        f.delete();
    }

    public static void copyDir(File from, File to) throws IOException {
        if (from.isDirectory()) {
            to.mkdirs();
            File[] children = from.listFiles();
            if (children != null) for (File c : children) copyDir(c, new File(to, c.getName()));
            return;
        }
        InputStream in = new FileInputStream(from);
        OutputStream out = new FileOutputStream(to);
        try {
            copy(in, out);
        } finally {
            in.close();
            out.close();
        }
    }

    public static boolean isValidName(String name) {
        return name != null && name.matches("[\\p{L}\\p{N} _.\\-]{1,60}")
            && !name.startsWith(".") && name.trim().equals(name);
    }

    /** Nome seguro para repositório, arquivo e linha de comando. */
    public static String slug(String name) {
        String s = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("^[-.]+|[-.]+$", "");
        return s.isEmpty() ? "projeto" : s;
    }

    /** Resolve um caminho relativo dentro de root; recusa "../" e caminhos absolutos. */
    public static File inside(File root, String relative) throws IOException {
        File f = new File(root, relative);
        String base = root.getCanonicalPath() + File.separator;
        if (relative.startsWith("/") || !f.getCanonicalPath().startsWith(base)) {
            throw new IOException("Caminho inválido: " + relative);
        }
        return f;
    }

    /** Extrai um zip em dest. Se tudo estiver dentro de uma única pasta, ela é removida. */
    public static int unzip(InputStream source, File dest) throws IOException {
        return unzip(source, dest, true);
    }

    public static int unzip(InputStream source, File dest, boolean stripRoot) throws IOException {
        dest.mkdirs();
        ZipInputStream zin = new ZipInputStream(source);
        List<String> names = new ArrayList<String>();
        long total = 0;
        byte[] buffer = new byte[16384];
        try {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                File out = inside(dest, entry.getName());
                out.getParentFile().mkdirs();
                OutputStream os = new FileOutputStream(out);
                try {
                    int read;
                    while ((read = zin.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_UNZIP_BYTES) throw new IOException("Zip grande demais");
                        os.write(buffer, 0, read);
                    }
                } finally {
                    os.close();
                }
                names.add(entry.getName());
            }
        } finally {
            zin.close();
        }
        if (stripRoot) stripSingleRoot(dest);
        return names.size();
    }

    private static void stripSingleRoot(File dest) throws IOException {
        File[] top = dest.listFiles();
        if (top == null || top.length != 1 || !top[0].isDirectory()) return;
        File holder = new File(dest, ".unwrap-" + System.nanoTime());
        if (!top[0].renameTo(holder)) return;
        File[] children = holder.listFiles();
        if (children != null) {
            for (File c : children) {
                if (!c.renameTo(new File(dest, c.getName()))) throw new IOException("Falha ao mover " + c.getName());
            }
        }
        holder.delete();
    }
}
