package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public class HudgramVerification {
    private static final String PREFS = "hudgram_verification";
    private static final String KEY_JSON = "roles_json";
    private static final String KEY_TS = "roles_ts";
    private static final String KEY_OWNED = "owned_v2";
    private static final String KEY_USED_PROMOS = "used_promos_v1";
    private static final long TTL_MS = 2 * 60 * 1000L;
    private static final long FORCE_MIN_GAP_MS = 3000L;
    // Edit this file in repo to manage roles.
    // Supports keys by id ("123456") or username ("@username" / "username").
    // Values can be one role or an array: {"roles":{"123456":["owner","coder"],"@myname":"media"}}
    private static final String URL_ROLES = "https://raw.githubusercontent.com/brputktest013-design/Telegram-Android/master/hudgram_roles.json";
    private static final String[] URL_ROLE_MIRRORS = {
            URL_ROLES,
            "https://cdn.jsdelivr.net/gh/brputktest013-design/Telegram-Android@master/hudgram_roles.json",
            "https://raw.githack.com/brputktest013-design/Telegram-Android/master/hudgram_roles.json"
    };
    private static final String DEFAULT_ROLES_JSON = "{\"roles\":{\"@weepek\":[\"owner\",\"coder\"]}}";

    public static final String TYPE_OWNER = "owner";
    public static final String TYPE_CODER = "coder";
    public static final String TYPE_MEDIA = "media";
    public static final String TYPE_GIVEAWAY = "giveaway";
    public static final String TYPE_SUPPORTER = "supporter";
    public static final String TYPE_MODERATOR = "moderator";
    public static final String TYPE_VERIFIED = "verified";
    public static final String TYPE_HUD = "hud";

    // Promo codes: 8 chars over this alphabet. First char = verification type,
    // next 3 chars = random/sequence payload, last 4 chars = FNV-1a checksum.
    // Keep in sync with docs/promo/index.html!
    private static final String PROMO_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String PROMO_HASH_PREFIX = "HUDGRAM-PROMO-V1|";
    private static final String[] PROMO_TYPES = {
            TYPE_OWNER, TYPE_CODER, TYPE_MEDIA, TYPE_GIVEAWAY, TYPE_SUPPORTER, TYPE_MODERATOR, TYPE_VERIFIED
    };

    private static volatile JSONObject cached;
    private static volatile long lastFetch;
    private static volatile long lastAttempt;
    private static boolean schedulerStarted;
    private static final java.util.concurrent.CopyOnWriteArrayList<Runnable> fetchListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    // Dedicated thread: never block Telegram's Utilities.globalQueue/DispatchQueue at startup
    // (blocking it breaks login/DNS fallback while mirrors are being fetched).
    private static final java.util.concurrent.ExecutorService FETCH_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "HudgramRolesFetch");
                t.setDaemon(true);
                return t;
            });

    public static class Owned {
        public String type;
        public int order;
        public String source;
        public String code;
        public long ts;
        public boolean selected;
    }

    public static class PromoResult {
        public boolean ok;
        public String type;
        public String message;
        public Owned owned;
    }

    private static Context appContext(Context context) {
        return context != null ? context.getApplicationContext() : ApplicationLoader.applicationContext;
    }

    public static void init(Context context) {
        Context app = appContext(context);
        if (app == null) return;
        try {
            SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String json = sp.getString(KEY_JSON, "");
            lastFetch = sp.getLong(KEY_TS, 0);
            if (!TextUtils.isEmpty(json)) cached = new JSONObject(json);
            if (cached == null) cached = new JSONObject(DEFAULT_ROLES_JSON);
        } catch (Throwable ignore) {}
        fetchIfNeeded(app, false);
        scheduleRefresh(app);
    }

    private static void scheduleRefresh(final Context app) {
        if (schedulerStarted) return;
        schedulerStarted = true;
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                try {
                    fetchIfNeeded(app, true);
                } catch (Throwable ignore) {}
                AndroidUtilities.runOnUIThread(this, TTL_MS);
            }
        }, TTL_MS);
    }

    public static void fetchIfNeeded(Context context) {
        fetchIfNeeded(context, false);
    }

    public static void fetchIfNeeded(Context context, boolean force) {
        final Context app = appContext(context);
        if (app == null) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastFetch < TTL_MS) return;
        if (now - lastAttempt < (force ? FORCE_MIN_GAP_MS : 15000L)) return;
        lastAttempt = now;
        try {
            FETCH_EXECUTOR.execute(() -> {
                try {
                    fetchNow(app);
                } catch (Throwable ignore) {}
            });
        } catch (Throwable ignore) {}
    }

    public static void fetchNow(Context context) {
        final Context app = appContext(context);
        if (app == null) return;
        JSONObject fetched = null;
        for (String base : URL_ROLE_MIRRORS) {
            HttpURLConnection c = null;
            try {
                URL url = new URL(base + "?t=" + System.currentTimeMillis());
                c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setUseCaches(false);
                c.setRequestProperty("Cache-Control", "no-cache, no-store");
                c.setRequestProperty("Pragma", "no-cache");
                c.setRequestProperty("User-Agent", "Hudgram");
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                JSONObject obj = new JSONObject(sb.toString());
                if (obj.optJSONObject("roles") != null || obj.optJSONObject("verifications") != null) {
                    fetched = obj;
                    break;
                }
            } catch (Throwable ignore) {
            } finally {
                try { if (c != null) c.disconnect(); } catch (Throwable ignore) {}
            }
        }
        lastAttempt = System.currentTimeMillis();
        if (fetched == null) return;
        try {
            cached = fetched;
            lastFetch = System.currentTimeMillis();
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_JSON, fetched.toString())
                    .putLong(KEY_TS, lastFetch)
                    .apply();
            notifyChanged();
            notifyFetchListeners();
        } catch (Throwable ignore) {}
    }

    public static void addFetchListener(Runnable listener) {
        if (listener != null && !fetchListeners.contains(listener)) fetchListeners.add(listener);
    }

    public static void removeFetchListener(Runnable listener) {
        if (listener != null) fetchListeners.remove(listener);
    }

    private static void notifyFetchListeners() {
        AndroidUtilities.runOnUIThread(() -> {
            for (Runnable r : new ArrayList<>(fetchListeners)) {
                try { r.run(); } catch (Throwable ignore) {}
            }
        });
    }

    public static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    try {
                        NotificationCenter.getInstance(a)
                                .postNotificationName(NotificationCenter.updateInterfaces, 0);
                    } catch (Throwable ignore) {}
                }
                try {
                    NotificationCenter.getGlobalInstance()
                            .postNotificationName(NotificationCenter.updateInterfaces, 0);
                } catch (Throwable ignore) {}
            } catch (Throwable ignore) {}
        });
    }

    private static void addRoleValue(ArrayList<String> out, Object value) {
        if (value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            for (int i = 0; i < arr.length(); i++) addRoleValue(out, arr.opt(i));
            return;
        }
        if (value instanceof JSONObject) {
            JSONObject obj = (JSONObject) value;
            Iterator<String> it = obj.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = obj.opt(k);
                if (v instanceof Boolean) {
                    if (((Boolean) v)) addRoleValue(out, k);
                } else {
                    addRoleValue(out, v);
                }
            }
            return;
        }
        String text = String.valueOf(value);
        String[] parts = text.split("[,;\\s]+");
        for (String part : parts) {
            String r = normalize(part);
            if (!TextUtils.isEmpty(r) && !out.contains(r)) out.add(r);
        }
    }

    private static String normalizeUsername(String username) {
        if (username == null) return "";
        String u = username.trim().toLowerCase(Locale.ROOT);
        while (u.startsWith("@")) u = u.substring(1);
        return u;
    }

    private static ArrayList<String> remoteRoles(long uid, String username) {
        ArrayList<String> out = new ArrayList<>();
        JSONObject root = cached;
        if (root == null) return out;
        JSONObject roles = root.optJSONObject("roles");
        if (roles == null) roles = root.optJSONObject("verifications");
        if (roles == null) return out;
        if (uid != 0) {
            addRoleValue(out, roles.opt(String.valueOf(uid)));
            addRoleValue(out, roles.opt(String.valueOf(Math.abs(uid))));
            addRoleValue(out, roles.opt(String.valueOf(-Math.abs(uid))));
        }
        String un = normalizeUsername(username);
        if (un.isEmpty() && uid != 0) {
            try {
                UserConfig uc = UserConfig.getInstance(UserConfig.selectedAccount);
                if (uc != null && uid == uc.getClientUserId()) {
                    TLRPC.User me = uc.getCurrentUser();
                    if (me != null) {
                        String pub = UserObject.getPublicUsername(me);
                        if (TextUtils.isEmpty(pub)) pub = me.username;
                        un = normalizeUsername(pub);
                    }
                }
            } catch (Throwable ignore) {}
        }
        if (!un.isEmpty()) {
            addRoleValue(out, roles.opt("@" + un));
            addRoleValue(out, roles.opt(un));
            Iterator<String> it = roles.keys();
            while (it.hasNext()) {
                String key = it.next();
                if (un.equals(normalizeUsername(key))) {
                    addRoleValue(out, roles.opt(key));
                }
            }
        }
        return out;
    }

    private static String normalize(String r) {
        if (r == null) return "";
        r = r.trim().toLowerCase(Locale.ROOT);
        switch (r) {
            case "owner":
            case "владелец":
            case "владелец hudgram":
                return TYPE_OWNER;
            case "coder":
            case "code":
            case "developer":
            case "dev":
            case "кодер":
                return TYPE_CODER;
            case "media":
            case "медиа":
                return TYPE_MEDIA;
            case "giveaway":
            case "giveaway_winner":
            case "winner":
            case "розыгрыш":
            case "в розыгрышах":
                return TYPE_GIVEAWAY;
            case "supporter":
            case "support":
            case "donate":
            case "donater":
            case "поддержал":
            case "поддержал разработчика":
                return TYPE_SUPPORTER;
            case "moderator":
            case "mod":
            case "модератор":
                return TYPE_MODERATOR;
            case "verified":
            case "verify":
            case "верифицирован":
                return TYPE_VERIFIED;
            case "hud":
            case "hudgram":
                return TYPE_HUD;
            default:
                return "";
        }
    }

    public static String roleFor(long userId, String username, boolean self) {
        ArrayList<String> roles = remoteRoles(userId, username);
        for (String r : roles) {
            if (!TYPE_HUD.equals(r)) return r;
        }
        if (self) return TYPE_HUD;
        for (String r : roles) return r;
        return "";
    }

    public static String labelFor(long userId, String username, boolean self) {
        String role = roleFor(userId, username, self);
        return typeLabel(role);
    }

    public static String typeLabel(String type) {
        if (type == null) return "";
        switch (type) {
            case TYPE_OWNER: return "владелец Hudgram";
            case TYPE_CODER: return "кодер Hudgram";
            case TYPE_MEDIA: return "медиа Hudgram";
            case TYPE_GIVEAWAY: return "розыгрыш Hudgram";
            case TYPE_SUPPORTER: return "поддержал Hudgram";
            case TYPE_MODERATOR: return "модератор Hudgram";
            case TYPE_VERIFIED: return "верифицирован Hudgram";
            case TYPE_HUD: return "hud";
            default: return "";
        }
    }

    public static String typeTitle(String type) {
        if (type == null) return "Верификация";
        switch (type) {
            case TYPE_OWNER: return "Владелец Hudgram";
            case TYPE_CODER: return "Кодер";
            case TYPE_MEDIA: return "Медиа";
            case TYPE_GIVEAWAY: return "Розыгрыш";
            case TYPE_SUPPORTER: return "Поддержал разработчика";
            case TYPE_MODERATOR: return "Модератор";
            case TYPE_VERIFIED: return "Верифицирован";
            case TYPE_HUD: return "Hudgram";
            default: return type;
        }
    }

    public static String typeMethodTitle(String type) {
        if (type == null) return "";
        switch (type) {
            case TYPE_OWNER: return "От владельца";
            case TYPE_CODER: return "Кодер";
            case TYPE_MEDIA: return "Быть медиа";
            case TYPE_GIVEAWAY: return "В розыгрышах";
            case TYPE_SUPPORTER: return "Поддержать разработчика";
            case TYPE_MODERATOR: return "От модератора";
            case TYPE_VERIFIED: return "Верификация";
            default: return typeTitle(type);
        }
    }

    public static String typeDescription(String type) {
        if (type == null) return "";
        switch (type) {
            case TYPE_OWNER:
                return "Верификация выдаётся владельцем Hudgram @weepek.";
            case TYPE_CODER:
                return "Верификация для разработчиков. Показывается значком «кодер» справа от ника в профиле.";
            case TYPE_MEDIA:
                return "Верификация для медиа-аккаунтов и авторов. Подтверди свой канал или TikTok у @weepek.";
            case TYPE_GIVEAWAY:
                return "Верификация победителя розыгрыша. Шанс получения — 1 из 100.";
            case TYPE_SUPPORTER:
                return "Верификация для тех, кто поддержал разработчика Hudgram.";
            case TYPE_MODERATOR:
                return "Верификация модератора Hudgram.";
            case TYPE_VERIFIED:
                return "Подтверждённая верификация Hudgram.";
            default:
                return "Верификация Hudgram.";
        }
    }

    public static String sourceLabel(Owned o) {
        if (o == null) return "";
        if ("promo".equals(o.source)) {
            return TextUtils.isEmpty(o.code) ? "Промокод" : "Промокод " + o.code;
        }
        if ("remote".equals(o.source)) return "Список ролей Hudgram";
        return "Hudgram";
    }

    private static Context prefsContext(Context context) {
        Context app = appContext(context);
        return app;
    }

    private static JSONObject loadOwnedRoot(Context context) {
        Context app = prefsContext(context);
        if (app == null) return new JSONObject();
        try {
            String raw = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_OWNED, "");
            if (!TextUtils.isEmpty(raw)) return new JSONObject(raw);
        } catch (Throwable ignore) {}
        return new JSONObject();
    }

    private static JSONObject loadUsedPromos(Context context) {
        Context app = prefsContext(context);
        if (app == null) return new JSONObject();
        try {
            String raw = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_USED_PROMOS, "");
            if (!TextUtils.isEmpty(raw)) return new JSONObject(raw);
        } catch (Throwable ignore) {}
        return new JSONObject();
    }

    private static String uidKey(long uid, boolean self) {
        if (uid != 0) return String.valueOf(uid);
        return self ? "self" : "other";
    }

    private static ArrayList<Owned> readOwnedArray(JSONArray arr) {
        ArrayList<Owned> list = new ArrayList<>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Owned v = new Owned();
            v.type = normalize(o.optString("type", ""));
            if (TextUtils.isEmpty(v.type) || TYPE_HUD.equals(v.type)) continue;
            v.order = o.optInt("order", 0);
            v.source = o.optString("source", "remote");
            v.code = o.optString("code", "");
            v.ts = o.optLong("ts", 0L);
            v.selected = o.optBoolean("selected", true);
            list.add(v);
        }
        sortOwned(list);
        return list;
    }

    private static JSONArray writeOwnedArray(List<Owned> list) {
        JSONArray arr = new JSONArray();
        sortOwned(list);
        for (Owned v : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("type", v.type);
                o.put("order", v.order);
                o.put("source", v.source == null ? "remote" : v.source);
                o.put("code", v.code == null ? "" : v.code);
                o.put("ts", v.ts);
                o.put("selected", v.selected);
                arr.put(o);
            } catch (Throwable ignore) {}
        }
        return arr;
    }

    private static void sortOwned(List<Owned> list) {
        Collections.sort(list, new Comparator<Owned>() {
            @Override
            public int compare(Owned a, Owned b) {
                if (a.order != b.order) return a.order < b.order ? -1 : 1;
                return a.type.compareTo(b.type);
            }
        });
    }

    private static int maxOrder(List<Owned> list) {
        int max = 0;
        for (Owned o : list) if (o.order > max) max = o.order;
        return max;
    }

    private static boolean hasType(List<Owned> list, String type) {
        for (Owned o : list) if (type.equals(o.type)) return true;
        return false;
    }

    private static ArrayList<Owned> loadOwned(Context context, long uid, boolean self) {
        JSONObject root = loadOwnedRoot(context);
        return readOwnedArray(root.optJSONArray(uidKey(uid, self)));
    }

    private static void saveOwned(Context context, long uid, boolean self, List<Owned> list) {
        Context app = prefsContext(context);
        if (app == null) return;
        try {
            JSONObject root = loadOwnedRoot(app);
            root.put(uidKey(uid, self), writeOwnedArray(list));
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_OWNED, root.toString())
                    .apply();
        } catch (Throwable ignore) {}
    }

    private static void syncRemoteRoles(Context context, long uid, String username) {
        if (cached == null) return;
        ArrayList<String> remote = remoteRoles(uid, username);
        ArrayList<String> remoteTypes = new ArrayList<>();
        for (String r : remote) {
            if (!TYPE_HUD.equals(r) && !remoteTypes.contains(r)) remoteTypes.add(r);
        }
        ArrayList<Owned> list = loadOwned(context, uid, true);
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            Owned o = list.get(i);
            if ("remote".equals(o.source) && !remoteTypes.contains(o.type)) {
                list.remove(i);
                changed = true;
            }
        }
        int nextOrder = maxOrder(list);
        for (String type : remoteTypes) {
            if (!hasType(list, type)) {
                Owned o = new Owned();
                o.type = type;
                o.order = ++nextOrder;
                o.source = "remote";
                o.ts = System.currentTimeMillis();
                o.selected = true;
                list.add(o);
                changed = true;
            }
        }
        if (changed) {
            sortOwned(list);
            saveOwned(context, uid, true, list);
        }
    }

    public static ArrayList<Owned> getOwned(long uid, String username, boolean self) {
        Context app = appContext(null);
        if (self) {
            syncRemoteRoles(app, uid, username);
            return loadOwned(app, uid, true);
        }
        ArrayList<Owned> list = new ArrayList<>();
        int order = 0;
        for (String type : remoteRoles(uid, username)) {
            if (TYPE_HUD.equals(type)) continue;
            if (hasType(list, type)) continue;
            Owned o = new Owned();
            o.type = type;
            o.order = ++order;
            o.source = "remote";
            o.ts = 0L;
            o.selected = true;
            list.add(o);
        }
        return list;
    }

    public static long currentUid() {
        try {
            UserConfig uc = UserConfig.getInstance(UserConfig.selectedAccount);
            if (uc == null) return 0;
            TLRPC.User u = uc.getCurrentUser();
            if (u != null && u.id != 0) return u.id;
            return uc.getClientUserId();
        } catch (Throwable ignore) {
            return 0;
        }
    }

    public static String currentUsername() {
        try {
            UserConfig uc = UserConfig.getInstance(UserConfig.selectedAccount);
            TLRPC.User u = uc != null ? uc.getCurrentUser() : null;
            if (u != null) {
                String un = UserObject.getPublicUsername(u);
                if (!TextUtils.isEmpty(un)) return un;
                if (!TextUtils.isEmpty(u.username)) return u.username;
            }
        } catch (Throwable ignore) {}
        return "";
    }

    public static ArrayList<Owned> getOwnedForCurrent() {
        return getOwned(currentUid(), currentUsername(), true);
    }

    public static Owned findOwnedForCurrent(String type) {
        if (type == null) return null;
        for (Owned o : getOwnedForCurrent()) {
            if (type.equals(o.type)) return o;
        }
        return null;
    }

    public static boolean ownedHasAny(long uid, String username, boolean self) {
        return !getOwned(uid, username, self).isEmpty();
    }

    public static ArrayList<String> selectedForProfile(long uid, String username, boolean self) {
        ArrayList<String> result = new ArrayList<>();
        for (Owned o : getOwned(uid, username, self)) {
            if (o.selected && !result.contains(o.type)) result.add(o.type);
        }
        return result;
    }

    public static Owned findOwned(long uid, String username, boolean self, String type) {
        if (type == null) return null;
        for (Owned o : getOwned(uid, username, self)) {
            if (type.equals(o.type)) return o;
        }
        return null;
    }

    public static int orderFor(long uid, String username, boolean self, String type) {
        Owned o = findOwned(uid, username, self, type);
        return o != null ? o.order : 0;
    }

    public static void setSelectedForCurrent(String type, boolean selected) {
        if (type == null) return;
        long uid = currentUid();
        ArrayList<Owned> list = loadOwned(appContext(null), uid, true);
        boolean changed = false;
        for (Owned o : list) {
            if (type.equals(o.type)) {
                o.selected = selected;
                changed = true;
            }
        }
        if (changed) {
            saveOwned(appContext(null), uid, true, list);
            notifyChanged();
        }
    }

    // ===== Promo codes =====
    private static int promoHash(String data) {
        int h = 0x811C9DC5;
        String s = PROMO_HASH_PREFIX + data;
        for (int i = 0; i < s.length(); i++) {
            h ^= (s.charAt(i) & 0xFF);
            h *= 0x01000193;
        }
        return h;
    }

    private static String promoChecksum(String data) {
        int h = promoHash(data) & 0xFFFFF;
        char[] out = new char[4];
        for (int i = 3; i >= 0; i--) {
            out[i] = PROMO_ALPHABET.charAt(h & 31);
            h >>>= 5;
        }
        return new String(out);
    }

    public static String normalizePromo(String raw) {
        if (raw == null) return "";
        return raw.trim().toUpperCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }

    public static String promoType(String raw) {
        String code = normalizePromo(raw);
        if (code.length() != 8) return null;
        for (int i = 0; i < code.length(); i++) {
            if (PROMO_ALPHABET.indexOf(code.charAt(i)) < 0) return null;
        }
        String data = code.substring(0, 4);
        if (!promoChecksum(data).equals(code.substring(4))) return null;
        int idx = PROMO_ALPHABET.indexOf(data.charAt(0));
        if (idx < 0 || idx >= PROMO_TYPES.length) return null;
        return PROMO_TYPES[idx];
    }

    public static PromoResult redeemPromo(long uid, String username, String raw) {
        PromoResult res = new PromoResult();
        String code = normalizePromo(raw);
        String type = promoType(code);
        if (type == null) {
            res.message = "Неверный промокод. Нужно 8 символов с сайта промокодов.";
            return res;
        }
        res.type = type;
        Context app = appContext(null);
        if (app == null) {
            res.message = "Не удалось сохранить промокод.";
            return res;
        }
        JSONObject used = loadUsedPromos(app);
        if (used.has(code)) {
            res.message = "Этот промокод уже использован.";
            return res;
        }
        syncRemoteRoles(app, uid, username);
        ArrayList<Owned> list = loadOwned(app, uid, true);
        if (hasType(list, type)) {
            res.message = "Верификация «" + typeTitle(type) + "» уже получена.";
            return res;
        }
        Owned o = new Owned();
        o.type = type;
        o.order = maxOrder(list) + 1;
        o.source = "promo";
        o.code = code;
        o.ts = System.currentTimeMillis();
        o.selected = true;
        list.add(o);
        sortOwned(list);
        saveOwned(app, uid, true, list);
        try {
            used.put(code, type);
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_USED_PROMOS, used.toString())
                    .apply();
        } catch (Throwable ignore) {}
        res.ok = true;
        res.owned = o;
        res.message = "Получена верификация «" + typeTitle(type) + "» · №" + o.order;
        notifyChanged();
        return res;
    }

    public static PromoResult redeemPromoForCurrent(String raw) {
        return redeemPromo(currentUid(), currentUsername(), raw);
    }
}
