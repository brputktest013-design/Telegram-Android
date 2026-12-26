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

    @Override
    public static void applyLocalProfileOverrides(org.telegram.messenger.BaseController c) {
        try {
            android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
            if (ctx == null || c == null) return;
            android.content.SharedPreferences sp = ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE);
            org.telegram.tgnet.TLRPC.User user = c.getUserConfig().getCurrentUser();
            if (user == null) return;
            boolean changed = false;

            String phone = sp.getString("hudgram_visual_phone", "");
            if (!android.text.TextUtils.isEmpty(phone)) {
                String raw = phone.startsWith("+") ? phone.substring(1) : phone;
                if (!raw.equals(user.phone)) { user.phone = raw; changed = true; }
            }

            String username = sp.getString("hudgram_local_username", "");
            if (!android.text.TextUtils.isEmpty(username)) {
                if (!username.equals(user.username)) { user.username = username; changed = true; }
                if (user.usernames == null) user.usernames = new java.util.ArrayList<>();
                boolean has = false;
                for (int i = 0; i < user.usernames.size(); i++) {
                    org.telegram.tgnet.TLRPC.TL_username u = user.usernames.get(i);
                    if (u != null && username.equals(u.username)) { has = true; u.active = true; }
                }
                if (!has) {
                    org.telegram.tgnet.TLRPC.TL_username u = new org.telegram.tgnet.TLRPC.TL_username();
                    u.username = username;
                    u.active = true;
                    u.editable = true;
                    user.usernames.clear();
                    user.usernames.add(u);
                    changed = true;
                }
            }

            String vmode = sp.getString("hudgram_verification_mode", "off");
            if (!"off".equals(vmode)) {
                if (!user.verified) { user.verified = true; changed = true; }
                if (("major".equals(vmode) || "hold".equals(vmode)) && !user.premium) { user.premium = true; changed = true; }
            }

            if (changed) {
                c.getMessagesController().putUser(user, true);
                c.getUserConfig().saveConfig(true);
            }
        } catch (Throwable ignore) {}
    }

    public View createView(Context context) {
        applyLocalProfileOverrides(this);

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
        addRow(context, "Доступ ко всем файлам", v -> onStorageAccessRow());
        addRow(context, "Архив моделей all-tgs.zip", v -> onArchiveRow());
        archiveInfo = addInfo(context, "");
        addInfo(context, "Модели апгрейдов читаются из Download/all-tgs.zip напрямую. Апгрейд доступен только при наличии реальной модели подарка — базовая модель больше не используется. На Android 11+ нужно выдать приложению доступ «Ко всем файлам».");

        addHeader(context, "ИНТЕРФЕЙС");
        addRow(context, "Профиль v2 (эксперимент)", v -> toggleProfileV2());
        addRow(context, "Открыть профиль v2 (тест)", v -> openProfileV2Preview());
        addInfo(context, "Профиль v2 сейчас в тестовом режиме: открывается отдельным экраном-превью. Основной профиль не заменяется автоматически, чтобы не ломать совместимость.");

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
        setRowValue("setusername", "открыть");
        setRowValue("nftusername", TextUtils.isEmpty(nft) ? "не задан" : ("@" + nft + " · " + nftPrice + " ⭐"));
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
            // no limits: allow +x ... +xxxxxxxx etc, keep as-is visually
            String raw = phone.startsWith("+") ? phone.substring(1) : phone;
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("hudgram_visual_phone", phone).apply();
            try {
                org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
                if (user != null) {
                    user.phone = raw;
                    getMessagesController().putUser(user, true);
                    getUserConfig().saveConfig(true);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
                }
                toast("Номер (визуально): " + phone);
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
                    user.emoji_status = new org.telegram.tgnet.TLRPC.TL_emojiStatusEmpty();
                } else {
                    user.verified = true;
                    user.premium = true;
                    if (emojiDocumentId != 0) {
                        org.telegram.tgnet.TLRPC.TL_emojiStatus status = new org.telegram.tgnet.TLRPC.TL_emojiStatus();
                        status.document_id = emojiDocumentId;
                        status.flags |= 1;
                        status.until = 0;
                        user.emoji_status = status;
                    }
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

    private void setLocalUsername() {
        final Context context = getContext();
        if (context == null) return;
        org.telegram.tgnet.TLRPC.User self = getUserConfig().getCurrentUser();
        String current = self != null && self.username != null ? self.username : "";
        showInputDialog("Username (без @)", current, InputType.TYPE_CLASS_TEXT, value -> {
            String username = value == null ? "" : value.trim().replace("@", "");
            try {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("hudgram_local_username", username).apply();
                org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
                if (user != null) {
                    user.username = username;
                    if (user.usernames == null) user.usernames = new java.util.ArrayList<>();
                    user.usernames.clear();
                    if (!TextUtils.isEmpty(username)) {
                        org.telegram.tgnet.TLRPC.TL_username u = new org.telegram.tgnet.TLRPC.TL_username();
                        u.username = username;
                        u.active = true;
                        u.editable = true;
                        user.usernames.add(u);
                    }
                    getMessagesController().putUser(user, true);
                    getUserConfig().saveConfig(true);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_NAME);
                    getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.mainUserInfoChanged);
                }
                toast(TextUtils.isEmpty(username) ? "Username очищен" : "Username @" + username + " установлен (локально)");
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
            showInputDialog("Цена в граммах (stars)", "1000", InputType.TYPE_CLASS_NUMBER, priceStr -> {
                long price = 1000;
                try { price = Long.parseLong(priceStr.trim()); } catch (Throwable ignore) {}
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString("hudgram_nft_username", username)
                        .putLong("hudgram_nft_username_price", price)
                        .putString("hudgram_local_username", username)
                        .apply();
                try {
                    org.telegram.tgnet.TLRPC.User user = getUserConfig().getCurrentUser();
                    if (user != null) {
                        user.username = username;
                        user.usernames = new java.util.ArrayList<>();
                        org.telegram.tgnet.TLRPC.TL_username u = new org.telegram.tgnet.TLRPC.TL_username();
                        u.username = username;
                        u.active = true;
                        u.editable = true;
                        user.usernames.add(u);
                        getMessagesController().putUser(user, true);
                        getUserConfig().saveConfig(true);
                    }
                } catch (Throwable ignore) {}
                toast("NFT username @" + username + " · " + price + " ⭐ (локально)");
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
