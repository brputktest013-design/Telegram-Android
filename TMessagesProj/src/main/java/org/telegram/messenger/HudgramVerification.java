package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;

public class HudgramVerification {
    private static final String PREFS = "hudgram_verification";
    private static final String KEY_JSON = "roles_json";
    private static final String KEY_TS = "roles_ts";
    private static final long TTL_MS = 30 * 60 * 1000L;
    // Edit this file in repo to manage roles: {"roles":{"123456":"owner","234567":"moderator","345678":"hud"}}
    private static final String URL_ROLES = "https://raw.githubusercontent.com/brputktest013-design/Telegram-Android/master/hudgram_roles.json";

    private static JSONObject cached;
    private static long lastFetch;

    public static void init(Context context) {
        if (context == null) return;
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String json = sp.getString(KEY_JSON, "");
            lastFetch = sp.getLong(KEY_TS, 0);
            if (!TextUtils.isEmpty(json)) cached = new JSONObject(json);
        } catch (Throwable ignore) {}
        fetchIfNeeded(context);
    }

    public static void fetchIfNeeded(Context context) {
        if (context == null) return;
        long now = System.currentTimeMillis();
        if (now - lastFetch < TTL_MS) return;
        Utilities.globalQueue.postRunnable(() -> fetchNow(context));
    }

    public static void fetchNow(Context context) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(URL_ROLES).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Hudgram");
            BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject obj = new JSONObject(sb.toString());
            cached = obj;
            lastFetch = System.currentTimeMillis();
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_JSON, obj.toString())
                    .putLong(KEY_TS, lastFetch)
                    .apply();
        } catch (Throwable ignore) {
            lastFetch = System.currentTimeMillis();
        }
    }

    public static String roleFor(long userId, boolean self) {
        try {
            if (cached != null) {
                JSONObject roles = cached.optJSONObject("roles");
                if (roles != null) {
                    String r = roles.optString(String.valueOf(userId), null);
                    if (r == null) r = roles.optString(String.valueOf(Math.abs(userId)), null);
                    if (!TextUtils.isEmpty(r)) return normalize(r);
                }
            }
        } catch (Throwable ignore) {}
        // For Hudgram users (self / app users) show client mark by default.
        if (self) return "hud";
        return "";
    }

    private static String normalize(String r) {
        r = r.trim().toLowerCase();
        if ("owner".equals(r) || "moderator".equals(r) || "verified".equals(r) || "hud".equals(r)) return r;
        return "";
    }

    public static String labelFor(long userId, boolean self) {
        String role = roleFor(userId, self);
        switch (role) {
            case "owner": return "владелец Hudgram";
            case "moderator": return "модератор Hudgram";
            case "verified": return "верифицирован Hudgram";
            case "hud": return "hud";
            default: return "";
        }
    }
}
