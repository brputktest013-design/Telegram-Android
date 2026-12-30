package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

public final class LocalConfig {
    public static final String PREFS = "tg_local_config";
    public static final String DEFAULT_HOST = "";
    public static final int DEFAULT_PORT = 443;
    public static final String DEFAULT_OTA_URL = "";
    public static final String DEFAULT_AUTO_LOGIN_CODE = "";
    public static final String DEFAULT_PUBLIC_KEY = "";

    private LocalConfig() {}

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getHost(Context context, int dc) {
        return "";
    }

    public static int getPort(Context context, int dc) {
        return DEFAULT_PORT;
    }

    public static String getOtaUrl(Context context) {
        return DEFAULT_OTA_URL;
    }

    public static String getAutoLoginCode(Context context) {
        return "";
    }

    public static void ensureKeyFiles(Context context) {
        // no-op: use normal Telegram servers
    }

    public static boolean applyLocalProfileOverrides(Context context, org.telegram.tgnet.TLRPC.User user) {
        return false;
    }

    public static void applyToConnections(int account, org.telegram.tgnet.ConnectionsManager manager) {
        // no-op: use normal Telegram servers
    }

    public static void applyToActiveConnections(Context context) {
        // no-op: use normal Telegram servers
    }

    public static void bootstrapFetch(final Context context) {
        // no-op
    }

    public static boolean fetchConfig(Context context, String url) {
        return false;
    }
}
