package org.telegram.messenger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Self-hosted OTA updater. Fetches ota.json (URL configured via LocalConfigReceiver or
 * LocalConfig.DEFAULT_OTA_URL), downloads the new APK when versionCode is higher,
 * verifies its SHA-256 and opens the system package installer through FileProvider.
 */
public final class OtaUpdater {

    private static final long CHECK_INTERVAL_MS = 5 * 60 * 1000L;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static long lastCheckTime = 0;
    private static boolean checking = false;
    private static int promptedVersionCode = -1;

    private static final class UpdateInfo {
        int versionCode;
        String versionName;
        String apkUrl;
        String sha256;
        String notes;
        long size;
    }

    private OtaUpdater() {
    }

    public static void onResume(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        try {
            SharedPreferences preferences = LocalConfig.prefs(activity);
            String pending = preferences.getString("pending_apk", "");
            if (!TextUtils.isEmpty(pending)
                    && (Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls())) {
                File apk = new File(pending);
                if (apk.exists()) {
                    preferences.edit().remove("pending_apk").apply();
                    try {
                        launchInstaller(activity, apk);
                    } catch (Throwable t) {
                        FileLog.e(t);
                    }
                } else {
                    preferences.edit().remove("pending_apk").apply();
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        check(activity);
    }

    public static void check(final Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        final Context appContext = activity.getApplicationContext();
        final String url = LocalConfig.getOtaUrl(appContext);
        if (TextUtils.isEmpty(url)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (checking || now - lastCheckTime < CHECK_INTERVAL_MS) {
            return;
        }
        lastCheckTime = now;
        checking = true;
        new Thread(() -> {
            UpdateInfo update = null;
            try {
                update = fetchManifest(appContext, url);
            } catch (Throwable t) {
                FileLog.e(t);
            } finally {
                checking = false;
            }
            final UpdateInfo found = update;
            if (found == null) {
                return;
            }
            mainHandler.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                boolean auto = LocalConfig.prefs(appContext).getBoolean("ota_auto", false);
                if (!auto && promptedVersionCode == found.versionCode) {
                    return;
                }
                promptedVersionCode = found.versionCode;
                if (auto) {
                    downloadAndInstall(activity, found);
                    return;
                }
                StringBuilder message = new StringBuilder();
                message.append("Доступна новая версия ").append(found.versionName)
                        .append(" (").append(found.versionCode).append(").");
                if (!TextUtils.isEmpty(found.notes)) {
                    message.append("\n\n").append(found.notes);
                }
                if (found.size > 0) {
                    message.append("\n\nРазмер: ").append(formatSize(found.size));
                }
                new AlertDialog.Builder(activity)
                        .setTitle("Обновление")
                        .setMessage(message.toString())
                        .setPositiveButton("Установить", (dialog, which) -> {
                            dialog.dismiss();
                            downloadAndInstall(activity, found);
                        })
                        .setNegativeButton("Позже", null)
                        .show();
            });
        }, "OtaUpdater-check").start();
    }

    private static UpdateInfo fetchManifest(Context context, String url) throws Exception {
        String freshUrl = url + (url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
        HttpURLConnection connection = (HttpURLConnection) new URL(freshUrl).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(true);
        connection.setUseCaches(false);
        connection.setRequestProperty("Cache-Control", "no-cache");
        connection.setRequestProperty("User-Agent", "Telegram-Android-Local/" + getVersionName(context));
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                return null;
            }
            StringBuilder builder = new StringBuilder();
            try (InputStream input = connection.getInputStream();
                 java.io.InputStreamReader reader = new java.io.InputStreamReader(input, "UTF-8")) {
                char[] buffer = new char[4096];
                int read;
                while ((read = reader.read(buffer)) > 0) {
                    builder.append(buffer, 0, read);
                }
            }
            JSONObject json = new JSONObject(builder.toString());
            int versionCode = json.optInt("versionCode", 0);
            String apkUrl = json.optString("apk", "");
            if (TextUtils.isEmpty(apkUrl)) {
                apkUrl = json.optString("apk_url", "");
            }
            String sha256 = json.optString("sha256", "").trim().toLowerCase();
            if (versionCode <= 0 || TextUtils.isEmpty(apkUrl) || TextUtils.isEmpty(sha256)) {
                return null;
            }
            if (!apkUrl.startsWith("http://") && !apkUrl.startsWith("https://")) {
                apkUrl = new URL(new URL(url), apkUrl).toString();
            }
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            long currentVersionCode = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            if (versionCode <= currentVersionCode) {
                return null;
            }
            UpdateInfo update = new UpdateInfo();
            update.versionCode = versionCode;
            update.versionName = json.optString("versionName", String.valueOf(versionCode));
            update.apkUrl = apkUrl;
            update.sha256 = sha256;
            update.size = json.optLong("size", 0L);
            update.notes = json.optString("notes", "");
            return update;
        } finally {
            connection.disconnect();
        }
    }

    private static void downloadAndInstall(final Activity activity, final UpdateInfo update) {
        final Context appContext = activity.getApplicationContext();
        mainHandler.post(() -> Toast.makeText(appContext, "Загрузка обновления...", Toast.LENGTH_SHORT).show());
        new Thread(() -> {
            File apkFile = new File(new File(appContext.getCacheDir(), "ota"), "update.apk");
            try {
                File dir = apkFile.getParentFile();
                if (dir != null && !dir.exists()) {
                    dir.mkdirs();
                }
                if (apkFile.exists()) {
                    apkFile.delete();
                }
                HttpURLConnection connection = (HttpURLConnection) new URL(update.apkUrl).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setInstanceFollowRedirects(true);
                connection.setUseCaches(false);
                connection.setRequestProperty("User-Agent", "Telegram-Android-Local/" + getVersionName(appContext));
                try {
                    int responseCode = connection.getResponseCode();
                    if (responseCode < 200 || responseCode >= 300) {
                        throw new RuntimeException("HTTP " + responseCode);
                    }
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    long total = 0;
                    try (InputStream input = connection.getInputStream();
                         FileOutputStream output = new FileOutputStream(apkFile)) {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = input.read(buffer)) > 0) {
                            output.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                            total += read;
                        }
                        output.flush();
                    }
                    if (total <= 0) {
                        throw new RuntimeException("empty apk");
                    }
                    if (update.size > 0 && total != update.size) {
                        throw new RuntimeException("size mismatch: " + total + " != " + update.size);
                    }
                    String actualSha256 = hex(digest.digest());
                    if (!actualSha256.equalsIgnoreCase(update.sha256)) {
                        throw new RuntimeException("sha256 mismatch");
                    }
                    mainHandler.post(() -> {
                        try {
                            installApk(appContext, apkFile);
                        } catch (Throwable t) {
                            FileLog.e(t);
                            Toast.makeText(appContext, "Не удалось запустить установку: " + t.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    connection.disconnect();
                }
            } catch (Throwable t) {
                FileLog.e(t);
                if (apkFile.exists()) {
                    apkFile.delete();
                }
                mainHandler.post(() -> Toast.makeText(appContext, "Ошибка загрузки обновления: " + t.getMessage(), Toast.LENGTH_LONG).show());
            }
        }, "OtaUpdater-download").start();
    }

    private static void installApk(Context context, File apkFile) {
        if (Build.VERSION.SDK_INT >= 26 && !context.getPackageManager().canRequestPackageInstalls()) {
            LocalConfig.prefs(context).edit().putString("pending_apk", apkFile.getAbsolutePath()).apply();
            try {
                Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.getPackageName()));
                settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(settingsIntent);
                Toast.makeText(context, "Разрешите установку обновлений из этого источника и вернитесь в приложение", Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                FileLog.e(t);
            }
            return;
        }
        LocalConfig.prefs(context).edit().remove("pending_apk").apply();
        launchInstaller(context, apkFile);
    }

    private static void launchInstaller(Context context, File apkFile) {
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", apkFile);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.setClipData(ClipData.newRawUri("apk", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    private static String getVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName != null ? info.versionName : "unknown";
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024 * 1024) {
            return (bytes / 1024) + " КБ";
        }
        return String.format(java.util.Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0));
    }

    private static String hex(byte[] data) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int value = data[i] & 0xff;
            out[i * 2] = digits[value >>> 4];
            out[i * 2 + 1] = digits[value & 15];
        }
        return new String(out);
    }
}
