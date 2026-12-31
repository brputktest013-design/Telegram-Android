package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.HudgramMod;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class HudgramFontHelper {
    public static final int REQUEST_CODE = 0x4855;
    public static final String FONT_FILE = "hudgram_custom.ttf";

    public static void pickFont(BaseFragment fragment) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.startActivityForResult(Intent.createChooser(intent, "Выберите TTF-шрифт"), REQUEST_CODE);
        } catch (Throwable t) {
            try {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                fragment.startActivityForResult(Intent.createChooser(intent, "Выберите TTF-шрифт"), REQUEST_CODE);
            } catch (Throwable ignore) {}
        }
    }

    public static boolean handleResult(Context context, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE) return false;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || context == null) {
            return true;
        }
        InputStream in = null;
        FileOutputStream out = null;
        try {
            Uri uri = data.getData();
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("no stream");
            File file = new File(context.getFilesDir(), FONT_FILE);
            out = new FileOutputStream(file);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            HudgramMod.put("hudgram_font", "custom");
            HudgramMod.put("hudgram_font_path", file.getAbsolutePath());
            HudgramMod.applyGlobal();
            try {
                org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.didSetNewTheme);
            } catch (Throwable ignore) {}
            Toast.makeText(context, "Шрифт применён", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(context, "Не удалось загрузить шрифт", Toast.LENGTH_SHORT).show();
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignore) {}
            try { if (out != null) out.close(); } catch (Throwable ignore) {}
        }
        return true;
    }

    public static String fontFileName() {
        String path = HudgramMod.get("hudgram_font_path", "");
        if (path == null || path.isEmpty()) return "";
        int i = path.lastIndexOf('/');
        return i >= 0 ? path.substring(i + 1) : path;
    }
}
