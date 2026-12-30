package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Hudgram settings (local features removed; app uses normal Telegram servers).
 */
public class HudgramSettingsActivity extends BaseFragment {

    public static boolean isProfileV2Enabled(Context context) {
        if (context == null) context = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (context == null) return false;
        return context.getSharedPreferences("hudgram_settings", Context.MODE_PRIVATE).getBoolean("profile_v2_enabled", true);
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Hudgram");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        ScrollView scrollView = new ScrollView(context);
        frameLayout.addView(scrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        linearLayout.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        scrollView.addView(linearLayout);

        TextView info = new TextView(context);
        info.setTextSize(15);
        info.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        info.setText("Локальные функции отключены.\n\n• Вход/аккаунты — через обычные серверы Telegram\n• Локальные номера/профили — удалены\n• Локальные подарки/маркет — удалены\n\nИспользуется стандартное подключение Telegram.");
        info.setLineSpacing(AndroidUtilities.dp(2), 1f);
        linearLayout.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        fragmentView = frameLayout;
        return fragmentView;
    }
}
