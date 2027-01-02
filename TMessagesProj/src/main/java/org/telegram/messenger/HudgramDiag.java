package org.telegram.messenger;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Temporary login diagnostics: mirrors every event to a text file in public Downloads. */
public class HudgramDiag {
    private static final String TAG = "HudgramDiag";
    private static final Object LOCK = new Object();
    private static final StringBuilder BUF = new StringBuilder();
    private static Uri mediaUri;
    private static File legacyFile;
    private static boolean uriTried;

    public static void log(String msg) {
        try {
            Log.e(TAG, String.valueOf(msg));
        } catch (Throwable ignore) {}
        synchronized (LOCK) {
            try {
                String ts = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
                BUF.append(ts).append(' ').append(msg).append('\n');
                if (BUF.length() > 200000) {
                    BUF.delete(0, BUF.length() - 200000);
                }
                writeLocked();
            } catch (Throwable ignore) {}
        }
    }

    public static void log(String tag, String msg) {
        log(tag + ": " + msg);
    }

    private static void writeLocked() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        byte[] data = BUF.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                if (mediaUri == null && !uriTried) {
                    uriTried = true;
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                            "HudgramDiag_" + android.os.Process.myPid() + "_" + System.currentTimeMillis() + ".txt");
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    mediaUri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                }
                if (mediaUri != null) {
                    ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(mediaUri, "rwt");
                    if (pfd != null) {
                        FileOutputStream fos = new FileOutputStream(pfd.getFileDescriptor());
                        fos.write(data);
                        fos.flush();
                        fos.close();
                        pfd.close();
                        return;
                    }
                }
            }
            if (legacyFile == null) {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                legacyFile = new File(dir, "HudgramDiag_" + android.os.Process.myPid() + ".txt");
            }
            FileOutputStream fos = new FileOutputStream(legacyFile, false);
            fos.write(data);
            fos.flush();
            fos.close();
        } catch (Throwable ignore) {}
    }
}
