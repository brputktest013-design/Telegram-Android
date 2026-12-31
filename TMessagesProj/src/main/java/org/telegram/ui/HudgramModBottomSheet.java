package org.telegram.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.List;

public class HudgramModBottomSheet extends BottomSheet {

    private static final int PAGE_MAIN = 0;
    private static final int PAGE_CATEGORY = 1;
    private static final int PAGE_SETTING = 2;

    private static final String CAT_LOOK = "look";
    private static final String CAT_PROFILE = "profile";
    private static final String CAT_TEXT = "text";
    private static final String CAT_DIAG = "diag";
    private static final String CAT_CAPSULE = "capsule";
    private static final String CAT_HIDE = "hide";

    private static class Setting {
        final String key, title, sub, category;
        final String[] labels, values, desc;
        final boolean isStyle;

        Setting(String key, String title, String sub, String category, String[] labels, String[] values, String[] desc, boolean isStyle) {
            this.key = key;
            this.title = title;
            this.sub = sub;
            this.category = category;
            this.labels = labels;
            this.values = values;
            this.desc = desc;
            this.isStyle = isStyle;
        }
    }

    private static final List<Setting> SETTINGS = new ArrayList<>();
    static {
        SETTINGS.add(new Setting("hudgram_ui_style", "Стиль интерфейса", "Оформление всего Telegram", CAT_LOOK,
                new String[]{"Material 3", "Liquid Glass", "Nothing UI", "WSN", "Telegram (стандарт)"},
                new String[]{"m3", "liquid", "nothing", "wsn", "telegram"},
                new String[]{"Material You: скруглённые формы", "Стекло, блики и размытие", "Монохром и дот-матрица", "Красный акцент, тёмная тема", "Стандартное оформление Telegram"}, true));
        SETTINGS.add(new Setting("hudgram_accent", "Акцентный цвет", "Цвет акцентов всего интерфейса", CAT_LOOK,
                new String[]{"Как в стиле", "Фиолетовый", "Синий", "Зелёный", "Розовый", "Оранжевый", "Красный", "Бирюзовый", "Золотой"},
                new String[]{"default", "#FFB388FF", "#FF64B5F6", "#FF69F0AE", "#FFF472B6", "#FFFF9800", "#FFFF5252", "#FF26C6DA", "#FFFFD54F"},
                new String[]{"Акцент из выбранного стиля", "Мягкий фиолетовый", "Синий", "Зелёный", "Розовый", "Оранжевый", "Красный", "Бирюзовый", "Золотой"}, false));
        SETTINGS.add(new Setting("hudgram_blur", "Сила размытия", "Размытие фона и панелей", CAT_LOOK,
                new String[]{"Выкл", "Низкая", "Средняя", "Высокая"},
                new String[]{"0", "8", "16", "28"}, null, false));
        SETTINGS.add(new Setting("hudgram_anim_speed", "Скорость анимаций", "Скорость переходов в интерфейсе", CAT_LOOK,
                new String[]{"0.5x", "1x", "1.5x", "2x"},
                new String[]{"0.5", "1", "1.5", "2"}, null, false));
        SETTINGS.add(new Setting("hudgram_button_shape", "Форма кнопок", "Форма одиночных кнопок по всему приложению", CAT_LOOK,
                new String[]{"Как в стиле", "Круглые", "Пилюля", "Квадратные", "Сердце"},
                new String[]{"default", "round", "pill", "square", "heart"},
                new String[]{"По выбранному стилю", "Сильное скругление", "Максимально круглые", "Более прямые углы", "Форма сердечка (где подходит)"}, false));
        SETTINGS.add(new Setting("hudgram_dock_style", "Нижняя панель", "Форма нижнего дока (Чаты/Контакты/Настройки)", CAT_LOOK,
                new String[]{"Как в стиле", "Пилюля", "Плоская", "Скруглённая", "Компактная"},
                new String[]{"default", "pill", "flat", "rounded", "compact"},
                new String[]{"По выбранному стилю", "Плавающая пилюля", "Без скругления", "Большие скругления", "Компактнее и ниже"}, false));

        SETTINGS.add(new Setting("hudgram_name_color", "Цвет ника", "Цвет имени в профиле", CAT_PROFILE,
                new String[]{"Красный", "Белый", "Синий", "Фиолетовый", "Зелёный", "Золотой"},
                new String[]{"#FFE53935", "#FFFFFFFF", "#FF64B5F6", "#FFB388FF", "#FF69F0AE", "#FFFFD54F"}, null, false));
        SETTINGS.add(new Setting("hudgram_avatar_glow", "Свечение аватарки", "Цвет и мягкое свечение аватара", CAT_PROFILE,
                new String[]{"Выкл", "Мягкое", "Среднее", "Сильное"},
                new String[]{"0", "8", "16", "28"}, null, false));
        SETTINGS.add(new Setting("hudgram_avatar_frame", "Рамка аватарки", "Рамка вокруг аватаров", CAT_PROFILE,
                new String[]{"Выкл", "Стекло", "Аврора", "Звёзды", "Золото"},
                new String[]{"none", "glass", "aurora", "stars", "gold"},
                new String[]{"Без рамки", "Прозрачное стекло с бликом", "Переливающееся северное сияние", "Тёмное небо со звёздами", "Металлическое золото"}, false));

        SETTINGS.add(new Setting("hudgram_font", "Шрифт", "Шрифт всего интерфейса", CAT_TEXT,
                new String[]{"Системный", "Roboto", "Serif", "Mono", "Свой (.ttf)"},
                new String[]{"system", "roboto", "serif", "mono", "custom"}, null, false));
        SETTINGS.add(new Setting("hudgram_show_username", "Юзернейм в чатах", "Показывать @username в шапке чата и списке чатов", CAT_TEXT,
                new String[]{"Выкл", "Вкл"},
                new String[]{"0", "1"}, null, false));

        SETTINGS.add(new Setting("hudgram_capsule_show", "Показывать капсулу", "Капсула статуса в профиле", CAT_CAPSULE,
                new String[]{"Выкл", "Вкл"},
                new String[]{"0", "1"}, null, false));
        SETTINGS.add(new Setting("hudgram_capsule_text", "Текст капсулы", "Свой текст (пусто — из списка ролей)", CAT_CAPSULE,
                null, null, null, false));
        SETTINGS.add(new Setting("hudgram_capsule_icon", "Значок", "Символ перед текстом", CAT_CAPSULE,
                new String[]{"✦ Звезда", "◆ Ромб", "♛ Корона", "◈ Сияние", "★ Звезда 2", "● Точка", "Без значка"},
                new String[]{"✦", "◆", "♛", "◈", "★", "●", ""}, null, false));
        SETTINGS.add(new Setting("hudgram_capsule_style", "Стиль капсулы", "Фон и обводка", CAT_CAPSULE,
                new String[]{"Стекло", "Аврора", "Золото", "Матовый"},
                new String[]{"glass", "aurora", "gold", "matte"},
                new String[]{"Прозрачное стекло с бликом", "Переливающийся градиент", "Золотой градиент", "Строгая матовая"}, false));
        SETTINGS.add(new Setting("hudgram_capsule_color", "Цвет капсулы", "Авто — акцент текущего стиля", CAT_CAPSULE,
                new String[]{"Авто", "Фиолетовый", "Синий", "Розовый", "Золотой", "Зелёный", "Красный", "Белый"},
                new String[]{"auto", "#FFB388FF", "#FF64B5F6", "#FFF472B6", "#FFFFD54F", "#FF69F0AE", "#FFFF5252", "#FFFFFFFF"},
                null, false));
        SETTINGS.add(new Setting("hudgram_capsule_glow", "Свечение капсулы", "Мягкое свечение вокруг", CAT_CAPSULE,
                new String[]{"Выкл", "Мягкое", "Сильное"},
                new String[]{"0", "8", "18"}, null, false));
        SETTINGS.add(new Setting("hudgram_capsule_size", "Размер текста", "Размер текста капсулы", CAT_CAPSULE,
                new String[]{"Маленький", "Средний", "Большой"},
                new String[]{"11", "12.5", "14"}, null, false));
        SETTINGS.add(new Setting("hudgram_capsule_pulse", "Пульсация", "Плавная анимация капсулы", CAT_CAPSULE,
                new String[]{"Выкл", "Вкл"},
                new String[]{"0", "1"}, null, false));

        SETTINGS.add(new Setting("hudgram_hide_profile_buttons", "Кнопки действий", "Скрыть кнопки «Сообщение», «Звонок» и др.", CAT_HIDE,
                new String[]{"Показать", "Скрыть"},
                new String[]{"0", "1"}, null, false));
        SETTINGS.add(new Setting("hudgram_hide_profile_phone", "Телефон", "Скрыть строку с номером телефона", CAT_HIDE,
                new String[]{"Показать", "Скрыть"},
                new String[]{"0", "1"}, null, false));
        SETTINGS.add(new Setting("hudgram_hide_profile_username", "Юзернейм в профиле", "Скрыть строку @username в профиле", CAT_HIDE,
                new String[]{"Показать", "Скрыть"},
                new String[]{"0", "1"}, null, false));
        SETTINGS.add(new Setting("hudgram_hide_profile_extra", "Доп. информация", "Скрыть день рождения, график и адрес", CAT_HIDE,
                new String[]{"Показать", "Скрыть"},
                new String[]{"0", "1"}, null, false));
    }

    private final BaseFragment fragment;
    private final LinearLayout content;
    private final ScrollView scroll;
    private final TextView headerTitle;
    private final TextView leftBtn;
    private final LinearLayout searchWrap;
    private final EditText searchEdit;
    private final WaveView wave;

    private final List<View> animItems = new ArrayList<>();

    private int page = PAGE_MAIN;
    private String catId;
    private Setting setting;
    private String query = "";
    private boolean ignoreSearch;

    public HudgramModBottomSheet(BaseFragment fragment) {
        super(fragment.getParentActivity(), false);
        this.fragment = fragment;
        Context context = fragment.getParentActivity();
        fixNavigationBar(HudgramMod.bgColor());
        this.useBackgroundTopPadding = false;

        FrameLayout root = new FrameLayout(context);

        LinearLayout main = new LinearLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = (int) (AndroidUtilities.displaySize.y * 0.88f);
                int minH = AndroidUtilities.dp(420);
                if (maxH < minH) maxH = minH;
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
                int h = getMeasuredHeight();
                if (h < minH) h = Math.min(minH, maxH);
                if (h > maxH) h = maxH;
                setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h);
            }
        };
        main.setOrientation(LinearLayout.VERTICAL);
        root.addView(main, new FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        // ===== Header =====
        FrameLayout header = new FrameLayout(context);
        header.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(6));
        leftBtn = new TextView(context);
        leftBtn.setGravity(Gravity.CENTER);
        leftBtn.setTypeface(AndroidUtilities.bold());
        leftBtn.setIncludeFontPadding(false);
        leftBtn.setOnClickListener(v -> {
            if (page == PAGE_MAIN) {
                dismiss();
            } else {
                goBack();
            }
        });
        header.addView(leftBtn, LayoutHelper.createFrame(42, 42, Gravity.CENTER_VERTICAL | Gravity.LEFT));

        headerTitle = new TextView(context);
        headerTitle.setGravity(Gravity.CENTER);
        headerTitle.setTextSize(19);
        headerTitle.setSingleLine(true);
        headerTitle.setEllipsize(TextUtils.TruncateAt.END);
        headerTitle.setShadowLayer(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(2), 0x66000000);
        header.addView(headerTitle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 52, 0, 52, 0));
        main.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // ===== Search =====
        searchWrap = new LinearLayout(context);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
        View searchIcon = new SearchIconView(context);
        searchWrap.addView(searchIcon, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));
        searchEdit = new EditText(context);
        searchEdit.setBackground(null);
        searchEdit.setSingleLine(true);
        searchEdit.setTextSize(15);
        searchEdit.setHint("Поиск по настройкам");
        searchEdit.setPadding(0, 0, 0, 0);
        searchEdit.setIncludeFontPadding(false);
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (ignoreSearch) return;
                query = s == null ? "" : s.toString();
                if (page != PAGE_MAIN) {
                    page = PAGE_MAIN;
                    catId = null;
                    setting = null;
                }
                applyChrome();
                rebuild(false);
            }
        });
        searchWrap.addView(searchEdit, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, Gravity.CENTER_VERTICAL));
        main.addView(searchWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 46, Gravity.CENTER_HORIZONTAL, 14, 4, 14, 6));

        // ===== Content =====
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(2), AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        scroll.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
        main.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        // ===== Bottom wave decoration =====
        wave = new WaveView(context);
        main.addView(wave, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 22));

        setCustomView(root);

        applyChrome();
        rebuild(true);
    }

    @Override
    public void show() {
        super.show();
        applyBackdrop();
        AndroidUtilities.runOnUIThread(this::applyBackdrop, 60);
    }

    private void applyBackdrop() {
        try {
            if (containerView != null) {
                containerView.setBackground(new BackdropDrawable(28));
                containerView.setPadding(0, 0, 0, 0);
            }
        } catch (Throwable ignore) {}
    }

    private int dp(float v) {
        return AndroidUtilities.dp(v);
    }

    private static int alpha(int color, float a) {
        int ia = Math.max(0, Math.min(255, (int) (255 * a)));
        return (color & 0x00FFFFFF) | (ia << 24);
    }

    private Typeface tf(boolean bold) {
        try {
            if (HudgramMod.isNothing()) {
                return Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
            }
            Typeface custom = HudgramMod.typeface();
            if (custom != null) {
                return Typeface.create(custom, bold ? Typeface.BOLD : Typeface.NORMAL);
            }
        } catch (Throwable ignore) {}
        return bold ? AndroidUtilities.bold() : Typeface.DEFAULT;
    }

    private String versionString() {
        try {
            String v = BuildVars.BUILD_VERSION_STRING;
            if (v != null && !v.isEmpty()) return v;
        } catch (Throwable ignore) {}
        return "Hudgram";
    }

    // ===== tokens =====
    private int surfaceFill() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0xFF211F26;
            case "liquid": return 0x26FFFFFF;
            case "nothing": return 0xFF1B1B1D;
            case "wsn": return 0xFF1A1010;
            default: return Theme.getColor(Theme.key_windowBackgroundWhite);
        }
    }

    private int surfaceStroke() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0x24FFFFFF;
            case "liquid": return 0x59FFFFFF;
            case "nothing": return 0x26FFFFFF;
            case "wsn": return 0x33FF8A80;
            default: return Theme.getColor(Theme.key_divider);
        }
    }

    private int selectedFill() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0xFF4F378B;
            case "liquid": return 0x4DFFFFFF;
            case "nothing": return 0xFFD71921;
            case "wsn": return 0xFF3A1515;
            default: return alpha(Theme.getColor(Theme.key_featuredStickers_addButton), 0.18f);
        }
    }

    private int selectedStroke() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0x66D0BCFF;
            case "liquid": return 0x99FFFFFF;
            case "nothing": return 0x66FFFFFF;
            case "wsn": return 0x99EF5350;
            default: return alpha(Theme.getColor(Theme.key_featuredStickers_addButton), 0.6f);
        }
    }

    private int rippleColor() {
        if ("nothing".equals(HudgramMod.uiStyle())) return 0x33FFFFFF;
        return alpha(HudgramMod.accentColor(), 0.22f);
    }

    private Drawable roundBg(int radiusDp, int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fill);
        if (stroke != 0) gd.setStroke(Math.max(1, dp(1)), stroke);
        return gd;
    }

    private Drawable selectableBg(int radiusDp, int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fill);
        if (stroke != 0) gd.setStroke(Math.max(1, dp(1)), stroke);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor()), gd, null);
    }

    private int iconColorA() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0xFFEADDFF;
            case "liquid": return 0xFFE0F7FF;
            case "nothing": return 0xFFFFFFFF;
            case "wsn": return 0xFFFF8A80;
            default: return HudgramMod.accentColor();
        }
    }

    private int iconColorB() {
        switch (HudgramMod.uiStyle()) {
            case "m3": return 0xFF7C5CFA;
            case "liquid": return 0xFF9B6BFF;
            case "nothing": return 0xFFD71921;
            case "wsn": return 0xFFD71921;
            default: return alpha(HudgramMod.accentColor(), 0.75f);
        }
    }

    // ===== state / navigation =====
    private String headerTitleText() {
        if (page == PAGE_SETTING && setting != null) return setting.title;
        if (page == PAGE_CATEGORY) return catTitle(catId);
        return "Настройки мода";
    }

    private void scrollTop() {
        try { scroll.scrollTo(0, 0); } catch (Throwable ignore) {}
    }

    private void goBack() {
        if (page == PAGE_SETTING) {
            page = PAGE_CATEGORY;
            setting = null;
            scrollTop();
            applyChrome();
            rebuild(true);
        } else if (page == PAGE_CATEGORY) {
            if (CAT_CAPSULE.equals(catId) || CAT_HIDE.equals(catId)) {
                catId = CAT_PROFILE;
            } else {
                page = PAGE_MAIN;
                catId = null;
            }
            scrollTop();
            applyChrome();
            rebuild(true);
        } else {
            dismiss();
        }
    }

    private void openCategory(String id) {
        page = PAGE_CATEGORY;
        catId = id;
        setting = null;
        scrollTop();
        applyChrome();
        rebuild(true);
    }

    private void openSetting(Setting s) {
        page = PAGE_SETTING;
        setting = s;
        catId = s.category;
        scrollTop();
        applyChrome();
        rebuild(true);
    }

    private void applyChrome() {
        try {
            if (containerView != null) containerView.setBackground(new BackdropDrawable(28));
        } catch (Throwable ignore) {}
        leftBtn.setText(page == PAGE_MAIN ? "✕" : "‹");
        leftBtn.setTextSize(page == PAGE_MAIN ? 17 : 27);
        leftBtn.setTextColor(0xFF1B1030);
        // soft camera-like white glass circle
        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xF2FFFFFF, 0xCCFFFFFF});
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(Math.max(1, dp(1)), 0x99FFFFFF);
        leftBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), circle, null));

        headerTitle.setTextColor(HudgramMod.mainTextColor());
        headerTitle.setTypeface(tf(true));
        headerTitle.setText(headerTitleText());

        searchWrap.setBackground(roundBg(24, surfaceFill(), surfaceStroke()));
        searchEdit.setTextColor(HudgramMod.mainTextColor());
        searchEdit.setHintTextColor(alpha(HudgramMod.subTextColor(), 0.75f));
        searchEdit.setTypeface(tf(false));
        searchWrap.setVisibility(page == PAGE_MAIN ? View.VISIBLE : View.GONE);
        if (page != PAGE_MAIN && !TextUtils.isEmpty(query)) {
            ignoreSearch = true;
            searchEdit.setText("");
            query = "";
            ignoreSearch = false;
        }
        wave.invalidate();
    }

    private void rebuild(boolean animate) {
        content.removeAllViews();
        animItems.clear();
        Context c = getContext();
        if (c == null) return;
        if (page == PAGE_MAIN) {
            if (!TextUtils.isEmpty(query)) buildSearch(c, animate);
            else buildMain(c, animate);
        } else if (page == PAGE_CATEGORY) {
            if (CAT_DIAG.equals(catId)) buildDiag(c, animate);
            else buildCategory(c, animate);
        } else if (page == PAGE_SETTING && setting != null) {
            buildSetting(c, animate);
        }
        if (animate) {
            content.post(this::playEntrance);
        } else {
            for (View v : animItems) {
                v.setAlpha(1f);
                v.setTranslationY(0f);
            }
        }
    }

    private void track(View v, boolean animate) {
        animItems.add(v);
        if (animate) {
            v.setAlpha(0f);
            v.setTranslationY(dp(76));
        }
    }

    private void playEntrance() {
        float sp = HudgramMod.animSpeed();
        if (sp <= 0.05f) sp = 0.05f;
        if (sp > 4f) sp = 4f;
        for (int i = 0; i < animItems.size(); i++) {
            final View v = animItems.get(i);
            v.animate().cancel();
            float start = dp(74 + Math.min(i, 4) * 7);
            v.setTranslationY(start);
            boolean strongBounce = (page == PAGE_MAIN && (i == 1 || i == 2));
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((long) ((35 + i * 58L) / sp))
                    .setDuration((long) ((strongBounce ? 540 : 440) / sp))
                    .setInterpolator(strongBounce ? new android.view.animation.OvershootInterpolator(2.6f) : new android.view.animation.OvershootInterpolator(1.1f))
                    .start();
        }
    }

    private void addSection(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(tf(true));
        tv.setTextColor(HudgramMod.subTextColor());
        tv.setLetterSpacing(0.015f);
        tv.setPadding(dp(14), dp(14), dp(14), dp(8));
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private TextView addHint(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(tf(false));
        tv.setTextColor(HudgramMod.subTextColor());
        tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(dp(14), dp(4), dp(14), dp(10));
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return tv;
    }

    private void addCard(View row, boolean animate) {
        content.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, dp(10)));
        track(row, animate);
    }

    // ===== row builder =====
    private LinearLayout makeRow(Context c, int shape, String title, String subtitle, String trailing, boolean chevron, boolean selected, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(13), dp(14));
        row.setBackground(selectableBg(22, selected ? selectedFill() : surfaceFill(), selected ? selectedStroke() : surfaceStroke()));
        row.setOnClickListener(click);
        row.setClickable(true);

        ShapeIconView icon = new ShapeIconView(c, shape, iconColorA(), iconColorB());
        row.addView(icon, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(tf(true));
        t.setTextColor(HudgramMod.mainTextColor());
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        texts.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(c);
            s.setText(subtitle);
            s.setTextSize(12.5f);
            s.setTypeface(tf(false));
            s.setTextColor(selected ? alpha(HudgramMod.mainTextColor(), 0.85f) : HudgramMod.subTextColor());
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setLineSpacing(dp(1.5f), 1f);
            s.setPadding(0, dp(3), 0, 0);
            s.setIncludeFontPadding(false);
            texts.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        if (trailing != null) {
            TextView tr = new TextView(c);
            tr.setText(trailing);
            tr.setTextSize(17);
            tr.setTypeface(tf(true));
            tr.setTextColor(HudgramMod.accentColor());
            tr.setIncludeFontPadding(false);
            row.addView(tr, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 4, 0));
        }
        if (chevron) {
            TextView ch = new TextView(c);
            ch.setText("›");
            ch.setTextSize(23);
            ch.setTypeface(tf(false));
            ch.setTextColor(HudgramMod.subTextColor());
            ch.setIncludeFontPadding(false);
            row.addView(ch, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 2, 0));
        }
        return row;
    }

    // ===== pages =====
    private void buildMain(Context c, boolean animate) {
        addSection(c, "Обновление");
        addCard(makeRow(c, ShapeIconView.DIAMOND, "Обновление Hudgram",
                "У тебя " + versionString() + " — нажми, чтобы открыть OTA",
                null, true, false, v -> openUpdate()), animate);

        addSection(c, "Настройки мода");
        addCard(makeRow(c, ShapeIconView.DIAMOND, "Оформление", "Стиль, размытие, анимации", null, true, false,
                v -> openCategory(CAT_LOOK)), animate);
        addCard(makeRow(c, ShapeIconView.HEX, "Профиль", "Цвет ника, свечение аватарки", null, true, false,
                v -> openCategory(CAT_PROFILE)), animate);
        addCard(makeRow(c, ShapeIconView.CIRCLE, "Текст и шрифт", "Шрифт всего интерфейса", null, true, false,
                v -> openCategory(CAT_TEXT)), animate);
        addCard(makeRow(c, ShapeIconView.OCT, "Диагностика", "Ошибки, логи и сброс", null, true, false,
                v -> openCategory(CAT_DIAG)), animate);

        TextView foot = new TextView(c);
        foot.setText("Hudgram Mod • " + versionString());
        foot.setTextSize(11);
        foot.setGravity(Gravity.CENTER);
        foot.setTypeface(tf(false));
        foot.setTextColor(alpha(HudgramMod.subTextColor(), 0.7f));
        foot.setPadding(0, dp(8), 0, 0);
        content.addView(foot, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void buildCategory(Context c, boolean animate) {
        addHint(c, catSub(catId));
        for (Setting s : SETTINGS) {
            if (!s.category.equals(catId)) continue;
            int shape = ShapeIconView.CIRCLE;
            addCard(makeRow(c, shape, s.title, currentLabel(s) + "  ·  " + s.sub, null, true, false,
                    v -> openSetting(s)), animate);
        }
        if (CAT_PROFILE.equals(catId)) {
            String capsuleSummary = "гибкая настройка";
            if (!org.telegram.ui.HudgramCapsule.show()) capsuleSummary = "выключена";
            else if (org.telegram.ui.HudgramCapsule.customText() != null && !org.telegram.ui.HudgramCapsule.customText().trim().isEmpty()) {
                capsuleSummary = org.telegram.ui.HudgramCapsule.customText().trim();
            } else {
                capsuleSummary = "из списка ролей";
            }
            addCard(makeRow(c, ShapeIconView.HEX, "Капсула статуса", capsuleSummary + "  ·  гибкая настройка", null, true, false,
                    v -> openCategory(CAT_CAPSULE)), animate);
            addCard(makeRow(c, ShapeIconView.DIAMOND, "Скрыть блоки профиля", "Кнопки, телефон, юзернейм, доп. информация", null, true, false,
                    v -> openCategory(CAT_HIDE)), animate);
        }
    }

    private void buildSetting(Context c, boolean animate) {
        if (setting == null) return;
        if (setting.labels == null || setting.values == null) {
            buildTextSetting(c, setting, animate);
            return;
        }
        addHint(c, setting.sub + ". Применяется сразу.");
        String cur = currentValue(setting);
        for (int i = 0; i < setting.labels.length; i++) {
            final String val = setting.values[i];
            boolean selected = val.equals(cur);
            String desc = (setting.desc != null && i < setting.desc.length) ? setting.desc[i] : null;
            addCard(makeRow(c, ShapeIconView.CIRCLE, setting.labels[i], desc, selected ? "✓" : null, false, selected,
                    v -> selectOption(setting, val)), animate);
        }
        if ("hudgram_font".equals(setting.key)) {
            String fn = org.telegram.messenger.HudgramFontHelper.fontFileName();
            addCard(makeRow(c, ShapeIconView.CIRCLE, "Выбрать TTF-файл",
                    fn.isEmpty() ? "Нажми, чтобы выбрать шрифт (.ttf)" : "Текущий файл: " + fn,
                    null, true, false, v -> pickCustomFont()), animate);
            addHint(c, "После выбора файла шрифт применится сразу ко всему интерфейсу.");
        }
    }

    private void buildTextSetting(Context c, Setting s, boolean animate) {
        addHint(c, s.sub + ". Применяется сразу.");
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(8), dp(16), dp(8));
        card.setBackground(roundBg(22, surfaceFill(), surfaceStroke()));
        EditText et = new EditText(c);
        et.setBackground(null);
        et.setSingleLine(true);
        et.setTextSize(15);
        et.setTypeface(tf(false));
        et.setText(HudgramMod.get(s.key, ""));
        et.setHint("Введите текст...");
        et.setTextColor(HudgramMod.mainTextColor());
        et.setHintTextColor(alpha(HudgramMod.subTextColor(), 0.7f));
        et.setPadding(0, dp(8), 0, dp(8));
        card.addView(et, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, dp(10)));
        track(card, animate);
        addCard(makeRow(c, ShapeIconView.CIRCLE, "Сохранить", "Применить и вернуться", null, false, false, v -> {
            HudgramMod.put(s.key, et.getText().toString());
            HudgramMod.applyGlobal();
            applyNow();
            goBack();
        }), animate);
        addCard(makeRow(c, ShapeIconView.CIRCLE, "Сбросить", "Пусто — показывать роль из списка", null, false, false, v -> {
            HudgramMod.put(s.key, "");
            HudgramMod.applyGlobal();
            applyNow();
            goBack();
        }), animate);
        try {
            et.requestFocus();
            et.postDelayed(() -> {
                try { AndroidUtilities.showKeyboard(et); } catch (Throwable ignore) {}
            }, 220);
        } catch (Throwable ignore) {}
    }

    private void pickCustomFont() {
        dismiss();
        try { org.telegram.messenger.HudgramFontHelper.pickFont(fragment); } catch (Throwable ignore) {}
    }

    private void buildDiag(Context c, boolean animate) {
        addHint(c, "Последние ошибки и вылеты. Лог хранится локально.");
        String log = HudgramMod.get("hudgram_last_crash", "");
        TextView tv = new TextView(c);
        tv.setText(log == null || log.trim().isEmpty() ? "Ошибок и вылетов пока нет." : log);
        tv.setTextColor(HudgramMod.mainTextColor());
        tv.setTextSize(12.5f);
        tv.setTypeface(tf(false));
        tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(dp(16), dp(16), dp(16), dp(16));
        tv.setBackground(roundBg(22, surfaceFill(), surfaceStroke()));
        tv.setTextIsSelectable(true);
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, dp(10)));
        track(tv, animate);

        addCard(makeRow(c, ShapeIconView.OCT, "Очистить лог", "Удалить сохранённые записи", null, false, false,
                v -> {
                    HudgramMod.put("hudgram_last_crash", "");
                    rebuild(true);
                }), animate);
    }

    private void buildSearch(Context c, boolean animate) {
        addSection(c, "Результаты поиска");
        String q = query == null ? "" : query.trim().toLowerCase();
        int found = 0;
        for (Setting s : SETTINGS) {
            if (!matches(s, q)) continue;
            found++;
            int shape = shapeForCategory(s.category);
            addCard(makeRow(c, shape, s.title, catTitle(s.category) + "  ·  " + currentLabel(s), null, true, false,
                    v -> openSetting(s)), animate);
        }
        if (found == 0) {
            TextView tv = new TextView(c);
            tv.setText("Ничего не найдено");
            tv.setTextSize(14);
            tv.setGravity(Gravity.CENTER);
            tv.setTypeface(tf(false));
            tv.setTextColor(HudgramMod.subTextColor());
            tv.setPadding(0, dp(26), 0, dp(26));
            tv.setBackground(roundBg(22, surfaceFill(), surfaceStroke()));
            content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            track(tv, animate);
        }
    }

    private boolean matches(Setting s, String q) {
        if (TextUtils.isEmpty(q)) return true;
        if (s.title.toLowerCase().contains(q) || s.sub.toLowerCase().contains(q)) return true;
        if (s.labels != null) for (String l : s.labels) if (l.toLowerCase().contains(q)) return true;
        return false;
    }

    private int shapeForCategory(String id) {
        if (CAT_LOOK.equals(id)) return ShapeIconView.DIAMOND;
        if (CAT_PROFILE.equals(id) || CAT_CAPSULE.equals(id)) return ShapeIconView.HEX;
        if (CAT_TEXT.equals(id) || CAT_CAPSULE.equals(id)) return ShapeIconView.CIRCLE;
        if (CAT_HIDE.equals(id)) return ShapeIconView.DIAMOND;
        return ShapeIconView.OCT;
    }

    private String catTitle(String id) {
        if (CAT_LOOK.equals(id)) return "Оформление";
        if (CAT_PROFILE.equals(id)) return "Профиль";
        if (CAT_TEXT.equals(id)) return "Текст и шрифт";
        if (CAT_CAPSULE.equals(id)) return "Капсула статуса";
        if (CAT_HIDE.equals(id)) return "Скрыть блоки профиля";
        return "Диагностика";
    }

    private String catSub(String id) {
        if (CAT_LOOK.equals(id)) return "Стиль интерфейса, акцент, размытие и скорость анимаций.";
        if (CAT_PROFILE.equals(id)) return "Кастомизация профиля: ник, свечение и рамка аватарки.";
        if (CAT_TEXT.equals(id)) return "Шрифт и отображение юзернеймов.";
        if (CAT_CAPSULE.equals(id)) return "Гибкая настройка капсулы звания в профиле.";
        if (CAT_HIDE.equals(id)) return "Уберите лишние строки и кнопки из профиля.";
        return "Ошибки и журнал.";
    }

    private String defaultValue(Setting s) {
        if ("hudgram_ui_style".equals(s.key)) return "telegram";
        if ("hudgram_blur".equals(s.key)) return "16";
        if ("hudgram_anim_speed".equals(s.key)) return "1";
        if ("hudgram_name_color".equals(s.key)) return "#FFE53935";
        if ("hudgram_avatar_glow".equals(s.key)) return "0";
        if ("hudgram_font".equals(s.key)) return "system";
        if ("hudgram_accent".equals(s.key)) return "default";
        if ("hudgram_avatar_frame".equals(s.key)) return "none";
        if ("hudgram_show_username".equals(s.key)) return "1";
        if ("hudgram_button_shape".equals(s.key)) return "default";
        if ("hudgram_dock_style".equals(s.key)) return "default";
        if ("hudgram_capsule_show".equals(s.key)) return "1";
        if ("hudgram_capsule_text".equals(s.key)) return "";
        if ("hudgram_capsule_icon".equals(s.key)) return "✦";
        if ("hudgram_capsule_style".equals(s.key)) return "glass";
        if ("hudgram_capsule_color".equals(s.key)) return "auto";
        if ("hudgram_capsule_glow".equals(s.key)) return "8";
        if ("hudgram_capsule_size".equals(s.key)) return "12.5";
        if ("hudgram_capsule_pulse".equals(s.key)) return "0";
        if (s.key != null && s.key.startsWith("hudgram_hide_")) return "0";
        return s.values[0];
    }

    private String currentValue(Setting s) {
        return HudgramMod.get(s.key, defaultValue(s));
    }

    private String currentLabel(Setting s) {
        if (s.labels == null || s.values == null) {
            String v = HudgramMod.get(s.key, "");
            return (v == null || v.trim().isEmpty()) ? "Пусто (из списка ролей)" : v.trim();
        }
        String cur = currentValue(s);
        for (int i = 0; i < s.values.length; i++) {
            if (s.values[i].equals(cur)) return s.labels[i];
        }
        return s.labels[0];
    }

    private void selectOption(Setting s, String val) {
        if ("hudgram_font".equals(s.key) && "custom".equals(val)) {
            pickCustomFont();
            return;
        }
        HudgramMod.put(s.key, val);
        if (s.isStyle) HudgramMod.applyUiStyle(val);
        else HudgramMod.applyGlobal();
        applyNow();
        applyChrome();
        rebuild(true);
    }

    private void applyNow() {
        try { HudgramMod.applyGlobal(); } catch (Throwable ignore) {}
        try { if (fragment != null && fragment.getParentLayout() != null) fragment.getParentLayout().rebuildAllFragmentViews(false, false); } catch (Throwable ignore) {}
        try { org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.didSetNewTheme); } catch (Throwable ignore) {}
    }

    private void openUpdate() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/brputktest013-design/Telegram-Android/releases/latest"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Context ctx = getContext();
            if (ctx == null && fragment != null) ctx = fragment.getParentActivity();
            if (ctx != null) ctx.startActivity(i);
        } catch (Throwable t) {
            try { Toast.makeText(getContext(), "OTA: github.com/brputktest013-design/Telegram-Android/releases", Toast.LENGTH_LONG).show(); } catch (Throwable ignore) {}
        }
    }

    // ===== drawing helpers =====
    private static class BackdropDrawable extends Drawable {
        private final float topRadius;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();

        BackdropDrawable(float topRadiusDp) {
            this.topRadius = AndroidUtilities.dp(topRadiusDp);
        }

        @Override
        public void draw(Canvas canvas) {
            float w = getBounds().width();
            float h = getBounds().height();
            if (w <= 0 || h <= 0) return;
            String style = HudgramMod.uiStyle();
            float r = Math.min(topRadius, Math.min(w, h) * 0.5f);
            clip.reset();
            clip.moveTo(0, h);
            clip.lineTo(0, r);
            clip.quadTo(0, 0, r, 0);
            clip.lineTo(w - r, 0);
            clip.quadTo(w, 0, w, r);
            clip.lineTo(w, h);
            clip.close();

            canvas.save();
            canvas.clipPath(clip);

            int base;
            switch (style) {
                case "m3": base = 0xFF141218; break;
                case "liquid": base = 0xFF1B1030; break;
                case "nothing": base = 0xFF000000; break;
                case "wsn": base = 0xFF120B0B; break;
                default: base = Theme.getColor(Theme.key_windowBackgroundGray); break;
            }
            canvas.drawColor(base);

            if ("liquid".equals(style)) {
                Paint stripes = new Paint(Paint.ANTI_ALIAS_FLAG);
                stripes.setColor(0x0DFFFFFF);
                stripes.setStrokeWidth(AndroidUtilities.dp(10));
                float gap = AndroidUtilities.dp(40);
                for (float x = -h; x < w + h; x += gap) {
                    canvas.drawLine(x, h, x + h, 0, stripes);
                }
                drawGlow(canvas, w * 0.12f, h * 0.16f, Math.max(w, h) * 0.62f, 0xFF7C3AED, 0.55f);
                drawGlow(canvas, w * 0.92f, h * 0.46f, Math.max(w, h) * 0.55f, 0xFFDB2777, 0.38f);
                drawGlow(canvas, w * 0.18f, h * 0.88f, Math.max(w, h) * 0.55f, 0xFF2563EB, 0.40f);
            } else if ("m3".equals(style)) {
                drawGlow(canvas, w * 0.15f, h * 0.12f, Math.max(w, h) * 0.8f, 0xFF4F378B, 0.38f);
            } else if ("wsn".equals(style)) {
                drawGlow(canvas, w * 0.2f, h * 0.88f, Math.max(w, h) * 0.75f, 0xFFD71921, 0.18f);
            }

            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setColor("nothing".equals(style) ? 0x26FFFFFF : 0x38FFFFFF);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, AndroidUtilities.dp(1)));
            Path border = new Path();
            border.moveTo(0.5f, h);
            border.lineTo(0.5f, r);
            border.quadTo(0.5f, 0.5f, r, 0.5f);
            border.lineTo(w - r, 0.5f);
            border.quadTo(w - 0.5f, 0.5f, w - 0.5f, r);
            canvas.drawPath(border, edge);
            canvas.restore();
        }

        private void drawGlow(Canvas c, float cx, float cy, float rad, int color, float a) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(cx, cy, rad, new int[]{alpha(color, a), alpha(color, 0f)}, null, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rad, p);
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class ShapeIconView extends View {
        static final int DIAMOND = 0;
        static final int HEX = 1;
        static final int CIRCLE = 2;
        static final int OCT = 3;

        private final int shape;
        private final int c1, c2;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ShapeIconView(Context c, int shape, int c1, int c2) {
            super(c);
            this.shape = shape;
            this.c1 = c1;
            this.c2 = c2;
            gloss.setColor(0x80FFFFFF);
            gloss.setStyle(Paint.Style.STROKE);
            gloss.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w / 2f;
            float cy = h / 2f;
            float r = Math.min(w, h) * 0.31f;
            paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, c1, c2, Shader.TileMode.CLAMP));
            if (shape == CIRCLE) {
                canvas.drawCircle(cx, cy, r, paint);
            } else if (shape == DIAMOND) {
                path.reset();
                path.moveTo(cx, cy - r * 1.12f);
                path.lineTo(cx + r * 1.12f, cy);
                path.lineTo(cx, cy + r * 1.12f);
                path.lineTo(cx - r * 1.12f, cy);
                path.close();
                canvas.drawPath(path, paint);
            } else if (shape == HEX) {
                polygon(canvas, cx, cy, r * 1.12f, 6, -90f);
            } else {
                polygon(canvas, cx, cy, r * 1.12f, 8, -67.5f);
            }
            gloss.setStrokeWidth(Math.max(1.5f, r * 0.16f));
            canvas.drawArc(cx - r * 0.62f, cy - r * 0.62f, cx + r * 0.62f, cy + r * 0.62f, 196, 68, false, gloss);
        }

        private void polygon(Canvas canvas, float cx, float cy, float r, int n, float startDeg) {
            path.reset();
            for (int i = 0; i < n; i++) {
                double a = Math.toRadians(startDeg + i * 360.0 / n);
                float x = cx + (float) Math.cos(a) * r;
                float y = cy + (float) Math.sin(a) * r;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    private static class SearchIconView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        SearchIconView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(AndroidUtilities.dp(1.8f));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            p.setColor(HudgramMod.subTextColor());
            p.setAlpha(210);
            canvas.drawCircle(w * 0.42f, h * 0.42f, w * 0.25f, p);
            canvas.drawLine(w * 0.61f, h * 0.61f, w * 0.86f, h * 0.86f, p);
        }
    }

    private static class WaveView extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        WaveView(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeWidth(AndroidUtilities.dp(2.1f));
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeCap(Paint.Cap.ROUND);
            glow.setStrokeWidth(AndroidUtilities.dp(7));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            boolean glass = HudgramMod.isGlass();
            boolean nothing = HudgramMod.isNothing();
            int cA = glass ? 0xFFA78BFA : (nothing ? 0xFFD71921 : HudgramMod.accentColor());
            int cB = glass ? 0xFFF472B6 : (nothing ? 0xFFFFFFFF : HudgramMod.accentColor());
            int cC = glass ? 0xFF60A5FA : HudgramMod.accentColor();
            Shader sh = new LinearGradient(0, 0, w, 0, new int[]{cA, cB, cC}, null, Shader.TileMode.CLAMP);
            glow.setShader(sh);
            glow.setAlpha(70);
            line.setShader(sh);
            line.setAlpha(255);
            path.reset();
            int steps = 64;
            float base = h * 0.54f;
            float amp = h * 0.26f;
            for (int i = 0; i <= steps; i++) {
                float x = w * i / (float) steps;
                float env = 0.35f + 0.65f * (float) Math.sin(i * 0.09 + 0.6);
                float y = base + (float) Math.sin(i * 0.34f + 0.8) * amp * env;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            Paint blob = new Paint(Paint.ANTI_ALIAS_FLAG);
            float rad = w * 0.2f;
            blob.setShader(new RadialGradient(w * 0.5f, h * 0.45f, rad, new int[]{alpha(cC, 0.45f), alpha(cC, 0f)}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(w * 0.5f, h * 0.45f, rad, blob);
            canvas.drawPath(path, glow);
            canvas.drawPath(path, line);
        }
    }
}
