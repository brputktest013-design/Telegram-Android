package org.telegram.ui;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.HudgramVerification;
import org.telegram.ui.ActionBar.Theme;

public class HudgramCapsule {
    public static boolean show() {
        return !"0".equals(HudgramMod.get("hudgram_capsule_show", "1"));
    }

    public static String style() {
        return HudgramMod.get("hudgram_capsule_style", "glass");
    }

    public static boolean pulse() {
        return "1".equals(HudgramMod.get("hudgram_capsule_pulse", "0"));
    }

    public static int glow() {
        try { return Integer.parseInt(HudgramMod.get("hudgram_capsule_glow", "8")); } catch (Throwable t) { return 8; }
    }

    public static float textSizeSp() {
        try { return Float.parseFloat(HudgramMod.get("hudgram_capsule_size", "12.5")); } catch (Throwable t) { return 12.5f; }
    }

    public static String icon() {
        return HudgramMod.get("hudgram_capsule_icon", "✦");
    }

    public static String customText() {
        return HudgramMod.get("hudgram_capsule_text", "");
    }

    public static String label(long uid, String username, boolean self) {
        String t = customText();
        if (t != null && !t.trim().isEmpty()) return t.trim();
        return HudgramVerification.labelFor(uid, username, self);
    }

    public static CharSequence fullText(long uid, String username, boolean self) {
        String l = label(uid, username, self);
        if (l == null || l.isEmpty()) return "";
        String ic = icon();
        if (ic == null || ic.isEmpty()) return l;
        return ic + "  " + l;
    }

    private static int alpha(int color, float a) {
        int ia = Math.max(0, Math.min(255, (int) (255 * a)));
        return (color & 0x00FFFFFF) | (ia << 24);
    }

    public static int baseColor() {
        String c = HudgramMod.get("hudgram_capsule_color", "auto");
        if (c != null && !"auto".equals(c) && !c.isEmpty()) {
            try { return Color.parseColor(c); } catch (Throwable ignore) {}
        }
        return HudgramMod.accentColor();
    }

    public static int textColor() {
        String st = style();
        if ("gold".equals(st)) return 0xFF3A2A00;
        if ("matte".equals(st)) return HudgramMod.mainTextColor();
        return 0xFFFFFFFF;
    }

    public static Drawable background() {
        int radius = 18;
        int base = baseColor();
        String st = style();
        int glow = glow();
        int innerFill1, innerFill2, innerFill3 = 0, stroke;

        if ("aurora".equals(st)) {
            float[] hsv = new float[3];
            Color.colorToHSV(base | 0xFF000000, hsv);
            hsv[0] = (hsv[0] + 60f) % 360f;
            int second = Color.HSVToColor(hsv);
            hsv[0] = (hsv[0] + 60f) % 360f;
            int third = Color.HSVToColor(hsv);
            innerFill1 = alpha(base, 0.85f);
            innerFill2 = alpha(second, 0.85f);
            innerFill3 = alpha(third, 0.75f);
            stroke = 0x99FFFFFF;
        } else if ("gold".equals(st)) {
            innerFill1 = 0xFFFFF8E1;
            innerFill2 = 0xFFFFE082;
            innerFill3 = 0xFFC8961E;
            stroke = 0xFFFFF3C4;
        } else if ("matte".equals(st)) {
            switch (HudgramMod.uiStyle()) {
                case "m3": innerFill1 = 0xFF2A2730; break;
                case "liquid": innerFill1 = 0xFF2A1D45; break;
                case "nothing": innerFill1 = 0xFF1B1B1D; break;
                case "wsn": innerFill1 = 0xFF2A1515; break;
                default: innerFill1 = Theme.getColor(Theme.key_windowBackgroundWhite); break;
            }
            innerFill2 = innerFill1;
            stroke = alpha(base, 0.75f);
        } else { // glass
            boolean auto = "auto".equals(HudgramMod.get("hudgram_capsule_color", "auto"));
            if (auto) {
                innerFill1 = 0x73FFFFFF;
                innerFill2 = 0x24FFFFFF;
                innerFill3 = 0x4DFFFFFF;
                stroke = alpha(base, 0.55f);
            } else {
                innerFill1 = alpha(base, 0.50f);
                innerFill2 = 0x1FFFFFFF;
                innerFill3 = alpha(base, 0.28f);
                stroke = 0x99FFFFFF;
            }
        }

        GradientDrawable inner = innerFill3 != 0
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{innerFill1, innerFill2, innerFill3})
                : new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{innerFill1, innerFill2});
        inner.setShape(GradientDrawable.RECTANGLE);
        inner.setCornerRadius(AndroidUtilities.dp(radius));
        inner.setStroke(Math.max(1, AndroidUtilities.dp(1)), stroke);

        if (glow <= 0) {
            return inner;
        }
        GradientDrawable halo = new GradientDrawable();
        halo.setShape(GradientDrawable.RECTANGLE);
        halo.setCornerRadius(AndroidUtilities.dp(radius + 1));
        halo.setColor(0x00000000);
        int glowColor = "gold".equals(st) ? 0xFFFFD54F : base;
        halo.setStroke(Math.max(1, AndroidUtilities.dp(glow >= 18 ? 4 : 3)), alpha(glowColor, glow >= 18 ? 0.65f : 0.40f));

        LayerDrawable ld = new LayerDrawable(new Drawable[]{halo, inner});
        int inset = AndroidUtilities.dp(2);
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }
}
