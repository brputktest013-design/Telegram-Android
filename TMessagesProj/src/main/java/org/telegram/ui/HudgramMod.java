package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.SharedConfig;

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
            default: return null; // system/default app
        }
    }

    public static void applyGlobal() {
        try { org.telegram.ui.Components.AnimationProperties.FACTOR = animSpeed(); } catch (Throwable ignore) {}
        // blur on/off is respected by SharedConfig.chatBlurEnabled() hook;
        // radius is exposed via blurRadius() for components that read it.
    }

    public static void applyUiStyle(String style) {
        if (style == null) style = "telegram";
        // Real presets: they set concrete working parameters (blur/anim/font/name/glow).
        switch (style) {
            case "m3":
                put("hudgram_blur", "16");
                put("hudgram_anim_speed", "1");
                put("hudgram_font", "roboto");
                put("hudgram_avatar_glow", "8");
                put("hudgram_name_color", "#FF64B5F6");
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
}
