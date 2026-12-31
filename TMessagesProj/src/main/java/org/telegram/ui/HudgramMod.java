package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

public class HudgramMod {
    public static final String PREFS = "hudgram_mod";

    public static SharedPreferences prefs() {
        Context c = ApplicationLoader.applicationContext;
        return c == null ? null : c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String get(String key, String def) {
        SharedPreferences p = prefs();
        return p == null ? def : p.getString(key, def);
    }

    public static void put(String key, String val) {
        SharedPreferences p = prefs();
        if (p != null) p.edit().putString(key, val).apply();
    }

    public static float animSpeed() {
        try { return Float.parseFloat(get("hudgram_anim_speed", "1")); } catch (Throwable e) { return 1f; }
    }

    public static int blurStrength() {
        try { return Integer.parseInt(get("hudgram_blur", "16")); } catch (Throwable e) { return 16; }
    }

    public static float blurRadius() {
        int b = blurStrength();
        if (b <= 0) return 0f;
        return b;
    }

    public static int nameColor() {
        try { return (int) Long.parseLong(get("hudgram_name_color", "#FFE53935").replace("#", ""), 16); } catch (Throwable e) { return 0xFFE53935; }
    }

    public static int avatarGlow() {
        try { return Integer.parseInt(get("hudgram_avatar_glow", "0")); } catch (Throwable e) { return 0; }
    }

    public static String uiStyle() { return get("hudgram_ui_style", "telegram"); }

    public static Typeface typeface() {
        String f = get("hudgram_font", "system");
        switch (f) {
            case "serif": return Typeface.SERIF;
            case "mono": return Typeface.MONOSPACE;
            case "roboto": return Typeface.DEFAULT;
            default: return null;
        }
    }

    public static void applyGlobal() {
        // animation speed factor is stored; applied where supported by components
        try { /* no-op placeholder removed: AnimationProperties.FACTOR not available */ } catch (Throwable ignore) {}
    }

    public static void applyUiStyle(String style) {
        if (style == null) style = "telegram";
        switch (style) {
            case "m3":
                put("hudgram_blur", "8");
                put("hudgram_anim_speed", "1");
                put("hudgram_font", "roboto");
                put("hudgram_avatar_glow", "0");
                put("hudgram_name_color", "#FFD0BCFF");
                break;
            case "liquid":
                put("hudgram_blur", "28");
                put("hudgram_anim_speed", "1");
                put("hudgram_font", "system");
                put("hudgram_avatar_glow", "16");
                put("hudgram_name_color", "#FFFFFFFF");
                break;
            case "nothing":
                put("hudgram_blur", "0");
                put("hudgram_anim_speed", "1");
                put("hudgram_font", "mono");
                put("hudgram_avatar_glow", "0");
                put("hudgram_name_color", "#FFFFFFFF");
                break;
            case "wsn":
                put("hudgram_blur", "8");
                put("hudgram_anim_speed", "1.2");
                put("hudgram_font", "roboto");
                put("hudgram_avatar_glow", "16");
                put("hudgram_name_color", "#FFE53935");
                break;
            case "telegram":
            default:
                put("hudgram_blur", "16");
                put("hudgram_anim_speed", "1");
                put("hudgram_font", "system");
                put("hudgram_avatar_glow", "0");
                put("hudgram_name_color", "#FFE53935");
                break;
        }
        applyGlobal();
    }

    public static boolean useBlur() {
        return blurStrength() > 0 && SharedConfig.canBlurChat();
    }

    // ===== UI tokens (based on tg_screens_html) =====
    public static int cardRadiusDp() {
        switch (uiStyle()) {
            case "m3": return 24;
            case "liquid": return 24;
            case "nothing": return 24;
            case "wsn": return 20;
            default: return 16;
        }
    }

    public static int buttonRadiusDp() {
        switch (uiStyle()) {
            case "m3": return 16; // acts buttons
            case "liquid": return 16;
            case "nothing": return 16;
            case "wsn": return 14;
            default: return 10;
        }
    }

    public static int cardColor() {
        switch (uiStyle()) {
            case "m3": return 0xFF211F26;
            case "liquid": return 0x2FFFFFFF; // #ffffff1c
            case "nothing": return 0xFF1B1B1D;
            case "wsn": return 0xFF1A1010;
            default: return Theme.getColor(Theme.key_windowBackgroundWhite);
        }
    }

    public static int bgColor() {
        switch (uiStyle()) {
            case "m3": return 0xFF141218;
            case "liquid": return 0xFF1B1030;
            case "nothing": return 0xFF000000;
            case "wsn": return 0xFF120B0B;
            default: return Theme.getColor(Theme.key_windowBackgroundGray);
        }
    }

    public static int accentColor() {
        switch (uiStyle()) {
            case "m3": return 0xFFD0BCFF;
            case "liquid": return 0xFFFFFFFF;
            case "nothing": return 0xFFFFFFFF;
            case "wsn": return 0xFFEF5350;
            default: return Theme.getColor(Theme.key_featuredStickers_addButton);
        }
    }

    public static int accentOnColor() {
        switch (uiStyle()) {
            case "m3": return 0xFF381E72;
            case "liquid": return 0xFF2A1250;
            case "nothing": return 0xFF000000;
            case "wsn": return 0xFFFFFFFF;
            default: return 0xFFFFFFFF;
        }
    }

    public static int tonalColor() {
        switch (uiStyle()) {
            case "m3": return 0xFF4F378B;
            case "liquid": return 0x26FFFFFF;
            case "nothing": return 0xFF2A2A2D;
            case "wsn": return 0xFF3A1515;
            default: return Theme.getColor(Theme.key_windowBackgroundWhite);
        }
    }

    public static int subTextColor() {
        switch (uiStyle()) {
            case "m3": return 0xFFCAC4D0;
            case "liquid": return 0xFFE6DCF5;
            case "nothing": return 0xFF8E8E93;
            case "wsn": return 0xFFCCBABA;
            default: return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        }
    }

    public static int mainTextColor() {
        switch (uiStyle()) {
            case "m3": return 0xFFF3EAFF;
            case "liquid": return 0xFFFFFFFF;
            case "nothing": return 0xFFFFFFFF;
            case "wsn": return 0xFFFFF1F1;
            default: return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        }
    }

    public static int dangerColor() {
        switch (uiStyle()) {
            case "nothing": return 0xFFD71921;
            case "wsn": return 0xFFD71921;
            default: return 0xFFD71921;
        }
    }

    public static android.graphics.drawable.Drawable glassPill(int radiusDp) {
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0x73FFFFFF, 0x24FFFFFF, 0x4DFFFFFF});
        gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        gd.setCornerRadius(AndroidUtilities.dp(radiusDp));
        int accent = accentColor();
        gd.setStroke(Math.max(1, AndroidUtilities.dp(1)), (0x66FFFFFF));
        android.graphics.drawable.GradientDrawable glow = new android.graphics.drawable.GradientDrawable();
        glow.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        glow.setCornerRadius(AndroidUtilities.dp(radiusDp + 1));
        glow.setColor(0x00000000);
        glow.setStroke(Math.max(1, AndroidUtilities.dp(1)), (accent & 0x00FFFFFF) | 0x55000000);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{glow, gd});
        ld.setLayerInset(0, 0, 0, 0, 0);
        ld.setLayerInset(1, AndroidUtilities.dp(1.5f), AndroidUtilities.dp(1.5f), AndroidUtilities.dp(1.5f), AndroidUtilities.dp(1.5f));
        return ld;
    }

    public static boolean isNothing() { return "nothing".equals(uiStyle()); }
    public static boolean isGlass() { return "liquid".equals(uiStyle()); }
    public static boolean isM3() { return "m3".equals(uiStyle()); }

    public static String role() { return get("hudgram_role", "none"); }
    public static String roleLabel() {
        switch (role()) {
            case "owner": return "владелец Hudgram";
            case "moderator": return "модератор Hudgram";
            case "verified": return "верифицирован Hudgram";
            default: return "";
        }
    }
}
