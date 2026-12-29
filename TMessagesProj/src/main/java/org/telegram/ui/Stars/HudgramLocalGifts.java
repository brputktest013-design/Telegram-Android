package org.telegram.ui.Stars;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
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
import org.telegram.messenger.LocalConfig;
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
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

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
    private static final String KEY_LOCAL_EMOJI_STATUS = "local_emoji_status_v1";

    private static final int LOCAL_DC_ID = 2;
    private static final long GIFT_ID_BASE = 8_100_000_000_000L;
    private static final Object LOCK = new Object();
    private static final Object ZIP_LOCK = new Object();

    // On-device archive with all gift upgrade models (tgs). Read directly on demand, never bundled in APK.
    private static final String[] GIFT_ARCHIVE_NAMES = new String[] {
            "/storage/emulated/0/Download/all-tgs.zip",
            "/storage/emulated/0/Download/alltgs.zip",
            "/sdcard/Download/all-tgs.zip",
            "/sdcard/Download/alltgs.zip"
    };
    // Second gifts folder (base.tgs + config.json + models + previews per slug).
    private static final String[] LATEST_GIFTS_ROOTS = new String[] {
            "/storage/emulated/0/Download/tg_gifts_latest/latest_gifts",
            "/data/data/com.termux/files/home/tg_gifts_latest/latest_gifts"
    };
    private static ZipFile giftZip;
    private static String giftZipPath;
    private static long giftZipSize = -1;
    private static long giftZipMtime = -1;
    private static HashMap<String, String[]> zipModelIndex;
    private static final LinkedHashMap<String, byte[]> zipModelCache =
            new LinkedHashMap<String, byte[]>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                    return size() > 48;
                }
            };

    private static ArrayList<TL_stars.StarGift> catalog;
    private static final HashMap<Long, GiftDef> DEFS = new HashMap<>();
    private static final HashMap<String, GiftDef> DEFS_BY_SLUG = new HashMap<>();
    private static JSONObject states;
    private static JSONObject supply;

    public static final class GiftDef {
        public final String slug;
        public final String title;
        final String emoji;
        public final long giftId;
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
                int availabilityTotal, int upgradeVariants, boolean limited, boolean canUpgrade,
                String baseAsset, String modelsDir,
                String modelsConfigAsset, String backdropsConfigAsset, String patternsConfigAsset,
                long stickerSetId, long stickerSetAccessHash,
                String stickerThumbJHex, int stickerThumbMW, int stickerThumbMH, int stickerThumbMSize) {
            this.slug = slug; this.title = title; this.emoji = emoji;
            this.giftId = giftId; this.baseDocId = baseDocId; this.baseAccessHash = baseAccessHash; this.baseFileRefHex = baseFileRefHex;
            this.baseDate = baseDate; this.baseSize = baseSize;
            this.stars = stars; this.convertStars = convertStars; this.upgradeStars = upgradeStars;
            this.availabilityTotal = availabilityTotal; this.upgradeVariants = upgradeVariants; this.limited = limited; this.canUpgrade = canUpgrade;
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
                        String title = g.optString("title", "");
                        if (TextUtils.isEmpty(title)) title = !TextUtils.isEmpty(slug) ? prettify(slug) : ("Gift " + giftId);
                        if ("digital_rain".equals(slug) || "redo".equals(slug) || "resistance_dog".equals(slug)) title = "Resistance Dog";
                        if (TextUtils.isEmpty(slug)) slug = slugify(title, "gift_" + giftId);
                        // assets/gifts/base_by_id files are named by gift id (from tgs/by_id), not sticker document id
                        String baseAsset = "gifts/base_by_id/" + giftId + ".tgs";
                        String folder = !TextUtils.isEmpty(slug) ? slug : slugify(title, String.valueOf(giftId));
                        String modelsDir = "gifts/" + folder + "/models";
                        String modelCfg = "gifts/" + folder + "/models_config.json";
                        String backCfg = "gifts/" + folder + "/backdrops_config.json";
                        String patCfg = "gifts/" + folder + "/patterns_config.json";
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
                                g.optInt("upgrade_variants", 0),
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
            try {
                ensureExternalGiftDefsLocked();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** Folder name inside tg_gifts_latest may differ from the catalog slug. */
    private static String externalFolderForSlug(String slug) {
        if (slug == null) return "";
        if ("b_day_candle".equals(slug) || "bday_candle".equals(slug)) return "bday_candle";
        if ("jack_in_the_box".equals(slug) || "jackinthebox".equals(slug)) return "jackinthebox";
        return slug;
    }

    private static byte[] readFileBytes(File f) {
        if (f == null || !f.isFile()) return null;
        try {
            InputStream is = new java.io.FileInputStream(f);
            try {
                return readAll(is);
            } finally {
                try { is.close(); } catch (Throwable ignore) {}
            }
        } catch (Throwable ignore) {
            return null;
        }
    }

    private static String readExternalGiftTitle(File dir, String folder) {
        try {
            byte[] b = readFileBytes(new File(dir, "info.json"));
            if (b != null) {
                JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
                String t = o.optString("display_name", "");
                if (TextUtils.isEmpty(t)) t = o.optString("title", "");
                t = t.replaceAll("\\s*\\([^)]*\\)\\s*$", "").trim();
                if (!TextUtils.isEmpty(t)) return t;
            }
        } catch (Throwable ignore) {}
        return prettify(folder);
    }

    private static int countExternalGiftModels(File dir) {
        try {
            byte[] b = readFileBytes(new File(dir, "config.json"));
            if (b != null) {
                JSONArray arr = new JSONArray(new String(b, StandardCharsets.UTF_8));
                int n = 0;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null && !TextUtils.isEmpty(o.optString("tgs_path", ""))) n++;
                }
                if (n > 0) return n;
            }
        } catch (Throwable ignore) {}
        try {
            File[] files = new File(dir, "models").listFiles();
            if (files != null) {
                int n = 0;
                for (File f : files) {
                    if (f != null && f.getName().endsWith(".tgs")) n++;
                }
                return n;
            }
        } catch (Throwable ignore) {}
        return 0;
    }

    /**
     * Registers gifts from the external "tg_gifts_latest" folder that are not part of the
     * official 149-gift catalog (quarantine/extra folders, e.g. fine_pen, lucky_locket,
     * mirage_lamp, myth_mask). They use base.tgs as sticker and config.json/models as upgrade set.
     */
    private static void ensureExternalGiftDefsLocked() {
        java.util.HashSet<String> knownFolders = new java.util.HashSet<>();
        for (GiftDef d : DEFS.values()) {
            knownFolders.add(externalFolderForSlug(d.slug));
        }
        for (String root : LATEST_GIFTS_ROOTS) {
            try {
                File rootDir = new File(root);
                if (!rootDir.isDirectory()) continue;
                File[] dirs = rootDir.listFiles();
                if (dirs == null) continue;
                Arrays.sort(dirs, (a, b) -> a.getName().compareTo(b.getName()));
                for (File dir : dirs) {
                    if (dir == null || !dir.isDirectory()) continue;
                    String folder = dir.getName();
                    if (TextUtils.isEmpty(folder) || knownFolders.contains(folder)) continue;
                    File base = new File(dir, "base.tgs");
                    if (!base.isFile() || base.length() <= 0) continue;
                    long giftId = stableId("hudgram_external_gift/" + folder);
                    if (DEFS.containsKey(giftId)) continue;
                    String title = readExternalGiftTitle(dir, folder);
                    int models = countExternalGiftModels(dir);
                    boolean canUpgrade = models > 0;
                    GiftDef def = new GiftDef(
                            folder,
                            title,
                            "🎁",
                            giftId,
                            stableId("hudgram_external_gift/" + folder + "/base"),
                            0L,
                            "",
                            0,
                            0,
                            100,
                            90,
                            25,
                            1000,
                            canUpgrade ? models : 0,
                            true,
                            canUpgrade,
                            "gifts/" + folder + "/base.tgs",
                            "gifts/" + folder + "/models",
                            "gifts/" + folder + "/models_config.json",
                            "gifts/" + folder + "/backdrops_config.json",
                            "gifts/" + folder + "/patterns_config.json",
                            0L,
                            0L,
                            "",
                            128,
                            128,
                            0
                    );
                    DEFS.put(giftId, def);
                    DEFS_BY_SLUG.put(folder, def);
                    DEFS_BY_SLUG.put(slugify(title, folder), def);
                    knownFolders.add(folder);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static String specialFolder(long giftId) {
        // Disabled: treat these as normal gifts so upgrades/models work from tg_gifts_latest/all-tgs.zip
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
                        if (gift != null) { result.add(gift); used.put(id, true); }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            // external-folder gifts (tg_gifts_latest) not present in the official catalog
            try {
                ArrayList<GiftDef> extra = new ArrayList<>();
                for (GiftDef def : DEFS.values()) {
                    if (!used.containsKey(def.giftId)) extra.add(def);
                }
                extra.sort((a, b) -> a.slug.compareTo(b.slug));
                for (GiftDef def : extra) {
                    TL_stars.StarGift gift = buildGift(context, def);
                    if (gift != null) {
                        result.add(gift);
                        used.put(def.giftId, true);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            // final dedupe by id
            ArrayList<TL_stars.StarGift> dedup = new ArrayList<>();
            HashMap<Long, Boolean> seen = new HashMap<>();
            for (int i = 0; i < result.size(); i++) {
                TL_stars.StarGift g = result.get(i);
                if (g == null || seen.containsKey(g.id)) continue;
                seen.put(g.id, true);
                dedup.add(g);
            }
            catalog = dedup;
            return new ArrayList<>(dedup);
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
                // fallback to special base or sticker-id naming
                String special = specialFolder(def.giftId);
                if (special != null) baseBytes = readAsset(context, "gifts/" + special + "/base.tgs");
            }
            if (baseBytes == null || baseBytes.length == 0) {
                baseBytes = readAsset(context, "gifts/base_by_id/" + def.baseDocId + ".tgs");
            }
            if (baseBytes == null || baseBytes.length == 0) {
                baseBytes = readAsset(context, "gifts/" + def.slug + "/base.tgs");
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
            gift.can_upgrade = canUpgradeLocally(def);
            gift.upgrade_variants = gift.can_upgrade ? def.upgradeVariants : 0;
            gift.upgrade_stars = gift.can_upgrade ? (int) localUpgradeStars(def) : 0;
            gift.title = def.title;
            gift.slug = def.slug;
            // TL_starGift flag bits: 1=limited, 2=sold_out, 4=birthday, 8=can_upgrade,
            // 32=title, 64=released_by, 128=require_premium, 256=limited_per_user,
            // 512=locked_until_date, 1024=peer_color_available, 2048=auction, 4096=upgrade_variants
            gift.flags = 0;
            if (gift.limited) gift.flags |= 1;
            if (gift.sold_out) gift.flags |= 2;
            if (gift.birthday) gift.flags |= 4;
            if (gift.can_upgrade) gift.flags |= 8;
            if (!TextUtils.isEmpty(gift.title)) gift.flags |= 32;
            if (gift.released_by != null) gift.flags |= 64;
            if (gift.require_premium) gift.flags |= 128;
            if (gift.limited_per_user) gift.flags |= 256;
            if (gift.peer_color_available) gift.flags |= 1024;
            if (gift.auction) gift.flags |= 2048;
            if (gift.upgrade_variants > 0) gift.flags |= 4096;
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
            if (context != null) {
                String[] files = context.getAssets().list(def.modelsDir);
                if (files != null) {
                    for (String f : files) {
                        if (f != null && f.endsWith(".tgs")) return true;
                    }
                }
            }
        } catch (Throwable ignore) {}
        try {
            String latestFolder = externalFolderForSlug(def.slug);
            String[] roots = new String[] {
                "/storage/emulated/0/Download/tg_gifts_latest/latest_gifts/" + latestFolder + "/models",
                "/data/data/com.termux/files/home/tg_gifts_latest/latest_gifts/" + latestFolder + "/models",
                "/storage/emulated/0/Download/TelegramGiftsAssests/TelegramGiftsAssests/models/" + def.slug,
                "/data/data/com.termux/files/home/TelegramGiftsAssests/TelegramGiftsAssests/models/" + def.slug
            };
            for (String root : roots) {
                File dir = new File(root);
                File[] files = dir.exists() && dir.isDirectory() ? dir.listFiles() : null;
                if (files == null) continue;
                for (File f : files) {
                    if (f != null && f.getName().endsWith(".tgs")) return true;
                }
            }
        } catch (Throwable ignore) {}
        try {
            String[] zipFiles = getGiftArchiveModels(def.slug);
            if (zipFiles != null && zipFiles.length > 0) return true;
        } catch (Throwable ignore) {}
        return false;
    }

    // --------------------- on-device all-tgs.zip archive ---------------------

    /** Folder names inside all-tgs.zip sometimes differ from catalog slugs. */
    private static String zipFolderForSlug(String slug) {
        if ("b_day_candle".equals(slug)) return "bday_candle";
        if ("jack_in_the_box".equals(slug)) return "jackinthebox";
        if ("bday_candle".equals(slug)) return "bday_candle";
        if ("jackinthebox".equals(slug)) return "jackinthebox";
        return slug;
    }

    private static ArrayList<String> giftArchiveCandidates(Context context) {
        ArrayList<String> out = new ArrayList<>();
        try {
            if (context != null) {
                SharedPreferences cfg = LocalConfig.prefs(context);
                String custom = cfg != null ? cfg.getString("gift_archive_path", "") : "";
                if (!TextUtils.isEmpty(custom)) out.add(custom.trim());
            }
        } catch (Throwable ignore) {}
        out.addAll(Arrays.asList(GIFT_ARCHIVE_NAMES));
        try {
            if (context != null) {
                File ext = context.getExternalFilesDir(null);
                if (ext != null) {
                    out.add(new File(ext, "all-tgs.zip").getAbsolutePath());
                    out.add(new File(ext, "alltgs.zip").getAbsolutePath());
                }
                File root = context.getFilesDir();
                if (root != null) {
                    out.add(new File(root, "all-tgs.zip").getAbsolutePath());
                    out.add(new File(root, "alltgs.zip").getAbsolutePath());
                }
            }
        } catch (Throwable ignore) {}
        return out;
    }

    private static ZipFile ensureGiftZipLocked(Context context) {
        ArrayList<String> candidates = giftArchiveCandidates(context);
        for (int i = 0; i < candidates.size(); i++) {
            String path = candidates.get(i);
            if (TextUtils.isEmpty(path)) continue;
            try {
                File f = new File(path);
                if (!f.isFile() || !f.canRead() || f.length() <= 0) continue;
                long len = f.length();
                long mtime = f.lastModified();
                if (giftZip != null && path.equals(giftZipPath) && len == giftZipSize && mtime == giftZipMtime) {
                    return giftZip;
                }
                ZipFile zf = new ZipFile(f);
                HashMap<String, LinkedHashMap<String, Boolean>> tmp = new HashMap<>();
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e == null || e.isDirectory()) continue;
                    String n = e.getName();
                    String rest = null;
                    if (n.startsWith("models/")) {
                        rest = n.substring("models/".length());
                    } else if (n.startsWith("TelegramGiftsAssests/models/")) {
                        rest = n.substring("TelegramGiftsAssests/models/".length());
                    } else if (n.startsWith("TelegramGiftsAssets/models/")) {
                        rest = n.substring("TelegramGiftsAssets/models/".length());
                    }
                    if (rest == null) continue;
                    int slash = rest.indexOf('/');
                    if (slash <= 0 || slash >= rest.length() - 1) continue;
                    String folder = rest.substring(0, slash);
                    String fn = rest.substring(slash + 1);
                    if (fn.indexOf('/') >= 0 || !fn.endsWith(".tgs") || fn.length() <= 4) continue;
                    LinkedHashMap<String, Boolean> files = tmp.get(folder);
                    if (files == null) {
                        files = new LinkedHashMap<>();
                        tmp.put(folder, files);
                    }
                    files.put(fn, Boolean.TRUE);
                }
                HashMap<String, String[]> index = new HashMap<>();
                for (Map.Entry<String, LinkedHashMap<String, Boolean>> ent : tmp.entrySet()) {
                    String[] arr = ent.getValue().keySet().toArray(new String[0]);
                    Arrays.sort(arr);
                    index.put(ent.getKey(), arr);
                }
                closeGiftZipLocked();
                giftZip = zf;
                giftZipPath = path;
                giftZipSize = len;
                giftZipMtime = mtime;
                zipModelIndex = index;
                zipModelCache.clear();
                return giftZip;
            } catch (Throwable ignore) {
                // try next candidate
            }
        }
        closeGiftZipLocked();
        return null;
    }

    private static void closeGiftZipLocked() {
        try {
            if (giftZip != null) giftZip.close();
        } catch (Throwable ignore) {}
        giftZip = null;
        giftZipPath = null;
        giftZipSize = -1;
        giftZipMtime = -1;
        zipModelIndex = null;
        zipModelCache.clear();
    }

    private static String[] getGiftArchiveModels(String slug) {
        if (TextUtils.isEmpty(slug)) return null;
        synchronized (ZIP_LOCK) {
            if (ensureGiftZipLocked(ApplicationLoader.applicationContext) == null || zipModelIndex == null) return null;
            return zipModelIndex.get(zipFolderForSlug(slug));
        }
    }

    private static byte[] readGiftArchiveModel(String folder, String file) {
        if (TextUtils.isEmpty(folder) || TextUtils.isEmpty(file)) return null;
        String zipFolder = zipFolderForSlug(folder);
        String key = zipFolder + "/" + file;
        synchronized (ZIP_LOCK) {
            if (zipModelCache.containsKey(key)) return zipModelCache.get(key);
            ZipFile zf = ensureGiftZipLocked(ApplicationLoader.applicationContext);
            if (zf == null) return null;
            try {
                ZipEntry entry = zf.getEntry("models/" + key);
                if (entry == null) entry = zf.getEntry("TelegramGiftsAssests/models/" + key);
                if (entry == null) entry = zf.getEntry("TelegramGiftsAssets/models/" + key);
                if (entry == null) return null;
                InputStream is = zf.getInputStream(entry);
                byte[] data = null;
                try {
                    data = readAll(is);
                } finally {
                    try { is.close(); } catch (Throwable ignore) {}
                }
                if (data != null) zipModelCache.put(key, data);
                return data;
            } catch (Throwable ignore) {
                return null;
            }
        }
    }

    private static byte[] readGiftArchiveByPath(String zipPath) {
        if (TextUtils.isEmpty(zipPath)) return null;
        synchronized (ZIP_LOCK) {
            ZipFile zf = ensureGiftZipLocked(ApplicationLoader.applicationContext);
            if (zf == null) return null;
            try {
                ZipEntry entry = zf.getEntry(zipPath);
                if (entry == null) return null;
                InputStream is = zf.getInputStream(entry);
                try {
                    return readAll(is);
                } finally {
                    try { is.close(); } catch (Throwable ignore) {}
                }
            } catch (Throwable ignore) {
                return null;
            }
        }
    }

    private static byte[] readGiftArchiveAsset(String name) {
        if (name == null || !name.startsWith("gifts/")) return null;
        String rest = name.substring("gifts/".length());
        if (rest.startsWith("base_by_id/") && rest.endsWith(".tgs")) {
            String id = rest.substring("base_by_id/".length(), rest.length() - 4);
            byte[] base = readGiftArchiveByPath("tgs/by_id/" + id + ".tgs");
            if (base != null) return base;
        }
        int marker = rest.indexOf("/models/");
        if (marker <= 0) return null;
        String folder = rest.substring(0, marker);
        String file = rest.substring(marker + "/models/".length());
        if (TextUtils.isEmpty(file) || file.indexOf('/') >= 0) return null;
        return readGiftArchiveModel(folder, file);
    }

    /** True when an accessible all-tgs.zip archive is found. */
    public static boolean isGiftArchiveAvailable() {
        synchronized (ZIP_LOCK) {
            return ensureGiftZipLocked(ApplicationLoader.applicationContext) != null;
        }
    }

    /** Number of model folders discovered in all-tgs.zip (0 if archive is unavailable). */
    public static int getGiftArchiveFolderCount() {
        synchronized (ZIP_LOCK) {
            if (ensureGiftZipLocked(ApplicationLoader.applicationContext) == null || zipModelIndex == null) return 0;
            return zipModelIndex.size();
        }
    }

    /** Path of the archive in use, or null. */
    public static String getGiftArchivePath() {
        synchronized (ZIP_LOCK) {
            if (ensureGiftZipLocked(ApplicationLoader.applicationContext) == null) return null;
            return giftZipPath;
        }
    }

    public static boolean hasAllFilesAccess() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                return Environment.isExternalStorageManager();
            }
        } catch (Throwable ignore) {}
        return true;
    }

    /** Opens Android's "All files access" screen for this app (needed to read Download/all-tgs.zip on Android 11+). */
    public static void requestGiftArchiveAccess(Activity activity) {
        if (activity == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + activity.getPackageName()));
                try {
                    activity.startActivity(intent);
                } catch (Throwable e) {
                    Intent all = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    activity.startActivity(all);
                }
            }
        } catch (Throwable ignore) {}
    }

    /** Hudgram: allow local upgrade when real unique model assets exist (from assets/zip/tg_gifts_latest), even if catalog flag is off. */
    private static boolean canUpgradeLocally(GiftDef def) {
        return def != null && hasLocalUpgradeAssets(def) && hasUsableModel(def);
    }

    /** Hudgram: true only if at least one real .tgs model can actually be read (no synthetic/base-sticker substitutes). */
    public static boolean hasUsableModel(long giftId) {
        ensureDefs();
        return hasUsableModel(DEFS.get(giftId));
    }

    private static final HashMap<Long, Boolean> usableModelCache = new HashMap<>();

    public static synchronized void clearUsableModelCache() {
        usableModelCache.clear();
    }

    public static synchronized ArrayList<String> listLocalGiftEntries(long dialogId) {
        ArrayList<String> out = new ArrayList<>();
        try {
            ensureDefs();
            JSONObject list = registry().optJSONObject(String.valueOf(dialogId));
            if (list == null) return out;
            java.util.Iterator<String> keys = list.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject o = list.optJSONObject(k);
                if (o == null) continue;
                long giftId = o.optLong("giftId");
                GiftDef def = DEFS.get(giftId);
                String title = def != null ? def.title : String.valueOf(giftId);
                boolean uniq = o.optBoolean("uniq", false);
                out.add(k + " | " + title + (uniq ? " (unique)" : "") + " | #" + giftId);
            }
        } catch (Throwable ignore) {}
        java.util.Collections.sort(out);
        return out;
    }

    public static synchronized String deleteLocalGiftEntry(long dialogId, String msgIdKey) {
        try {
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list == null || !list.has(msgIdKey)) return "Не найдено";
            list.remove(msgIdKey);
            if (list.length() == 0) root.remove(String.valueOf(dialogId));
            saveRegistry();
            // also remove state override
            try {
                JSONObject st = states();
                st.remove(dialogId + "_" + msgIdKey);
                st.remove("0_" + msgIdKey);
                saveStates();
            } catch (Throwable ignore) {}
            return "OK";
        } catch (Throwable e) {
            return "Ошибка: " + e.getMessage();
        }
    }

    public static TLRPC.Document getModelPreviewDocument(long giftId, String modelName) {
        try {
            ensureDefs();
            GiftDef def = DEFS.get(giftId);
            if (def == null) return null;
            ArrayList<ModelDef> models = loadModels(def);
            ModelDef md = pickModel(def, models, modelName);
            if (md == null) return null;
            TL_stars.starGiftAttributeModel attr = buildModelAttribute(def, md);
            return attr != null ? attr.document : null;
        } catch (Throwable ignore) {}
        return null;
    }

    public static ArrayList<String> listGiftTitles() {
        ensureDefs();
        ArrayList<String> out = new ArrayList<>();
        for (GiftDef d : DEFS.values()) {
            if (d == null) continue;
            out.add(d.title + " (" + d.giftId + ")");
        }
        java.util.Collections.sort(out);
        return out;
    }

    public static ArrayList<GiftDef> listGiftDefs() {
        ensureDefs();
        ArrayList<GiftDef> out = new ArrayList<>(DEFS.values());
        java.util.Collections.sort(out, (a,b) -> {
            String aa = a != null && a.title != null ? a.title : "";
            String bb = b != null && b.title != null ? b.title : "";
            return aa.compareToIgnoreCase(bb);
        });
        return out;
    }

    public static ArrayList<String> listModelNames(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        ArrayList<String> out = new ArrayList<>();
        if (def == null) return out;
        for (ModelDef m : loadModels(def)) {
            if (m != null && !TextUtils.isEmpty(m.name)) out.add(m.name);
        }
        return out;
    }

    public static ArrayList<String> listBackdropNames(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        ArrayList<String> out = new ArrayList<>();
        if (def == null) return out;
        for (NameRarity n : loadNameRarities(def.backdropsConfigAsset)) {
            if (n != null && !TextUtils.isEmpty(n.name)) out.add(n.name);
        }
        if (out.isEmpty()) {
            String[] names = new String[] {"Black","Graphite","Silver","Navy","Blue","Cyan","Sky","Emerald","Mint","Green","Lime","Amber","Gold","Orange","Coral","Red","Burgundy","Pink","Violet","Indigo"};
            for (String n : names) out.add(n);
        }
        return out;
    }

    public static ArrayList<String> listPatternNames(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        ArrayList<String> out = new ArrayList<>();
        if (def == null) return out;
        for (NameRarity n : loadNameRarities(def.patternsConfigAsset)) {
            if (n != null && !TextUtils.isEmpty(n.name)) out.add(n.name);
        }
        return out;
    }

    public static synchronized String giveLocalGift(long dialogId, String giftIdOrSlug, String modelName, String backdropName, String patternName, String numberText) {
        try {
            ensureDefs();
            GiftDef def = null;
            if (giftIdOrSlug != null) {
                String q = giftIdOrSlug.trim();
                try { def = DEFS.get(Long.parseLong(q)); } catch (Throwable ignore) {}
                if (def == null) def = DEFS_BY_SLUG.get(q);
                if (def == null) {
                    for (GiftDef d : DEFS.values()) {
                        if (d != null && (q.equalsIgnoreCase(d.slug) || q.equalsIgnoreCase(d.title))) { def = d; break; }
                    }
                }
            }
            if (def == null) return "Подарок не найден: " + giftIdOrSlug;

            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list == null) { list = new JSONObject(); root.put(String.valueOf(dialogId), list); }
            int msgId = (int) (System.currentTimeMillis() / 1000L) + (int) (Math.random() * 1000);
            while (list.has(String.valueOf(msgId))) msgId++;

            JSONObject o = new JSONObject();
            o.put("giftId", def.giftId);
            o.put("uniq", true);
            o.put("upgraded", true);
            o.put("anon", false);
            o.put("text", "");
            o.put("date", (int) (System.currentTimeMillis() / 1000L));
            o.put("fromId", dialogId > 0 ? dialogId : 0);
            o.put("unsaved", false);
            list.put(String.valueOf(msgId), o);
            saveRegistry();

            JSONObject sel = new JSONObject();
            if (!TextUtils.isEmpty(modelName)) sel.put("model", modelName.trim());
            if (!TextUtils.isEmpty(backdropName)) sel.put("backdrop", backdropName.trim());
            if (!TextUtils.isEmpty(patternName)) sel.put("pattern", patternName.trim());
            // ensure defaults if missing
            JSONObject auto = pickUpgradeSelection(def, dialogId ^ msgId);
            if (!sel.has("model") && auto.has("model")) sel.put("model", auto.optString("model"));
            if (!sel.has("backdrop") && auto.has("backdrop")) sel.put("backdrop", auto.optString("backdrop"));
            if (!sel.has("pattern") && auto.has("pattern")) sel.put("pattern", auto.optString("pattern"));

            JSONObject patch = new JSONObject();
            patch.put("uniq", true);
            patch.put("upgraded", true);
            patch.put("sel", sel);
            if (numberText != null && numberText.trim().length() > 0) {
                String nt = numberText.trim();
                patch.put("custom_num_text", nt);
                try { patch.put("custom_num", Integer.parseInt(nt)); } catch (Throwable ignore) {
                    try { patch.put("custom_num", Long.parseLong(nt)); } catch (Throwable ignore2) {}
                }
            }
            putStateOverride(dialogId, msgId, patch);
            return "OK: " + def.title + " (#" + (numberText == null || numberText.trim().isEmpty() ? "auto" : numberText.trim()) + ", msgId=" + msgId + ")";
        } catch (Throwable e) {
            FileLog.e(e);
            return "Ошибка: " + e.getMessage();
        }
    }

    public static synchronized void saveLocalEmojiStatus(int account, TLRPC.EmojiStatus status) {
        try {
            SharedPreferences p = prefs();
            if (p == null) return;
            if (status == null || status instanceof TLRPC.TL_emojiStatusEmpty) {
                p.edit().remove(KEY_LOCAL_EMOJI_STATUS + "_" + account).apply();
                return;
            }
            if (!(status instanceof TLRPC.TL_emojiStatusCollectible)) {
                // non-local status: clear local override
                p.edit().remove(KEY_LOCAL_EMOJI_STATUS + "_" + account).apply();
                return;
            }
            TLRPC.TL_emojiStatusCollectible s = (TLRPC.TL_emojiStatusCollectible) status;
            JSONObject o = new JSONObject();
            o.put("collectible_id", s.collectible_id);
            o.put("document_id", s.document_id);
            o.put("slug", s.slug);
            o.put("title", s.title);
            o.put("until", s.until);
            o.put("pattern_document_id", s.pattern_document_id);
            o.put("center_color", s.center_color);
            o.put("edge_color", s.edge_color);
            o.put("pattern_color", s.pattern_color);
            o.put("text_color", s.text_color);
            p.edit().putString(KEY_LOCAL_EMOJI_STATUS + "_" + account, o.toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized TLRPC.TL_emojiStatusCollectible getLocalEmojiStatus(int account) {
        try {
            SharedPreferences p = prefs();
            if (p == null) return null;
            String v = p.getString(KEY_LOCAL_EMOJI_STATUS + "_" + account, null);
            if (TextUtils.isEmpty(v)) return null;
            JSONObject o = new JSONObject(v);
            TLRPC.TL_emojiStatusCollectible s = new TLRPC.TL_emojiStatusCollectible();
            s.collectible_id = o.optLong("collectible_id", 0);
            s.document_id = o.optLong("document_id", 0);
            s.slug = o.optString("slug", "");
            s.title = o.optString("title", "");
            s.until = o.optInt("until", 0);
            s.pattern_document_id = o.optLong("pattern_document_id", 0);
            s.center_color = o.optInt("center_color", 0);
            s.edge_color = o.optInt("edge_color", 0);
            s.pattern_color = o.optInt("pattern_color", 0);
            s.text_color = o.optInt("text_color", 0);
            s.flags = 0;
            if (s.collectible_id != 0) s.flags |= 1;
            if (!TextUtils.isEmpty(s.title)) s.flags |= 2;
            if (!TextUtils.isEmpty(s.slug)) s.flags |= 4;
            return s;
        } catch (Throwable e) {
            return null;
        }
    }

    public static synchronized void clearLocalEmojiStatus(int account) {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().remove(KEY_LOCAL_EMOJI_STATUS + "_" + account).apply();
        } catch (Throwable ignore) {}
    }

    public static synchronized void clearLocalData(boolean includeEmojiStatuses) {
        try {
            SharedPreferences p = prefs();
            if (p != null) {
                SharedPreferences.Editor e = p.edit();
                e.remove(KEY_REGISTRY);
                e.remove(KEY_STATES);
                e.remove(KEY_SUPPLY);
                if (includeEmojiStatuses) {
                    // remove all local emoji status keys
                    try {
                        java.util.Map<String, ?> all = p.getAll();
                        if (all != null) {
                            for (String k : all.keySet()) {
                                if (k != null && k.startsWith(KEY_LOCAL_EMOJI_STATUS + "_")) {
                                    e.remove(k);
                                }
                            }
                        }
                    } catch (Throwable ignore) {}
                }
                e.apply();
            }
            registry = null;
            states = null;
            supply = null;
            clearUsableModelCache();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static boolean hasUsableModel(GiftDef def) {
        if (def == null) return false;
        synchronized (usableModelCache) {
            Boolean cached = usableModelCache.get(def.giftId);
            if (cached != null && cached) return true;
        }
        boolean result = false;
        try {
            ArrayList<ModelDef> models = loadModels(def);
            if (models != null) {
                for (int i = 0; i < models.size(); i++) {
                    if (readModelBytes(def, models.get(i)) != null) { result = true; break; }
                }
            }
        } catch (Throwable ignore) {}
        if (result) {
            synchronized (usableModelCache) { usableModelCache.put(def.giftId, true); }
        } else {
            // Don't cache negative result: files/access may appear later (e.g. Download permission granted).
            synchronized (usableModelCache) { usableModelCache.remove(def.giftId); }
        }
        return result;
    }

    private static byte[] readModelBytes(GiftDef def, ModelDef model) {
        if (def == null || model == null) return null;
        try {
            Context context = ApplicationLoader.applicationContext;
            byte[] bytes = null;
            if (!TextUtils.isEmpty(model.name)) {
                bytes = readAsset(context, def.modelsDir + "/" + model.name + ".tgs");
            }
            if (bytes == null && !TextUtils.isEmpty(model.file)) {
                bytes = readAsset(context, def.modelsDir + "/" + model.file);
            }
            if (bytes == null && !TextUtils.isEmpty(model.tgsPath)) {
                bytes = readAsset(context, model.tgsPath);
            }
            if (bytes == null && !TextUtils.isEmpty(model.name)) {
                // try common sanitized filename variants
                String safe = model.name.replace(' ', '_').replace('-', '_');
                if (!safe.equals(model.name)) {
                    bytes = readAsset(context, def.modelsDir + "/" + safe + ".tgs");
                }
            }
            return bytes;
        } catch (Throwable e) {
            return null;
        }
    }

    private static long localUpgradeStars(GiftDef def) {
        if (def == null) return 0;
        return def.upgradeStars > 0 ? def.upgradeStars : 25;
    }

    public static long getLocalUpgradeStars(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        if (def == null) return 25;
        return localUpgradeStars(def);
    }

    private static synchronized void decrementSupply(long giftId, int total) {
        try {
            int rem = getRemaining(giftId, total);
            if (rem > 0) rem--;
            supply.put(String.valueOf(giftId), rem);
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_SUPPLY, supply.toString()).apply();
            // update cached catalog entries in place so UI sees new remain without full rebuild
            if (catalog != null) {
                for (int i = 0; i < catalog.size(); i++) {
                    TL_stars.StarGift g = catalog.get(i);
                    if (g != null && g.id == giftId) {
                        g.availability_remains = rem;
                    }
                }
            }
        } catch (Throwable ignore) {}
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
        // 1) APK assets
        try {
            InputStream is = context.getAssets().open(name);
            try {
                return readAll(is);
            } finally {
                is.close();
            }
        } catch (Throwable ignore) {}
        // 2) on-device fallbacks (Termux/local assets)
        try {
            String mapped = mapExternalAssetPath(name);
            if (mapped != null) {
                File f = new File(mapped);
                if (f.exists() && f.isFile()) {
                    InputStream is = new java.io.FileInputStream(f);
                    try { return readAll(is); } finally { is.close(); }
                }
            }
            // direct path fallback for custom path names
            try {
                File f = new File(name);
                if (f.exists() && f.isFile()) {
                    InputStream is = new java.io.FileInputStream(f);
                    try { return readAll(is); } finally { is.close(); }
                }
            } catch (Throwable ignore) {}
        } catch (Throwable ignore) {}
        // 3) on-device all-tgs.zip archive
        try {
            byte[] zipped = readGiftArchiveAsset(name);
            if (zipped != null) return zipped;
        } catch (Throwable ignore) {}
        return null;
    }

    private static String mapExternalAssetPath(String name) {
        if (name == null) return null;
        // gifts/<slug>/models/<file>.tgs => tg_gifts_latest/latest_gifts/<slug>/models/<file>.tgs
        // gifts/<slug>/models_config.json => tg_gifts_latest/latest_gifts/<slug>/config.json
        // gifts/<slug>/backdrops_config.json => tg_gifts_latest/latest_gifts/<slug>/backdrops.json (or prices-derived later)
        // gifts/<slug>/patterns_config.json => tg_gifts_latest/latest_gifts/<slug>/patterns.json
        String prefix = "gifts/";
        if (!name.startsWith(prefix)) return null;
        String rest = name.substring(prefix.length());
        int slash = rest.indexOf('/');
        if (slash <= 0) return null;
        String slug = rest.substring(0, slash);
        String tail = rest.substring(slash + 1);
        // skip bundled special folder ids used as-is
        String latestFolder = externalFolderForSlug(slug);
        String baseLatest = "/data/data/com.termux/files/home/tg_gifts_latest/latest_gifts/" + latestFolder + "/";
        String baseLatestDownload = "/storage/emulated/0/Download/tg_gifts_latest/latest_gifts/" + latestFolder + "/";
        String baseAssets = "/data/data/com.termux/files/home/TelegramGiftsAssests/TelegramGiftsAssests/";
        String baseAssetsDownload = "/storage/emulated/0/Download/TelegramGiftsAssests/TelegramGiftsAssests/";
        if ("models_config.json".equals(tail)) {
            File f = new File(baseLatest + "config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatestDownload + "config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssets + "models/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssetsDownload + "models/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            return baseLatest + "config.json";
        }
        if ("backdrops_config.json".equals(tail)) {
            File f = new File(baseAssets + "backdrops/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssetsDownload + "backdrops/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatest + "backdrops.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatestDownload + "backdrops.json");
            if (f.exists()) return f.getAbsolutePath();
            return null;
        }
        if ("patterns_config.json".equals(tail)) {
            File f = new File(baseAssets + "patterns/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssetsDownload + "patterns/" + slug + "/config.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatest + "patterns.json");
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatestDownload + "patterns.json");
            if (f.exists()) return f.getAbsolutePath();
            return null;
        }
        if (tail.startsWith("models/")) {
            String file = tail.substring("models/".length());
            File f = new File(baseLatest + "models/" + file);
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatestDownload + "models/" + file);
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssets + "models/" + slug + "/" + file);
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseAssetsDownload + "models/" + slug + "/" + file);
            if (f.exists()) return f.getAbsolutePath();
            // default
            return new File(baseLatest + "models/" + file).getAbsolutePath();
        }
        if (tail.startsWith("backdrops/") || tail.startsWith("patterns/")) {
            File f = new File(baseLatest + tail);
            if (f.exists()) return f.getAbsolutePath();
            f = new File(baseLatestDownload + tail);
            if (f.exists()) return f.getAbsolutePath();
        }
        // base_by_id/<id>.tgs may exist in Download/https or Download
        if (rest.startsWith("base_by_id/")) {
            String fn = rest.substring("base_by_id/".length());
            File f = new File("/storage/emulated/0/Download/https/gift_" + fn);
            if (f.exists()) return f.getAbsolutePath();
            f = new File("/storage/emulated/0/Download/https/" + fn);
            if (f.exists()) return f.getAbsolutePath();
            f = new File("/storage/emulated/0/Download/" + fn);
            if (f.exists()) return f.getAbsolutePath();
        }
        File f = new File(baseLatest + tail);
        if (f.exists()) return f.getAbsolutePath();
        f = new File(baseLatestDownload + tail);
        if (f.exists()) return f.getAbsolutePath();
        return baseLatest + tail;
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
        if (upgraded && !canUpgradeLocally(def)) upgraded = false;
        final long price = (long) def.stars + (upgraded ? localUpgradeStars(def) : 0L);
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
        try {
            StarsController.getInstance(currentAccount).invalidateStarGifts();
            StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
        } catch (Throwable ignore) {}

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
        long price = (long) def.stars + (upgrade ? localUpgradeStars(def) : 0L);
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
            final boolean saved = obj.optBoolean("saved", true);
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
                }
                if (msg.peer_id != null) {
                    action.peer = msg.peer_id;
                }
                if (!TextUtils.isEmpty(userText)) {
                    action.message = new TLRPC.TL_textWithEntities();
                    action.message.text = userText;
                    action.message.entities = new ArrayList<>();
                }
                // TL_messageActionStarGiftUnique flags: 1=upgrade, 2=transferred, 4=saved,
                // 32=refunded, 64=from_id, 128=peer, 2048=prepaid_upgrade, 8192=assigned,
                // 16384=from_offer, 65536=craft, 131072=name_hidden, 262144=message
                action.flags = 0;
                if (action.upgrade) action.flags |= 1;
                if (action.transferred) action.flags |= 2;
                if (action.saved) action.flags |= 4;
                if (action.refunded) action.flags |= 32;
                if (action.from_id != null) action.flags |= 64;
                if (action.peer != null) action.flags |= 128;
                if (action.prepaid_upgrade) action.flags |= 2048;
                if (action.assigned) action.flags |= 8192;
                if (action.from_offer) action.flags |= 16384;
                if (action.craft) action.flags |= 65536;
                if (action.name_hidden) action.flags |= 131072;
                if (action.message != null) action.flags |= 262144;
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
                action.can_upgrade = canUpgradeLocally(def);
                action.upgrade_separate = false;
                action.auction_acquired = false;
                action.convert_stars = def.convertStars;
                action.upgrade_stars = action.can_upgrade ? (int) localUpgradeStars(def) : 0;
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
                }
                // TL_messageActionStarGift flags: 1=name_hidden, 2=message, 4=saved,
                // 8=converted, 16=convert_stars, 32=upgraded(+upgrade_msg_id),
                // 64=transferred, 256=upgrade_stars, 512=refunded, 1024=can_upgrade,
                // 2048=from_id, 4096=peer(+saved_id), 8192=prepaid_upgrade, 65536=upgrade_separate
                action.flags = 0;
                if (action.name_hidden) action.flags |= 1;
                if (action.message != null) action.flags |= 2;
                if (action.saved) action.flags |= 4;
                if (action.converted) action.flags |= 8;
                if (action.convert_stars > 0) action.flags |= 16;
                if (action.upgraded) action.flags |= 32;
                if (action.transferred) action.flags |= 64;
                if (action.upgrade_stars > 0) action.flags |= 256;
                if (action.refunded) action.flags |= 512;
                if (action.can_upgrade) action.flags |= 1024;
                if (action.from_id != null) action.flags |= 2048;
                if (action.peer != null) action.flags |= 4096;
                if (action.prepaid_upgrade) action.flags |= 8192;
                if (action.upgrade_separate) action.flags |= 65536;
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
            g.gift_id = def.giftId;
            g.stars = def.stars;
            g.convert_stars = def.convertStars;
            g.upgrade_stars = def.upgradeStars;
            g.title = def.title;
            g.slug = def.slug;
            g.limited = def.limited || def.availabilityTotal > 0;
            g.can_upgrade = canUpgradeLocally(def);
            g.upgrade_variants = g.can_upgrade ? def.upgradeVariants : 0;
            g.upgrade_stars = g.can_upgrade ? (int) localUpgradeStars(def) : 0;
            g.availability_total = def.availabilityTotal;
            g.availability_remains = getRemaining(def.giftId, def.availabilityTotal);
            g.flags = 0;
            if (g.limited) g.flags |= 1;
            if (g.can_upgrade) g.flags |= 8;
            if (!TextUtils.isEmpty(g.title)) g.flags |= 32;
            if (g.upgrade_variants > 0) g.flags |= 4096;
            return g;
        }
    }

    // --------------------- unique / upgrade ---------------------

    public static TL_stars.starGiftUpgradePreview getUpgradePreview(long giftId) {
        ensureDefs();
        GiftDef def = DEFS.get(giftId);
        if (def == null || !canUpgradeLocally(def)) return null;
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
            if (backs.isEmpty()) {
                for (int i = 0; i < 6; i++) preview.sample_attributes.add(buildFallbackBackdropAttribute(def, i));
            }
            int pcount = Math.min(pats.size(), 10);
            for (int i = 0; i < pcount; i++) {
                TL_stars.starGiftAttributePattern pa = buildPatternAttribute(def, pats.get(i), i);
                if (pa != null) preview.sample_attributes.add(pa);
            }
            preview.prices = new ArrayList<>();
            preview.next_prices = new ArrayList<>();
            return preview;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static final String KEY_NEXT_NUM = "next_num_v1";
    private static JSONObject nextNum;

    private static synchronized JSONObject nextNum() {
        if (nextNum != null) return nextNum;
        try {
            SharedPreferences p = prefs();
            String s = p != null ? p.getString(KEY_NEXT_NUM, null) : null;
            nextNum = !TextUtils.isEmpty(s) ? new JSONObject(s) : new JSONObject();
        } catch (Throwable e) {
            nextNum = new JSONObject();
        }
        return nextNum;
    }

    private static synchronized void saveNextNum() {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_NEXT_NUM, nextNum().toString()).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static synchronized int allocateUniqueNum(long giftId, long dialogId, int msgId, int availabilityTotal) {
        try {
            JSONObject root = nextNum();
            String k = String.valueOf(giftId);
            // stable per-message mapping
            String mk = k + "_" + dialogId + "_" + msgId;
            if (root.has(mk)) {
                int n = root.optInt(mk, 0);
                if (n > 0) return n;
            }
            int n = Math.max(0, root.optInt(k, 0)) + 1;
            root.put(k, n);
            root.put(mk, n);
            saveNextNum();
            return n;
        } catch (Throwable e) {
            FileLog.e(e);
            int total = Math.max(1, availabilityTotal);
            return 1 + (Math.abs((dialogId + "_" + msgId).hashCode()) % total);
        }
    }

    private static void applyLocalCraftChance(TL_stars.StarGift gift) {
        if (gift == null) return;
        // Hudgram: 1 gift = 23% craft chance
        gift.craft_chance_permille = 230;
        gift.flags |= 65536; // FLAG_16 craft_chance_permille
    }

    private static TL_stars.TL_starGiftUnique buildUniqueGift(GiftDef def, JSONObject marker, TLRPC.Message msg) throws Exception {
        TL_stars.TL_starGiftUnique u = new TL_stars.TL_starGiftUnique();
        u.id = def.giftId; // keep same base id namespace for local lookup
        u.gift_id = def.giftId;
        u.title = def.title;
        u.slug = def.slug;
        u.num = allocateUniqueNum(def.giftId, msg != null ? msg.dialog_id : 0, msg != null ? msg.id : 0, def.availabilityTotal);
        // Hudgram: allow custom number override (including negative / text label)
        try {
            JSONObject ovNum = getStateOverride(msg);
            if (ovNum != null && (ovNum.has("custom_num") || ovNum.has("custom_num_text"))) {
                String txt = ovNum.optString("custom_num_text", "");
                if (ovNum.has("custom_num")) {
                    u.num = ovNum.optInt("custom_num", u.num);
                } else {
                    try { u.num = Integer.parseInt(txt.trim()); } catch (Throwable ignore) {}
                }
                // keep original title; numeric custom nums (including negative) are applied to u.num.
                // non-numeric labels are stored in override (displayed where UI allows).
            }
        } catch (Throwable ignore) {}
        u.owner_id = makePeer(getRecipientDialogId(msg));
        applyLocalCraftChance(u);

        JSONObject sel = marker.optJSONObject("sel");
        if (sel == null) sel = pickUpgradeSelection(def, msg.date * 1000L + msg.id);

        ArrayList<ModelDef> models = loadModels(def);
        ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
        ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);

        ModelDef model = pickModel(def, models, sel.optString("model"));
        NameRarity back = pickNameRarity(backs, sel.optString("backdrop"));
        NameRarity pat = pickNameRarity(pats, sel.optString("pattern"));

        u.attributes = new ArrayList<>();
        if (model != null) {
            TL_stars.starGiftAttributeModel ma = buildModelAttribute(def, model);
            if (ma != null) u.attributes.add(ma);
        }
        if (back != null) {
            u.attributes.add(buildBackdropAttribute(def, back, indexOf(backs, back.name)));
        } else {
            String selBack = sel.optString("backdrop", "");
            if (!TextUtils.isEmpty(selBack)) {
                u.attributes.add(buildFallbackBackdropAttributeByName(def, selBack));
            } else {
                u.attributes.add(buildFallbackBackdropAttribute(def, (int) (u.num % 20)));
            }
        }
        if (pat != null) {
            TL_stars.starGiftAttributePattern pa = buildPatternAttribute(def, pat, indexOf(pats, pat.name));
            if (pa != null) u.attributes.add(pa);
        }

        // original details
        TL_stars.starGiftAttributeOriginalDetails od = new TL_stars.starGiftAttributeOriginalDetails();
        od.flags = 0;
        od.recipient_id = msg.peer_id;
        od.date = msg.date;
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
        u.attributes.add(od);

        u.availability_issued = def.availabilityTotal;
        u.availability_total = def.availabilityTotal;
        u.flags = 0;
        if (u.owner_id != null) u.flags |= 1;
        if (u.owner_name != null) u.flags |= 2;
        if (u.owner_address != null) u.flags |= 4;
        if (u.gift_address != null) u.flags |= 8;
        if (u.resell_amount != null && !u.resell_amount.isEmpty()) u.flags |= 16;
        if (u.released_by != null) u.flags |= 32;
        return u;
    }

    private static JSONObject pickUpgradeSelection(GiftDef def, long seed) {
        try {
            ArrayList<ModelDef> models = loadModels(def);
            ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
            ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);
            Random rnd = (seed == 0) ? new Random() : new Random(seed ^ System.nanoTime());
            JSONObject o = new JSONObject();
            // prefer readable models
            ArrayList<ModelDef> readable = new ArrayList<>();
            for (ModelDef m : models) {
                if (m != null && readModelBytes(def, m) != null) readable.add(m);
            }
            ArrayList<ModelDef> modelPool = !readable.isEmpty() ? readable : models;
            if (!modelPool.isEmpty()) o.put("model", modelPool.get(rnd.nextInt(modelPool.size())).name);
            if (!backs.isEmpty()) {
                o.put("backdrop", backs.get(rnd.nextInt(backs.size())).name);
            } else {
                // no config backdrops: pick from fallback palette names so each upgrade gets varied background
                String[] names = new String[] {"Black","Graphite","Silver","Navy","Blue","Cyan","Sky","Emerald","Mint","Green","Lime","Amber","Gold","Orange","Coral","Red","Burgundy","Pink","Violet","Indigo"};
                o.put("backdrop", names[rnd.nextInt(names.length)]);
                o.put("backdrop_fallback", true);
            }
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
        // on-device filesystem fallback (Termux/local)
        try {
            String latestFolder = externalFolderForSlug(def.slug);
            String[] roots = new String[] {
                "/storage/emulated/0/Download/tg_gifts_latest/latest_gifts/" + latestFolder + "/models",
                "/data/data/com.termux/files/home/tg_gifts_latest/latest_gifts/" + latestFolder + "/models",
                "/storage/emulated/0/Download/TelegramGiftsAssests/TelegramGiftsAssests/models/" + def.slug,
                "/data/data/com.termux/files/home/TelegramGiftsAssests/TelegramGiftsAssests/models/" + def.slug
            };
            for (String root : roots) {
                File dir = new File(root);
                File[] files = dir.exists() && dir.isDirectory() ? dir.listFiles() : null;
                if (files == null) continue;
                Arrays.sort(files, (a,b) -> a.getName().compareTo(b.getName()));
                for (File f : files) {
                    if (f == null) continue;
                    String fn = f.getName();
                    if (!fn.endsWith(".tgs")) continue;
                    String name = fn.substring(0, fn.length() - 4);
                    if (byName.containsKey(name)) continue;
                    ModelDef m = new ModelDef();
                    m.name = name;
                    m.file = fn;
                    m.tgsPath = def.modelsDir + "/" + fn;
                    m.rarityPermille = 10.0;
                    m.documentId = stableId(def.slug + "/model/" + name);
                    out.add(m);
                    byName.put(name, m);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // on-device all-tgs.zip source (remaining upgrade models)
        try {
            String[] zipFiles = getGiftArchiveModels(def.slug);
            if (zipFiles != null) {
                for (String fn : zipFiles) {
                    if (fn == null || !fn.endsWith(".tgs")) continue;
                    String name = fn.substring(0, fn.length() - 4);
                    if (byName.containsKey(name)) continue;
                    ModelDef m = new ModelDef();
                    m.name = name;
                    m.file = fn;
                    m.tgsPath = def.modelsDir + "/" + fn;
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

    private static ModelDef pickModel(GiftDef def, ArrayList<ModelDef> list, String name) {
        if (list == null || list.isEmpty()) return null;
        ModelDef preferred = null;
        if (!TextUtils.isEmpty(name)) {
            for (ModelDef m : list) if (name.equals(m.name)) { preferred = m; break; }
        }
        if (preferred != null && readModelBytes(def, preferred) != null) return preferred;
        for (ModelDef m : list) if (readModelBytes(def, m) != null) return m;
        return preferred != null ? preferred : list.get(0);
    }

    private static ModelDef pickDifferentModel(GiftDef def, ArrayList<ModelDef> list, java.util.Set<String> used) {
        if (list == null || list.isEmpty()) return null;
        ArrayList<ModelDef> readable = new ArrayList<>();
        for (ModelDef m : list) {
            if (m != null && readModelBytes(def, m) != null) readable.add(m);
        }
        if (readable.isEmpty()) readable = new ArrayList<>(list);
        ArrayList<ModelDef> fresh = new ArrayList<>();
        for (ModelDef m : readable) {
            if (m != null && (used == null || !used.contains(m.name))) fresh.add(m);
        }
        ArrayList<ModelDef> pool = !fresh.isEmpty() ? fresh : readable;
        return pool.get(new java.util.Random().nextInt(pool.size()));
    }

    private static NameRarity pickDifferentNameRarity(ArrayList<NameRarity> list, java.util.Set<String> used) {
        if (list == null || list.isEmpty()) return null;
        ArrayList<NameRarity> fresh = new ArrayList<>();
        for (NameRarity m : list) {
            if (m != null && (used == null || !used.contains(m.name))) fresh.add(m);
        }
        ArrayList<NameRarity> pool = !fresh.isEmpty() ? fresh : list;
        return pool.get(new java.util.Random().nextInt(pool.size()));
    }

    private static NameRarity pickNameRarity(ArrayList<NameRarity> list, String name) {
        if (list == null || list.isEmpty()) return null;
        if (!TextUtils.isEmpty(name)) {
            for (NameRarity m : list) if (name.equals(m.name)) return m;
        }
        // unknown/missing selection: pick random (avoid always-first => identical backgrounds)
        return list.get(new java.util.Random().nextInt(list.size()));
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
            if (bytes == null && !TextUtils.isEmpty(model.file)) {
                bytes = readAsset(context, def.modelsDir + "/" + model.file);
            }
            if (bytes == null && !TextUtils.isEmpty(model.tgsPath)) {
                bytes = readAsset(context, model.tgsPath);
            }
            if (bytes == null && !TextUtils.isEmpty(model.name)) {
                String safe = model.name.replace(' ', '_').replace('-', '_');
                if (!safe.equals(model.name)) {
                    bytes = readAsset(context, def.modelsDir + "/" + safe + ".tgs");
                }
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

    private static NameRarity defaultBackdrop() {
        NameRarity n = new NameRarity();
        n.name = "Blue";
        n.rarityPercent = 10.0;
        return n;
    }

    private static NameRarity defaultPattern() {
        NameRarity n = new NameRarity();
        n.name = "Hudgram";
        n.rarityPercent = 10.0;
        return n;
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
        // Hudgram: patterns must come from real .tgs assets. Never substitute a base sticker or synthetic doc.
        if (def == null || nr == null) return null;
        byte[] bytes = null;
        try {
            bytes = readAsset(ApplicationLoader.applicationContext, "gifts/" + def.slug + "/patterns/" + nr.name + ".tgs");
        } catch (Throwable ignore) {}
        if (bytes == null) return null;
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.id = stableId(def.slug + "/pattern/" + nr.name);
        doc.access_hash = 0;
        doc.file_reference = new byte[0];
        doc.date = def.baseDate;
        doc.mime_type = "application/x-tgsticker";
        doc.size = bytes.length;
        doc.dc_id = LOCAL_DC_ID;
        doc.file_name = nr.name + ".tgs";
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
        try {
            copyToDirs(FileLoader.getDirectory(FileLoader.MEDIA_DIR_DOCUMENT), FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), doc.id, bytes);
        } catch (Throwable ignore) {}
        TL_stars.starGiftAttributePattern p = new TL_stars.starGiftAttributePattern();
        p.name = nr.name;
        p.document = doc;
        p.rarity = permilleRarity(nr.rarityPercent * 10.0);
        return p;
    }


    private static TL_stars.starGiftAttributeBackdrop buildFallbackBackdropAttributeByName(GiftDef def, String name) {
        String[] names = new String[] {"Black","Graphite","Silver","Navy","Blue","Cyan","Sky","Emerald","Mint","Green","Lime","Amber","Gold","Orange","Coral","Red","Burgundy","Pink","Violet","Indigo"};
        int idx = 0;
        if (name != null) {
            for (int i = 0; i < names.length; i++) {
                if (names[i].equalsIgnoreCase(name)) { idx = i; break; }
            }
            if (idx == 0 && name != null && !name.equalsIgnoreCase(names[0])) {
                idx = Math.abs(name.hashCode()) % names.length;
            }
        }
        return buildFallbackBackdropAttribute(def, idx);
    }

    private static TL_stars.starGiftAttributeBackdrop buildFallbackBackdropAttribute(GiftDef def, int index) {
        String[] names = new String[] {"Black","Graphite","Silver","Navy","Blue","Cyan","Sky","Emerald","Mint","Green","Lime","Amber","Gold","Orange","Coral","Red","Burgundy","Pink","Violet","Indigo"};
        int[][] colors = new int[][] {{0x2b2b2b,0x1a1a1a,0x6f6f6f,0xcfcfcf},{0x3a3f47,0x20242a,0x8a9099,0xe2e2e2},{0x7a828a,0x4f555c,0xc0c6cc,0xffffff},{0x223a5e,0x13243e,0x5e8ecf,0xd8ebff},{0x2f6fd6,0x1f4e99,0x8ec0ff,0xe8f4ff},{0x2aa7b8,0x167383,0x87e6f2,0xe8fbff},{0x57a6ff,0x2c6cc0,0xb9dcff,0xf2f9ff},{0x1f8f6a,0x14614a,0x7ed9b6,0xeafff7},{0x49b38f,0x2d7f67,0xa8ead2,0xf0fff9},{0x4a8f3a,0x2f6625,0xa6de8a,0xf4ffe8},{0x8fb62a,0x617f18,0xd8f07a,0xfbffe8},{0xd4a32c,0x9a7014,0xffde8a,0xfff9e8},{0xd1a84a,0x8e6b1f,0xffe2a0,0xfffaee},{0xe07a2f,0xa64f16,0xffc28f,0xfff2e8},{0xe06a5a,0xa84439,0xffb8ad,0xfff1ef},{0xd64545,0x982a2a,0xffa3a3,0xffefef},{0x7a2f45,0x4e1b2b,0xd28aa3,0xffedf3},{0xd16ba6,0x8f3f72,0xffbde0,0xfff1f8},{0x7a5bd6,0x4e349f,0xc7b4ff,0xf6f2ff},{0x4f5bd6,0x2f3a9a,0xaeb8ff,0xf2f4ff}};
        int i = Math.max(0, index) % names.length;
        TL_stars.starGiftAttributeBackdrop a = new TL_stars.starGiftAttributeBackdrop();
        a.name = names[i];
        a.backdrop_id = i + 1;
        a.center_color = colors[i][0];
        a.edge_color = colors[i][1];
        a.pattern_color = colors[i][2];
        a.text_color = colors[i][3];
        TL_stars.TL_starGiftAttributeRarity r = new TL_stars.TL_starGiftAttributeRarity();
        r.permille = 50;
        a.rarity = r;
        return a;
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
        // Deterministic but varied backdrop colors per (gift,name). Avoid tiny fixed palette so upgrades don't look identical.
        String key = String.valueOf(slug) + "|" + String.valueOf(name) + "|" + index;
        int h = Math.abs(key.hashCode());
        float hue = (h % 3600) / 10f;
        float sat = 0.38f + ((h >>> 6) % 28) / 100f;      // 0.38..0.65
        float valCenter = 0.72f + ((h >>> 11) % 18) / 100f; // 0.72..0.89
        float valEdge = Math.max(0.24f, valCenter - 0.36f);
        int center = android.graphics.Color.HSVToColor(new float[]{hue, Math.min(0.72f, sat), Math.min(0.92f, valCenter)});
        int edge = android.graphics.Color.HSVToColor(new float[]{hue, Math.min(0.82f, sat + 0.12f), valEdge});
        int pattern = (center & 0x00FFFFFF) | 0x3A000000;
        int text = 0xFFFFFFFF;
        return new int[] { center, edge, pattern, text };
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
        registerGiftMessage(dialogId, msgId, giftId, uniq, anon, text, date, 0);
    }

    public static synchronized void registerGiftMessage(long dialogId, int msgId, long giftId, boolean uniq, boolean anon, String text, int date, long fromDialogId) {
        if (dialogId == 0 || msgId == 0 || giftId == 0) return;
        try {
            JSONObject root = registry();
            String key = String.valueOf(msgId);
            // if this message is already registered in any dialog bucket, update it there (prevents duplicates)
            JSONObject list = null;
            String listKey = String.valueOf(dialogId);
            java.util.Iterator<String> dlgKeys = root.keys();
            while (dlgKeys.hasNext()) {
                String dk = dlgKeys.next();
                JSONObject l = root.optJSONObject(dk);
                if (l != null && l.has(key)) {
                    list = l;
                    listKey = dk;
                    break;
                }
            }
            if (list == null) {
                list = root.optJSONObject(String.valueOf(dialogId));
                if (list == null) list = new JSONObject();
                listKey = String.valueOf(dialogId);
            }
            JSONObject o = list.optJSONObject(key);
            if (o == null) o = new JSONObject();
            o.put("giftId", giftId);
            o.put("uniq", uniq || o.optBoolean("uniq", false));
            o.put("anon", anon);
            if (!TextUtils.isEmpty(text)) o.put("text", text);
            if (date != 0) o.put("date", date);
            if (fromDialogId != 0) o.put("fromId", fromDialogId);
            list.put(key, o);
            root.put(listKey, list);
            saveRegistry();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** Dialog id of the actual gift recipient (profile where the gift should be shown). */
    private static long getRecipientDialogId(TLRPC.Message msg) {
        if (msg == null) return 0;
        long peerDialogId = DialogObject.getPeerDialogId(msg.peer_id);
        if (msg.peer_id != null && (msg.peer_id.channel_id != 0 || msg.peer_id.chat_id != 0)) {
            // gift sent to a chat/channel belongs to that chat's profile
            return peerDialogId;
        }
        if (msg.out) {
            // outgoing private message: recipient is the peer user
            if (peerDialogId != 0) return peerDialogId;
            return msg.dialog_id;
        }
        // incoming private message: recipient is the current user
        try {
            long self = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            if (self != 0) return self;
        } catch (Throwable ignore) {}
        return msg.dialog_id;
    }

    public static synchronized void registerGiftMessageFromMessage(TLRPC.Message msg, JSONObject marker) {
        if (msg == null || marker == null) return;
        long did = getRecipientDialogId(msg);
        if (did == 0) {
            // final fallback: chat dialog
            did = msg.dialog_id;
            if (did == 0 && msg.peer_id != null) did = DialogObject.getPeerDialogId(msg.peer_id);
        }
        boolean uniq = marker.optBoolean("uniq", marker.optBoolean("upgraded", false));
        long fromId = msg.from_id != null ? DialogObject.getPeerDialogId(msg.from_id) : 0;
        registerGiftMessage(did, msg.id, marker.optLong("giftId"), uniq, marker.optBoolean("anon", false), marker.optString("text", ""), msg.date, fromId);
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

    public static synchronized long getRegistryGiftId(long dialogId, int msgId) {
        try {
            JSONObject list = registry().optJSONObject(String.valueOf(dialogId));
            if (list != null) {
                JSONObject o = list.optJSONObject(String.valueOf(msgId));
                if (o != null) return o.optLong("giftId", 0);
            }
            // fallback: scan all dialogs by msgId
            JSONObject root = registry();
            java.util.Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                JSONObject list2 = root.optJSONObject(keys.next());
                if (list2 == null) continue;
                JSONObject o = list2.optJSONObject(String.valueOf(msgId));
                if (o != null && o.optLong("giftId", 0) != 0) return o.optLong("giftId", 0);
            }
        } catch (Throwable ignore) {}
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
                JSONObject sel = pickUpgradeSelection(def, System.currentTimeMillis() ^ ((long) msgId << 16) ^ dialogId);
                patch.put("sel", sel);
            }
            putStateOverride(dialogId, msgId, patch);

            // update registry: recipient key may differ from message dialog id (e.g. incoming gift)
            JSONObject root = registry();
            String key = String.valueOf(msgId);
            java.util.Iterator<String> dlgKeys = root.keys();
            while (dlgKeys.hasNext()) {
                String dk = dlgKeys.next();
                JSONObject list = root.optJSONObject(dk);
                if (list == null) continue;
                JSONObject o = list.optJSONObject(key);
                if (o == null) continue;
                long entryGiftId = o.optLong("giftId");
                if (giftId == 0) continue;
                if (entryGiftId != 0 && entryGiftId != giftId) continue;
                o.put("giftId", giftId);
                o.put("uniq", true);
                o.put("upgraded", true);
            }
            saveRegistry();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void markSaved(long dialogId, int msgId, boolean saved) {
        try {
            JSONObject patch = new JSONObject();
            patch.put("saved", saved);
            patch.put("unsaved", !saved);
            putStateOverride(dialogId, msgId, patch);
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list != null) {
                JSONObject o = list.optJSONObject(String.valueOf(msgId));
                if (o != null) {
                    o.put("unsaved", !saved);
                    saveRegistry();
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static synchronized void markPinned(long dialogId, int msgId, boolean pinned) {
        try {
            JSONObject patch = new JSONObject();
            patch.put("pinned", pinned);
            putStateOverride(dialogId, msgId, patch);
            JSONObject root = registry();
            JSONObject list = root.optJSONObject(String.valueOf(dialogId));
            if (list != null) {
                JSONObject o = list.optJSONObject(String.valueOf(msgId));
                if (o != null) {
                    o.put("pinned", pinned);
                    saveRegistry();
                }
            }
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

    /** Build fake Updates containing upgraded local gift message so native upgrade animation can play. */
    public static TLRPC.Updates buildLocalUpgradeUpdates(TLRPC.Message oldMsg) {
        try {
            if (oldMsg == null) return null;
            TLRPC.Message upgraded = maybeConvertLocalGiftMessage(oldMsg);
            if (upgraded == null) upgraded = oldMsg;
            org.telegram.tgnet.tl.TL_update.TL_updateNewMessage um = new org.telegram.tgnet.tl.TL_update.TL_updateNewMessage();
            um.message = upgraded;
            um.pts = 0;
            um.pts_count = 0;
            TLRPC.TL_updates updates = new TLRPC.TL_updates();
            updates.updates = new ArrayList<>();
            updates.updates.add(um);
            updates.users = new ArrayList<>();
            updates.chats = new ArrayList<>();
            updates.date = (int) (System.currentTimeMillis() / 1000);
            updates.seq = 0;
            return updates;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Number of local gifts stored for this profile dialog (user id > 0 or -chat id). */
    public static synchronized int getLocalGiftCount(long dialogId) {
        try {
            ensureDefs();
            JSONObject list = registry().optJSONObject(String.valueOf(dialogId));
            if (list == null) return 0;
            int count = 0;
            java.util.Iterator<String> keys = list.keys();
            while (keys.hasNext()) {
                JSONObject o = list.optJSONObject(keys.next());
                if (o == null) continue;
                long giftId = o.optLong("giftId");
                if (giftId != 0 && DEFS.containsKey(giftId)) count++;
            }
            return count;
        } catch (Throwable e) {
            return 0;
        }
    }

    public static void applyLocalGiftCount(TLRPC.UserFull info, long dialogId) {
        if (info == null) return;
        int count = getLocalGiftCount(dialogId);
        if (count > info.stargifts_count) info.stargifts_count = count;
    }

    public static void applyLocalGiftCount(TLRPC.ChatFull info, long dialogId) {
        if (info == null) return;
        int count = getLocalGiftCount(dialogId);
        if (count > info.stargifts_count) info.stargifts_count = count;
    }

    private static TLRPC.Peer makePeer(long dialogId) {
        if (dialogId > 0) {
            TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
            peer.user_id = dialogId;
            return peer;
        } else if (dialogId < 0) {
            TLRPC.TL_peerChannel peer = new TLRPC.TL_peerChannel();
            peer.channel_id = -dialogId;
            return peer;
        }
        return null;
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
                s.msg_id = msgId;
                s.name_hidden = anon;
                JSONObject ovState = states().optJSONObject(dialogId + "_" + msgId);
                if (ovState == null) ovState = states().optJSONObject("0_" + msgId);
                boolean pinned = o.optBoolean("pinned", false);
                boolean unsaved = o.optBoolean("unsaved", false);
                if (ovState != null) {
                    if (ovState.has("pinned")) pinned = ovState.optBoolean("pinned", pinned);
                    if (ovState.has("saved")) unsaved = !ovState.optBoolean("saved", !unsaved);
                    if (ovState.has("unsaved")) unsaved = ovState.optBoolean("unsaved", unsaved);
                    if (ovState.optBoolean("uniq", false) || ovState.optBoolean("upgraded", false)) uniq = true;
                }
                s.unsaved = unsaved;
                s.refunded = false;
                s.pinned_to_top = pinned;
                s.upgrade_separate = false;
                s.can_upgrade = !uniq; // local gifts: allow upgrade flow; model availability checked on upgrade/build
                s.upgrade_stars = !uniq ? (int) localUpgradeStars(def) : 0;
                if (!uniq && s.upgrade_stars <= 0) s.upgrade_stars = 25;
                s.convert_stars = def.convertStars;
                // TL_savedStarGift flags: 1=name_hidden, 2=from_id, 4=message, 8=msg_id,
                // 16=convert_stars, 64=upgrade_stars, 1024=can_upgrade
                s.flags = 0;
                if (s.name_hidden) s.flags |= 1;
                long fromId = o.optLong("fromId", 0);
                if (fromId != 0) {
                    s.from_id = makePeer(fromId);
                    if (s.from_id != null) s.flags |= 2;
                }
                if (!TextUtils.isEmpty(text)) s.flags |= 4;
                if (msgId != 0) s.flags |= 8;
                if (s.convert_stars > 0) s.flags |= 16;
                if (s.upgrade_stars > 0) s.flags |= 64;
                if (s.can_upgrade) s.flags |= 1024;

                if (uniq) {
                    TL_stars.TL_starGiftUnique u = new TL_stars.TL_starGiftUnique();
                    u.id = def.giftId;
                    u.gift_id = def.giftId;
                    u.title = def.title;
                    u.slug = def.slug;
                    u.num = allocateUniqueNum(def.giftId, dialogId, msgId, def.availabilityTotal);
                    try {
                        if (ovState != null && (ovState.has("custom_num") || ovState.has("custom_num_text"))) {
                            String txt = ovState.optString("custom_num_text", "");
                            if (ovState.has("custom_num")) {
                                u.num = ovState.optInt("custom_num", u.num);
                            } else {
                                try { u.num = Integer.parseInt(txt.trim()); } catch (Throwable ignore) {}
                            }
                            if (!TextUtils.isEmpty(txt) && !txt.matches("-?\\d+")) {
                                u.title = def.title + " #" + txt;
                            }
                        }
                    } catch (Throwable ignore) {}
                    u.availability_issued = def.availabilityTotal;
                    u.availability_total = def.availabilityTotal;
                    u.owner_id = makePeer(dialogId);
                    u.flags = 0;
                    if (u.owner_id != null) u.flags |= 1;
                    applyLocalCraftChance(u);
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
                    boolean selWasGenerated = false;
                    if (sel == null) {
                        sel = pickUpgradeSelection(def, dialogId * 1000L + msgId);
                        selWasGenerated = true;
                    }
                    // Persist generated selection so backdrop/model stay stable across renders.
                    if (selWasGenerated && sel != null) {
                        try {
                            JSONObject patch = new JSONObject();
                            patch.put("sel", sel);
                            putStateOverride(dialogId, msgId, patch);
                        } catch (Throwable ignore) {}
                    }
                    ModelDef model = pickModel(def, models, sel.optString("model"));
                    NameRarity back = pickNameRarity(backs, sel.optString("backdrop"));
                    NameRarity pat = pickNameRarity(pats, sel.optString("pattern"));
                    if (model != null) {
                        TL_stars.starGiftAttributeModel ma = buildModelAttribute(def, model);
                        if (ma != null) u.attributes.add(ma);
                    }
                    if (back != null) {
                        u.attributes.add(buildBackdropAttribute(def, back, indexOf(backs, back.name)));
                    } else {
                        String selBack = sel.optString("backdrop", "");
                        if (!TextUtils.isEmpty(selBack)) {
                            u.attributes.add(buildFallbackBackdropAttributeByName(def, selBack));
                        } else {
                            u.attributes.add(buildFallbackBackdropAttribute(def, (int) (u.num % 20)));
                        }
                    }
                    if (pat != null) {
                        TL_stars.starGiftAttributePattern pa = buildPatternAttribute(def, pat, indexOf(pats, pat.name));
                        if (pa != null) u.attributes.add(pa);
                    }
                    applyLocalCraftChance(u);
                    if (ovState != null && ovState.optBoolean("crafted", false)) {
                        u.crafted = true;
                        u.flags |= 8192;
                    }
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
                long resaleStars = o.optLong("resale_stars", 0);
                if (ovState != null && ovState.has("resale_stars")) resaleStars = ovState.optLong("resale_stars", resaleStars);
                // resale fields vary by TL version; keep local state only (no unsupported field assignment)
                if (resaleStars > 0 && uniq) {
                    // stored in registry/override for future use
                }
                out.add(s);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // pinned first, then newest first
        try {
            java.util.Collections.sort(out, (a, b) -> {
                if (a.pinned_to_top != b.pinned_to_top) return a.pinned_to_top ? -1 : 1;
                return Integer.compare(b.date, a.date);
            });
        } catch (Throwable ignore) {}
        return out;
    }

    /**
     * Hudgram local craft: combines selected local unique gifts into one crafted unique gift.
     * This is a local/offline emulation (no server). Returns null on failure.
     */
    public static TL_stars.TL_starGiftUnique craftLocal(int currentAccount, long dialogId, ArrayList<TL_stars.StarGift> gifts) {
        if (gifts == null || gifts.isEmpty()) return null;
        try {
            TL_stars.TL_starGiftUnique base = null;
            for (int i = 0; i < gifts.size(); i++) {
                TL_stars.StarGift g = gifts.get(i);
                if (g instanceof TL_stars.TL_starGiftUnique) { base = (TL_stars.TL_starGiftUnique) g; break; }
            }
            if (base == null) return null;
            GiftDef def = getDef(base.gift_id);
            if (def == null) return null;
            if (!hasUsableModel(base.gift_id)) return null; // Hudgram: craft only with a real usable model

            // collect used attribute names to prefer a different result
            java.util.HashSet<String> usedModels = new java.util.HashSet<>();
            java.util.HashSet<String> usedBackdrops = new java.util.HashSet<>();
            java.util.HashSet<String> usedPatterns = new java.util.HashSet<>();
            for (int i = 0; i < gifts.size(); i++) {
                TL_stars.StarGift g = gifts.get(i);
                if (!(g instanceof TL_stars.TL_starGiftUnique)) continue;
                TL_stars.TL_starGiftUnique gu = (TL_stars.TL_starGiftUnique) g;
                if (gu.attributes == null) continue;
                for (int j = 0; j < gu.attributes.size(); j++) {
                    TL_stars.StarGiftAttribute a = gu.attributes.get(j);
                    if (a instanceof TL_stars.starGiftAttributeModel) usedModels.add(((TL_stars.starGiftAttributeModel) a).name);
                    else if (a instanceof TL_stars.starGiftAttributeBackdrop) usedBackdrops.add(((TL_stars.starGiftAttributeBackdrop) a).name);
                    else if (a instanceof TL_stars.starGiftAttributePattern) usedPatterns.add(((TL_stars.starGiftAttributePattern) a).name);
                }
            }

            ArrayList<ModelDef> models = loadModels(def);
            ArrayList<NameRarity> backs = loadNameRarities(def.backdropsConfigAsset);
            ArrayList<NameRarity> pats = loadNameRarities(def.patternsConfigAsset);

            ModelDef modelDef = pickDifferentModel(def, models, usedModels);
            NameRarity backDef = pickDifferentNameRarity(backs, usedBackdrops);
            NameRarity patDef = pickDifferentNameRarity(pats, usedPatterns);

            TL_stars.TL_starGiftUnique u = new TL_stars.TL_starGiftUnique();
            u.flags = base.flags;
            u.crafted = true;
            u.flags |= 8192; // crafted flag (best-effort for local UI)
            u.id = base.id;
            u.gift_id = base.gift_id;
            u.title = base.title;
            u.slug = "hudgram_craft_" + Math.abs(base.gift_id) + "_" + (System.currentTimeMillis() / 1000L);
            u.num = allocateUniqueNum(base.gift_id, dialogId, (int) (System.currentTimeMillis() % Integer.MAX_VALUE), base.availability_total > 0 ? base.availability_total : 1000);
            u.availability_issued = base.availability_issued;
            u.availability_total = base.availability_total;
            u.owner_id = makePeer(dialogId);
            if (u.owner_id != null) u.flags |= 1;
            u.attributes = new ArrayList<>();

            TL_stars.starGiftAttributeModel model = modelDef != null ? buildModelAttribute(def, modelDef) : null;
            TL_stars.starGiftAttributeBackdrop backdrop = backDef != null ? buildBackdropAttribute(def, backDef, indexOf(backs, backDef.name)) : buildFallbackBackdropAttribute(def, (int) (u.num % 20));
            TL_stars.starGiftAttributePattern pattern = patDef != null ? buildPatternAttribute(def, patDef, indexOf(pats, patDef.name)) : null;

            // fallback to input attributes only if real generation failed
            if (model == null || backdrop == null) {
                for (int i = 0; i < gifts.size() && (model == null || backdrop == null || pattern == null); i++) {
                    TL_stars.StarGift g = gifts.get(i);
                    if (!(g instanceof TL_stars.TL_starGiftUnique)) continue;
                    TL_stars.TL_starGiftUnique gu = (TL_stars.TL_starGiftUnique) g;
                    if (gu.attributes == null) continue;
                    for (int j = 0; j < gu.attributes.size(); j++) {
                        TL_stars.StarGiftAttribute a = gu.attributes.get(j);
                        if (a instanceof TL_stars.starGiftAttributeModel && model == null) model = (TL_stars.starGiftAttributeModel) a;
                        else if (a instanceof TL_stars.starGiftAttributeBackdrop && backdrop == null) backdrop = (TL_stars.starGiftAttributeBackdrop) a;
                        else if (a instanceof TL_stars.starGiftAttributePattern && pattern == null) pattern = (TL_stars.starGiftAttributePattern) a;
                    }
                }
            }

            if (model != null) u.attributes.add(model);
            if (pattern != null) u.attributes.add(pattern);
            if (backdrop != null) u.attributes.add(backdrop);

            // persist as local saved gift so it appears in profile
            try {
                int msgId = (int) (System.currentTimeMillis() % 2_000_000_000L);
                int date = (int) (System.currentTimeMillis() / 1000L);
                registerGiftMessage(dialogId, msgId, u.gift_id, true, false, "", date, 0);
                JSONObject patch = new JSONObject();
                patch.put("uniq", true);
                patch.put("upgraded", true);
                patch.put("crafted", true);
                patch.put("num", u.num);
                JSONObject sel = new JSONObject();
                if (modelDef != null) sel.put("model", modelDef.name);
                if (backDef != null) sel.put("backdrop", backDef.name);
                if (patDef != null) sel.put("pattern", patDef.name);
                patch.put("sel", sel);
                putStateOverride(dialogId, msgId, patch);
                try {
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                    StarsController.getInstance(currentAccount).invalidateStarGifts();
                } catch (Throwable ignore) {}
            } catch (Throwable ignore) {}
            return u;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
