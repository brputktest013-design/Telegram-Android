package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Runtime configuration for pointing the client at a local / self-hosted MTProto server.
 *
 * Stored in SharedPreferences "tg_local_config" and can be changed without rebuilding:
 *   adb shell am broadcast -n org.telegram.messenger/.LocalConfigReceiver \
 *       -a org.telegram.local.CONFIG --es host 127.0.0.1 --ei port 10443
 */
public final class LocalConfig {

    public static final String PREFS = "tg_local_config";
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 10443;
    public static final String DEFAULT_OTA_URL =
            "https://github.com/brputktest013-design/Telegram-Android-build/releases/download/ota-latest/ota.json";
    /** Fixed confirmation code submitted automatically (Teamgram's default "none" verifier accepts 12345). */
    public static final String DEFAULT_AUTO_LOGIN_CODE = "12345";
    /** Teamgram server RSA public key (PKCS#1) baked into the local build. */
    public static final String DEFAULT_PUBLIC_KEY =
            "-----BEGIN RSA PUBLIC KEY-----\n" +
            "MIIBCgKCAQEAvKLEOWTzt9Hn3/9Kdp/RdHcEhzmd8xXeLSpHIIzaXTLJDw8BhJy1\n" +
            "jR/iqeG8Je5yrtVabqMSkA6ltIpgylH///FojMsX1BHu4EPYOXQgB0qOi6kr08iX\n" +
            "ZIH9/iOPQOWDsL+Lt8gDG0xBy+sPe/2ZHdzKMjX6O9B4sOsxjFrk5qDoWDrioJor\n" +
            "AJ7eFAfPpOBf2w73ohXudSrJE0lbQ8pCWNpMY8cB9i8r+WBitcvouLDAvmtnTX7a\n" +
            "khoDzmKgpJBYliAY4qA73v7u5UIepE8QgV0jCOhxJCPubP8dg+/PlLLVKyxU5Cdi\n" +
            "QtZj2EMy4s9xlNKzX8XezE0MHEa6bQpnFwIDAQAB\n" +
            "-----END RSA PUBLIC KEY-----";

    private static final String KEY_FILE = "local_server_keys.pem";

    private LocalConfig() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String getHost(Context context, int dc) {
        SharedPreferences sp = prefs(context);
        String value = sp.getString("dc" + dc + "_host", "");
        if (TextUtils.isEmpty(value)) {
            value = sp.getString("host", DEFAULT_HOST);
        }
        if (TextUtils.isEmpty(value)) {
            value = DEFAULT_HOST;
        }
        return value.trim();
    }

    public static int getPort(Context context, int dc) {
        SharedPreferences sp = prefs(context);
        int value = sp.getInt("dc" + dc + "_port", -1);
        if (value <= 0 || value > 65535) {
            value = sp.getInt("port", DEFAULT_PORT);
        }
        if (value <= 0 || value > 65535) {
            value = DEFAULT_PORT;
        }
        return value;
    }

    public static String getOtaUrl(Context context) {
        String value = prefs(context).getString("ota_url", "");
        if (TextUtils.isEmpty(value)) {
            return DEFAULT_OTA_URL;
        }
        return value.trim();
    }

    /**
     * Fixed code that the login screen submits automatically right after auth.sendCode.
     * Defaults to 12345; an explicitly stored empty value disables auto-login.
     */
    public static String getAutoLoginCode(Context context) {
        if (context == null) {
            return "";
        }
        SharedPreferences sp = prefs(context);
        if (!sp.contains("auto_code")) {
            return DEFAULT_AUTO_LOGIN_CODE;
        }
        String value = sp.getString("auto_code", "");
        if (value == null) {
            return "";
        }
        value = value.trim();
        if ("off".equalsIgnoreCase(value) || "none".equalsIgnoreCase(value) || "disabled".equalsIgnoreCase(value)) {
            return "";
        }
        return value;
    }

    /**
     * Writes the configured server public key (PEM) where tgnet looks for it:
     * <filesDir>/local_server_keys.pem for account 0 and inside every account dir.
     */
    public static void ensureKeyFiles(Context context) {
        if (context == null) {
            return;
        }
        try {
            String pem = prefs(context).getString("public_key", "");
            if (TextUtils.isEmpty(pem)) {
                pem = DEFAULT_PUBLIC_KEY;
            }
            if (!TextUtils.isEmpty(pem)) {
                pem = pem.replace("\r\n", "\n").replace('\r', '\n');
                if (!pem.endsWith("\n")) {
                    pem += "\n";
                }
            }
            File root = context.getFilesDir();
            if (root == null) {
                return;
            }
            writeOrDelete(new File(root, KEY_FILE), pem);
            for (int account = 1; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                File dir = new File(root, "account" + account);
                if (!TextUtils.isEmpty(pem) || dir.exists()) {
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    writeOrDelete(new File(dir, KEY_FILE), pem);
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void writeOrDelete(File file, String pem) throws Exception {
        if (TextUtils.isEmpty(pem)) {
            if (file.exists()) {
                file.delete();
            }
            return;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(pem.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static void appendUsernames(java.util.ArrayList<String> out, String raw) {
        if (TextUtils.isEmpty(raw)) {
            return;
        }
        String[] parts = raw.split("[,\\s;]+");
        for (int i = 0; i < parts.length; i++) {
            String name = parts[i] == null ? "" : parts[i].trim();
            while (name.startsWith("@")) {
                name = name.substring(1);
            }
            if (!TextUtils.isEmpty(name) && !out.contains(name)) {
                out.add(name);
            }
        }
    }

    /**
     * Applies local "Hudgram" profile overrides (visual phone, local/NFT username, verification)
     * stored in {@link #PREFS}. Safe to call repeatedly: server syncs keep calling it and the
     * stored values win over the real account data.
     *
     * @return true when any field was changed.
     */
    public static boolean applyLocalProfileOverrides(Context context, org.telegram.tgnet.TLRPC.User user) {
        if (user == null) {
            return false;
        }
        if (context == null) {
            context = ApplicationLoader.applicationContext;
        }
        if (context == null) {
            return false;
        }
        boolean changed = false;
        try {
            SharedPreferences sp = prefs(context);

            String phone = sp.getString("hudgram_visual_phone", "");
            if (!TextUtils.isEmpty(phone)) {
                String raw = phone.startsWith("+") ? phone.substring(1) : phone;
                if (!raw.equals(user.phone)) {
                    user.phone = raw;
                    changed = true;
                }
            }

            String username = sp.getString("hudgram_local_username", "");
            String extraUsernames = sp.getString("hudgram_extra_usernames", "");
            String nftUsername = sp.getString("hudgram_nft_username", "");

            java.util.ArrayList<String> desiredLocal = new java.util.ArrayList<>();
            appendUsernames(desiredLocal, username);
            appendUsernames(desiredLocal, extraUsernames);
            appendUsernames(desiredLocal, nftUsername);

            java.util.ArrayList<String> appliedOld = new java.util.ArrayList<>();
            appendUsernames(appliedOld, sp.getString("hudgram_applied_local_usernames", ""));

            java.util.HashSet<String> desiredSet = new java.util.HashSet<>(desiredLocal);
            java.util.HashSet<String> oldSet = new java.util.HashSet<>(appliedOld);
            if (user.usernames == null) {
                user.usernames = new java.util.ArrayList<>();
            }
            final String previousPrimary = user.username;
            boolean usernamesChanged = false;

            // Remember the real (server) primary username as an extra so it stays visible in "also" list.
            if (!TextUtils.isEmpty(previousPrimary) && !oldSet.contains(previousPrimary) && !desiredSet.contains(previousPrimary)) {
                boolean present = false;
                for (int i = 0; i < user.usernames.size(); i++) {
                    org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                    if (u != null && previousPrimary.equals(u.username)) {
                        present = true;
                        break;
                    }
                }
                if (!present) {
                    org.telegram.tgnet.TLRPC.TL_username u = new org.telegram.tgnet.TLRPC.TL_username();
                    u.username = previousPrimary;
                    u.active = true;
                    u.editable = true;
                    user.usernames.add(u);
                    usernamesChanged = true;
                }
            }

            // Drop stale local usernames that were removed in settings.
            for (int i = user.usernames.size() - 1; i >= 0; i--) {
                org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                if (u == null) {
                    user.usernames.remove(i);
                    usernamesChanged = true;
                    continue;
                }
                if (oldSet.contains(u.username) && !desiredSet.contains(u.username)) {
                    user.usernames.remove(i);
                    usernamesChanged = true;
                }
            }

            if (!desiredLocal.isEmpty()) {
                // Keep all existing usernames, just append local ones (primary first) instead of replacing them.
                java.util.ArrayList<org.telegram.tgnet.TLRPC.TL_username> newList = new java.util.ArrayList<>();
                java.util.HashSet<String> added = new java.util.HashSet<>();
                for (int d = 0; d < desiredLocal.size(); d++) {
                    String name = desiredLocal.get(d);
                    org.telegram.tgnet.TLRPC.TL_username found = null;
                    for (int i = 0; i < user.usernames.size(); i++) {
                        org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                        if (u != null && name.equals(u.username)) {
                            found = u;
                            break;
                        }
                    }
                    if (found == null) {
                        found = new org.telegram.tgnet.TLRPC.TL_username();
                        found.username = name;
                        found.active = true;
                        found.editable = true;
                        usernamesChanged = true;
                    } else if (!found.active) {
                        found.active = true;
                        usernamesChanged = true;
                    }
                    if (added.add(name)) {
                        newList.add(found);
                    }
                }
                for (int i = 0; i < user.usernames.size(); i++) {
                    org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                    if (u != null && added.add(u.username)) {
                        newList.add(u);
                    }
                }
                boolean orderChanged = newList.size() != user.usernames.size();
                if (!orderChanged) {
                    for (int i = 0; i < newList.size(); i++) {
                        if (newList.get(i) != user.usernames.get(i)) {
                            orderChanged = true;
                            break;
                        }
                    }
                }
                if (orderChanged) {
                    user.usernames = newList;
                    usernamesChanged = true;
                }
                String primary = desiredLocal.get(0);
                if (!primary.equals(user.username)) {
                    user.username = primary;
                    changed = true;
                }
                if ((user.flags & 8) == 0) { // FLAG_3: username is present
                    user.flags |= 8;
                    changed = true;
                }
                if ((user.flags2 & 1) == 0) { // FLAG_0 of flags2: usernames vector
                    user.flags2 |= 1;
                    changed = true;
                }
            } else if (!oldSet.isEmpty()) {
                // All local usernames cleared: restore primary from remaining real usernames.
                String primary = null;
                for (int i = 0; i < user.usernames.size(); i++) {
                    org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                    if (u != null && u.active && !TextUtils.isEmpty(u.username)) {
                        primary = u.username;
                        break;
                    }
                }
                if (primary == null) {
                    user.username = null;
                    user.flags &= ~8;
                    user.flags2 &= ~1;
                } else if (!primary.equals(user.username)) {
                    user.username = primary;
                }
                changed = true;
            }
            if (usernamesChanged) {
                changed = true;
            }
            String appliedNow = TextUtils.join(",", desiredLocal);
            if (!appliedNow.equals(sp.getString("hudgram_applied_local_usernames", ""))) {
                sp.edit().putString("hudgram_applied_local_usernames", appliedNow).apply();
            }

            String vmode = sp.getString("hudgram_verification_mode", "off");
            if (!TextUtils.isEmpty(vmode) && !"off".equals(vmode)) {
                if (!user.verified) {
                    user.verified = true;
                    user.flags |= (1 << 17);
                    changed = true;
                }
                // Hudgram: keep premium for major/hold/owner local modes so badge is visible
                if ("owner".equals(vmode) || "major".equals(vmode) || "hold".equals(vmode)) {
                    if (!user.premium) {
                        user.premium = true;
                        user.flags |= (1 << 28);
                        changed = true;
                    }
                }
                long emojiId = sp.getLong("hudgram_verification_emoji_" + vmode, 0);
                if (emojiId != 0) {
                    boolean already = user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatus
                            && ((org.telegram.tgnet.TLRPC.TL_emojiStatus) user.emoji_status).document_id == emojiId;
                    if (!already) {
                        org.telegram.tgnet.TLRPC.TL_emojiStatus status = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
                        status.document_id = emojiId;
                        status.flags |= 1;
                        status.until = 0;
                        user.emoji_status = status;
                        user.flags |= (1 << 30);
                        changed = true;
                    }
                }
            } else {
                // Hudgram: keep local emoji status (e.g. gift/status set by user) across relogin when no verification mode is active.
                if (user.emoji_status == null || user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty) {
                    boolean restored = false;
                    String savedB64 = sp.getString("hudgram_saved_emoji_status_b64", "");
                    if (!TextUtils.isEmpty(savedB64)) {
                        try {
                            byte[] bytes = Base64.decode(savedB64, Base64.NO_WRAP);
                            org.telegram.tgnet.SerializedData data = new org.telegram.tgnet.SerializedData(bytes);
                            int constructor = data.readInt32(true);
                            org.telegram.tgnet.TLRPC.EmojiStatus status = org.telegram.tgnet.TLRPC.EmojiStatus.TLdeserialize(data, constructor, true);
                            data.cleanup();
                            if (status != null && !(status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty)) {
                                user.emoji_status = status;
                                user.flags |= (1 << 30);
                                changed = true;
                                restored = true;
                            }
                        } catch (Throwable ignore) {}
                    }
                    if (!restored) {
                        long savedEmoji = sp.getLong("hudgram_saved_emoji_status_id", 0L);
                        int savedUntil = sp.getInt("hudgram_saved_emoji_status_until", 0);
                        if (savedEmoji != 0L) {
                            org.telegram.tgnet.TLRPC.TL_emojiStatus status = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
                            status.document_id = savedEmoji;
                            status.flags |= 1;
                            status.until = savedUntil;
                            user.emoji_status = status;
                            user.flags |= (1 << 30);
                            changed = true;
                        }
                    }
                }
            }
            // Persist current emoji status locally so it survives relogin (gift/emoji/collectible status on local server).
            try {
                if (user.emoji_status != null && !(user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty)) {
                    org.telegram.tgnet.SerializedData data = new org.telegram.tgnet.SerializedData();
                    user.emoji_status.serializeToStream(data);
                    String b64 = Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP);
                    android.content.SharedPreferences.Editor e = sp.edit();
                    e.putString("hudgram_saved_emoji_status_b64", b64);
                    e.putInt("hudgram_saved_emoji_status_constructor", user.emoji_status.getObjectSize() >= 0 ? user.emoji_status.constructor : 0);
                    // also keep simple id for old builds
                    if (user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatus) {
                        org.telegram.tgnet.TLRPC.TL_emojiStatus st = (org.telegram.tgnet.TLRPC.TL_emojiStatus) user.emoji_status;
                        e.putLong("hudgram_saved_emoji_status_id", st.document_id);
                        e.putInt("hudgram_saved_emoji_status_until", st.until);
                    }
                    e.apply();
                    data.cleanup();
                } else if (user.emoji_status instanceof org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty) {
                    // don't wipe saved status aggressively; only clear when explicit empty selected and no mode
                }
            } catch (Throwable ignore) {}
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return changed;
    }

    /** Called from ConnectionsManager.init() right after native_init. */
    public static void applyToConnections(int account, ConnectionsManager manager) {
        Context context = ApplicationLoader.applicationContext;
        if (context == null || manager == null) {
            return;
        }
        for (int dc = 1; dc <= 5; dc++) {
            manager.applyDatacenterAddress(dc, getHost(context, dc), getPort(context, dc));
        }
    }

    /** Applies the current address configuration to already created ConnectionsManager instances. */
    public static void applyToActiveConnections(Context context) {
        if (context == null) {
            return;
        }
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            ConnectionsManager manager = ConnectionsManager.getExistingInstance(account);
            if (manager == null) {
                continue;
            }
            for (int dc = 1; dc <= 5; dc++) {
                manager.applyDatacenterAddress(dc, getHost(context, dc), getPort(context, dc));
            }
        }
    }

    /** If a config_url is stored, refresh config.json in the background at app startup. */
    public static void bootstrapFetch(final Context context) {
        if (context == null) {
            return;
        }
        final String url = prefs(context).getString("config_url", "");
        if (TextUtils.isEmpty(url)) {
            return;
        }
        Thread thread = new Thread(() -> fetchConfig(context, url), "LocalConfig-fetch");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Fetches a JSON config from the given URL and stores it. Supported fields:
     * host, port, dcs: {"1":{"host":"...","port":1234}, ...}, public_key (PEM) or public_key_b64,
     * ota_url, ota_auto, auto_code (or auto_login boolean).
     */
    public static boolean fetchConfig(Context context, String url) {
        if (context == null || TextUtils.isEmpty(url)) {
            return false;
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Cache-Control", "no-cache");
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new RuntimeException("HTTP " + responseCode);
            }
            StringBuilder builder = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    builder.append(line).append('\n');
                }
            }
            JSONObject json = new JSONObject(builder.toString());
            SharedPreferences.Editor editor = prefs(context).edit();
            if (json.has("host")) {
                editor.putString("host", json.optString("host", DEFAULT_HOST).trim());
            }
            if (json.has("port")) {
                editor.putInt("port", json.optInt("port", DEFAULT_PORT));
            }
            for (int dc = 1; dc <= 5; dc++) {
                editor.remove("dc" + dc + "_host");
                editor.remove("dc" + dc + "_port");
            }
            JSONObject dcs = json.optJSONObject("dcs");
            if (dcs != null) {
                for (int dc = 1; dc <= 5; dc++) {
                    JSONObject entry = dcs.optJSONObject(String.valueOf(dc));
                    if (entry == null) {
                        entry = dcs.optJSONObject("dc" + dc);
                    }
                    if (entry == null) {
                        continue;
                    }
                    if (entry.has("host")) {
                        editor.putString("dc" + dc + "_host", entry.optString("host", "").trim());
                    }
                    if (entry.has("port")) {
                        editor.putInt("dc" + dc + "_port", entry.optInt("port", DEFAULT_PORT));
                    }
                }
            }
            if (json.has("public_key")) {
                editor.putString("public_key", json.optString("public_key", ""));
            }
            if (json.has("public_key_b64")) {
                byte[] decoded = Base64.decode(json.optString("public_key_b64", ""), Base64.DEFAULT);
                editor.putString("public_key", new String(decoded, StandardCharsets.UTF_8));
            }
            if (json.has("ota_url")) {
                editor.putString("ota_url", json.optString("ota_url", "").trim());
            }
            if (json.has("ota_auto")) {
                editor.putBoolean("ota_auto", json.optBoolean("ota_auto", false));
            }
            if (json.has("auto_login")) {
                editor.putString("auto_code", json.optBoolean("auto_login", true) ? DEFAULT_AUTO_LOGIN_CODE : "");
            }
            if (json.has("auto_code")) {
                editor.putString("auto_code", json.optString("auto_code", "").trim());
            }
            editor.putLong("last_fetch_time", System.currentTimeMillis());
            editor.putString("last_status", "fetch ok");
            editor.apply();
            ensureKeyFiles(context);
            applyToActiveConnections(context);
            return true;
        } catch (Throwable t) {
            FileLog.e(t);
            try {
                prefs(context).edit().putString("last_status", "fetch error: " + t).apply();
            } catch (Throwable ignore) {
            }
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
