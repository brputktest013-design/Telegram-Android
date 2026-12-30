package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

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

    public static float animSpeed() {
        try { return Float.parseFloat(get("hudgram_anim_speed", "1")); } catch (Throwable e) { return 1f; }
    }

    public static int blurStrength() {
        try { return Integer.parseInt(get("hudgram_blur", "16")); } catch (Throwable e) { return 16; }
    }

    public static int nameColor() {
        try { return (int) Long.parseLong(get("hudgram_name_color", "#FFE53935").replace("#",""), 16); } catch (Throwable e) { return 0xFFE53935; }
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
    }
}
