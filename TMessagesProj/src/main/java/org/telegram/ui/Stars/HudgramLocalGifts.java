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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Random;

/**
 * Hudgram local gifts: 3 real Telegram gifts (Scared Cat, Plush Pepe, Durov's Cap)
 * with real metadata/prices and bundled base+upgrade model .tgs assets.
 *
 * Teamgram CE has no star-gifts API, so this class:
 * - exposes a native catalog for GiftSheet/SendGiftSheet
 * - deducts local stars bonus on purchase/upgrade
 * - sends a marker message and converts it to native TL_messageActionStarGift locally
 * - stores local upgrade/result state in SharedPreferences
 */
public final class HudgramLocalGifts {

    public static final String MARKER_PREFIX = "__HUDGRAM_GIFT__";
    public static final String MARKER_SUFFIX = "__END_HUDGRAM_GIFT__";

    private static final String PREFS = "hudgram_local_gifts";
    private static final String KEY_STATES = "states_v1";

    private static final int LOCAL_DC_ID = 2;
    private static final long GIFT_ID_BASE = 8_100_000_000_000L; // local unique ids namespace
    private static final Object LOCK = new Object();

    private static ArrayList<TL_stars.StarGift> catalog;
    private static final HashMap<Long, GiftDef> DEFS = new HashMap<>();
    private static final HashMap<String, GiftDef> DEFS_BY_SLUG = new HashMap<>();
    private static JSONObject states;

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
        final int upgradeVariants;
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
                int availabilityTotal, int upgradeVariants,
                String baseAsset, String modelsDir,
                String modelsConfigAsset, String backdropsConfigAsset, String patternsConfigAsset,
                long stickerSetId, long stickerSetAccessHash,
                String stickerThumbJHex, int stickerThumbMW, int stickerThumbMH, int stickerThumbMSize) {
            this.slug = slug;
            this.title = title;
            this.emoji = emoji;
            this.giftId = giftId;
            this.baseDocId = baseDocId;
            this.baseAccessHash = baseAccessHash;
            this.baseFileRefHex = baseFileRefHex;
            this.baseDate = baseDate;
            this.baseSize = baseSize;
            this.stars = stars;
            this.convertStars = convertStars;
            this.upgradeStars = upgradeStars;
            this.availabilityTotal = availabilityTotal;
            this.upgradeVariants = upgradeVariants;
            this.baseAsset = baseAsset;
            this.modelsDir = modelsDir;
            this.modelsConfigAsset = modelsConfigAsset;
            this.backdropsConfigAsset = backdropsConfigAsset;
            this.patternsConfigAsset = patternsConfigAsset;
            this.stickerSetId = stickerSetId;
            this.stickerSetAccessHash = stickerSetAccessHash;
            this.stickerThumbJHex = stickerThumbJHex;
            this.stickerThumbMW = stickerThumbMW;
            this.stickerThumbMH = stickerThumbMH;
            this.stickerThumbMSize = stickerThumbMSize;
        }
    }

    private static void ensureDefs() {
        if (!DEFS.isEmpty()) return;
        addDef(new GiftDef(
                "scared_cat", "Scared Cat", "🐈\u200D⬛",
                5837059369300132790L,
                5256041592271157291L, 7749863609909875759L,
                "006a3c2eabea67c2f20a9a9ce58e9c2c8176bfb4dd",
                1696441780, 21216,
                25, 21, 25,
                20000, 414000,
                "gifts/scared_cat/base.tgs",
                "gifts/scared_cat/models",
                "gifts/scared_cat/models_config.json",
                "gifts/scared_cat/backdrops_config.json",
                "gifts/scared_cat/patterns_config.json",
                1471004892762996745L, -2583086733850276833L,
                "2903b209dc618150574e64824d435d4569818042554354498b46b84f8703478e698d6e43434b854f86598355514d02654e0548445fa062a652a6498d025c8f0544854e835483528061465b5b81448748874b8351437449460881424183418541884191429a429b82bc5fbc47804f82554343424749474d804b874e885684524472494607814356435a44644847025848067d495648718147018247884b895284524f6e44470683488a589557a484b4b68905b382808f6391679e75880548018e044803bc428b07a38e008809868f8b9d8fad81848190828da065784c045152038a4fa262b5559b9448b545870784afa688049c8d0547a36eb5738605448a458c04488f00459e428705688705",
                128, 128, 4762
        ));
        addDef(new GiftDef(
                "durovs_cap", "Durov’s Cap", "🧢",
                5915521180483191380L,
                5330191715850541636L, 3921228561330411875L,
                "006a3c2eab453edd50181c80073b72f1790ee45d01",
                1732185654, 21731,
                1000, 850, 25,
                5000, 653400,
                "gifts/durovs_cap/base.tgs",
                "gifts/durovs_cap/models",
                "gifts/durovs_cap/models_config.json",
                "gifts/durovs_cap/backdrops_config.json",
                "gifts/durovs_cap/patterns_config.json",
                7173162320003092L, -356929825587291897L,
                "1d07a903dc66924d0048054f04470955857a86084904bb5a48526b447a9254af6387026e834188418945994a04a05100900252008d41924ca24a8a818a878e8d84859a85a08690849f8bad94bba888008e00af940449907246768048874d94549c579a76af4809b1",
                128, 128, 3054
        ));
        addDef(new GiftDef(
                "plush_pepe", "Plush Pepe", "🐸",
                5936013938331222567L,
                5334887566804016544L, 9014431218948152118L,
                "006a3c2eab799652389b3c26f0f90fa37f2a036c26",
                1732356079, 14800,
                2000, 1700, 25,
                3000, 840000,
                "gifts/plush_pepe/base.tgs",
                "gifts/plush_pepe/models",
                "gifts/plush_pepe/models_config.json",
                "gifts/plush_pepe/backdrops_config.json",
                "gifts/plush_pepe/patterns_config.json",
                7173162320003092L, -356929825587291897L,
                "0a01b208dc6b84470772460648098e73b84dbe4f84414248454b6b6f554704584d03815a4f6f504702425d8c71954701844a8056836085539766aa6d9a4aaa868604868880a06687075a9f89a3a2b5b88a8c949294a481944ba545b8869247ad47ad85838b8191829a86b79bb4b842985aa05ea942864195429b8084468a438d86869f83a7868b84988aa48d8281924801b67c9a90848805478a0643874d94559558844800594a0761464255495b464e87569965a04683524657465041638773884f81664573424f845187047a8708",
                128, 128, 6402
        ));
    }

    private static void addDef(GiftDef def) {
        DEFS.put(def.giftId, def);
        DEFS_BY_SLUG.put(def.slug, def);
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
            // Fixed order: Scared Cat, Plush Pepe, Durov's Cap
            GiftDef[] order = new GiftDef[] { DEFS.get(5837059369300132790L), DEFS.get(5936013938331222567L), DEFS.get(5915521180483191380L) };
            for (GiftDef def : order) {
                if (def == null) continue;
                try {
                    TL_stars.StarGift gift = buildGift(context, def);
                    if (gift != null) result.add(gift);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
            catalog = result;
            return new ArrayList<>(result);
        }
    }

    public static TL_stars.StarGift findGift(long giftId) {
        ArrayList<TL_stars.StarGift> list = getCatalog(ApplicationLoader.applicationContext);
        for (int i = 0; i < list.size(); i++) {
            TL_stars.StarGift g = list.get(i);
            if (g != null && g.id == giftId) return g;
        }
        return null;
    }

    private static TL_stars.StarGift buildGift(Context context, GiftDef def) throws Exception {
        File docDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_DOCUMENT);
        File cacheDir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
        if (docDir != null && !docDir.exists()) docDir.mkdirs();
        if (cacheDir != null && !cacheDir.exists()) cacheDir.mkdirs();

        byte[] baseBytes = readAsset(context, def.baseAsset);
        if (baseBytes == null || baseBytes.length == 0) return null;
        copyToDirs(docDir, cacheDir, def.baseDocId, baseBytes);

        TLRPC.TL_document sticker = buildStickerDocument(def.baseDocId, def.baseAccessHash, def.baseFileRefHex,
                def.baseDate, baseBytes.length, "gifts/" + def.slug + "/base.tgs", def.emoji,
                def.stickerSetId, def.stickerSetAccessHash,
                def.stickerThumbJHex, def.stickerThumbMW, def.stickerThumbMH, def.stickerThumbMSize);

        final TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
        gift.id = def.giftId;
        gift.gift_id = def.giftId;
        gift.sticker = sticker;
        gift.stars = def.stars;
        gift.convert_stars = def.convertStars;
        gift.upgrade_stars = def.upgradeStars;
        gift.availability_remains = def.availabilityTotal;
        gift.availability_total = def.availabilityTotal;
        gift.flags |= 1; // limited
        gift.limited = true;
        gift.sold_out = false;
        gift.availability_remains = def.availabilityTotal;
        gift.flags |= 2; // sold_out? no - don't set sold_out; remains is set via field
        // availability flags in TL: flags has bits for remains/total etc; safest to set fields used by code
        gift.flags |= 4; // availability_total
        gift.flags |= 8; // availability_remains
        gift.flags |= 256; // can_upgrade
        gift.can_upgrade = true;
        gift.title = def.title;
        gift.slug = def.slug;
        gift.flags |= 128; // title
        gift.flags |= 512; // slug

        // attributes for base gift: at least backdrop? not required; models/patterns/backdrops are for unique/upgrades.
        return gift;
    }

    private static TLRPC.TL_document buildStickerDocument(long docId, long accessHash, String fileRefHex,
                                                          int date, int size, String fileName,
                                                          String emoji, long setId, long setAccessHash,
                                                          String thumbJHex, int thumbW, int thumbH, int thumbSize) {
        final TLRPC.TL_document document = new TLRPC.TL_document();
        document.flags = 0;
        document.id = docId;
        document.access_hash = accessHash;
        document.file_reference = hexToBytes(fileRefHex);
        document.date = date;
        document.file_name = fileName;
        document.file_name_fixed = fileName;
        document.mime_type = "application/x-tgsticker";
        document.size = size;
        document.dc_id = LOCAL_DC_ID;

        // thumbs
        byte[] j = hexToBytes(thumbJHex);
        if (j != null && j.length > 0) {
            try {
                TLRPC.TL_photoStrippedSize stripped = new TLRPC.TL_photoStrippedSize();
                stripped.type = "j";
                stripped.bytes = j;
                document.thumbs.add(stripped);
                document.flags |= 1;
            } catch (Throwable ignore) {}
        }
        try {
            TLRPC.TL_photoSize thumb = new TLRPC.TL_photoSize();
            thumb.type = "m";
            thumb.w = thumbW;
            thumb.h = thumbH;
            thumb.size = thumbSize;
            thumb.location = new TLRPC.TL_fileLocationUnavailable();
            document.thumbs.add(thumb);
            document.flags |= 1;
        } catch (Throwable ignore) {}

        TLRPC.TL_documentAttributeSticker stickerAttr = new TLRPC.TL_documentAttributeSticker();
        stickerAttr.alt = emoji;
        stickerAttr.stickerset = new TLRPC.TL_inputStickerSetID();
        ((TLRPC.TL_inputStickerSetID) stickerAttr.stickerset).id = setId;
        ((TLRPC.TL_inputStickerSetID) stickerAttr.stickerset).access_hash = setAccessHash;
        document.attributes.add(stickerAttr);

        TLRPC.TL_documentAttributeImageSize sizeAttr = new TLRPC.TL_documentAttributeImageSize();
        sizeAttr.w = 512;
        sizeAttr.h = 512;
        document.attributes.add(sizeAttr);

        TLRPC.TL_documentAttributeFilename fn = new TLRPC.TL_documentAttributeFilename();
        fn.file_name = "AnimatedSticker.tgs";
        document.attributes.add(fn);

        return document;
    }

    private static void copyToDirs(File docDir, File cacheDir, long docId, byte[] data) {
        if (data == null) return;
        writeIfNeeded(docDir, LOCAL_DC_ID + "_" + docId + ".tgs", data);
        writeIfNeeded(cacheDir, LOCAL_DC_ID + "_" + docId + ".tgs", data);
    }

    private static void writeIfNeeded(File dir, String name, byte[] data) {
        if (dir == null) return;
        try {
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, name);
            if (f.exists() && f.length() == data.length) return;
            FileOutputStream fos = new FileOutputStream(f);
            try {
                fos.write(data);
            } finally {
                fos.close();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static byte[] readAsset(Context context, String name) {
        try {
            InputStream is = context.getAssets().open(name);
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int r;
                while ((r = is.read(buf)) != -1) baos.write(buf, 0, r);
                return baos.toByteArray();
            } finally {
                is.close();
            }
        } catch (Throwable e) {
            return null;
        }
    }

    private static byte[] readAll(InputStream is) throws Exception {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            while ((r = is.read(buf)) != -1) baos.write(buf, 0, r);
            return baos.toByteArray();
        } finally {
            is.close();
        }
    }

    private static byte[] hexToBytes(String hex) {
        if (TextUtils.isEmpty(hex)) return new byte[0];
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i + 1 < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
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

        // Save pending local state by dialog; actual msgId assigned later, but marker carries enough info.
        // We also store a "pending" record so deserializer can enrich if needed.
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
}
