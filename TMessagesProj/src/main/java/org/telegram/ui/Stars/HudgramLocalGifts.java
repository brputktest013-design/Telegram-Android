package org.telegram.ui.Stars;

import android.content.Context;
import android.content.res.AssetManager;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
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
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Hudgram: local embedded star gift catalog.
 *
 * The native GiftSheet / SendGiftSheet UI is kept as is. Embedded .tgs files are
 * exposed as local TLRPC.Document files (Telegram's normal Lottie document cache
 * location), so the native gift grid and send preview animate them without a
 * server-side gift catalog.
 */
public final class HudgramLocalGifts {

    private static final long GIFT_ID_BASE = 8_100_000_000_000L;
    private static final long DOC_ID_BASE = 8_200_000_000_000L;
    private static final int LOCAL_DC_ID = 2;
    private static final int GIFT_COUNT_LIMIT = 5000;

    private static final Object LOCK = new Object();
    private static ArrayList<TL_stars.StarGift> catalog;

    // center, edge, pattern, text
    private static final int[][] BACKDROPS = {
        {0xFFF2A33A, 0xFF7A3E12, 0xFFE07A2E, 0xFFFFFFFF},
        {0xFF4FA3F7, 0xFF194B8C, 0xFF2F7CD6, 0xFFFFFFFF},
        {0xFFE66FA8, 0xFF7B2358, 0xFFC94E8C, 0xFFFFFFFF},
        {0xFF66D3A3, 0xFF1D6651, 0xFF38AD7E, 0xFFFFFFFF},
        {0xFFB48CF2, 0xFF4A2F87, 0xFF8E63D8, 0xFFFFFFFF},
        {0xFFF2D05A, 0xFF806311, 0xFFD9AE2D, 0xFFFFFFFF},
        {0xFFF07C6C, 0xFF7E2A24, 0xFFD15347, 0xFFFFFFFF},
        {0xFF5AD1E6, 0xFF1B5A6B, 0xFF2FAAC2, 0xFFFFFFFF},
        {0xFFE99A5B, 0xFF743F1A, 0xFFCC7434, 0xFFFFFFFF},
        {0xFF8FA7F2, 0xFF2F3F7C, 0xFF5D78D4, 0xFFFFFFFF},
    };

    private HudgramLocalGifts() {
    }

    public static boolean isLocalGift(TL_stars.StarGift gift) {
        return gift != null && gift.id >= GIFT_ID_BASE && gift.id < GIFT_ID_BASE + GIFT_COUNT_LIMIT;
    }

    public static String getLabel(TL_stars.StarGift gift) {
        if (gift == null) return "Подарок";
        if (!TextUtils.isEmpty(gift.title)) return gift.title;
        if (!TextUtils.isEmpty(gift.slug)) return gift.slug;
        return "Подарок";
    }

    public static ArrayList<TL_stars.StarGift> getCatalog(Context context) {
        synchronized (LOCK) {
            if (catalog != null) {
                return new ArrayList<>(catalog);
            }
            final ArrayList<TL_stars.StarGift> result = new ArrayList<>();
            if (context == null) {
                context = ApplicationLoader.applicationContext;
            }
            if (context == null) {
                catalog = result;
                return result;
            }
            try {
                final AssetManager assets = context.getAssets();
                final String[] names = assets.list("gifts");
                if (names != null) {
                    Arrays.sort(names);
                    final File dir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_DOCUMENT);
                    if (dir != null && !dir.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        dir.mkdirs();
                    }
                    int index = 0;
                    for (String assetName : names) {
                        if (assetName == null || !assetName.toLowerCase().endsWith(".tgs")) continue;
                        if (index >= GIFT_COUNT_LIMIT) break;
                        try {
                            final byte[] data = readAll(assets.open("gifts/" + assetName));
                            if (data == null || data.length == 0) continue;

                            final long giftId = GIFT_ID_BASE + index;
                            final long docId = DOC_ID_BASE + index;
                            final String baseName = assetName.substring(0, assetName.length() - 4);
                            final String label = prettify(baseName);

                            final TLRPC.TL_document document = new TLRPC.TL_document();
                            document.flags = 1; // thumbs
                            document.id = docId;
                            document.access_hash = 0;
                            document.file_reference = new byte[0];
                            document.date = (int) (System.currentTimeMillis() / 1000);
                            document.file_name = assetName;
                            document.file_name_fixed = assetName;
                            document.mime_type = "application/x-tgsticker";
                            document.size = data.length;
                            document.dc_id = LOCAL_DC_ID;

                            TLRPC.TL_photoSizeEmpty emptyThumb = new TLRPC.TL_photoSizeEmpty();
                            emptyThumb.type = "s";
                            document.thumbs.add(emptyThumb);

                            TLRPC.TL_documentAttributeSticker stickerAttr = new TLRPC.TL_documentAttributeSticker();
                            stickerAttr.alt = "🎁";
                            stickerAttr.stickerset = new TLRPC.TL_inputStickerSetEmpty();
                            document.attributes.add(stickerAttr);
                            document.attributes.add(new TLRPC.TL_documentAttributeAnimated());

                            TLRPC.TL_documentAttributeImageSize sizeAttr = new TLRPC.TL_documentAttributeImageSize();
                            sizeAttr.w = 512;
                            sizeAttr.h = 512;
                            document.attributes.add(sizeAttr);

                            if (dir == null) continue;
                            final File target = new File(dir, LOCAL_DC_ID + "_" + docId + ".tgs");
                            if (!target.exists() || target.length() != data.length) {
                                try (FileOutputStream out = new FileOutputStream(target)) {
                                    out.write(data);
                                }
                            }
                            if (!target.exists()) continue;

                            final TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
                            gift.id = giftId;
                            gift.gift_id = giftId;
                            gift.sticker = document;
                            gift.stars = 1;
                            gift.convert_stars = 1;
                            gift.title = label;
                            gift.slug = baseName;

                            final TL_stars.starGiftAttributeBackdrop backdrop = new TL_stars.starGiftAttributeBackdrop();
                            final int[] colors = BACKDROPS[index % BACKDROPS.length];
                            backdrop.name = label;
                            backdrop.backdrop_id = index + 1;
                            backdrop.center_color = colors[0];
                            backdrop.edge_color = colors[1];
                            backdrop.pattern_color = colors[2];
                            backdrop.text_color = colors[3];
                            final TL_stars.TL_starGiftAttributeRarity rarity = new TL_stars.TL_starGiftAttributeRarity();
                            rarity.permille = 1000;
                            backdrop.rarity = rarity;
                            gift.attributes.add(backdrop);

                            result.add(gift);
                            index++;
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            catalog = result;
            return new ArrayList<>(result);
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            final byte[] buffer = new byte[16384];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static String prettify(String baseName) {
        final String[] parts = baseName.split("_");
        final StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) sb.append(part.substring(1));
        }
        return sb.length() > 0 ? sb.toString() : baseName;
    }

    /**
     * Delivers a local gift as a regular Teamgram-supported message and triggers
     * the same UI feedback path as the native "gift sent" flow.
     */
    public static void sendGift(
            int currentAccount,
            TL_stars.StarGift gift,
            long dialogId,
            boolean anonymous,
            TLRPC.TL_textWithEntities text,
            Utilities.Callback2<Boolean, String> whenDone
    ) {
        final String label = getLabel(gift);
        final String userText = text != null && text.text != null ? text.text : "";
        final StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(userText)) {
            sb.append(userText).append('\n');
        }
        sb.append(anonymous ? "🎁 Анонимный подарок Худграма: " : "🎁 Подарок Худграма: ").append(label);

        final SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(sb.toString(), dialogId);
        if (text != null && text.entities != null && !text.entities.isEmpty() && !TextUtils.isEmpty(userText)) {
            params.entities = new ArrayList<>(text.entities);
        }
        try {
            SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
        } catch (Throwable e) {
            FileLog.e(e);
            if (whenDone != null) whenDone.run(false, null);
            return;
        }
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
                            .createSimpleBulletin(R.raw.stars_send, title, label)
                            .show(true);
                } else {
                    final ChatActivity chatActivity = ChatActivity.of(dialogId);
                    chatActivity.whenFullyVisible(() -> BulletinFactory.of(chatActivity)
                            .createSimpleBulletin(R.raw.stars_send, title, label)
                            .show(true));
                    fragment.presentFragment(chatActivity);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }, 250);
    }
}
