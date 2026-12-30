package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class HudgramModActivity extends BaseFragment {

    private static final String PREFS = "hudgram_mod";
    private int tab = 0; // 0 design, 1 style, 2 diag
    private LinearLayout content;
    private TextView tab1, tab2, tab3;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Hudgram Mod");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        LinearLayout main = new LinearLayout(context);
        main.setOrientation(LinearLayout.VERTICAL);
        root.addView(main, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        main.addView(tabs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        tab1 = makeTab(context, "Оформление", v -> { tab = 0; refresh(); });
        tab2 = makeTab(context, "Кастомизация", v -> { tab = 1; refresh(); });
        tab3 = makeTab(context, "Диагностика", v -> { tab = 2; refresh(); });
        tabs.addView(tab1, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));
        tabs.addView(tab2, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));
        tabs.addView(tab3, LayoutHelper.createLinear(0, 40, 1f, 4, 0, 4, 0));

        ScrollView scroll = new ScrollView(context);
        main.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        scroll.addView(content);

        refresh();
        fragmentView = root;
        return root;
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
        int accent = 0xFFB71C1C;
        styleTab(tab1, tab == 0, accent);
        styleTab(tab2, tab == 1, accent);
        styleTab(tab3, tab == 2, accent);
    }
    private void styleTab(TextView t, boolean on, int accent) {
        t.setTextColor(on ? 0xFFFFFFFF : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        t.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(20), on ? accent : Theme.getColor(Theme.key_windowBackgroundWhite), Theme.multAlpha(accent, 0.2f)));
    }

    private SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private void buildDesign(Context c) {
        addInfo(c, "Выбор стиля интерфейса. При выборе стиль реально применяется (шрифт, blur, glow, скорость, цвет ника).");
        addChoice(c, "Стиль интерфейса", "hudgram_ui_style", new String[]{"Material 3","Liquid Glass","Nothing UI","WSN","Telegram (стандарт)"}, new String[]{"m3","liquid","nothing","wsn","telegram"});
    }

    private void buildStyle(Context c) {
        addInfo(c, "Кастомизация (всё применяется сразу).");
        addChoice(c, "Цвет ника", "hudgram_name_color", new String[]{"Красный","Белый","Синий","Фиолетовый","Зелёный","Золотой"}, new String[]{"#FFE53935","#FFFFFFFF","#FF64B5F6","#FFB388FF","#FF69F0AE","#FFFFD54F"});
        addChoice(c, "Свечение аватарки (цвет + мягкое свечение)", "hudgram_avatar_glow", new String[]{"Выкл","Мягкое","Среднее","Сильное"}, new String[]{"0","8","16","28"});
        addChoice(c, "Шрифт", "hudgram_font", new String[]{"Системный","Roboto","Serif","Mono"}, new String[]{"system","roboto","serif","mono"});
        addChoice(c, "Скорость анимаций", "hudgram_anim_speed", new String[]{"0.5x","1x","1.5x","2x"}, new String[]{"0.5","1","1.5","2"});
        addChoice(c, "Сила размытия (blur)", "hudgram_blur", new String[]{"Выкл","Низкая","Средняя","Высокая"}, new String[]{"0","8","16","28"});
    }

    private void buildDiag(Context c) {
        addInfo(c, "Диагностика (последние ошибки/вылеты).");
        String log = prefs(c).getString("hudgram_last_crash", "");
        TextView tv = new TextView(c);
        tv.setText(log == null || log.trim().isEmpty() ? "Логов пока нет." : log);
        tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        tv.setTextSize(13);
        tv.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        tv.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)));
        content.addView(tv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        addAction(c, "Очистить лог", () -> { prefs(c).edit().remove("hudgram_last_crash").apply(); refresh(); });
    }

    private void addInfo(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        tv.setTextSize(14);
        tv.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(4), AndroidUtilities.dp(6), AndroidUtilities.dp(10));
        content.addView(tv);
    }

    private void addAction(Context c, String text, Runnable action) {
        TextView b = new TextView(c);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(AndroidUtilities.bold());
        b.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
        b.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(14), 0xFFB71C1C, 0xFFD32F2F));
        b.setOnClickListener(v -> action.run());
        content.addView(b, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
    }

    private void addChoice(Context c, String title, String key, String[] labels, String[] values) {
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        t.setTextSize(15);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(6));
        content.addView(t);
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        content.addView(wrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        String cur = prefs(c).getString(key, values[0]);
        for (int i = 0; i < labels.length; i++) {
            final String val = values[i];
            TextView row = new TextView(c);
            boolean on = val.equals(cur);
            row.setText((on ? "● " : "○ ") + labels[i]);
            row.setTextColor(on ? 0xFFFFFFFF : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            row.setTextSize(14);
            row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(12), on ? 0xFFB71C1C : Theme.getColor(Theme.key_windowBackgroundWhite), Theme.multAlpha(0xFFB71C1C, 0.2f)));
            row.setOnClickListener(v -> { prefs(c).edit().putString(key, val).apply(); applySetting(key, val); refresh(); });
            LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            lp.bottomMargin = AndroidUtilities.dp(8);
            wrap.addView(row, lp);
        }
    }

    private void applySetting(String key, String val) {
        try {
            HudgramMod.applyGlobal();
            if ("hudgram_ui_style".equals(key)) {
                HudgramMod.applyUiStyle(val);
            }
        } catch (Throwable ignore) {}
        // rebuild UI so style/font/color/glow/blur changes become visible
        try {
            if (getParentLayout() != null) {
                getParentLayout().rebuildAllFragmentViews(false, false);
            }
        } catch (Throwable ignore) {}
        try {
            org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(org.telegram.messenger.NotificationCenter.didSetNewTheme);
        } catch (Throwable ignore) {}
    }
}
