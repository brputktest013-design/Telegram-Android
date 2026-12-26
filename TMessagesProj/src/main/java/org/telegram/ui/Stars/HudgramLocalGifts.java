package org.telegram.ui.Stars;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Random;

/**
 * Hudgram local gifts: full Telegram gifts catalog from bundled assets.
 * Special full-upgrade support for Scared Cat, Plush Pepe, Durov's Cap.
 */
public final class HudgramLocalGifts {

    public static final String MARKER_PREFIX = "__HUDGRAM_GIFT__";
    public static final String MARKER_SUFFIX = "__END_HUDGRAM_GIFT__";

    private static final String PREFS = "hudgram_local_gifts";
    private static final String KEY_STATES = "states_v1";
    private static final String KEY_REGISTRY = "registry_v1";
    private static final String KEY_SUPPLY = "supply_v1";

    private static final int LOCAL_DC_ID = 2;
    private static final long GIFT_ID_BASE = 8_100_000_000_000L;
    private static final Object LOCK = new Object();

    private static ArrayList<TL_stars.StarGift> catalog;
    private static final HashMap<Long, GiftDef> DEFS = new HashMap<>();
    private static final HashMap<String, GiftDef> DEFS_BY_SLUG = new HashMap<>();
    private static JSONObject states;
    private static JSONObject supply;

    private static final class GiftDef {
        final String slug;
        final String title;
        final String emoji;
        final long giftId;
        final long baseDocId;
        final long baseAccessHash;
        final String baseFileRefHex;
        final int baseDate;
        final int baseSize;
        final int stars;
        final int convertStars;
        final int upgradeStars;
        final int availabilityTotal;
        final boolean limited;
        final boolean canUpgrade;
        final String baseAsset;
        final String modelsDir;
        final String modelsConfigAsset;
        final String backdropsConfigAsset;
        final String patternsConfigAsset;
        final long stickerSetId;
        final long stickerSetAccessHash;
        final String stickerThumbJHex;
        final int stickerThumbMW;
        final int stickerThumbMH;
        final int stickerThumbMSize;

        GiftDef(String slug, String title, String emoji,
                long giftId, long baseDocId, long baseAccessHash, String baseFileRefHex,
                int baseDate, int baseSize,
                int stars, int convertStars, int upgradeStars,
                int availabilityTotal, boolean limited, boolean canUpgrade,
                String baseAsset, String modelsDir,
                String modelsConfigAsset, String backdropsConfigAsset, String patternsConfigAsset,
                long stickerSetId, long stickerSetAccessHash,
                String stickerThumbJHex, int stickerThumbMW, int stickerThumbMH, int stickerThumbMSize) {
            this.slug = slug; this.title = title; this.emoji = emoji;
            this.giftId = giftId; this.baseDocId = baseDocId; this.baseAccessHash = baseAccessHash; this.baseFileRefHex = baseFileRefHex;
            this.baseDate = baseDate; this.baseSize = baseSize;
            this.stars = stars; this.convertStars = convertStars; this.upgradeStars = upgradeStars;
            this.availabilityTotal = availabilityTotal; this.limited = limited; this.canUpgrade = canUpgrade;
            this.baseAsset = baseAsset; this.modelsDir = modelsDir;
            this.modelsConfigAsset = modelsConfigAsset; this.backdropsConfigAsset = backdropsConfigAsset; this.patternsConfigAsset = patternsConfigAsset;
            this.stickerSetId = stickerSetId; this.stickerSetAccessHash = stickerSetAccessHash;
            this.stickerThumbJHex = stickerThumbJHex; this.stickerThumbMW = stickerThumbMW; this.stickerThumbMH = stickerThumbMH; this.stickerThumbMSize = stickerThumbMSize;
        }
    }

    private static void ensureDefs() {
        if (!DEFS.isEmpty()) return;
        synchronized (LOCK) {
            if (!DEFS.isEmpty()) return;
            try {
                Context context = ApplicationLoader.applicationContext;
                byte[] b = readAsset(context, "gifts/catalog.json");
                if (b != null) {
                    JSONArray arr = new JSONArray(new String(b, StandardCharsets.UTF_8));
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject g = arr.optJSONObject(i);
                        if (g == null) continue;
                        JSONObject st = g.optJSONObject("sticker");
                        if (st == null) continue;
                        long giftId = g.optLong("id");
                        long stickerId = st.optLong("id");
                        if (giftId == 0 || stickerId == 0) continue;
                        String slug = g.optString("slug", "");
                        String title = g.optString("title", slug);
                        String baseAsset = "gifts/base_by_id/" + stickerId + ".tgs";
                        String modelsDir = "gifts/" + slugify(title, slug) + "/models";
                        String modelCfg = "gifts/" + slugify(title, slug) + "/models_config.json";
                        String backCfg = "gifts/" + slugify(title, slug) + "/backdrops_config.json";
                        String patCfg = "gifts/" + slugify(title, slug) + "/patterns_config.json";
                        // prefer explicit folders for the 3 main gifts
                        String special = specialFolder(giftId);
                        if (special != null) {
                            modelsDir = "gifts/" + special + "/models";
                            modelCfg = "gifts/" + special + "/models_config.json";
                            backCfg = "gifts/" + special + "/backdrops_config.json";
                            patCfg = "gifts/" + special + "/patterns_config.json";
                        }
                        GiftDef def = new GiftDef(
                                !TextUtils.isEmpty(slug) ? slug : slugify(title, String.valueOf(giftId)),
                                title,
                                st.optString("alt", "🎁"),
                                giftId,
                                stickerId,
                                st.optLong("access_hash", 0),
                                st.optString("file_reference", ""),
                                st.optInt("date", 0),
                                st.optInt("size", 0),
                                g.optInt("stars", 0),
                                g.optInt("convert_stars", 0),
                                g.optInt("upgrade_stars", 0),
                                g.optInt("availability_total", 0),
                                g.optBoolean("limited", false),
                                g.optInt("upgrade_variants", 0) > 0 || g.optBoolean("can_upgrade", false),
                                baseAsset,
                                modelsDir, modelCfg, backCfg, patCfg,
                                st.optLong("set_id", 0),
                                st.optLong("set_access_hash", 0),
                                st.optString("thumb_j", ""),
                                st.optInt("thumb_m_w", 128), st.optInt("thumb_m_h", 128), st.optInt("thumb_m_size", 0)
                        );
                        DEFS.put(def.giftId, def);
                        DEFS_BY_SLUG.put(def.slug, def);
                        DEFS_BY_SLUG.put(slugify(def.title, def.slug), def);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static String specialFolder(long giftId) {
        if (giftId == 5837059369300132790L) return "scared_cat";
        if (giftId == 5936013938331222567L) return "plush_pepe";
        if (giftId == 5915521180483191380L) return "durovs_cap";
        return null;
    }

    private static String slugify(String title, String fallback) {
        String s = !TextUtils.isEmpty(title) ? title : fallback;
        if (s == null) s = "";
        s = s.toLowerCase(Locale.US).replace("’", "").replace("'", "").replace("&", "and");
        s = s.replaceAll("[^a-z0-9]+", "_");
        s = s.replaceAll("^_+|_+$", "");
        return s.length() == 0 ? fallback : s;
    }

    private HudgramLocalGifts() {
    }

    public static boolean isLocalGift(TL_stars.StarGift gift) {
        return gift != null && isLocalGiftId(gift.id);
    }

    public static boolean isLocalGiftId(long id) {
        ensureDefs();
        return DEFS.containsKey(id);
    }

    public static GiftDef getDef(long giftId) {
        ensureDefs();
        return DEFS.get(giftId);
    }

    public static String getLabel(TL_stars.StarGift gift) {
        if (gift == null) return "Подарок";
        GiftDef def = getDef(gift.id);
        if (def != null) return def.title;
        if (!TextUtils.isEmpty(gift.title)) return gift.title;
        if (!TextUtils.isEmpty(gift.slug)) return gift.slug;
        return "Подарок";
    }

    public static ArrayList<TL_stars.StarGift> getCatalog(Context context) {
        synchronized (LOCK) {
            if (catalog != null) {
                return new ArrayList<>(catalog);
            }
            ensureDefs();
            final ArrayList<TL_stars.StarGift> result = new ArrayList<>();
            if (context == null) context = ApplicationLoader.applicationContext;
            if (context == null) {
                catalog = result;
                return result;
            }
            // put the 3 requested first
            long[] first = new long[] {5837059369300132790L, 5936013938331222567L, 5915521180483191380L};
            HashMap<Long, Boolean> used = new HashMap<>();
            for (long id : first) {
                GiftDef def = DEFS.get(id);
                if (def != null) {
                    TL_stars.StarGift g = buildGift(context, def);
                    if (g != null) { result.add(g); used.put(id, true); }
                }
            }
            // then all others from catalog order
            try {
                byte[] b = readAsset(context, "gifts/catalog.json");
                if (b != null) {
                    JSONArray arr = new JSONArray(new String(b, StandardCharsets.UTF_8));
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject g = arr.optJSONObject(i);
                        if (g == null) continue;
                        long id = g.optLong("id");
                        if (id == 0 || used.containsKey(id)) continue;
                        GiftDef def = DEFS.get(id);
                        if (def == null) continue;
                        TL_stars.StarGift gift = buildGift(context, def);
                        if (gift != null) result.add(gift);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            catalog = result;
            return new ArrayList<>(result);
        }
    }

    public static TL_stars.StarGift findGift(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        if (def == null) return null;
        return buildGift(ApplicationLoader.applicationContext, def);
    }

    private static TL_stars.StarGift buildGift(Context context, GiftDef def) {
        try {
            if (context == null) context = ApplicationLoader.applicationContext;
            if (context == null) return null;
            File docDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_DOCUMENT);
            File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
            if (docDir != null && !docDir.exists()) docDir.mkdirs();
            if (cacheDir != null && !cacheDir.exists()) cacheDir.mkdirs();

            byte[] baseBytes = readAsset(context, def.baseAsset);
            if (baseBytes == null || baseBytes.length == 0) {
                // fallback to special base
                String special = specialFolder(def.giftId);
                if (special != null) baseBytes = readAsset(context, "gifts/" + special + "/base.tgs");
            }
            if (baseBytes == null || baseBytes.length == 0) return null;
            copyToDirs(docDir, cacheDir, def.baseDocId, baseBytes);

            TLRPC.TL_document sticker = buildStickerDocument(def.baseDocId, def.baseAccessHash, def.baseFileRefHex,
                    def.baseDate, baseBytes.length, "gifts/" + def.giftId + "/base.tgs", def.emoji,
                    def.stickerSetId, def.stickerSetAccessHash,
                    def.stickerThumbJHex, def.stickerThumbMW, def.stickerThumbMH, def.stickerThumbMSize);

            final TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
            gift.id = def.giftId;
            gift.gift_id = def.giftId;
            gift.sticker = sticker;
            gift.stars = def.stars;
            gift.convert_stars = def.convertStars;
            gift.upgrade_stars = def.upgradeStars;
            gift.availability_total = def.availabilityTotal;
            gift.availability_remains = getRemaining(def.giftId, def.availabilityTotal);
            gift.limited = def.limited || def.availabilityTotal > 0;
            gift.sold_out = false;
            gift.can_upgrade = def.canUpgrade && hasLocalUpgradeAssets(def);
            gift.title = def.title;
            gift.slug = def.slug;
            gift.flags |= 1; // limited
            gift.flags |= 4; // availability_total
            gift.flags |= 8; // availability_remains
            if (gift.can_upgrade) gift.flags |= 256;
            gift.flags |= 128; // title
            if (!TextUtils.isEmpty(gift.slug)) gift.flags |= 512;
            return gift;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static synchronized int getRemaining(long giftId, int total) {
        try {
            if (supply == null) {
                SharedPreferences p = prefs();
                String s = p != null ? p.getString(KEY_SUPPLY, null) : null;
                supply = !TextUtils.isEmpty(s) ? new JSONObject(s) : new JSONObject();
            }
            if (supply.has(String.valueOf(giftId))) {
                return Math.max(0, supply.optInt(String.valueOf(giftId), total));
            }
        } catch (Throwable ignore) {}
        return total;
    }

    private static boolean hasLocalUpgradeAssets(GiftDef def) {
        if (def == null) return false;
        if (specialFolder(def.giftId) != null) return true;
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) return false;
            String[] files = context.getAssets().list(def.modelsDir);
            return files != null && files.length > 0;
        } catch (Throwable e) {
            return false;
        }
    }

    private static synchronized void decrementSupply(long giftId, int total) {
        try {
            int rem = getRemaining(giftId, total);
            if (rem > 0) rem--;
            supply.put(String.valueOf(giftId), rem);
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_SUPPLY, supply.toString()).apply();
            // invalidate catalog so UI sees new remain
            catalog = null;
        } catch (Throwable ignore) {}
    }

    // --------------------- purchase / send ---------------------

    public static void sendGift(
            int currentAccount,
            TL_stars.StarGift gift,
            long dialogId,
            boolean anonymous,
            boolean upgraded,
            TLRPC.TL_textWithEntities text,
            Utilities.Callback2<Boolean, String> whenDone
    ) {
        final GiftDef def = gift != null ? getDef(gift.id) : null;
        if (def == null || gift == null) {
            if (whenDone != null) whenDone.run(false, "LOCAL_GIFT_NOT_FOUND");
            return;
        }
        final long price = (long) def.stars + (upgraded ? (long) def.upgradeStars : 0L);
        if (!deductLocalStars(currentAccount, price)) {
            if (whenDone != null) whenDone.run(false, "BALANCE_TOO_LOW");
            return;
        }

        final String messageText = buildMarkerMessage(def, anonymous, upgraded, text);

        final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(messageText, dialogId);
        // keep text entities only for user part? easier to not attach entities to marker
        try {
            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
        } catch (Throwable e) {
            FileLog.e(e);
            // refund
            addLocalStars(currentAccount, price);
            if (whenDone != null) whenDone.run(false, null);
            return;
        }

        decrementSupply(def.giftId, def.availabilityTotal);
        try { StarsController.getInstance(currentAccount).invalidateStarGifts(); } catch (Throwable ignore) {}

        if (whenDone != null) {
            whenDone.run(true, null);
        }

        AndroidUtilities.runOnUIThread(() -> {
            try {
                final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                if (fragment == null) return;
                final String title = LocaleController.getString(R.string.StarsGiftCompleted);
                if (fragment instanceof ChatActivity && ((ChatActivity) fragment).getDialogId() == dialogId) {
                    BulletinFactory.of(fragment)
                            .createSimpleBulletin(R.raw.stars_send, title, def.title)
                            .show(true);
                } else {
                    final ChatActivity chatActivity = ChatActivity.of(dialogId);
                    chatActivity.whenFullyVisible(() -> BulletinFactory.of(chatActivity)
                            .createSimpleBulletin(R.raw.stars_send, title, def.title)
                            .show(true));
                    fragment.presentFragment(chatActivity);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }, 250);
    }

    // compatibility with old call sites
    public static void sendGift(
            int currentAccount,
            TL_stars.StarGift gift,
            long dialogId,
            boolean anonymous,
            TLRPC.TL_textWithEntities text,
            Utilities.Callback2<Boolean, String> whenDone
    ) {
        sendGift(currentAccount, gift, dialogId, anonymous, false, text, whenDone);
    }

    private static boolean deductLocalStars(int currentAccount, long amount) {
        if (amount <= 0) return true;
        try {
            StarsController c = StarsController.getInstance(currentAccount);
            synchronized (HudgramLocalGifts.class) {
                long bonus = c.getLocalStarsBonus();
                if (bonus < amount) return false;
                c.addLocalStarsBonus(-amount);
                return true;
            }
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    private static void addLocalStars(int currentAccount, long amount) {
        if (amount <= 0) return;
        try {
            StarsController.getInstance(currentAccount).addLocalStarsBonus(amount);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static boolean canAffordLocal(int currentAccount, TL_stars.StarGift gift, boolean upgrade) {
        GiftDef def = gift == null ? null : getDef(gift.id);
        if (def == null) return false;
        long price = (long) def.stars + (upgrade ? (long) def.upgradeStars : 0L);
        return StarsController.getInstance(currentAccount).getLocalStarsBonus() >= price;
    }

    private static String buildMarkerMessage(GiftDef def, boolean anonymous, boolean upgraded, TLRPC.TL_textWithEntities text) {
        String userText = text != null && !TextUtils.isEmpty(text.text) ? text.text : "";
        JSONObject obj = new JSONObject();
        try {
            obj.put("v", 1);
            obj.put("giftId", def.giftId);
            obj.put("slug", def.slug);
            obj.put("title", def.title);
            obj.put("stars", def.stars);
            obj.put("convertStars", def.convertStars);
            obj.put("upgradeStars", def.upgradeStars);
            obj.put("anon", anonymous);
            obj.put("upgraded", upgraded);
            obj.put("uniq", upgraded); // if bought as upgraded, mark as unique immediately for local display
            obj.put("ts", System.currentTimeMillis());
            if (!TextUtils.isEmpty(userText)) obj.put("text", userText);
            // preselect unique attributes if upgraded
            if (upgraded) {
                JSONObject sel = pickUpgradeSelection(def, System.currentTimeMillis());
                if (sel != null) obj.put("sel", sel);
            }
        } catch (Throwable ignore) {}
        String marker = MARKER_PREFIX + encode(obj.toString()) + MARKER_SUFFIX;
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(userText)) {
            sb.append(userText).append('\n');
        }
        sb.append(anonymous ? "🎁 Анонимный подарок Худграма: " : "🎁 Подарок Худграма: ").append(def.title);
        if (upgraded) sb.append(" (улучшенный)");
        sb.append('\n').append(marker);
        return sb.toString();
    }

    private static String encode(String s) {
        try {
            return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP | Base64.URL_SAFE);
        } catch (Throwable e) {
            return "";
        }
    }

    private static String decode(String s) {
        try {
            return new String(Base64.decode(s, Base64.NO_WRAP | Base64.URL_SAFE), StandardCharsets.UTF_8);
        } catch (Throwable e) {
            try {
                return new String(Base64.decode(s, Base64.DEFAULT), StandardCharsets.UTF_8);
            } catch (Throwable e2) {
                return null;
            }
        }
    }

    // --------------------- marker parsing / conversion ---------------------

    public static String extractMarker(String message) {
        if (message == null) return null;
        int i = message.indexOf(MARKER_PREFIX);
        int j = message.indexOf(MARKER_SUFFIX);
        if (i < 0 || j < 0 || j <= i) return null;
        return message.substring(i + MARKER_PREFIX.length(), j);
    }

    public static JSONObject parseMarker(String message) {
        String marker = extractMarker(message);
        if (marker == null) return null;
        String json = decode(marker);
        if (json == null) return null;
        try {
            return new JSONObject(json);
        } catch (Throwable e) {
            return null;
        }
    }

    public static TLRPC.Message maybeConvertLocalGiftMessage(TLRPC.Message msg) {
        if (msg == null || msg.message == null) return msg;
        JSONObject obj = parseMarker(msg.message);
        if (obj == null) return msg;
        try {
            ensureDefs();
            long giftId = obj.optLong("giftId");
            GiftDef def = DEFS.get(giftId);
            if (def == null) {
                String slug = obj.optString("slug");
                def = DEFS_BY_SLUG.get(slug);
            }
            if (def == null) return msg;

            // apply local override (upgrade etc.)
            JSONObject override = getStateOverride(msg);
            if (override != null) {
                // merge override fields
                java.util.Iterator<String> it = override.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    obj.put(k, override.opt(k));
                }
            }

            final boolean uniq = obj.optBoolean("uniq", obj.optBoolean("upgraded", false));
            final boolean anon = obj.optBoolean("anon", false);
            final boolean saved = obj.optBoolean("saved", false);
            final boolean refunded = obj.optBoolean("refunded", false);
            final boolean converted = obj.optBoolean("converted", false);
            final String userText = obj.optString("text", "");

            try { registerGiftMessageFromMessage(msg, obj); } catch (Throwable ignore) {}

            TLRPC.TL_messageService service = new TLRPC.TL_messageService();
            copyMessageBase(msg, service);
            service.flags |= 256; // action
            if (uniq) {
                TLRPC.TL_messageActionStarGiftUnique action = new TLRPC.TL_messageActionStarGiftUnique();
                action.gift = buildUniqueGift(def, obj, msg);
                action.upgrade = obj.optBoolean("wasUpgrade", obj.optBoolean("upgraded", false));
                action.transferred = false;
                action.saved = saved;
                action.refunded = refunded;
                action.prepaid_upgrade = false;
                action.assigned = false;
                action.from_offer = false;
                action.craft = false;
                action.name_hidden = anon;
                if (msg.from_id != null) {
                    action.from_id = msg.from_id;
                    action.flags |= 1;
                }
                if (msg.peer_id != null) {
                    action.peer = msg.peer_id;
                    action.flags |= 2;
                }
                if (!TextUtils.isEmpty(userText)) {
                    action.message = new TLRPC.TL_textWithEntities();
                    action.message.text = userText;
                    action.message.entities = new ArrayList<>();
                    action.flags |= 32;
                }
                if (action.saved) action.flags |= 4;
                if (action.refunded) action.flags |= 8;
                if (action.upgrade) action.flags |= 512;
                // can_export_at / transfer/craft/resell fields left 0
                service.action = action;
            } else {
                TLRPC.TL_messageActionStarGift action = new TLRPC.TL_messageActionStarGift();
                action.gift = findGift(def.giftId);
                if (action.gift == null) action.gift = buildGiftFallback(def);
                action.name_hidden = anon;
                action.saved = saved;
                action.converted = converted;
                action.upgraded = false;
                action.transferred = false;
                action.refunded = refunded;
                action.prepaid_upgrade = false;
                action.can_upgrade = true;
                action.upgrade_separate = false;
                action.auction_acquired = false;
                action.convert_stars = def.convertStars;
                action.upgrade_stars = def.upgradeStars;
                if (msg.from_id != null) {
                    action.from_id = msg.from_id;
                }
                if (msg.peer_id != null) {
                    action.peer = msg.peer_id;
                }
                if (!TextUtils.isEmpty(userText)) {
                    action.message = new TLRPC.TL_textWithEntities();
                    action.message.text = userText;
                    action.message.entities = new ArrayList<>();
                    action.flags |= 2;
                }
                action.flags |= 4; // convert_stars
                // saved/converted/name_hidden/refunded/can_upgrade flags
                if (action.name_hidden) action.flags |= 1;
                if (action.saved) action.flags |= 32;
                if (action.converted) action.flags |= 64;
                if (action.can_upgrade) action.flags |= 1024;
                if (action.upgrade_stars > 0) action.flags |= 16;
                service.action = action;
            }
            // keep marker hidden in message field so override/refresh can still detect it
            service.message = msg.message;
            return service;
        } catch (Throwable e) {
            FileLog.e(e);
            return msg;
        }
    }

    private static void copyMessageBase(TLRPC.Message from, TLRPC.Message to) {
        to.id = from.id;
        to.from_id = from.from_id;
        to.peer_id = from.peer_id;
        to.date = from.date;
        to.out = from.out;
        to.unread = from.unread;
        to.flags = from.flags;
        to.dialog_id = from.dialog_id;
        to.local_id = from.local_id;
        to.random_id = from.random_id;
        to.send_state = from.send_state;
        to.seq_in = from.seq_in;
        to.seq_out = from.seq_out;
        to.fwd_from = from.fwd_from;
        to.reply_to = from.reply_to;
        to.mentioned = from.mentioned;
        to.media_unread = from.media_unread;
        to.silent = from.silent;
        to.post = from.post;
        to.legacy = from.legacy;
        to.edit_hide = from.edit_hide;
        to.pinned = from.pinned;
        to.reactions = from.reactions;
        to.restriction_reason = from.restriction_reason;
        to.entities = from.entities;
        to.views = from.views;
        to.forwards = from.forwards;
        to.replies = from.replies;
        to.edit_date = from.edit_date;
        to.post_author = from.post_author;
        to.grouped_id = from.grouped_id;
        to.via_bot_id = from.via_bot_id;
        to.attachPath = from.attachPath;
        to.params = from.params;
        to.ttl = from.ttl;
        to.ttl_period = from.ttl_period;
    }

    private static TL_stars.StarGift buildGiftFallback(GiftDef def) {
        try {
            return buildGift(ApplicationLoader.applicationContext, def);
        } catch (Throwable e) {
            TL_stars.TL_starGift g = new TL_stars.TL_starGift();
            g.id = def.giftId;
            g.stars = def.stars;
            g.convert_stars = def.convertStars;
            g.upgrade_stars = def.upgradeStars;
            g.title = def.title;
            g.slug = def.slug;
            g.limited = true;
            g.can_upgrade = true;
            g.availability_total = def.availabilityTotal;
            g.availability_remains = def.availabilityTotal;
            return g;
        }
    }

    // --------------------- unique / upgrade ---------------------

    public static TL_stars.starGiftUpgradePreview getUpgradePreview(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        if (def == null) return null;
        try {
            TL_stars.starGiftUpgradePreview preview = new TL_stars.starGiftUpgradePreview();
            preview.sample_attributes = new ArrayList<>();

            ArrayList<ModelDef> models = loadModels(def);
            ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
            ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);

            // sample a few models
            int count = Math.min(models.size(), 20);
            for (int i = 0; i < count; i++) {
                ModelDef m = models.get((i * Math.max(1, models.size() / Math.max(1, count))) % models.size());
                TL_stars.starGiftAttributeModel attr = buildModelAttribute(def, m);
                if (attr != null) preview.sample_attributes.add(attr);
            }
            // add backdrops/patterns
            int bcount = Math.min(backs.size(), 10);
            for (int i = 0; i < bcount; i++) {
                preview.sample_attributes.add(buildBackdropAttribute(def, backs.get(i), i));
            }
            int pcount = Math.min(pats.size(), 10);
            for (int i = 0; i < pcount; i++) {
                preview.sample_attributes.add(buildPatternAttribute(def, pats.get(i), i));
            }
            preview.prices = new ArrayList<>();
            preview.next_prices = new ArrayList<>();
            return preview;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static TL_stars.TL_starGiftUnique buildUniqueGift(GiftDef def, JSONObject marker, TLRPC.Message msg) throws Exception {
        TL_stars.TL_starGiftUnique u = new TL_stars.TL_starGiftUnique();
        u.id = def.giftId; // keep same base id namespace for local lookup
        u.gift_id = def.giftId;
        u.title = def.title;
        u.slug = def.slug;
        u.num = 1 + (Math.abs((msg.dialog_id + "_" + msg.id).hashCode()) % Math.max(1, def.availabilityTotal));
        u.flags |= 1; // num
        u.flags |= 2; // title
        u.flags |= 4; // slug

        JSONObject sel = marker.optJSONObject("sel");
        if (sel == null) sel = pickUpgradeSelection(def, msg.date * 1000L + msg.id);

        ArrayList<ModelDef> models = loadModels(def);
        ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
        ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);

        ModelDef model = pickModel(models, sel.optString("model"));
        NameRarity back = pickNameRarity(backs, sel.optString("backdrop"));
        NameRarity pat = pickNameRarity(pats, sel.optString("pattern"));

        u.attributes = new ArrayList<>();
        if (model != null) {
            TL_stars.starGiftAttributeModel ma = buildModelAttribute(def, model);
            if (ma != null) u.attributes.add(ma);
        }
        if (back != null) u.attributes.add(buildBackdropAttribute(def, back, indexOf(backs, back.name)));
        if (pat != null) u.attributes.add(buildPatternAttribute(def, pat, indexOf(pats, pat.name)));

        // original details
        TL_stars.starGiftAttributeOriginalDetails od = new TL_stars.starGiftAttributeOriginalDetails();
        od.flags = 0;
        od.recipient_id = msg.peer_id;
        od.date = msg.date;
        od.flags |= 0; // recipient is set directly in struct? field exists
        TLRPC.TL_textWithEntities m = new TLRPC.TL_textWithEntities();
        m.text = marker.optString("text", "");
        m.entities = new ArrayList<>();
        if (!TextUtils.isEmpty(m.text)) {
            od.message = m;
            od.flags |= 2;
        }
        if (msg.from_id != null) {
            od.sender_id = msg.from_id;
            od.flags |= 1;
        }
        // store original details as attribute too? Some code reads from attributes list.
        // The TL schema has original_details as separate attribute type; keep in list.
        u.attributes.add(od);

        u.availability_issued = def.availabilityTotal;
        u.availability_total = def.availabilityTotal;
        u.flags |= 16;
        u.flags |= 32;
        return u;
    }

    private static JSONObject pickUpgradeSelection(GiftDef def, long seed) {
        try {
            ArrayList<ModelDef> models = loadModels(def);
            ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
            ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);
            Random rnd = new Random(seed);
            JSONObject o = new JSONObject();
            if (!models.isEmpty()) o.put("model", models.get(rnd.nextInt(models.size())).name);
            if (!backs.isEmpty()) o.put("backdrop", backs.get(rnd.nextInt(backs.size())).name);
            if (!pats.isEmpty()) o.put("pattern", pats.get(rnd.nextInt(pats.size())).name);
            return o;
        } catch (Throwable e) {
            return new JSONObject();
        }
    }

    private static class ModelDef {
        String name;
        String file;
        double rarityPermille; // from percent
        long documentId;
        String tgsPath;
    }

    private static class NameRarity {
        String name;
        double rarityPercent;
    }

    private static ArrayList<ModelDef> loadModels(GiftDef def) {
        ArrayList<ModelDef> out = new ArrayList<>();
        HashMap<String, ModelDef> byName = new HashMap<>();
        try {
            byte[] b = readAsset(ApplicationLoader.applicationContext, def.modelsConfigAsset);
            if (b != null) {
                JSONArray arr = new JSONArray(new String(b, StandardCharsets.UTF_8));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    ModelDef m = new ModelDef();
                    m.name = o.optString("name");
                    m.tgsPath = o.optString("tgs_path");
                    m.file = m.name + ".tgs";
                    m.rarityPermille = o.optDouble("rarity_percent", 1.0) * 10.0; // percent->permille
                    m.documentId = o.optLong("model_id", 0);
                    if (m.documentId == 0) m.documentId = o.optLong("telegram_document_id", 0);
                    if (m.documentId == 0) m.documentId = stableId(def.slug + "/model/" + m.name);
                    out.add(m);
                    byName.put(m.name, m);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // add missing .tgs files from assets
        try {
            Context context = ApplicationLoader.applicationContext;
            String[] files = context.getAssets().list(def.modelsDir);
            if (files != null) {
                Arrays.sort(files);
                for (String f : files) {
                    if (f == null || !f.endsWith(".tgs")) continue;
                    String name = f.substring(0, f.length() - 4);
                    if (byName.containsKey(name)) continue;
                    ModelDef m = new ModelDef();
                    m.name = name;
                    m.file = f;
                    m.tgsPath = def.modelsDir + "/" + f;
                    m.rarityPermille = 10.0;
                    m.documentId = stableId(def.slug + "/model/" + name);
                    out.add(m);
                    byName.put(name, m);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    private static ArrayList<NameRarity> loadNameRarities(String asset) {
        ArrayList<NameRarity> out = new ArrayList<>();
        try {
            byte[] b = readAsset(ApplicationLoader.applicationContext, asset);
            if (b == null) return out;
            JSONArray arr = new JSONArray(new String(b, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                NameRarity nr = new NameRarity();
                nr.name = o.optString("name");
                nr.rarityPercent = o.optDouble("rarity_percent", 1.0);
                out.add(nr);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    private static ModelDef pickModel(ArrayList<ModelDef> list, String name) {
        if (list == null || list.isEmpty()) return null;
        if (!TextUtils.isEmpty(name)) {
            for (ModelDef m : list) if (name.equals(m.name)) return m;
        }
        return list.get(0);
    }

    private static NameRarity pickNameRarity(ArrayList<NameRarity> list, String name) {
        if (list == null || list.isEmpty()) return null;
        if (!TextUtils.isEmpty(name)) {
            for (NameRarity m : list) if (name.equals(m.name)) return m;
        }
        return list.get(0);
    }

    private static int indexOf(ArrayList<NameRarity> list, String name) {
        if (list == null) return 0;
        for (int i = 0; i < list.size(); i++) if (list.get(i).name.equals(name)) return i;
        return 0;
    }

    private static TL_stars.starGiftAttributeModel buildModelAttribute(GiftDef def, ModelDef model) {
        try {
            Context context = ApplicationLoader.applicationContext;
            String assetPath = def.modelsDir + "/" + model.name + ".tgs";
            byte[] bytes = readAsset(context, assetPath);
            if (bytes == null) {
                // try file field
                if (!TextUtils.isEmpty(model.file)) bytes = readAsset(context, def.modelsDir + "/" + model.file);
            }
            if (bytes == null) return null;
            File docDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_DOCUMENT);
            File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
            copyToDirs(docDir, cacheDir, model.documentId, bytes);

            TLRPC.TL_document doc = new TLRPC.TL_document();
            doc.id = model.documentId;
            doc.access_hash = 0;
            doc.file_reference = new byte[0];
            doc.date = def.baseDate;
            doc.mime_type = "application/x-tgsticker";
            doc.size = bytes.length;
            doc.dc_id = LOCAL_DC_ID;
            doc.file_name = model.name + ".tgs";
            doc.file_name_fixed = doc.file_name;
            doc.attributes.add(new TLRPC.TL_documentAttributeAnimated());
            TLRPC.TL_documentAttributeSticker st = new TLRPC.TL_documentAttributeSticker();
            st.alt = def.emoji;
            st.stickerset = new TLRPC.TL_inputStickerSetEmpty();
            doc.attributes.add(st);
            TLRPC.TL_documentAttributeImageSize sz = new TLRPC.TL_documentAttributeImageSize();
            sz.w = 512; sz.h = 512;
            doc.attributes.add(sz);
            TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
            fn.file_name = doc.file_name;
            doc.attributes.add(fn);

            TL_stars.starGiftAttributeModel attr = new TL_stars.starGiftAttributeModel();
            attr.name = prettify(model.name);
            attr.document = doc;
            attr.rarity = permilleRarity(model.rarityPermille);
            return attr;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static TL_stars.starGiftAttributeBackdrop buildBackdropAttribute(GiftDef def, NameRarity nr, int index) {
        TL_stars.starGiftAttributeBackdrop b = new TL_stars.starGiftAttributeBackdrop();
        b.name = nr.name;
        b.backdrop_id = Math.abs((def.slug + "/" + nr.name).hashCode());
        int[] colors = pickBackdropColors(def.slug, index, nr.name);
        b.center_color = colors[0];
        b.edge_color = colors[1];
        b.pattern_color = colors[2];
        b.text_color = colors[3];
        b.rarity = permilleRarity(nr.rarityPercent * 10.0);
        return b;
    }

    private static TL_stars.starGiftAttributePattern buildPatternAttribute(GiftDef def, NameRarity nr, int index) {
        TL_stars.starGiftAttributePattern p = new TL_stars.starGiftAttributePattern();
        p.name = nr.name;
        // no pattern .tgs assets; reuse base document so field is non-null
        TL_stars.StarGift base = findGift(def.giftId);
        if (base != null && base.sticker != null) {
            p.document = base.sticker;
        } else {
            // minimal fallback
            TLRPC.TL_document doc = new TLRPC.TL_document();
            doc.id = stableId(def.slug + "/pattern/" + nr.name);
            doc.dc_id = LOCAL_DC_ID;
            doc.mime_type = "application/x-tgsticker";
            doc.attributes.add(new TLRPC.TL_documentAttributeAnimated());
            doc.file_reference = new byte[0];
            p.document = doc;
        }
        p.rarity = permilleRarity(nr.rarityPercent * 10.0);
        return p;
    }

    private static TL_stars.TL_starGiftAttributeRarity permilleRarity(double permille) {
        TL_stars.TL_starGiftAttributeRarity r = new TL_stars.TL_starGiftAttributeRarity();
        r.permille = Math.max(1, (int) Math.round(permille));
        return r;
    }

    private static long stableId(String s) {
        long h = 1125899906842597L;
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                h = 31 * h + s.charAt(i);
            }
        }
        if (h < 0) h = -h;
        return GIFT_ID_BASE + (h % 1_000_000_000L);
    }

    private static String prettify(String s) {
        if (TextUtils.isEmpty(s)) return s;
        String[] parts = s.replace('-', '_').split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.length() == 0 ? s : sb.toString();
    }

    private static int[] pickBackdropColors(String slug, int index, String name) {
        // deterministic pleasant palettes: center, edge, pattern, text
        int[][] palettes = new int[][] {
                {0xFF5EA8FF, 0xFF1F4F99, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFFFF8FB1, 0xFF8A2E52, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFF7ED98F, 0xFF2E6B45, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFFFFC36A, 0xFF8A4B16, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFFB38CFF, 0xFF4D2E8A, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFF76D6E3, 0xFF1F6C7A, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFFFF7A7A, 0xFF7A1F2A, 0x66FFFFFF, 0xFFFFFFFF},
                {0xFF9EA7B3, 0xFF3E4652, 0x66FFFFFF, 0xFFFFFFFF}
        };
        int h = Math.abs((slug + "|" + name + "|" + index).hashCode());
        int[] p = palettes[h % palettes.length];
        // make pattern color a softer tint of center
        int center = p[0];
        int pattern = (center & 0x00FFFFFF) | 0x33000000;
        return new int[] { p[0], p[1], pattern, p[3] };
    }

    // --------------------- local state ---------------------

    private static SharedPreferences prefs() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) return null;
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static synchronized JSONObject states() {
        if (states != null) return states;
        try {
            SharedPreferences p = prefs();
            String s = p != null ? p.getString(KEY_STATES, null) : null;
            states = !TextUtils.isEmpty(s) ? new JSONObject(s) : new JSONObject();
        } catch (Throwable e) {
            states = new JSONObject();
        }
        return states;
    }

    private static synchronized void saveStates() {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_STATES, states().toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static JSONObject registry;
    private static synchronized JSONObject registry() {
        if (registry != null) return registry;
        try {
            SharedPreferences p = prefs();
            String s = p != null ? p.getString(KEY_REGISTRY, null) : null;
            registry = !TextUtils.isEmpty(s) ? new JSONObject(s) : new JSONObject();
        } catch (Throwable e) {
            registry = new JSONObject();
        }
        return registry;
    }
    private static synchronized void saveRegistry() {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_REGISTRY, registry().toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void registerGiftMessage(long dialogId, int msgId, long giftId, boolean uniq, boolean anon, String text, int date) {
        if (dialogId == 0 || msgId == 0 || giftId == 0) return;
        try {
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list == null) list = new JSONObject();
            String key = String.valueOf(msgId);
            JSONObject o = list.optJSONObject(key);
            if (o == null) o = new JSONObject();
            o.put("giftId", giftId);
            o.put("uniq", uniq || o.optBoolean("uniq", false));
            o.put("anon", anon);
            if (!TextUtils.isEmpty(text)) o.put("text", text);
            if (date != 0) o.put("date", date);
            list.put(key, o);
            root.put(String.valueOf(dialogId), list);
            saveRegistry();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void registerGiftMessageFromMessage(TLRPC.Message msg, JSONObject marker) {
        if (msg == null || marker == null) return;
        long did = msg.dialog_id;
        if (did == 0 && msg.peer_id != null) {
            if (msg.peer_id.channel_id != 0) did = -msg.peer_id.channel_id;
            else if (msg.peer_id.chat_id != 0) did = -msg.peer_id.chat_id;
            else did = msg.peer_id.user_id;
        }
        boolean uniq = marker.optBoolean("uniq", marker.optBoolean("upgraded", false));
        registerGiftMessage(did, msg.id, marker.optLong("giftId"), uniq, marker.optBoolean("anon", false), marker.optString("text", ""), msg.date);
    }

    private static String stateKey(TLRPC.Message msg) {
        if (msg == null) return null;
        long did = msg.dialog_id;
        if (did == 0 && msg.peer_id != null) {
            if (msg.peer_id.channel_id != 0) did = -msg.peer_id.channel_id;
            else if (msg.peer_id.chat_id != 0) did = -msg.peer_id.chat_id;
            else did = msg.peer_id.user_id;
        }
        return did + "_" + msg.id;
    }

    private static synchronized JSONObject getStateOverride(TLRPC.Message msg) {
        try {
            String key = stateKey(msg);
            if (key != null) {
                JSONObject o = states().optJSONObject(key);
                if (o != null) return o;
            }
            // fallback: any key ending with _<id>
            if (msg != null) {
                String suffix = "_" + msg.id;
                JSONObject root = states();
                java.util.Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    if (k != null && k.endsWith(suffix)) {
                        JSONObject o = root.optJSONObject(k);
                        if (o != null) return o;
                    }
                }
            }
            return null;
        } catch (Throwable e) {
            return null;
        }
    }

    public static synchronized void putStateOverride(long dialogId, int msgId, JSONObject patch) {
        try {
            String key = dialogId + "_" + msgId;
            JSONObject root = states();
            JSONObject cur = root.optJSONObject(key);
            if (cur == null) cur = new JSONObject();
            java.util.Iterator<String> it = patch.keys();
            while (it.hasNext()) {
                String k = it.next();
                cur.put(k, patch.opt(k));
            }
            root.put(key, cur);
            // also store a generic key for fallback lookup
            String generic = "0_" + msgId;
            if (dialogId != 0) {
                JSONObject g = root.optJSONObject(generic);
                if (g == null) g = new JSONObject();
                java.util.Iterator<String> it2 = patch.keys();
                while (it2.hasNext()) {
                    String k = it2.next();
                    g.put(k, patch.opt(k));
                }
                root.put(generic, g);
            }
            saveStates();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static boolean isLocalGiftMessage(TLRPC.Message msg) {
        return msg != null && msg.message != null && msg.message.contains(MARKER_PREFIX);
    }

    public static boolean isLocalGiftAction(TLRPC.MessageAction action) {
        if (action == null) return false;
        try {
            if (action instanceof TLRPC.TL_messageActionStarGift) {
                TL_stars.StarGift g = ((TLRPC.TL_messageActionStarGift) action).gift;
                return isLocalGift(g);
            }
            if (action instanceof TLRPC.TL_messageActionStarGiftUnique) {
                TLRPC.TL_messageActionStarGiftUnique a = (TLRPC.TL_messageActionStarGiftUnique) action;
                if (a.gift instanceof TL_stars.TL_starGiftUnique) {
                    long id = ((TL_stars.TL_starGiftUnique) a.gift).gift_id;
                    if (id == 0) id = ((TL_stars.TL_starGiftUnique) a.gift).id;
                    return isLocalGiftId(id);
                }
            }
        } catch (Throwable ignore) {}
        return false;
    }

    public static long getActionGiftId(TLRPC.MessageAction action) {
        if (action instanceof TLRPC.TL_messageActionStarGift) {
            TL_stars.StarGift g = ((TLRPC.TL_messageActionStarGift) action).gift;
            return g != null ? g.id : 0;
        }
        if (action instanceof TLRPC.TL_messageActionStarGiftUnique) {
            TL_stars.StarGift g = ((TLRPC.TL_messageActionStarGiftUnique) action).gift;
            if (g instanceof TL_stars.TL_starGiftUnique) {
                long id = ((TL_stars.TL_starGiftUnique) g).gift_id;
                return id != 0 ? id : g.id;
            }
            return g != null ? g.id : 0;
        }
        return 0;
    }

    public static synchronized void markUpgraded(long dialogId, int msgId, long giftId) {
        try {
            GiftDef def = getDef(giftId);
            JSONObject patch = new JSONObject();
            patch.put("uniq", true);
            patch.put("upgraded", true);
            patch.put("wasUpgrade", true);
            if (def != null) {
                JSONObject sel = pickUpgradeSelection(def, dialogId * 1000L + msgId + System.currentTimeMillis());
                patch.put("sel", sel);
            }
            putStateOverride(dialogId, msgId, patch);

            // update registry
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list == null) list = new JSONObject();
            JSONObject o = list.optJSONObject(String.valueOf(msgId));
            if (o == null) o = new JSONObject();
            o.put("giftId", giftId);
            o.put("uniq", true);
            o.put("upgraded", true);
            list.put(String.valueOf(msgId), o);
            root.put(String.valueOf(dialogId), list);
            saveRegistry();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void markSaved(long dialogId, int msgId, boolean saved) {
        try {
            JSONObject patch = new JSONObject();
            patch.put("saved", saved);
            putStateOverride(dialogId, msgId, patch);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void markConverted(long dialogId, int msgId) {
        try {
            JSONObject patch = new JSONObject();
            patch.put("converted", true);
            putStateOverride(dialogId, msgId, patch);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static ArrayList<TL_stars.SavedStarGift> getLocalSavedGifts(long dialogId) {
        ArrayList<TL_stars.SavedStarGift> out = new ArrayList<>();
        try {
            ensureDefs();
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list == null) return out;
            java.util.Iterator<String> keys = list.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject o = list.optJSONObject(k);
                if (o == null) continue;
                long giftId = o.optLong("giftId");
                GiftDef def = DEFS.get(giftId);
                if (def == null) continue;
                int msgId = Utilities.parseInt(k);
                boolean uniq = o.optBoolean("uniq", false);
                boolean anon = o.optBoolean("anon", false);
                String text = o.optString("text", "");
                int date = o.optInt("date", (int) (System.currentTimeMillis() / 1000));

                TL_stars.TL_savedStarGift s = new TL_stars.TL_savedStarGift();
                s.date = date;
                s.flags |= 1; // date? actually check flags
                s.msg_id = msgId;
                s.flags |= 8; // msg_id
                s.name_hidden = anon;
                if (anon) s.flags |= 32;
                s.unsaved = false;
                s.refunded = false;
                s.pinned_to_top = false;
                s.can_upgrade = !uniq;
                if (s.can_upgrade) s.flags |= 256;
                s.upgrade_stars = def.upgradeStars;
                s.convert_stars = def.convertStars;
                s.flags |= 1024; // upgrade_stars? varies; safe to set
                s.flags |= 2048;

                if (uniq) {
                    TL_stars.TL_starGiftUnique u = new TL_stars.TL_starGiftUnique();
                    u.id = def.giftId;
                    u.gift_id = def.giftId;
                    u.title = def.title;
                    u.slug = def.slug;
                    u.num = 1 + (Math.abs((dialogId + "_" + msgId).hashCode()) % Math.max(1, def.availabilityTotal));
                    u.flags |= 1; u.flags |= 2; u.flags |= 4;
                    u.availability_issued = def.availabilityTotal;
                    u.availability_total = def.availabilityTotal;
                    u.flags |= 16; u.flags |= 32;
                    // attributes
                    u.attributes = new ArrayList<>();
                    ArrayList<ModelDef> models = loadModels(def);
                    ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
                    ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);
                    JSONObject sel = null;
                    JSONObject ov = states().optJSONObject(dialogId + "_" + msgId);
                    if (ov != null) sel = ov.optJSONObject("sel");
                    if (sel == null) {
                        // try generic
                        JSONObject ov2 = states().optJSONObject("0_" + msgId);
                        if (ov2 != null) sel = ov2.optJSONObject("sel");
                    }
                    if (sel == null) sel = pickUpgradeSelection(def, dialogId * 1000L + msgId);
                    ModelDef model = pickModel(models, sel.optString("model"));
                    NameRarity back = pickNameRarity(backs, sel.optString("backdrop"));
                    NameRarity pat = pickNameRarity(pats, sel.optString("pattern"));
                    if (model != null) {
                        TL_stars.starGiftAttributeModel ma = buildModelAttribute(def, model);
                        if (ma != null) u.attributes.add(ma);
                    }
                    if (back != null) u.attributes.add(buildBackdropAttribute(def, back, indexOf(backs, back.name)));
                    if (pat != null) u.attributes.add(buildPatternAttribute(def, pat, indexOf(pats, pat.name)));
                    s.gift = u;
                } else {
                    TL_stars.StarGift g = findGift(def.giftId);
                    if (g == null) g = buildGiftFallback(def);
                    s.gift = g;
                }
                if (!TextUtils.isEmpty(text)) {
                    s.message = new TLRPC.TL_textWithEntities();
                    s.message.text = text;
                    s.message.entities = new ArrayList<>();
                    s.flags |= 4;
                }
                out.add(s);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // newest first
        try {
            java.util.Collections.sort(out, (a, b) -> Integer.compare(b.date, a.date));
        } catch (Throwable ignore) {}
        return out;
    }
}
