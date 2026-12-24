package org.telegram.messenger;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Base64;

import java.nio.charset.StandardCharsets;

/**
 * Runtime configuration receiver, no rebuild needed:
 *
 *   adb shell am broadcast -n org.telegram.messenger/.LocalConfigReceiver \
 *       -a org.telegram.local.CONFIG \
 *       --es host 10.0.2.2 --ei port 10443
 *
 * Supported extras: host, port, dc (1..5), config_url, ota_url, ota_auto, public_key,
 * public_key_b64, auto_code, auto_login (boolean), clear (boolean).
 * Extra action=fetch fetches config_url immediately.
 *
 * Passwordless login (on by default, code 12345):
 *   adb shell am broadcast -n org.telegram.messenger/.LocalConfigReceiver \
 *       -a org.telegram.local.CONFIG --es auto_code 12345
 * Disable auto-login:
 *   adb shell am broadcast -n org.telegram.messenger/.LocalConfigReceiver \
 *       -a org.telegram.local.CONFIG --ez auto_login false
 */
public class LocalConfigReceiver extends BroadcastReceiver {

    public static final String ACTION = "org.telegram.local.CONFIG";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        final PendingResult pending = goAsync();
        final Context appContext = context.getApplicationContext();
        boolean asyncStarted = false;
        try {
            SharedPreferences.Editor editor = LocalConfig.prefs(appContext).edit();
            boolean changed = false;

            if (intent.getBooleanExtra("clear", false)) {
                editor.clear();
                changed = true;
            }

            int dc = intent.getIntExtra("dc", 0);
            if (intent.hasExtra("host")) {
                String host = intent.getStringExtra("host");
                if (dc >= 1 && dc <= 5) {
                    editor.putString("dc" + dc + "_host", host);
                } else {
                    editor.putString("host", host);
                }
                changed = true;
            }
            if (intent.hasExtra("port")) {
                int port = intent.getIntExtra("port", LocalConfig.DEFAULT_PORT);
                if (dc >= 1 && dc <= 5) {
                    editor.putInt("dc" + dc + "_port", port);
                } else {
                    editor.putInt("port", port);
                }
                changed = true;
            }
            if (intent.hasExtra("config_url")) {
                editor.putString("config_url", intent.getStringExtra("config_url"));
                changed = true;
            }
            if (intent.hasExtra("ota_url")) {
                editor.putString("ota_url", intent.getStringExtra("ota_url"));
                changed = true;
            }
            if (intent.hasExtra("ota_auto")) {
                editor.putBoolean("ota_auto", intent.getBooleanExtra("ota_auto", false));
                changed = true;
            }
            if (intent.hasExtra("public_key")) {
                editor.putString("public_key", intent.getStringExtra("public_key"));
                changed = true;
            }
            if (intent.hasExtra("public_key_b64")) {
                try {
                    byte[] decoded = Base64.decode(intent.getStringExtra("public_key_b64"), Base64.DEFAULT);
                    editor.putString("public_key", new String(decoded, StandardCharsets.UTF_8));
                    changed = true;
                } catch (Throwable t) {
                    FileLog.e(t);
                }
            }
            if (intent.hasExtra("auto_login")) {
                boolean enabled = intent.getBooleanExtra("auto_login", true);
                editor.putString("auto_code", enabled ? LocalConfig.DEFAULT_AUTO_LOGIN_CODE : "");
                changed = true;
            }
            if (intent.hasExtra("auto_code")) {
                String autoCode = intent.getStringExtra("auto_code");
                editor.putString("auto_code", autoCode == null ? "" : autoCode.trim());
                changed = true;
            }

            if (changed) {
                editor.apply();
                LocalConfig.ensureKeyFiles(appContext);
                LocalConfig.applyToActiveConnections(appContext);
            }

            String action = intent.getStringExtra("action");
            String configUrl = LocalConfig.prefs(appContext).getString("config_url", "");
            boolean fetch = "fetch".equalsIgnoreCase(action) || intent.hasExtra("config_url");
            if (fetch && !TextUtils.isEmpty(configUrl)) {
                final String url = configUrl;
                asyncStarted = true;
                new Thread(() -> {
                    try {
                        LocalConfig.fetchConfig(appContext, url);
                    } finally {
                        pending.finish();
                    }
                }, "LocalConfigReceiver-fetch").start();
            }
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            if (!asyncStarted) {
                pending.finish();
            }
        }
    }
}
