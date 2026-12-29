package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocalConfig;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stars.HudgramLocalGifts;
import org.telegram.ui.Stars.StarsController;

/**
 * Hudgram hidden settings: runtime local-server config, local stars, gift model archive access,
 * Profile v2 toggle. Opened by long-pressing the version row in Settings (or from the debug menu).
 */
public class HudgramSettingsActivity extends BaseFragment {

    private static final String PREFS = LocalConfig.PREFS;
    private static final String KEY_PROFILE_V2 = "profile_v2_enabled";

    public static final String KEY_PLUGINS_ENABLED = "extera_plugins_enabled";

    private LinearLayout content;
    private TextInfoPrivacyCell archiveInfo;
    private TextInfoPrivacyCell starsInfo;

    private interface TextCallback {
        void onText(String value);
    }

    public static boolean isProfileV2Enabled(Context context) {
        if (context == null) return true;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_PROFILE_V2, true);
    }

    public static void setProfileV2Enabled(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROFILE_V2, enabled).apply();
    }

    private void applyLocalProfileOverrides() {
        try {
            android.content.Context ctx = getContext();
            if (ctx == null) ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
            org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
            if (user != null && org.telegram.messenger.LocalConfig.applyLocalProfileOverrides(ctx, user)) {
                getMessagesController().putUser(user, true, true);
                getUserConfig().saveConfig(true);
            }
        } catch (Throwable ignore) {}
    }

    public View createView(Context context) {
        applyLocalProfileOverrides();

        actionBar.setTitle("Hudgram — скрытые настройки");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider));

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider));
        frameLayout.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildContent(context);
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void buildContent(Context context) {
        addHeader(context, "СЕРВЕР TEAMGRAM");
        addRow(context, "Адрес сервера", v -> editServer());
        addRow(context, "Код автологина", v -> editAutoCode());
        addRow(context, "OTA URL", v -> editOtaUrl());
        addInfo(context, "Адрес и порт применяются к активным подключениям сразу. Код автологина 12345 используется по умолчанию; пустое значение или «off» отключает автовход. Для теста у друга нужно указать публичный адрес вашего TCP-туннеля.");

        addHeader(context, "ЗВЁЗДЫ И ПОДАРКИ");
        addRow(context, "Локальный баланс звёзд", v -> editStars());
        addRow(context, "Локальный баланс Gram", v -> editGrams());
        addRow(context, "Доступ ко всем файлам", v -> onStorageAccessRow());
        addRow(context, "Архив моделей all-tgs.zip", v -> onArchiveRow());
        addRow(context, "Выдать себе подарок (локально)", v -> giveLocalGiftDialog());
        addRow(context, "Удалить один локальный подарок", v -> deleteOneLocalGiftDialog());
        addRow(context, "Очистить локальную базу подарков", v -> clearLocalGiftsDb());
        addRow(context, "Снег: выкл/слабый/сильный/снегопад", v -> cycleSnowMode());
        addRow(context, "Сбросить таймер рейтинга (локально)", v -> resetRatingTimer());
        addRow(context, "Установить рейтинг (локально)", v -> setLocalRating());
        addRow(context, "Маркет подарков (локально)", v -> toggleLocalMarket());
        addRow(context, "Разрешить перепродажу локальных подарков", v -> toggleLocalResale());
        addRow(context, "Создать/включить локальный HG аккаунт", v -> createLocalHgAccount());
        addRow(context, "Очистить локальные данные Hudgram (всё)", v -> clearAllHudgramLocalData());
        archiveInfo = addInfo(context, "");
        addInfo(context, "Модели апгрейдов читаются из Download/all-tgs.zip напрямую. Апгрейд доступен только при наличии реальной модели подарка — базовая модель больше не используется. На Android 11+ нужно выдать приложению доступ «Ко всем файлам».");

        addHeader(context, "ИНТЕРФЕЙС");
        addRow(context, "Профиль v2 (эксперимент)", v -> toggleProfileV2());
        addRow(context, "Открыть профиль v2 (тест)", v -> openProfileV2Preview());
        addRow(context, "Чёрно-красная тема (HUDGRAM RED)", v -> applyHudgramRedTheme());
        addInfo(context, "Профиль v2 применяется к обычным профилям (свой и чужие пользователи/чаты) при включённом флаге. Для служебных экранов (подарки, темы, сохранённые, шифрованные чаты, отчёты) остаётся классический профиль.");

        addHeader(context, "ПРОФИЛЬ / АККАУНТ");
        addRow(context, "Сменить номер (визуально)", v -> setVisualPhoneNumber());
        addRow(context, "Сменить номер (Telegram)", v -> openChangeNumber());
        addRow(context, "Верификация: Владелец Telegram", v -> setVerificationMode("owner"));
        addRow(context, "Верификация: Major", v -> setVerificationMode("major"));
        addRow(context, "Верификация: Hold", v -> setVerificationMode("hold"));
        addRow(context, "Верификация: Выкл", v -> setVerificationMode("off"));
        addRow(context, "Установить username", v -> setLocalUsername());
        addRow(context, "Выдать NFT username", v -> grantNftUsername());
        addRow(context, "Открыть мой профиль (статус/эмодзи)", v -> openMyProfile());
        addInfo(context, "Локальные флаги профиля (для теста/Hudgram). Некоторые требуют перезапуска профиля/приложения.");

        addHeader(context, "ПЛАГИНЫ");
        addRow(context, "Плагины exteraGram", v -> showPluginsInfo());
        addInfo(context, "Совместимость с плагинами exteraGram подключается отдельно.");
    }


    private void applyHudgramRedTheme() {
        try {
            android.content.Context ctx = getContext();
            if (ctx == null) ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
            java.io.File dir = ctx.getFilesDir();
            if (dir == null) dir = org.telegram.messenger.ApplicationLoader.getFilesDirFixed();
            java.io.File file = new java.io.File(dir, "HudgramRed.attheme");
            StringBuilder sb = new StringBuilder();
            int black = 0xFF000000;
            int dark = 0xFF0D0D0D;
            int dark2 = 0xFF161616;
            int dark3 = 0xFF1E1E1E;
            int red = 0xFFE53935;
            int redDark = 0xFFB71C1C;
            int redLight = 0xFFFF5252;
            int white = 0xFFFFFFFF;
            int gray = 0xFF9E9E9E;
            String[] keys = new String[] {
                "actionBarDefault","actionBarDefaultSelector","actionBarDefaultSubmenuBackground","actionBarDefaultSubmenuItem",
                "actionBarDefaultIcon","actionBarDefaultTitle","actionBarDefaultSubtitle","actionBarActionModeDefault","actionBarActionModeDefaultIcon","actionBarActionModeDefaultSelector",
                "windowBackgroundWhite","windowBackgroundWhiteBlackText","windowBackgroundWhiteGrayText","windowBackgroundWhiteGrayText2","windowBackgroundWhiteGrayText3","windowBackgroundWhiteGrayText4","windowBackgroundWhiteGrayText5","windowBackgroundWhiteGrayText6","windowBackgroundWhiteGrayText8",
                "windowBackgroundGray","windowBackgroundGrayShadow","windowBackgroundChecked",
                "divider","graySection",
                "chats_actionBackground","chats_actionPressedBackground","chats_unreadCounter","chats_unreadCounterMuted","chats_unreadCounterText","chats_name","chats_secretName","chats_secretIcon","chats_onlineCircle","chats_sentCheck","chats_sentClock","chats_sentReadCheck","chats_attachMessage","chats_actionMessage","chats_date","chats_nameMessage","chats_pinnedIcon","chats_menuBackground","chats_menuItemIcon","chats_menuItemText","chats_menuName",
                "inappPlayerBackground","inappPlayerPlayPause","inappPlayerClose","inappPlayerTitle","inappPlayerPerformer",
                "player_actionBar","player_actionBarSelector","player_actionBarTitle","player_actionBarSubtitle","player_background","player_button","player_buttonActive","player_progress","player_progressBackground","player_time",
                "profile_actionBackground","profile_actionPressedBackground","profile_actionIcon","profile_verifiedBackground","profile_verifiedCheck","profile_title","profile_status","profile_creatorIcon",
                "chat_inBubble","chat_inBubbleSelected","chat_outBubble","chat_outBubbleSelected","chat_outBubbleGradient","chat_outBubbleGradient2","chat_outBubbleGradient3","chat_messageTextIn","chat_messageTextOut","chat_messageLinkIn","chat_messageLinkOut","chat_inReplyLine","chat_outReplyLine","chat_inReplyNameText","chat_outReplyNameText","chat_inSentClock","chat_outSentClock","chat_inSentClockSelected","chat_outSentClockSelected","chat_outSentCheck","chat_outSentCheckRead","chat_fieldOverlayText","chat_messagePanelBackground","chat_messagePanelText","chat_messagePanelHint","chat_messagePanelSend","chat_messagePanelVoiceBackground","chat_topPanelBackground","chat_topPanelTitle","chat_topPanelLine","chat_topPanelMessage","chat_topPanelClose","chat_reportSpam","chat_inPreviewLine","chat_outPreviewLine","chat_secretTimerBackground","chat_secretTimerText","chat_attachActiveTab","chat_attachMediaBanBackground","chat_attachMediaBanText",
                "featuredStickers_addButton","featuredStickers_addButtonPressed","featuredStickers_buttonText",
                "switchTrack","switchTrackChecked","switchThumb","switchThumbChecked",
                "dialogBackground","dialogBackgroundGray","dialogTextBlack","dialogTextGray","dialogTextGray2","dialogTextBlue","dialogTextBlue2","dialogTextBlue3","dialogTextBlue4","dialogTextRed","dialogTextRed2","dialogIcon","dialogInputField","dialogInputFieldActivated","dialogCheckboxSquareBackground","dialogCheckboxSquareCheck","dialogCheckboxSquareUnchecked","dialogCheckboxSquareDisabled","dialogRadioBackground","dialogRadioBackgroundChecked","dialogButton","dialogButtonSelector",
                "chat_messagePanelVoiceLock","chat_recordedVoiceProgress","chat_recordedVoiceProgressInner","chat_recordVoiceCancel",
                "avatar_backgroundRed","avatar_backgroundSaved","avatar_background2Red","avatar_nameInMessageRed","avatar_actionBarSelectorRed","avatar_actionBarIconRed","avatar_subtitleInProfileRed",
                "chats_tabUnreadActiveBackground","chats_tabUnreadUnactiveBackground",
                "checkbox","checkboxCheck","checkboxSquareBackground","checkboxSquareCheck","checkboxSquareUnchecked","checkboxSquareDisabled",
                "radioBackground","radioBackgroundChecked",
                "returnToCallBackground","returnToCallText",
                "fastScrollActive","fastScrollInactive","fastScrollText",
                "files_folderIcon","files_folderIconBackground","files_iconText",
                "chat_inFileBackground","chat_inFileBackgroundSelected","chat_outFileBackground","chat_outFileBackgroundSelected",
                "chat_inFileNameText","chat_outFileNameText","chat_inFileInfoText","chat_outFileInfoText","chat_inFileInfoSelectedText","chat_outFileInfoSelectedText",
                "chat_inFileIcon","chat_outFileIcon","chat_inFileSelectedIcon","chat_outFileSelectedIcon",
                "chat_inFileProgress","chat_outFileProgress","chat_inFileProgressSelected","chat_outFileProgressSelected",
                "chat_inMediaIcon","chat_outMediaIcon","chat_inMediaIconSelected","chat_outMediaIconSelected",
                "chat_mediaLoaderPhoto","chat_mediaLoaderPhotoSelected","chat_mediaLoaderPhotoIcon","chat_mediaLoaderPhotoIconSelected",
                "sharedMedia_startStopLoadIcon","sharedMedia_linkPlaceholder","sharedMedia_linkPlaceholderText",
                "chat_attachFileBackground","chat_attachFileText","chat_attachFileIcon",
                "chat_attachContactBackground","chat_attachContactText","chat_attachContactIcon",
                "chat_attachLocationBackground","chat_attachLocationText","chat_attachLocationIcon",
                "chat_attachAudioBackground","chat_attachAudioText","chat_attachAudioIcon",
                "chat_attachPollBackground","chat_attachPollText","chat_attachPollIcon",
                "chat_attachGalleryBackground","chat_attachGalleryText","chat_attachGalleryIcon",
                "chat_attachPermissionImage","chat_attachPermissionMark","chat_attachPermissionText",
                "chat_attachEmptyImage","chat_attachCheckBoxBackground","chat_attachCheckBoxCheck",
                "chat_inAudioPerfomerText","chat_outAudioPerfomerText","chat_inAudioPerfomerSelectedText","chat_outAudioPerfomerSelectedText",
                "chat_inAudioTitleText","chat_outAudioTitleText","chat_inAudioDurationText","chat_outAudioDurationText",
                "chat_inAudioDurationSelectedText","chat_outAudioDurationSelectedText",
                "chat_inAudioSeekbar","chat_outAudioSeekbar","chat_inAudioSeekbarSelected","chat_outAudioSeekbarSelected",
                "chat_inAudioSeekbarFill","chat_outAudioSeekbarFill","chat_inAudioProgress","chat_outAudioProgress",
                "chat_inAudioSelectedProgress","chat_outAudioSelectedProgress","chat_inAudioCacheSeekbar","chat_outAudioCacheSeekbar",
                "chat_inVoiceSeekbar","chat_outVoiceSeekbar","chat_inVoiceSeekbarSelected","chat_outVoiceSeekbarSelected",
                "chat_inVoiceSeekbarFill","chat_outVoiceSeekbarFill","chat_inPsaNameText","chat_outPsaNameText",
                "chat_serviceBackground","chat_serviceBackgroundSelected","chat_serviceText","chat_serviceLink","chat_serviceIcon"
            };
            int[] vals = new int[] {
                black, dark2, dark2, white,
                white, white, gray, dark, white, dark2,
                black, white, gray, gray, gray, gray, gray, gray, gray,
                dark, dark, dark3,
                0xFF1A1A1A, dark2,
                red, redDark, red, 0xFF444444, white, white, redLight, redLight, redLight, red, gray, red, gray, redLight, red, dark2, white, white, white,
                dark, red, white, white, gray,
                dark, dark2, white, gray, black, red, red, red, dark3, gray,
                red, redDark, white, red, white, white, gray, white,
                dark2, dark3, 0xFF2A0F0F, dark3, red, redDark, redDark, white, white, redLight, redLight, redLight, redLight, redLight, redLight, gray, gray, gray, gray, red, red, white, dark2, white, gray, red, redDark, dark, red, red, gray, white, 0xFF5A1A1A, red, red, redDark, white, red, 0x33E53935, white,
                red, redDark, white,
                0xFF444444, red, 0xFF444444, red,
                dark2, dark2, white, gray, gray, red, red, red, red, redLight, redLight, white, dark3, red, red, white, 0xFF444444, 0xFF444444, red, red, red, dark2,
                red, red, red, redLight,
                red, red, red, red, red, red, red,
                red, 0xFF444444,
                red, white, red, white, 0xFF444444,
                red, red,
                redDark, white,
                red, 0xFF444444, white,
                red, dark2, white,
                0xFF2A2A2A, 0xFF3A1A1A, 0xFF3A1212, 0xFF4A1A1A,
                white, white, gray, gray, gray, gray,
                red, redLight, red, redLight,
                red, redLight, red, redLight,
                red, redLight, red, redLight,
                0x66000000, 0x88000000, white, white,
                red, dark2, gray,
                dark3, white, red,
                dark3, white, red,
                dark3, white, red,
                dark3, white, red,
                dark3, white, red,
                dark3, white, red,
                dark3, red, gray,
                dark2, dark3, red,
                white, white, white, white,
                white, white, gray, gray,
                gray, gray,
                0xFF3A3A3A, 0xFF4A1A1A, 0xFF3A3A3A, 0xFF4A1A1A,
                red, redLight, red, redLight,
                red, redLight, 0xFF3A3A3A, 0xFF4A1A1A,
                0xFF3A3A3A, 0xFF4A1A1A, 0xFF3A3A3A, 0xFF4A1A1A,
                red, redLight, redLight, redLight,
                dark2, dark3, white, redLight, red
            };
            for (int i = 0; i < keys.length && i < vals.length; i++) {
                sb.append(keys[i]).append("=").append(vals[i]).append("\n");
            }
            sb.append("WLS=0\n");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(file);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
            Theme.ThemeInfo applied = Theme.applyThemeFile(file, "Hudgram Red", null, false);
            if (applied != null) {
                if (parentLayout != null) {
                    Theme.turnOffAutoNight(this);
                    parentLayout.rebuildAllFragmentViews(false, false);
                }
                Toast.makeText(ctx, "HUDGRAM RED применена", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(ctx, "Не удалось применить тему", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            Toast.makeText(getContext(), "Ошибка темы: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
    private void refresh() {
        if (content == null) return;
        Context context = getContext();
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        setRowValue("server", LocalConfig.getHost(context, 1) + ":" + LocalConfig.getPort(context, 1));
        String code = LocalConfig.getAutoLoginCode(context);
        setRowValue("autocode", TextUtils.isEmpty(code) ? "выключен" : code);
        setRowValue("ota", LocalConfig.getOtaUrl(context));

        long stars = 0;
        try {
            stars = StarsController.getInstance(currentAccount).getLocalStarsBonus();
        } catch (Throwable ignore) {}
        setRowValue("stars", stars + " ⭐");

        boolean allFiles = HudgramLocalGifts.hasAllFilesAccess();
        setRowValue("storage", allFiles ? "Разрешён" : "Нужно разрешить");

        boolean archive = false;
        try {
            archive = HudgramLocalGifts.isGiftArchiveAvailable();
        } catch (Throwable ignore) {}
        if (archive) {
            int folders = 0;
            String path = null;
            try {
                folders = HudgramLocalGifts.getGiftArchiveFolderCount();
                path = HudgramLocalGifts.getGiftArchivePath();
            } catch (Throwable ignore) {}
            setRowValue("archive", "найден · " + folders + " папок");
            if (archiveInfo != null) {
                archiveInfo.setText("Файл: " + (path != null ? path : "all-tgs.zip") + "\nМодели подарков загружаются из архива по мере открытия апгрейда.");
            }
        } else {
            setRowValue("archive", allFiles ? "не найден" : "нет доступа");
            if (archiveInfo != null) {
                archiveInfo.setText("Ожидается /storage/emulated/0/Download/all-tgs.zip\n" +
                        (allFiles ? "Файл не найден или повреждён." : "Выдайте доступ «Ко всем файлам», чтобы приложение могло читать архив в Download."));
            }
        }

        boolean v2 = sp.getBoolean(KEY_PROFILE_V2, true);
        setRowValue("profilev2", v2 ? "включён" : "выключен");
        String vphone = sp.getString("hudgram_visual_phone", "");
        setRowValue("visualphone", TextUtils.isEmpty(vphone) ? (getUserConfig().getCurrentUser() != null ? "+" + getUserConfig().getCurrentUser().phone : "не задан") : vphone);
        setRowValue("changenumber", "открыть");
        String vmode = sp.getString("hudgram_verification_mode", "off");
        setRowValue("ver_owner", "owner".equals(vmode) ? "выбрано" : "");
        setRowValue("ver_major", "major".equals(vmode) ? "выбрано" : "");
        setRowValue("ver_hold", "hold".equals(vmode) ? "выбрано" : "");
        setRowValue("ver_off", "off".equals(vmode) ? "выбрано" : "");
        String nft = sp.getString("hudgram_nft_username", "");
        long nftPrice = sp.getLong("hudgram_nft_username_price", 0);
        String localUser = sp.getString("hudgram_local_username", "");
        String extraUsers = sp.getString("hudgram_extra_usernames", "");
        String userValue = "открыть";
        if (!TextUtils.isEmpty(localUser)) {
            userValue = "@" + localUser + (TextUtils.isEmpty(extraUsers) ? "" : " + ещё");
        }
        setRowValue("setusername", userValue);
        setRowValue("nftusername", TextUtils.isEmpty(nft) ? "не задан" : ("@" + nft + " · " + nftPrice + " GRAM"));
        setRowValue("myprofile", "открыть");
    }

    private final java.util.HashMap<String, TextSettingsCell> rows = new java.util.HashMap<>();

    private TextSettingsCell addRow(Context context, String title, View.OnClickListener listener) {
        TextSettingsCell cell = new TextSettingsCell(context, resourceProvider);
        cell.setBackground(Theme.getSelectorDrawable(true));
        cell.setTextAndValue(title, "", true);
        cell.setOnClickListener(listener);
        content.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        rows.put(rowKey(title), cell);
        return cell;
    }

    private static String rowKey(String title) {
        if (title.startsWith("Адрес")) return "server";
        if (title.startsWith("Код")) return "autocode";
        if (title.startsWith("OTA")) return "ota";
        if (title.startsWith("Локальный")) return "stars";
        if (title.startsWith("Доступ")) return "storage";
        if (title.startsWith("Архив")) return "archive";
        if (title.startsWith("Профиль v2 (эксперимент)")) return "profilev2";
        if (title.startsWith("Открыть профиль")) return "profilev2test";
        if (title.startsWith("Сменить номер (визуально)")) return "visualphone";
        if (title.startsWith("Сменить номер (Telegram)")) return "changenumber";
        if (title.startsWith("Верификация: Владелец Telegram")) return "ver_owner";
        if (title.startsWith("Верификация: Major")) return "ver_major";
        if (title.startsWith("Верификация: Hold")) return "ver_hold";
        if (title.startsWith("Верификация: Выкл")) return "ver_off";
        if (title.startsWith("Установить username")) return "setusername";
        if (title.startsWith("Выдать NFT username")) return "nftusername";
        if (title.startsWith("Открыть мой профиль")) return "myprofile";
        return title;
    }

    private void setRowValue(String key, String value) {
        TextSettingsCell cell = rows.get(key);
        if (cell == null) return;
        CharSequence title = cell.getTextView().getText();
        cell.setTextAndValue(title, value == null ? "" : value, true);
    }

    private void addHeader(Context context, String title) {
        ShadowSectionCell section = new ShadowSectionCell(context, resourceProvider);
        content.addView(section, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        HeaderCell header = new HeaderCell(context, resourceProvider);
        header.setText(title);
        content.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private TextInfoPrivacyCell addInfo(Context context, String text) {
        TextInfoPrivacyCell info = new TextInfoPrivacyCell(context, resourceProvider);
        info.setText(text);
        content.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return info;
    }

    private void editServer() {
        final Context context = getContext();
        if (context == null) return;
        String host = LocalConfig.getHost(context, 1);
        int port = LocalConfig.getPort(context, 1);
        showInputDialog("Адрес сервера (host:port)", host + ":" + port, InputType.TYPE_CLASS_TEXT, value -> {
            String input = value == null ? "" : value.trim();
            if (TextUtils.isEmpty(input)) return;
            String newHost = input;
            int newPort = LocalConfig.DEFAULT_PORT;
            int colon = input.lastIndexOf(':');
            if (colon > 0 && colon < input.length() - 1) {
                newHost = input.substring(0, colon).trim();
                try {
                    newPort = Integer.parseInt(input.substring(colon + 1).trim());
                } catch (Throwable ignore) {
                    newPort = LocalConfig.DEFAULT_PORT;
                }
            }
            if (TextUtils.isEmpty(newHost) || newPort <= 0 || newPort > 65535) {
                toast("Некорректный адрес");
                return;
            }
            SharedPreferences.Editor e = LocalConfig.prefs(context).edit();
            e.putString("host", newHost);
            e.putInt("port", newPort);
            for (int dc = 1; dc <= 5; dc++) {
                e.remove("dc" + dc + "_host");
                e.remove("dc" + dc + "_port");
            }
            e.apply();
            LocalConfig.applyToActiveConnections(context);
            toast("Сервер: " + newHost + ":" + newPort);
            refresh();
        });
    }

    private void editAutoCode() {
        final Context context = getContext();
        if (context == null) return;
        showInputDialog("Код автологина (off — выключить)", LocalConfig.getAutoLoginCode(context), InputType.TYPE_CLASS_TEXT, value -> {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("auto_code", value == null ? "" : value.trim()).apply();
            refresh();
        });
    }

    private void editOtaUrl() {
        final Context context = getContext();
        if (context == null) return;
        showInputDialog("OTA URL", LocalConfig.getOtaUrl(context), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, value -> {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("ota_url", value == null ? "" : value.trim()).apply();
            refresh();
        });
    }

    private void editStars() {
        final Context context = getContext();
        if (context == null) return;
        long current = 0;
        try {
            current = StarsController.getInstance(currentAccount).getLocalStarsBonus();
        } catch (Throwable ignore) {}
        showInputDialog("Локальный баланс звёзд (сейчас " + current + ")", "", InputType.TYPE_CLASS_NUMBER, value -> {
            long target;
            try {
                target = Long.parseLong(value.trim());
            } catch (Throwable ignore) {
                toast("Введите число");
                return;
            }
            if (target < 0) target = 0;
            try {
                StarsController c = StarsController.getInstance(currentAccount);
                c.addLocalStarsBonus(target - c.getLocalStarsBonus());
            } catch (Throwable ignore) {}
            refresh();
        });
    }

    private void cycleSnowMode() {
        Context c = getContext(); if (c == null) return;
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int mode = p.getInt("hudgram_snow_mode", 0); // 0 off,1 light,2 strong,3 blizzard
        mode = (mode + 1) % 4;
        p.edit().putInt("hudgram_snow_mode", mode).apply();
        String[] names = new String[]{"выкл", "снег", "сильный снег", "снегопад"};
        toast("Снег: " + names[mode]);
    }

    private void resetRatingTimer() {
        try {
            Context c = getContext(); if (c == null) return;
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("hudgram_rating_reset_at", System.currentTimeMillis()).apply();
            toast("Таймер рейтинга сброшен локально");
        } catch (Throwable e) { toast("Ошибка"); }
    }

    private void toggleLocalMarket() {
        Context c = getContext(); if (c == null) return;
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean on = !p.getBoolean("hudgram_market_enabled", true);
        p.edit().putBoolean("hudgram_market_enabled", on).apply();
        toast("Маркет подарков: " + (on ? "вкл" : "выкл"));
    }

    private void toggleLocalResale() {
        Context c = getContext(); if (c == null) return;
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean on = !p.getBoolean("hudgram_resale_enabled", true);
        p.edit().putBoolean("hudgram_resale_enabled", on).apply();
        toast("Перепродажа локальных подарков: " + (on ? "вкл" : "выкл"));
    }

    private void setLocalRating() {
        final Context context = getContext(); if (context == null) return;
        showInputDialog("Рейтинг (локально)", "0", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED, value -> {
            try {
                long v = Long.parseLong(value.trim());
                getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("hudgram_local_rating", v).apply();
                toast("Рейтинг сохранён локально: " + v);
            } catch (Throwable e) {
                toast("Ошибка: " + e.getMessage());
            }
        });
    }

    private void editGrams() {
        final Context context = getContext();
        if (context == null) return;
        long current = 0;
        try {
            org.telegram.ui.Wallet.GramWallet w = org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount);
            if (w != null) current = w.getBalance() / 1000000000L;
        } catch (Throwable ignore) {}
        showInputDialog("Локальный баланс Gram (сейчас " + current + ")", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED, value -> {
            double target;
            try {
                target = Double.parseDouble(value.trim().replace(',', '.'));
            } catch (Throwable ignore) {
                toast("Введите число");
                return;
            }
            try {
                org.telegram.ui.Wallet.GramWallet w = org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount);
                if (w != null) {
                    long nano = (long) (target * 1000000000L);
                    // local balance override via prefs (safe fallback)
                    getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("hudgram_local_grams_nano_" + currentAccount, nano).apply();
                    toast("Баланс Gram сохранён локально: " + target);
                }
            } catch (Throwable ignore) {}
            refresh();
        });
    }

    private void giveLocalGiftDialog() {
        final Context context = getContext();
        if (context == null) return;
        final long selfId = getUserConfig().getClientUserId();
        final java.util.ArrayList<org.telegram.ui.Stars.HudgramLocalGifts.GiftDef> defs = org.telegram.ui.Stars.HudgramLocalGifts.listGiftDefs();
        if (defs == null || defs.isEmpty()) {
            showInputDialog("Gift ID или slug", "5170145012310081615", InputType.TYPE_CLASS_TEXT, giftId -> {
                giveLocalGiftAskModel(selfId, giftId, 0);
            });
            return;
        }
        CharSequence[] items = new CharSequence[defs.size() + 1];
        items[0] = "Вручную (ID/slug)";
        for (int i = 0; i < defs.size(); i++) {
            org.telegram.ui.Stars.HudgramLocalGifts.GiftDef d = defs.get(i);
            items[i + 1] = (d.title != null ? d.title : d.slug) + "  (" + d.giftId + ")";
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Выбери подарок")
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        showInputDialog("Gift ID или slug", "5170145012310081615", InputType.TYPE_CLASS_TEXT, giftId -> giveLocalGiftAskModel(selfId, giftId, 0));
                    } else {
                        org.telegram.ui.Stars.HudgramLocalGifts.GiftDef d = defs.get(which - 1);
                        giveLocalGiftAskModel(selfId, String.valueOf(d.giftId), d.giftId);
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void giveLocalGiftAskModel(long selfId, String giftIdOrSlug, long giftId) {
        java.util.ArrayList<String> models = giftId != 0 ? org.telegram.ui.Stars.HudgramLocalGifts.listModelNames(giftId) : new java.util.ArrayList<String>();
        java.util.ArrayList<String> items = new java.util.ArrayList<>();
        items.add("Авто");
        items.add("Вручную...");
        items.addAll(models);
        CharSequence[] arr = items.toArray(new CharSequence[0]);
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Модель")
                .setItems(arr, (d, w) -> {
                    if (w == 0) giveLocalGiftAskBackdrop(selfId, giftIdOrSlug, giftId, "");
                    else if (w == 1) showInputDialog("Модель (имя)", "", InputType.TYPE_CLASS_TEXT, v -> giveLocalGiftAskBackdrop(selfId, giftIdOrSlug, giftId, v));
                    else giveLocalGiftAskBackdrop(selfId, giftIdOrSlug, giftId, items.get(w));
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void giveLocalGiftAskBackdrop(long selfId, String giftIdOrSlug, long giftId, String model) {
        java.util.ArrayList<String> backs = giftId != 0 ? org.telegram.ui.Stars.HudgramLocalGifts.listBackdropNames(giftId) : new java.util.ArrayList<String>();
        java.util.ArrayList<String> items = new java.util.ArrayList<>();
        items.add("Авто");
        items.add("Вручную...");
        items.addAll(backs);
        CharSequence[] arr = items.toArray(new CharSequence[0]);
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Фон / Backdrop")
                .setItems(arr, (d, w) -> {
                    if (w == 0) giveLocalGiftAskPattern(selfId, giftIdOrSlug, giftId, model, "");
                    else if (w == 1) showInputDialog("Фон/backdrop (имя)", "", InputType.TYPE_CLASS_TEXT, v -> giveLocalGiftAskPattern(selfId, giftIdOrSlug, giftId, model, v));
                    else giveLocalGiftAskPattern(selfId, giftIdOrSlug, giftId, model, items.get(w));
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void giveLocalGiftAskPattern(long selfId, String giftIdOrSlug, long giftId, String model, String backdrop) {
        java.util.ArrayList<String> pats = giftId != 0 ? org.telegram.ui.Stars.HudgramLocalGifts.listPatternNames(giftId) : new java.util.ArrayList<String>();
        java.util.ArrayList<String> items = new java.util.ArrayList<>();
        items.add("Авто");
        items.add("Вручную...");
        items.add("Без паттерна");
        items.addAll(pats);
        CharSequence[] arr = items.toArray(new CharSequence[0]);
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Паттерн")
                .setItems(arr, (d, w) -> {
                    String pat;
                    if (w == 0) pat = "";
                    else if (w == 1) { showInputDialog("Паттерн (имя)", "", InputType.TYPE_CLASS_TEXT, v -> giveLocalGiftAskNumber(selfId, giftIdOrSlug, model, backdrop, v)); return; }
                    else if (w == 2) pat = "__none__";
                    else pat = items.get(w);
                    giveLocalGiftAskNumber(selfId, giftIdOrSlug, model, backdrop, pat);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void giveLocalGiftAskNumber(long selfId, String giftIdOrSlug, String model, String backdrop, String pattern) {
        showInputDialog("Номер (любой: 123, -1, Larp)", "1", InputType.TYPE_CLASS_TEXT, num -> {
            String preview = "Подарок: " + giftIdOrSlug
                    + "\nМодель: " + (TextUtils.isEmpty(model) ? "Авто" : model)
                    + "\nФон: " + (TextUtils.isEmpty(backdrop) ? "Авто" : backdrop)
                    + "\nПаттерн: " + ("__none__".equals(pattern) ? "Нет" : (TextUtils.isEmpty(pattern) ? "Авто" : pattern))
                    + "\nНомер: " + num;

            android.widget.LinearLayout ll = new android.widget.LinearLayout(getParentActivity());
            ll.setOrientation(android.widget.LinearLayout.VERTICAL);
            ll.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(12), AndroidUtilities.dp(20), AndroidUtilities.dp(4));

            org.telegram.ui.Components.BackupImageView imageView = new org.telegram.ui.Components.BackupImageView(getParentActivity());
            imageView.setRoundRadius(AndroidUtilities.dp(16));
            try {
                long gid = 0;
                try { gid = Long.parseLong(String.valueOf(giftIdOrSlug).trim()); } catch (Throwable ignore) {}
                if (gid == 0) {
                    org.telegram.ui.Stars.HudgramLocalGifts.GiftDef d = null;
                    // try resolve by slug/title via give result not needed; just search
                    java.util.ArrayList<org.telegram.ui.Stars.HudgramLocalGifts.GiftDef> defs = org.telegram.ui.Stars.HudgramLocalGifts.listGiftDefs();
                    if (defs != null) {
                        for (org.telegram.ui.Stars.HudgramLocalGifts.GiftDef dd : defs) {
                            if (dd != null && (String.valueOf(dd.giftId).equals(String.valueOf(giftIdOrSlug)) || (dd.slug != null && dd.slug.equalsIgnoreCase(String.valueOf(giftIdOrSlug))) || (dd.title != null && dd.title.equalsIgnoreCase(String.valueOf(giftIdOrSlug))))) {
                                gid = dd.giftId; break;
                            }
                        }
                    }
                }
                if (gid != 0) {
                    org.telegram.tgnet.TLRPC.Document doc = org.telegram.ui.Stars.HudgramLocalGifts.getModelPreviewDocument(gid, model);
                    if (doc != null) {
                        org.telegram.messenger.ImageLocation loc = org.telegram.messenger.ImageLocation.getForDocument(doc);
                        imageView.setImage(loc, "120_120", null, null, 0, null);
                    }
                }
            } catch (Throwable ignore) {}
            ll.addView(imageView, new android.widget.LinearLayout.LayoutParams(AndroidUtilities.dp(120), AndroidUtilities.dp(120)));
            android.widget.TextView tv = new android.widget.TextView(getParentActivity());
            tv.setText(preview);
            tv.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            tv.setTextSize(14);
            tv.setPadding(0, AndroidUtilities.dp(10), 0, 0);
            ll.addView(tv);

            new AlertDialog.Builder(getParentActivity())
                    .setTitle("Превью / подтверждение")
                    .setView(ll)
                    .setPositiveButton("Выдать", (dialog, which) -> {
                        String res = org.telegram.ui.Stars.HudgramLocalGifts.giveLocalGift(selfId, giftIdOrSlug, model, backdrop, "__none__".equals(pattern) ? "" : pattern, num);
                        try {
                            org.telegram.ui.Stars.StarsController.getInstance(currentAccount).invalidateProfileGifts(selfId);
                        } catch (Throwable ignore) {}
                        if (res != null && res.startsWith("OK")) {
                            org.telegram.ui.Components.BulletinFactory.of(HudgramSettingsActivity.this).createSimpleBulletin(R.raw.contact_check, res).show();
                        } else {
                            org.telegram.ui.Components.BulletinFactory.of(HudgramSettingsActivity.this).createErrorBulletin(String.valueOf(res));
                        }
                        refresh();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        });
    }

    private void deleteOneLocalGiftDialog() {
        final long selfId = getUserConfig().getClientUserId();
        java.util.ArrayList<String> entries = org.telegram.ui.Stars.HudgramLocalGifts.listLocalGiftEntries(selfId);
        if (entries.isEmpty()) {
            toast("Локальных подарков нет");
            return;
        }
        CharSequence[] arr = entries.toArray(new CharSequence[0]);
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Удалить подарок")
                .setItems(arr, (d, w) -> {
                    String row = entries.get(w);
                    String msgIdKey = row.split("\\|")[0].trim();
                    String res = org.telegram.ui.Stars.HudgramLocalGifts.deleteLocalGiftEntry(selfId, msgIdKey);
                    try { org.telegram.ui.Stars.StarsController.getInstance(currentAccount).invalidateProfileGifts(selfId); } catch (Throwable ignore) {}
                    if ("OK".equals(res)) {
                        org.telegram.ui.Components.BulletinFactory.of(HudgramSettingsActivity.this).createSimpleBulletin(R.raw.contact_check, "Подарок удалён").show();
                    } else {
                        org.telegram.ui.Components.BulletinFactory.of(HudgramSettingsActivity.this).createErrorBulletin(String.valueOf(res));
                    }
                    refresh();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void clearLocalGiftsDb() {
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Очистить локальную базу подарков")
                .setMessage("Удалить локальный реестр подарков, состояния апгрейда/крафта/закрепов и кэш? Это не затронет Telegram-аккаунт.")
                .setPositiveButton("Очистить", (d, w) -> {
                    try {
                        org.telegram.ui.Stars.HudgramLocalGifts.clearLocalData(false);
                        org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Локальная база подарков очищена").show();
                    } catch (Throwable e) {
                        org.telegram.ui.Components.BulletinFactory.of(this).createErrorBulletin("Ошибка очистки");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void createLocalHgAccount() {
        try {
            org.telegram.messenger.UserConfig uc = getUserConfig();
            if (uc == null) { toast("Нет UserConfig"); return; }
            org.telegram.tgnet.TLRPC.User u = uc.getCurrentUser();
            if (u == null) {
                u = new org.telegram.tgnet.TLRPC.TL_user();
                u.id = 700000000L + (System.currentTimeMillis() % 1000000L);
                u.first_name = "Hudgram";
                u.last_name = "Local";
                u.username = "hudgram_local";
                u.phone = "70000000000";
                u.mutual_contact = true;
                u.contact = true;
            }
            uc.setCurrentUser(u);
            uc.saveConfig(true);
            org.telegram.messenger.MessagesController.getInstance(currentAccount).putUser(u, false);
            toast("Локальный HG аккаунт включён: " + u.first_name);
            refresh();
        } catch (Throwable e) {
            toast("Ошибка: " + e.getMessage());
        }
    }

    private void clearAllHudgramLocalData() {
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Очистить локальные данные Hudgram")
                .setMessage("Удалить подарки, локальные статусы/состояния и локальные настройки Hudgram (включая локальный emoji-status)?")
                .setPositiveButton("Очистить всё", (d, w) -> {
                    try {
                        org.telegram.ui.Stars.HudgramLocalGifts.clearLocalData(true);
                        org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, "Локальные данные Hudgram очищены").show();
                        refresh();
                    } catch (Throwable e) {
                        org.telegram.ui.Components.BulletinFactory.of(this).createErrorBulletin("Ошибка очистки");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onStorageAccessRow() {
        if (HudgramLocalGifts.hasAllFilesAccess()) {
            refresh();
            toast("Доступ уже разрешён");
        } else {
            Activity activity = getParentActivity();
            if (activity != null) {
                toast("Включите «Разрешить управление всеми файлами» для Hudgram");
                HudgramLocalGifts.requestGiftArchiveAccess(activity);
            }
        }
    }

    private void onArchiveRow() {
        if (!HudgramLocalGifts.hasAllFilesAccess()) {
            onStorageAccessRow();
            return;
        }
        refresh();
        if (HudgramLocalGifts.isGiftArchiveAvailable()) {
            toast("Архив найден: " + HudgramLocalGifts.getGiftArchiveFolderCount() + " папок");
        } else {
            toast("all-tgs.zip не найден в Download");
        }
    }

    private void toggleProfileV2() {
        Context context = getContext();
        if (context == null) return;
        boolean enabled = !isProfileV2Enabled(context);
        setProfileV2Enabled(context, enabled);
        toast(enabled ? "Флаг Profile v2 включён" : "Флаг Profile v2 выключен");
        refresh();
    }

    private void openProfileV2Preview() {
        try {
            long selfId = getUserConfig().getClientUserId();
            presentFragment(ProfileActivity2.of(selfId));
        } catch (Throwable t) {
            toast("Не удалось открыть Profile v2: " + t.getMessage());
        }
    }

    private void setVisualPhoneNumber() {
        final Context context = getContext();
        if (context == null) return;
        org.telegram.tgnet.TLRPC.User self = getUserConfig().getCurrentUser();
        String current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("hudgram_visual_phone", "");
        if (TextUtils.isEmpty(current) && self != null && self.phone != null) current = "+" + self.phone;
        showInputDialog("Номер (визуально, любой формат)", current, InputType.TYPE_CLASS_TEXT, value -> {
            String phone = value == null ? "" : value.trim();
            // no limits: allow any format (+x, +1, digits only, letters, etc.)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("hudgram_visual_phone", phone).apply();
            try {
                if (TextUtils.isEmpty(phone)) {
                    org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
                    if (user != null) {
                        user.phone = "";
                        getMessagesController().putUser(user, true, true);
                        getUserConfig().saveConfig(true);
                    }
                } else {
                    applyLocalProfileOverrides();
                }
                getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
                toast(TextUtils.isEmpty(phone) ? "Локальный номер очищен" : ("Номер (визуально): " + phone));
                refresh();
            } catch (Throwable t) {
                toast("Ошибка: " + t.getMessage());
            }
        });
    }

    private void openChangeNumber() {
        try {
            presentFragment(new ActionIntroActivity(ActionIntroActivity.ACTION_TYPE_CHANGE_PHONE_NUMBER));
        } catch (Throwable t) {
            toast("Не удалось открыть смену номера: " + t.getMessage());
        }
    }

    private void toggleSelfFlag(String prefKey, String field) {
        final Context context = getContext();
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean enabled = !sp.getBoolean(prefKey, false);
        sp.edit().putBoolean(prefKey, enabled).apply();
        try {
            org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
            if (user != null) {
                if ("verified".equals(field)) user.verified = enabled;
                if ("premium".equals(field)) user.premium = enabled;
                getMessagesController().putUser(user, true);
                getUserConfig().saveConfig(true);
            }
        } catch (Throwable ignore) {}
        toast((enabled ? "Включено: " : "Выключено: ") + prefKey);
        refresh();
    }

    private void setVerificationMode(String mode) {
        final Context context = getContext();
        if (context == null) return;
        if ("off".equals(mode)) {
            applyVerificationMode(mode, 0);
            return;
        }
        // For exact look: allow setting custom emoji status document id (collectible/status icon before name).
        String current = String.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("hudgram_verification_emoji_" + mode, 0));
        showInputDialog("ID эмодзи-статуса для " + mode + " (0 = без)", current, InputType.TYPE_CLASS_NUMBER, value -> {
            long docId = 0;
            try { docId = Long.parseLong(value.trim()); } catch (Throwable ignore) {}
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("hudgram_verification_emoji_" + mode, docId).apply();
            applyVerificationMode(mode, docId);
        });
    }

    private void applyVerificationMode(String mode, long emojiDocumentId) {
        final Context context = getContext();
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString("hudgram_verification_mode", mode).apply();
        try {
            org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
            if (user != null) {
                if ("off".equals(mode)) {
                    user.verified = false;
                    user.flags &= ~(1 << 17);
                    user.emoji_status = new org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty();
                } else {
                    user.verified = true;
                    user.flags |= (1 << 17);
                    user.premium = true;
                    user.flags |= (1 << 28);
                    if (emojiDocumentId != 0) {
                        org.telegram.tgnet.TLRPC.TL_emojiStatus status = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
                        status.document_id = emojiDocumentId;
                        status.flags |= 1;
                        status.until = 0;
                        user.emoji_status = status;
                        user.flags |= (1 << 30);
                    }
                    org.telegram.messenger.LocalConfig.applyLocalProfileOverrides(context, user);
                }
                getMessagesController().putUser(user, true);
                getUserConfig().saveConfig(true);
                getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
            }
        } catch (Throwable ignore) {}
        toast("Верификация: " + mode);
        refresh();
    }

    private void openMyProfile() {
        try {
            long selfId = getUserConfig().getClientUserId();
            android.os.Bundle args = new android.os.Bundle();
            args.putLong("user_id", selfId);
            args.putBoolean("my_profile", true);
            presentFragment(new ProfileActivity(args));
        } catch (Throwable t) {
            toast("Не удалось открыть профиль: " + t.getMessage());
        }
    }

    private static java.util.ArrayList<String> parseHudgramUsernames(String raw) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (TextUtils.isEmpty(raw)) return out;
        String[] parts = raw.split("[,\\s;]+");
        for (int i = 0; i < parts.length; i++) {
            String name = parts[i] == null ? "" : parts[i].trim();
            while (name.startsWith("@")) name = name.substring(1);
            if (!TextUtils.isEmpty(name) && !out.contains(name)) out.add(name);
        }
        return out;
    }

    private void setLocalUsername() {
        final Context context = getContext();
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String currentPrimary = sp.getString("hudgram_local_username", "");
        String currentExtra = sp.getString("hudgram_extra_usernames", "");
        String initial = currentPrimary;
        if (!TextUtils.isEmpty(currentExtra)) {
            initial = TextUtils.isEmpty(initial) ? currentExtra : (initial + ", " + currentExtra);
        }
        showInputDialog("Usernameы (до 36, через запятую). Первый = основной. Чтобы сменить основной — поставь новый первым.", initial, InputType.TYPE_CLASS_TEXT, value -> {
            java.util.ArrayList<String> names = parseHudgramUsernames(value);
            String oldPrimary = sp.getString("hudgram_local_username", "");
            // If old primary is still present, keep it first to avoid accidental main-username change when adding more.
            if (!TextUtils.isEmpty(oldPrimary) && names.contains(oldPrimary) && !oldPrimary.equals(names.get(0))) {
                names.remove(oldPrimary);
                names.add(0, oldPrimary);
            }
            // If old primary was intentionally removed, respect entered order (new first = new main).
            if (names.size() > 36) {
                names = new java.util.ArrayList<String>(names.subList(0, 36));
            }
            String primary = names.isEmpty() ? "" : names.get(0);
            StringBuilder extra = new StringBuilder();
            for (int i = 1; i < names.size(); i++) {
                if (extra.length() > 0) extra.append(',');
                extra.append(names.get(i));
            }
            try {
                sp.edit()
                        .putString("hudgram_local_username", primary)
                        .putString("hudgram_extra_usernames", extra.toString())
                        .apply();
                org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
                if (user != null) {
                    org.telegram.messenger.LocalConfig.applyLocalProfileOverrides(context, user);
                    getMessagesController().putUser(user, true, true);
                    getUserConfig().saveConfig(true);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
                }
                toast(names.isEmpty() ? "Локальные username очищены" : ("Usernameы: " + TextUtils.join(", @", names)));
                refresh();
            } catch (Throwable t) {
                toast("Ошибка: " + t.getMessage());
            }
        });
    }

    private void grantNftUsername() {
        final Context context = getContext();
        if (context == null) return;
        showInputDialog("NFT username (без @)", "", InputType.TYPE_CLASS_TEXT, value -> {
            String username = value == null ? "" : value.trim().replace("@", "");
            if (TextUtils.isEmpty(username)) {
                toast("Пустой username");
                return;
            }
            showInputDialog("Цена в GRAM (граммах)", "1000", InputType.TYPE_CLASS_NUMBER, priceStr -> {
                long price = 1000;
                try { price = Long.parseLong(priceStr.trim()); } catch (Throwable ignore) {}
                SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                sp.edit()
                        .putString("hudgram_nft_username", username)
                        .putLong("hudgram_nft_username_price", price)
                        .putBoolean("hudgram_nft_username_owned", true)
                        .apply();
                try {
                    applyLocalProfileOverrides();
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
                } catch (Throwable ignore) {}
                toast("NFT username @" + username + " · " + price + " GRAM (локально)");
                refresh();
            });
        });
    }

    private void showPluginsInfo() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourceProvider);
        builder.setTitle("Плагины exteraGram");
        builder.setMessage("Загрузчик плагинов exteraGram пока не перенесён.\n\n" +
                "Это отдельная крупная интеграция (Python/Chaquopy, hook-API, загрузка .py-плагинов и правки UI). " +
                "В этой сборке сначала закрепляем: подарки из all-tgs.zip, скрытые настройки и тестовый Profile v2.");
        builder.setPositiveButton("OK", null);
        showDialog(builder.create());
    }

    private void showInputDialog(String title, String initial, int inputType, TextCallback callback) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        final EditText editText = new EditText(activity);
        editText.setSingleLine(true);
        editText.setInputType(inputType);
        editText.setText(initial == null ? "" : initial);
        if (!TextUtils.isEmpty(initial)) editText.setSelection(editText.length());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        editText.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider));
        editText.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourceProvider));
        editText.setBackground(null);
        FrameLayout container = new FrameLayout(activity);
        int pad = AndroidUtilities.dp(21);
        container.setPadding(pad, AndroidUtilities.dp(8), pad, 0);
        container.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, resourceProvider);
        builder.setTitle(title);
        builder.setView(container);
        builder.setPositiveButton("Сохранить", (dialog, which) -> callback.onText(editText.getText().toString()));
        builder.setNegativeButton("Отмена", null);
        AlertDialog dialog = builder.create();
        dialog.show();
        editText.requestFocus();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
    }

    private void toast(String text) {
        try {
            Activity activity = getParentActivity();
            if (activity != null) {
                Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignore) {}
    }
}
