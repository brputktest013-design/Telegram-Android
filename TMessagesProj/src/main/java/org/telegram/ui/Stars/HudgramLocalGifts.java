package org.telegram.ui.Stars;

import android.app.Activity;
import android.content.Context;

import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import org.json.JSONObject;

import java.util.ArrayList;

public final class HudgramLocalGifts {
    public static final String MARKER_PREFIX = "__HUDGRAM_GIFT__";
    public static final String MARKER_SUFFIX = "__END_HUDGRAM_GIFT__";

    public static final class GiftDef {
        public long id;
        public String title;
        public String slug;
        public String emoji;
        public int stars;
        public int upgradeStars;
        public boolean limited;
        public boolean soldOut;
        public int availabilityRemains;
        public int availabilityTotal;
    }

    private HudgramLocalGifts() {}

    public static boolean isLocalGift(TL_stars.StarGift gift) { return false; }
    public static boolean isLocalGiftId(long id) { return false; }
    public static GiftDef getDef(long giftId) { return null; }
    public static String getLabel(TL_stars.StarGift gift) { return ""; }
    public static ArrayList<TL_stars.StarGift> getCatalog(Context context) { return new ArrayList<>(); }
    public static TL_stars.StarGift findGift(long giftId) { return null; }
    public static boolean isGiftArchiveAvailable() { return false; }
    public static int getGiftArchiveFolderCount() { return 0; }
    public static String getGiftArchivePath() { return null; }
    public static boolean hasAllFilesAccess() { return false; }
    public static void requestGiftArchiveAccess(Activity activity) {}
    public static boolean hasUsableModel(long giftId) { return false; }
    public static synchronized void clearUsableModelCache() {}
    public static synchronized ArrayList<String> listLocalGiftEntries(long dialogId) { return new ArrayList<>(); }
    public static synchronized String deleteLocalGiftEntry(long dialogId, String msgIdKey) { return "Локальные подарки отключены"; }
    public static TLRPC.Document getModelPreviewDocument(long giftId, String modelName) { return null; }
    public static ArrayList<String> listGiftTitles() { return new ArrayList<>(); }
    public static ArrayList<GiftDef> listGiftDefs() { return new ArrayList<>(); }
    public static ArrayList<String> listModelNames(long giftId) { return new ArrayList<>(); }
    public static ArrayList<String> listBackdropNames(long giftId) { return new ArrayList<>(); }
    public static ArrayList<String> listPatternNames(long giftId) { return new ArrayList<>(); }
    public static synchronized String giveLocalGift(long dialogId, String giftIdOrSlug, String modelName, String backdropName, String patternName, String numberText) { return "Локальные подарки отключены"; }
    public static synchronized void saveLocalEmojiStatus(int account, TLRPC.EmojiStatus status) {}
    public static synchronized TLRPC.TL_emojiStatusCollectible getLocalEmojiStatus(int account) { return null; }
    public static synchronized void clearLocalEmojiStatus(int account) {}
    public static synchronized void clearLocalData(boolean includeEmojiStatuses) {}
    public static long getLocalUpgradeStars(long giftId) { return 0; }
    public static void sendGift(int currentAccount, long dialogId, TL_stars.StarGift gift, boolean anonymous, boolean upgrade, String text, Utilities.Callback<Void> done, Utilities.Callback<String> error) { if (error != null) error.run("Локальные подарки отключены"); }
    public static void sendGift(int currentAccount, long dialogId, TL_stars.StarGift gift, boolean anonymous, boolean upgrade, String text, Utilities.Callback<Void> done, Utilities.Callback<String> error, Object... ignored) { if (error != null) error.run("Локальные подарки отключены"); }
    public static void sendGift(int currentAccount, TL_stars.StarGift gift, long dialogId, boolean anonymous, boolean upgrade, String text, Runnable whenDone) { if (whenDone != null) whenDone.run(); }
    public static void sendGift(int currentAccount, TL_stars.StarGift gift, long dialogId, boolean anonymous, boolean upgrade, String text, Utilities.Callback<Void> whenDone) { if (whenDone != null) whenDone.run(null); }
    public static void sendGift(int currentAccount, TL_stars.StarGift gift, long dialogId, boolean anonymous, boolean upgrade, String text, Object whenDone) { }
    public static void sendGift(int currentAccount, TL_stars.StarGift gift, long dialogId, boolean anonymous, boolean upgrade, Object text, Object whenDone) { }
    public static boolean canAffordLocal(int currentAccount, TL_stars.StarGift gift, boolean upgrade) { return false; }
    public static String extractMarker(String message) { return null; }
    public static JSONObject parseMarker(String message) { return null; }
    public static TLRPC.Message maybeConvertLocalGiftMessage(TLRPC.Message msg) { return msg; }
    public static TL_stars.starGiftUpgradePreview getUpgradePreview(long giftId) { return null; }
    public static synchronized void registerGiftMessage(long dialogId, int msgId, long giftId, boolean uniq, boolean anon, String text, int date) {}
    public static synchronized void registerGiftMessage(long dialogId, int msgId, long giftId, boolean uniq, boolean anon, String text, int date, long fromDialogId) {}
    public static synchronized void registerGiftMessageFromMessage(TLRPC.Message msg, JSONObject marker) {}
    public static synchronized void putStateOverride(long dialogId, int msgId, JSONObject patch) {}
    public static boolean isLocalGiftMessage(TLRPC.Message msg) { return false; }
    public static boolean isLocalGiftAction(TLRPC.MessageAction action) { return false; }
    public static long getActionGiftId(TLRPC.MessageAction action) { return 0; }
    public static synchronized long getRegistryGiftId(long dialogId, int msgId) { return 0; }
    public static synchronized void markUpgraded(long dialogId, int msgId, long giftId) {}
    public static synchronized void markSaved(long dialogId, int msgId, boolean saved) {}
    public static synchronized void markPinned(long dialogId, int msgId, boolean pinned) {}
    public static synchronized void markConverted(long dialogId, int msgId) {}
    public static TLRPC.Updates buildLocalUpgradeUpdates(TLRPC.Message oldMsg) { return null; }
    public static synchronized int getLocalGiftCount(long dialogId) { return 0; }
    public static void applyLocalGiftCount(TLRPC.UserFull info, long dialogId) {}
    public static void applyLocalGiftCount(TLRPC.ChatFull info, long dialogId) {}
    public static ArrayList<TL_stars.SavedStarGift> getLocalSavedGifts(long dialogId) { return new ArrayList<>(); }
    public static TL_stars.TL_starGiftUnique craftLocal(int currentAccount, long dialogId, ArrayList<TL_stars.StarGift> gifts) { return null; }
}
