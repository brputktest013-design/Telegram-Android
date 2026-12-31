package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import org.telegram.messenger.AndroidUtilities;

public class HudgramIcons {

    public static final String SEND = "send";
    public static final String ATTACH = "attach";
    public static final String MIC = "mic";
    public static final String SEARCH = "search";
    public static final String MORE = "more";
    public static final String BACK = "back";
    public static final String MENU = "menu";

    private static final Paint ICON_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path ICON_PATH = new Path();
    private static final RectF ICON_RECT = new RectF();

    public static boolean active() {
        try {
            String s = HudgramMod.uiStyle();
            return s != null && !"telegram".equals(s);
        } catch (Throwable t) {
            return false;
        }
    }

    public static String style() {
        try {
            String s = HudgramMod.uiStyle();
            return s == null ? "telegram" : s;
        } catch (Throwable t) {
            return "telegram";
        }
    }

    private static String kindForName(String name) {
        if (name == null) return null;
        String n = name.toLowerCase();
        if (n.contains("search")) return SEARCH;
        if (n.equals("ic_ab_other") || n.equals("msg_menu") || n.equals("ic_ab_drawer") || n.equals("menu") || n.contains("more_vert") || n.contains("more_horiz") || n.equals("more")) {
            return MORE;
        }
        if (n.equals("send_plane_24") || n.equals("attach_send") || n.equals("input_schedule") || n.equals("send_outline") || n.equals("send_plane")) {
            return SEND;
        }
        if (n.contains("mic")) return MIC;
        if (n.contains("attach")) return ATTACH;
        if (n.equals("ic_ab_back") || n.equals("msg_back") || n.equals("ic_back")) return BACK;
        return null;
    }

    public static Drawable get(Context ctx, int resId) {
        Drawable orig = null;
        try {
            orig = ctx.getResources().getDrawable(resId);
        } catch (Throwable ignore) {}
        return wrap(ctx, resId, orig);
    }

    public static Drawable wrap(Context ctx, int resId, Drawable original) {
        if (!active() || original == null) return original;
        try {
            String name = ctx.getResources().getResourceEntryName(resId);
            String kind = kindForName(name);
            if (kind == null) return original;
            return new StyleIconDrawable(kind, original.getIntrinsicWidth() > 0 ? original.getIntrinsicWidth() : AndroidUtilities.dp(24),
                    original.getIntrinsicHeight() > 0 ? original.getIntrinsicHeight() : AndroidUtilities.dp(24));
        } catch (Throwable t) {
            return original;
        }
    }

    public static boolean isStyleIconRes(Context ctx, int resId) {
        if (!active()) return false;
        try {
            return kindForName(ctx.getResources().getResourceEntryName(resId)) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    // ===== back arrow / menu icon hooks =====

    public static boolean drawBack(Canvas canvas, Drawable d, Paint src) {
        if (!active() || d == null || src == null) return false;
        try {
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0) w = AndroidUtilities.dp(24);
            if (h <= 0) h = AndroidUtilities.dp(24);
            int color = src.getColor();
            int alpha = src.getAlpha();
            drawShape(canvas, d, BACK, color, alpha, w, h, true, src.getColorFilter());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean drawMenu(Canvas canvas, Drawable d, int color, int alpha) {
        if (!active() || d == null) return false;
        try {
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0) w = AndroidUtilities.dp(24);
            if (h <= 0) h = AndroidUtilities.dp(24);
            drawShape(canvas, d, MENU, color, alpha, w, h, true, null);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void drawShape(Canvas canvas, Drawable d, String kind, int color, int alpha, int w, int h, boolean inBounds, ColorFilter cf) {
        ICON_PAINT.reset();
        ICON_PAINT.setAntiAlias(true);
        ICON_PAINT.setColor(color | 0xFF000000);
        if (cf != null) ICON_PAINT.setColorFilter(cf);
        int colorAlpha = (color >>> 24) & 0xFF;
        int effAlpha = alpha;
        if (inBounds) {
            effAlpha = (int) (alpha * (colorAlpha / 255f));
        }
        ICON_PAINT.setAlpha(Math.max(0, Math.min(255, effAlpha)));
        String st = style();
        canvas.save();
        float left = 0, top = 0;
        if (inBounds && d != null) {
            Rect b = d.getBounds();
            left = b.left;
            top = b.top;
        }
        float sc = Math.min(w, h) / 24f;
        float ox = (w - 24f * sc) / 2f;
        float oy = (h - 24f * sc) / 2f;
        canvas.translate(left + ox, top + oy);
        canvas.scale(sc, sc);
        if ("nothing".equals(st)) {
            drawDotMatrix(canvas, kind);
        } else if ("liquid".equals(st)) {
            drawLiquid(canvas, kind);
        } else if ("wsn".equals(st)) {
            drawWsn(canvas, kind);
        } else {
            drawM3(canvas, kind);
        }
        canvas.restore();
    }

    // ===== Material 3 (rounded) =====
    private static void drawM3(Canvas canvas, String kind) {
        Paint p = ICON_PAINT;
        if (SEND.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(3.4f, 19.8f);
            ICON_PATH.lineTo(20.8f, 12f);
            ICON_PATH.lineTo(3.4f, 4.2f);
            ICON_PATH.lineTo(3.4f, 9.9f);
            ICON_PATH.lineTo(14.4f, 12f);
            ICON_PATH.lineTo(3.4f, 14.1f);
            ICON_PATH.close();
            p.setStyle(Paint.Style.FILL_AND_STROKE);
            p.setStrokeWidth(1.5f);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(ICON_PATH, p);
        } else if (ATTACH.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(15.8f, 7.2f);
            ICON_PATH.lineTo(9.2f, 13.8f);
            ICON_PATH.cubicTo(7.8f, 15.2f, 9.8f, 17.2f, 11.2f, 15.8f);
            ICON_PATH.lineTo(17.6f, 9.4f);
            ICON_PATH.cubicTo(19.6f, 7.4f, 16.6f, 4.4f, 14.6f, 6.4f);
            ICON_PATH.lineTo(7.0f, 14.0f);
            ICON_PATH.cubicTo(4.6f, 16.4f, 8.4f, 20.2f, 10.8f, 17.8f);
            ICON_PATH.lineTo(16.4f, 12.2f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.0f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(ICON_PATH, p);
        } else if (MIC.equals(kind)) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(8.2f, 2.8f, 15.8f, 14.2f, 3.8f, 3.8f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.9f);
            p.setStrokeCap(Paint.Cap.ROUND);
            ICON_RECT.set(4.8f, 5.8f, 19.2f, 18.2f);
            canvas.drawArc(ICON_RECT, 0, 180, false, p);
            canvas.drawLine(12f, 18.1f, 12f, 21.3f, p);
            canvas.drawLine(8.4f, 21.3f, 15.6f, 21.3f, p);
        } else if (SEARCH.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.1f);
            p.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawCircle(10.4f, 10.4f, 6.2f, p);
            p.setStrokeWidth(2.5f);
            canvas.drawLine(15.1f, 15.1f, 20.2f, 20.2f, p);
        } else if (MORE.equals(kind)) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(5.4f, 12f, 1.75f, p);
            canvas.drawCircle(12f, 12f, 1.75f, p);
            canvas.drawCircle(18.6f, 12f, 1.75f, p);
        } else if (BACK.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawLine(20.2f, 12f, 4.6f, 12f, p);
            ICON_PATH.reset();
            ICON_PATH.moveTo(11.2f, 5.2f);
            ICON_PATH.lineTo(4.4f, 12f);
            ICON_PATH.lineTo(11.2f, 18.8f);
            canvas.drawPath(ICON_PATH, p);
        } else if (MENU.equals(kind)) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(3.6f, 5.4f, 20.4f, 7.6f, 1.1f, 1.1f, p);
            canvas.drawRoundRect(3.6f, 10.9f, 20.4f, 13.1f, 1.1f, 1.1f, p);
            canvas.drawRoundRect(3.6f, 16.4f, 20.4f, 18.6f, 1.1f, 1.1f, p);
        }
    }

    // ===== Liquid Glass (outline + gloss) =====
    private static void drawLiquid(Canvas canvas, String kind) {
        Paint p = ICON_PAINT;
        int baseAlpha = p.getAlpha();
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (SEND.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(3.6f, 19.8f);
            ICON_PATH.lineTo(20.4f, 12f);
            ICON_PATH.lineTo(3.6f, 4.2f);
            ICON_PATH.lineTo(3.6f, 10.2f);
            ICON_PATH.lineTo(13.8f, 12f);
            ICON_PATH.lineTo(3.6f, 13.8f);
            ICON_PATH.close();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            canvas.drawPath(ICON_PATH, p);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha((int) (baseAlpha * 0.45f));
            canvas.drawCircle(6.4f, 9.4f, 1.0f, p);
        } else if (ATTACH.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(15.8f, 7.2f);
            ICON_PATH.lineTo(9.2f, 13.8f);
            ICON_PATH.cubicTo(7.8f, 15.2f, 9.8f, 17.2f, 11.2f, 15.8f);
            ICON_PATH.lineTo(17.6f, 9.4f);
            ICON_PATH.cubicTo(19.6f, 7.4f, 16.6f, 4.4f, 14.6f, 6.4f);
            ICON_PATH.lineTo(7.0f, 14.0f);
            ICON_PATH.cubicTo(4.6f, 16.4f, 8.4f, 20.2f, 10.8f, 17.8f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f);
            canvas.drawPath(ICON_PATH, p);
            p.setAlpha((int) (baseAlpha * 0.4f));
            canvas.drawLine(14.4f, 6.2f, 16.4f, 8.2f, p);
        } else if (MIC.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.7f);
            canvas.drawRoundRect(8.4f, 3.0f, 15.6f, 14.2f, 3.6f, 3.6f, p);
            ICON_RECT.set(5.0f, 6.0f, 19.0f, 18.0f);
            canvas.drawArc(ICON_RECT, 0, 180, false, p);
            canvas.drawLine(12f, 18.0f, 12f, 21.2f, p);
            canvas.drawLine(8.6f, 21.2f, 15.4f, 21.2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha((int) (baseAlpha * 0.45f));
            canvas.drawRoundRect(9.6f, 4.6f, 11.0f, 10.6f, 0.7f, 0.7f, p);
        } else if (SEARCH.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.9f);
            p.setAlpha((int) (baseAlpha * 0.55f));
            canvas.drawCircle(10.4f, 10.4f, 7.1f, p);
            p.setAlpha(baseAlpha);
            p.setStrokeWidth(1.7f);
            canvas.drawCircle(10.4f, 10.4f, 5.4f, p);
            p.setStrokeWidth(2.2f);
            canvas.drawLine(15.2f, 15.2f, 20.2f, 20.2f, p);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha((int) (baseAlpha * 0.5f));
            canvas.drawCircle(8.4f, 8.4f, 1.2f, p);
        } else if (MORE.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f);
            canvas.drawCircle(5.4f, 12f, 2.0f, p);
            canvas.drawCircle(12f, 12f, 2.0f, p);
            canvas.drawCircle(18.6f, 12f, 2.0f, p);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha((int) (baseAlpha * 0.6f));
            canvas.drawCircle(5.4f, 12f, 0.7f, p);
            canvas.drawCircle(12f, 12f, 0.7f, p);
            canvas.drawCircle(18.6f, 12f, 0.7f, p);
        } else if (BACK.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.4f);
            p.setAlpha((int) (baseAlpha * 0.4f));
            canvas.drawCircle(12f, 12f, 9.2f, p);
            p.setAlpha(baseAlpha);
            p.setStrokeWidth(2.0f);
            canvas.drawLine(19.4f, 12f, 5.0f, 12f, p);
            ICON_PATH.reset();
            ICON_PATH.moveTo(11.0f, 5.6f);
            ICON_PATH.lineTo(4.6f, 12f);
            ICON_PATH.lineTo(11.0f, 18.4f);
            canvas.drawPath(ICON_PATH, p);
        } else if (MENU.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.0f);
            canvas.drawLine(4.2f, 6.4f, 19.8f, 6.4f, p);
            canvas.drawLine(4.2f, 12f, 19.8f, 12f, p);
            canvas.drawLine(4.2f, 17.6f, 19.8f, 17.6f, p);
            p.setAlpha((int) (baseAlpha * 0.4f));
            p.setStrokeWidth(1.0f);
            canvas.drawLine(4.2f, 4.9f, 19.8f, 4.9f, p);
        }
    }

    // ===== WSN (sharp angular) =====
    private static void drawWsn(Canvas canvas, String kind) {
        Paint p = ICON_PAINT;
        p.setStrokeCap(Paint.Cap.SQUARE);
        p.setStrokeJoin(Paint.Join.MITER);
        if (SEND.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(2.8f, 20.2f);
            ICON_PATH.lineTo(21.2f, 12f);
            ICON_PATH.lineTo(2.8f, 3.8f);
            ICON_PATH.lineTo(6.8f, 12f);
            ICON_PATH.close();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.1f);
            canvas.drawPath(ICON_PATH, p);
            canvas.drawLine(6.8f, 12f, 14.4f, 12f, p);
        } else if (ATTACH.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(16.2f, 6.8f);
            ICON_PATH.lineTo(9.0f, 14.0f);
            ICON_PATH.lineTo(11.4f, 16.4f);
            ICON_PATH.lineTo(18.6f, 9.2f);
            ICON_PATH.close();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.0f);
            canvas.drawPath(ICON_PATH, p);
            ICON_PATH.reset();
            ICON_PATH.moveTo(11.0f, 16.8f);
            ICON_PATH.lineTo(7.6f, 20.2f);
            ICON_PATH.lineTo(5.2f, 17.8f);
            ICON_PATH.lineTo(8.6f, 14.4f);
            canvas.drawPath(ICON_PATH, p);
            canvas.drawLine(13.4f, 4.6f, 19.4f, 10.6f, p);
        } else if (MIC.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.1f);
            canvas.drawRect(8.4f, 2.8f, 15.6f, 13.8f, p);
            ICON_PATH.reset();
            ICON_PATH.moveTo(5.2f, 10.6f);
            ICON_PATH.lineTo(7.6f, 17.8f);
            ICON_PATH.lineTo(16.4f, 17.8f);
            ICON_PATH.lineTo(18.8f, 10.6f);
            canvas.drawPath(ICON_PATH, p);
            canvas.drawLine(12f, 17.8f, 12f, 21.4f, p);
            canvas.drawLine(8.2f, 21.4f, 15.8f, 21.4f, p);
        } else if (SEARCH.equals(kind)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f);
            canvas.drawCircle(10.2f, 10.2f, 6.0f, p);
            canvas.drawLine(14.8f, 14.8f, 20.6f, 20.6f, p);
            canvas.drawLine(18.6f, 15.6f, 20.6f, 20.6f, p);
        } else if (MORE.equals(kind)) {
            p.setStyle(Paint.Style.FILL);
            ICON_PATH.reset();
            for (int i = 0; i < 3; i++) {
                float cx = 5.2f + i * 6.8f;
                ICON_PATH.moveTo(cx, 9.8f);
                ICON_PATH.lineTo(cx + 2.3f, 12f);
                ICON_PATH.lineTo(cx, 14.2f);
                ICON_PATH.lineTo(cx - 2.3f, 12f);
                ICON_PATH.close();
            }
            canvas.drawPath(ICON_PATH, p);
        } else if (BACK.equals(kind)) {
            ICON_PATH.reset();
            ICON_PATH.moveTo(3.6f, 12f);
            ICON_PATH.lineTo(10.4f, 5.0f);
            ICON_PATH.lineTo(10.4f, 9.2f);
            ICON_PATH.lineTo(20.4f, 9.2f);
            ICON_PATH.lineTo(20.4f, 14.8f);
            ICON_PATH.lineTo(10.4f, 14.8f);
            ICON_PATH.lineTo(10.4f, 19.0f);
            ICON_PATH.close();
            p.setStyle(Paint.Style.FILL);
            canvas.drawPath(ICON_PATH, p);
        } else if (MENU.equals(kind)) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawRect(3.4f, 5.0f, 20.6f, 7.4f, p);
            canvas.drawRect(3.4f, 10.8f, 16.4f, 13.2f, p);
            canvas.drawRect(3.4f, 16.6f, 20.6f, 19.0f, p);
        }
    }

    // ===== Nothing (dot matrix) =====
    private static final String[] DOT_SEND = {
            "00001000",
            "00001100",
            "11111110",
            "11111111",
            "11111110",
            "00001100",
            "00001000",
            "00000000"
    };
    private static final String[] DOT_ATTACH = {
            "00111100",
            "01000010",
            "01000010",
            "01000010",
            "11000010",
            "01000010",
            "01000010",
            "00111100"
    };
    private static final String[] DOT_MIC = {
            "00111100",
            "00111100",
            "00111100",
            "00111100",
            "10111101",
            "01011010",
            "00011000",
            "00011000"
    };
    private static final String[] DOT_SEARCH = {
            "00111100",
            "01000010",
            "01000010",
            "01000010",
            "00111100",
            "00001100",
            "00000110",
            "00000011"
    };
    private static final String[] DOT_MORE = {
            "00000000",
            "00000000",
            "00000000",
            "00000000",
            "00101010",
            "00000000",
            "00000000",
            "00000000"
    };
    private static final String[] DOT_BACK = {
            "00010000",
            "00110000",
            "01100000",
            "11111110",
            "11111110",
            "01100000",
            "00110000",
            "00010000"
    };
    private static final String[] DOT_MENU = {
            "11111111",
            "00000000",
            "00000000",
            "11111111",
            "00000000",
            "00000000",
            "11111111",
            "00000000"
    };

    private static void drawDotMatrix(Canvas canvas, String kind) {
        String[] pat;
        if (SEND.equals(kind)) pat = DOT_SEND;
        else if (ATTACH.equals(kind)) pat = DOT_ATTACH;
        else if (MIC.equals(kind)) pat = DOT_MIC;
        else if (SEARCH.equals(kind)) pat = DOT_SEARCH;
        else if (MORE.equals(kind)) pat = DOT_MORE;
        else if (BACK.equals(kind)) pat = DOT_BACK;
        else pat = DOT_MENU;
        Paint p = ICON_PAINT;
        p.setStyle(Paint.Style.FILL);
        float cell = 24f / 8f;
        float rad = 1.02f;
        for (int r = 0; r < pat.length; r++) {
            String row = pat[r];
            for (int c = 0; c < row.length(); c++) {
                if (row.charAt(c) == '1') {
                    canvas.drawCircle((c + 0.5f) * cell, (r + 0.5f) * cell, rad, p);
                }
            }
        }
    }

    // ===== Drawable wrapper =====
    public static class StyleIconDrawable extends Drawable {
        private final String kind;
        private final int width;
        private final int height;
        private int alpha = 255;
        private ColorFilter colorFilter;

        public StyleIconDrawable(String kind, int width, int height) {
            this.kind = kind;
            this.width = width > 0 ? width : AndroidUtilities.dp(24);
            this.height = height > 0 ? height : AndroidUtilities.dp(24);
        }

        @Override
        public int getIntrinsicWidth() {
            return width;
        }

        @Override
        public int getIntrinsicHeight() {
            return height;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            ICON_PAINT.reset();
            ICON_PAINT.setAntiAlias(true);
            ICON_PAINT.setColor(0xFFFFFFFF);
            ICON_PAINT.setAlpha(alpha);
            ICON_PAINT.setColorFilter(colorFilter);
            int save = canvas.save();
            canvas.translate(b.left, b.top);
            float sc = Math.min(w, h) / 24f;
            float ox = (w - 24f * sc) / 2f;
            float oy = (h - 24f * sc) / 2f;
            canvas.translate(ox, oy);
            canvas.scale(sc, sc);
            String st = style();
            if ("nothing".equals(st)) {
                drawDotMatrix(canvas, kind);
            } else if ("liquid".equals(st)) {
                drawLiquid(canvas, kind);
            } else if ("wsn".equals(st)) {
                drawWsn(canvas, kind);
            } else {
                drawM3(canvas, kind);
            }
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int a) {
            alpha = a;
            invalidateSelf();
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            colorFilter = cf;
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
