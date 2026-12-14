package com.mkapp.solardroid;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Grava arquivos em Download/SolarDroid, onde o Termux e o gerenciador de arquivos enxergam. */
public final class Downloads {

    public interface Writer {
        void write(OutputStream out) throws IOException;
    }

    /** Antes do Android 10 é preciso permissão. Devolve false se ainda vai pedir. */
    public static boolean ensurePermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 29 || Build.VERSION.SDK_INT < 23) return true;
        if (activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED) return true;
        activity.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        return false;
    }

    /** Devolve o caminho real do arquivo criado. */
    public static String save(Activity activity, String fileName, String mime, Writer writer) throws IOException {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (Build.VERSION.SDK_INT < 29) {
            File dir = new File(downloads, "SolarDroid");
            dir.mkdirs();
            File out = new File(dir, fileName);
            OutputStream os = new FileOutputStream(out);
            try {
                writer.write(os);
            } finally {
                os.close();
            }
            return out.getAbsolutePath();
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SolarDroid");
        Uri uri = activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Não consegui criar o arquivo em Download");
        OutputStream os = activity.getContentResolver().openOutputStream(uri);
        try {
            writer.write(os);
        } finally {
            os.close();
        }
        String finalName = fileName;
        Cursor c = activity.getContentResolver().query(uri,
            new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null);
        if (c != null) {
            if (c.moveToFirst()) finalName = c.getString(0);
            c.close();
        }
        return new File(new File(downloads, "SolarDroid"), finalName).getAbsolutePath();
    }
}
