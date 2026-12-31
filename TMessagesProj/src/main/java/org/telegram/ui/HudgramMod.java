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
        if ("hudgram_accent".equals(key)) {
            accentLoaded = false;
        }
        if ("hudgram_ui_style".equals(key)) {
            cachedUiStyle = null;
        }
        if ("hudgram_font".equals(key) || "hudgram_font_path".equals(key)) {
            loadedFontPath = null;
            loadedFontTypeface = null;
        }
    }

    private static boolean accentLoaded;
    private static int cachedAccent;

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

    private static String cachedUiStyle;

    public static String uiStyle() {
        if (cachedUiStyle == null) cachedUiStyle = get("hudgram_ui_style", "telegram");
        return cachedUiStyle;
    }

    public static boolean styleActive() {
        String s = uiStyle();
        return s != null && !s.isEmpty() && !"telegram".equals(s);
    }

    public static String buttonShape() { return get("hudgram_button_shape", "default"); }

    public static float buttonRadiusMul() {
        String s = buttonShape();
        if ("pill".equals(s)) return 3.0f;
        if ("round".equals(s)) return 1.8f;
        if ("square".equals(s)) return 0.45f;
        if ("heart".equals(s)) return 2.2f;
        return 1.0f;
    }

    public static String dockStyle() { return get("hudgram_dock_style", "default"); }

    public static int dockRadiusDp(int def) {
        String s = dockStyle();
        if ("flat".equals(s)) return 8;
        if ("rounded".equals(s)) return 22;
        if ("compact".equals(s)) return Math.max(14, def - 6);
        if ("pill".equals(s)) return def;
        // default follows style
        String ui = uiStyle();
        if ("m3".equals(ui)) return def;
        if ("liquid".equals(ui)) return def;
        if ("nothing".equals(ui)) return 18;
        if ("wsn".equals(ui)) return 20;
        return def;
    }

    public static int dockPaddingDp(int def) {
        String s = dockStyle();
        if ("flat".equals(s)) return 0;
        if ("compact".equals(s)) return Math.max(0, def - 3);
        if ("rounded".equals(s)) return def;
        return def;
    }

    public static android.graphics.drawable.Drawable heartDrawable(int color) {
        return new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(android.graphics.Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float w = b.width(), h = b.height();
                if (w <= 0 || h <= 0) return;
                float cx = b.left + w / 2f;
                float cy = b.top + h / 2f + h * 0.03f;
                float s = Math.min(w, h) * 0.48f;
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(cx, cy + s * 0.75f);
                path.cubicTo(cx - s * 1.35f, cy + s * 0.10f, cx - s * 1.10f, cy - s * 0.85f, cx, cy - s * 0.35f);
                path.cubicTo(cx + s * 1.10f, cy - s * 0.85f, cx + s * 1.35f, cy + s * 0.10f, cx, cy + s * 0.75f);
                path.close();
                p.setColor(color);
                canvas.drawPath(path, p);
            }
            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    public static android.graphics.drawable.Drawable heartSelector(int color, int pressed) {
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, heartDrawable(pressed));
        sl.addState(new int[]{android.R.attr.state_selected}, heartDrawable(pressed));
        sl.addState(new int[]{}, heartDrawable(color));
        return sl;
    }

    private static String loadedFontPath;
    private static Typeface loadedFontTypeface;

    public static Typeface typeface() {
        String f = get("hudgram_font", "system");
        if ("custom".equals(f)) {
            String path = get("hudgram_font_path", "");
            if (path == null || path.isEmpty()) return null;
            if (path.equals(loadedFontPath) && loadedFontTypeface != null) return loadedFontTypeface;
            try {
                Typeface tf = Typeface.createFromFile(path);
                if (tf != null) {
                    loadedFontPath = path;
                    loadedFontTypeface = tf;
                    return tf;
                }
            } catch (Throwable ignore) {}
            return null;
        }
        switch (f) {
            case "serif": return Typeface.SERIF;
            case "mono": return Typeface.MONOSPACE;
            case "roboto": return Typeface.DEFAULT;
            default: return null;
        }
    }

    private static boolean durationScaleCaptured;
    private static float baseDurationScale = 1f;

    public static void applyGlobal() {
        try {
            float speed = animSpeed();
            if (speed <= 0f) speed = 1f;
            Class<?> va = android.animation.ValueAnimator.class;
            if (!durationScaleCaptured) {
                durationScaleCaptured = true;
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        baseDurationScale = android.animation.ValueAnimator.getDurationScale();
                    }
                } catch (Throwable ignore) {}
                if (baseDurationScale < 0f) baseDurationScale = 1f;
            }
            float target = baseDurationScale / speed;
            boolean done = false;
            try {
                java.lang.reflect.Method m = va.getDeclaredMethod("setDurationScale", float.class);
                m.setAccessible(true);
                m.invoke(null, target);
                done = true;
            } catch (Throwable ignore) {}
            if (!done) {
                try {
                    java.lang.reflect.Field f = va.getDeclaredField("sDurationScale");
                    f.setAccessible(true);
                    f.setFloat(null, target);
                } catch (Throwable ignore) {}
            }
        } catch (Throwable ignore) {}
    }

    public static void applyUiStyle(String style) {
        if (style == null) style = "telegram";
        put("hudgram_ui_style", style);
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

    public static int customAccent() {
        if (!accentLoaded) {
            accentLoaded = true;
            cachedAccent = 0;
            String c = get("hudgram_accent", "default");
            if (c != null && !c.isEmpty() && !"default".equals(c) && !"auto".equals(c)) {
                try {
                    cachedAccent = android.graphics.Color.parseColor(c) | 0xFF000000;
                } catch (Throwable ignore) {
                    cachedAccent = 0;
                }
            }
        }
        return cachedAccent;
    }

    public static int customAccentOn() {
        int c = customAccent();
        if (c == 0) return 0;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return lum > 0.62 ? 0xFF1B1030 : 0xFFFFFFFF;
    }

    public static int accentColor() {
        int custom = customAccent();
        if (custom != 0) return custom;
        switch (uiStyle()) {
            case "m3": return 0xFFD0BCFF;
            case "liquid": return 0xFFFFFFFF;
            case "nothing": return 0xFFFFFFFF;
            case "wsn": return 0xFFEF5350;
            default: return Theme.getColor(Theme.key_featuredStickers_addButton);
        }
    }

    public static int accentOnColor() {
        int custom = customAccentOn();
        if (custom != 0) return custom;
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
