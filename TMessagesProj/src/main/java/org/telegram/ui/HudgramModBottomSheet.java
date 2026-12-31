package org.telegram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class HudgramModBottomSheet extends BottomSheet {

    private int tab = 0;
    private final LinearLayout content;
    private final TextView tab1, tab2, tab3;
    private final BaseFragment fragment;

    public HudgramModBottomSheet(BaseFragment fragment) {
        super(fragment.getParentActivity(), false);
        this.fragment = fragment;
        Context context = fragment.getParentActivity();
        fixNavigationBar(Theme.getColor(Theme.key_windowBackgroundWhite));

        LinearLayout main = new LinearLayout(context);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        main.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(28), AndroidUtilities.dp(28), HudgramMod.cardColor()));

        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(2), HudgramMod.subTextColor()));
        FrameLayout handleWrap = new FrameLayout(context);
        handleWrap.addView(handle, LayoutHelper.createFrame(36, 4, Gravity.CENTER, 0, 4, 0, 8));
        main.addView(handleWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView title = new TextView(context);
        title.setText("Hudgram Mod");
        title.setTextSize(22);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(HudgramMod.mainTextColor());
        title.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(4), AndroidUtilities.dp(18), AndroidUtilities.dp(10));
        main.addView(title);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        main.addView(tabs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        tab1 = makeTab(context, "Оформление", v -> { tab = 0; refresh(); });
        tab2 = makeTab(context, "Кастомизация", v -> { tab = 1; refresh(); });
        tab3 = makeTab(context, "Диагностика", v -> { tab = 2; refresh(); });
        tabs.addView(tab1, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));
        tabs.addView(tab2, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));
        tabs.addView(tab3, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));

        ScrollView scroll = new ScrollView(context);
        main.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 460));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        scroll.addView(content);

        setCustomView(main);
        // make sheet bg match style
        try {
            if (containerView != null) {
                containerView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(28), AndroidUtilities.dp(28), HudgramMod.cardColor()));
            }
        } catch (Throwable ignore) {}
        refresh();
    }

    private TextView makeTab(Context context, String text, View.OnClickListener onClick) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(13);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8), 0);
        t.setOnClickListener(onClick);
        return t;
    }

    private void refresh() {
        updateTabs();
        content.removeAllViews();
        Context c = getContext(); if (c == null) return;
        if (tab == 0) buildDesign(c);
        else if (tab == 1) buildStyle(c);
        else buildDiag(c);
    }

    private void updateTabs() {
        styleTab(tab1, tab == 0);
        styleTab(tab2, tab == 1);
        styleTab(tab3, tab == 2);
    }
    private void styleTab(TextView t, boolean on) {
        int bg = on ? HudgramMod.tonalColor() : 0x00000000;
        int fg = on ? HudgramMod.mainTextColor() : HudgramMod.subTextColor();
        if (HudgramMod.isNothing() && on) { bg = HudgramMod.dangerColor(); fg = 0xFFFFFFFF; }
        t.setTextColor(fg);
        t.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(18), bg, Theme.multAlpha(HudgramMod.accentColor(), 0.2f)));
    }

    private void buildDesign(Context c) {
        addInfo(c, "Выбор стиля интерфейса. Применяется сразу.");
        addChoice(c, "Стиль интерфейса", "hudgram_ui_style", new String[]{"Material 3","Liquid Glass","Nothing UI","WSN","Telegram (стандарт)"}, new String[]{"m3","liquid","nothing","wsn","telegram"}, true);
    }

    private void buildStyle(Context c) {
        addInfo(c, "Кастомизация (всё применяется сразу).");
        addChoice(c, "Цвет ника", "hudgram_name_color", new String[]{"Красный","Белый","Синий","Фиолетовый","Зелёный","Золотой"}, new String[]{"#FFE53935","#FFFFFFFF","#FF64B5F6","#FFB388FF","#FF69F0AE","#FFFFD54F"}, false);
        addChoice(c, "Свечение аватарки (цвет + мягкое свечение)", "hudgram_avatar_glow", new String[]{"Выкл","Мягкое","Среднее","Сильное"}, new String[]{"0","8","16","28"}, false);
        addChoice(c, "Шрифт", "hudgram_font", new String[]{"Системный","Roboto","Serif","Mono"}, new String[]{"system","roboto","serif","mono"}, false);
        addChoice(c, "Скорость анимаций", "hudgram_anim_speed", new String[]{"0.5x","1x","1.5x","2x"}, new String[]{"0.5","1","1.5","2"}, false);
        addChoice(c, "Сила размытия (blur)", "hudgram_blur", new String[]{"Выкл","Низкая","Средняя","Высокая"}, new String[]{"0","8","16","28"}, false);
        addChoice(c, "Метка (верификация)", "hudgram_role", new String[]{"Нет","Владелец Hudgram","Модератор Hudgram","Верифицирован Hudgram"}, new String[]{"none","owner","moderator","verified"}, false);
    }

    private void buildDiag(Context c) {
        addInfo(c, "Диагностика (последние ошибки/вылеты).");
        String log = HudgramMod.get("hudgram_last_crash", "");
        TextView tv = new TextView(c);
        tv.setText(log == null || log.trim().isEmpty() ? "Логов пока нет." : log);
        tv.setTextColor(HudgramMod.mainTextColor());
        tv.setTextSize(13);
        tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        tv.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(HudgramMod.cardRadiusDp()), HudgramMod.tonalColor()));
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        addAction(c, "Очистить лог", () -> { HudgramMod.put("hudgram_last_crash", ""); refresh(); });
    }

    private void addInfo(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextColor(HudgramMod.subTextColor());
        tv.setTextSize(14);
        tv.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(4), AndroidUtilities.dp(6), AndroidUtilities.dp(10));
        content.addView(tv);
    }

    private void addAction(Context c, String text, Runnable action) {
        TextView b = new TextView(c);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(HudgramMod.isNothing() ? 0xFFFFFFFF : HudgramMod.accentOnColor());
        b.setTypeface(AndroidUtilities.bold());
        b.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
        int bg = HudgramMod.isNothing() ? HudgramMod.dangerColor() : HudgramMod.accentColor();
        b.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(20), bg, Theme.multAlpha(bg, 0.7f)));
        b.setOnClickListener(v -> action.run());
        content.addView(b, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
    }

    private void addChoice(Context c, String title, String key, String[] labels, String[] values, boolean isStyle) {
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(HudgramMod.mainTextColor());
        t.setTextSize(15);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(6));
        content.addView(t);
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        content.addView(wrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        String cur = HudgramMod.get(key, values[0]);
        for (int i = 0; i < labels.length; i++) {
            final String val = values[i];
            TextView row = new TextView(c);
            boolean on = val.equals(cur);
            row.setText((on ? "● " : "○  ") + labels[i]);
            row.setTextColor(on ? (HudgramMod.isNothing() ? 0xFFFFFFFF : HudgramMod.accentOnColor()) : HudgramMod.mainTextColor());
            row.setTextSize(14);
            row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            int onBg = HudgramMod.isNothing() ? HudgramMod.dangerColor() : HudgramMod.accentColor();
            int offBg = HudgramMod.tonalColor();
            row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(HudgramMod.buttonRadiusDp()), on ? onBg : offBg, Theme.multAlpha(onBg, 0.25f)));
            row.setOnClickListener(v -> {
                HudgramMod.put(key, val);
                if (isStyle) HudgramMod.applyUiStyle(val); else HudgramMod.applyGlobal();
                applyNow();
                dismiss();
                // reopen to apply new style to sheet itself
                try { new HudgramModBottomSheet(fragment).show(); } catch (Throwable ignore) {}
            });
            LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            lp.bottomMargin = AndroidUtilities.dp(8);
            wrap.addView(row, lp);
        }
    }

    private void applyNow() {
        try { HudgramMod.applyGlobal(); } catch (Throwable ignore) {}
        try { if (fragment != null && fragment.getParentLayout() != null) fragment.getParentLayout().rebuildAllFragmentViews(false, false); } catch (Throwable ignore) {}
        try { org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.didSetNewTheme); } catch (Throwable ignore) {}
    }
}
