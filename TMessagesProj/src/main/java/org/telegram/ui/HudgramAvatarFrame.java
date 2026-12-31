package org.telegram.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SweepGradient;

import org.telegram.messenger.AndroidUtilities;

public class HudgramAvatarFrame {
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF oval = new RectF();
    private static final Path starPath = new Path();

    public static String style() {
        return HudgramMod.get("hudgram_avatar_frame", "aurora");
    }

    public static void drawFrame(Canvas canvas, float cx, float cy, float radius) {
        String s = style();
        if ("none".equals(s) || radius < AndroidUtilities.dp(13)) return;
        try {
            float ring = Math.max(AndroidUtilities.dp(1.5f), radius * 0.085f);
            float r = radius - ring * 0.45f;
            oval.set(cx - r, cy - r, cx + r, cy + r);
            paint.setStrokeCap(Paint.Cap.ROUND);
            glowPaint.setStrokeCap(Paint.Cap.ROUND);

            if ("glass".equals(s)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ring);
                paint.setShader(new SweepGradient(cx, cy,
                        new int[]{0xD9FFFFFF, 0x33FFFFFF, 0x99E0F7FF, 0x26FFFFFF, 0xD9FFFFFF},
                        new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}));
                canvas.drawArc(oval, 0, 360, false, paint);
                paint.setShader(null);
                paint.setColor(0x4DFFFFFF);
                paint.setStrokeWidth(Math.max(AndroidUtilities.dp(1), ring * 0.35f));
                oval.inset(ring * 0.55f, ring * 0.55f);
                canvas.drawArc(oval, 0, 360, false, paint);
                oval.inset(-ring * 0.55f, -ring * 0.55f);
                paint.setColor(0xCCFFFFFF);
                paint.setStrokeWidth(ring * 0.4f);
                canvas.drawArc(oval, 205, 75, false, paint);
            } else if ("stars".equals(s)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ring);
                paint.setShader(new SweepGradient(cx, cy,
                        new int[]{0xE61B1030, 0xFF3B2A6B, 0xFF201640, 0xFF4C1D95, 0xE61B1030},
                        new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}));
                canvas.drawArc(oval, 0, 360, false, paint);
                paint.setShader(null);
                paint.setColor(0x66FFFFFF);
                paint.setStrokeWidth(Math.max(AndroidUtilities.dp(1), ring * 0.3f));
                canvas.drawArc(oval, 0, 360, false, paint);

                starPaint.setStyle(Paint.Style.FILL);
                float[] angles = {-65f, -15f, 40f, 105f, 160f, 215f, 275f};
                float[] scales = {1.15f, 0.8f, 1.35f, 0.75f, 1.05f, 0.85f, 1.25f};
                for (int i = 0; i < angles.length; i++) {
                    double a = Math.toRadians(angles[i]);
                    float px = cx + (float) Math.cos(a) * r;
                    float py = cy + (float) Math.sin(a) * r;
                    float sr = ring * 1.9f * scales[i];
                    drawStar(canvas, px, py, sr, i % 3 == 0 ? 0xFFFFE082 : 0xFFFFFFFF, starPaint);
                }
            } else if ("gold".equals(s)) {
                int[] cols = {0xFFFFF3C4, 0xFFD4A017, 0xFFFFE082, 0xFF9C6B12, 0xFFFFF3C4};
                SweepGradient sg = new SweepGradient(cx, cy, cols, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f});
                glowPaint.setStyle(Paint.Style.STROKE);
                glowPaint.setStrokeWidth(ring * 2.1f);
                glowPaint.setShader(sg);
                glowPaint.setAlpha(70);
                canvas.drawArc(oval, 0, 360, false, glowPaint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ring);
                paint.setShader(sg);
                canvas.drawArc(oval, 0, 360, false, paint);
                paint.setShader(null);
                paint.setColor(0xCCFFFDE7);
                paint.setStrokeWidth(ring * 0.32f);
                canvas.drawArc(oval, 205, 70, false, paint);
            } else { // aurora (default)
                int[] cols = {0xFF8B5CF6, 0xFFEC4899, 0xFFFFB347, 0xFF22D3EE, 0xFF8B5CF6};
                SweepGradient sg = new SweepGradient(cx, cy, cols, new float[]{0f, 0.25f, 0.5f, 0.75f, 1f});
                glowPaint.setStyle(Paint.Style.STROKE);
                glowPaint.setStrokeWidth(ring * 2.2f);
                glowPaint.setShader(sg);
                glowPaint.setAlpha(75);
                canvas.drawArc(oval, 0, 360, false, glowPaint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ring);
                paint.setShader(sg);
                canvas.drawArc(oval, 0, 360, false, paint);
                paint.setShader(null);
                paint.setColor(0x99FFFFFF);
                paint.setStrokeWidth(ring * 0.32f);
                canvas.drawArc(oval, 200, 65, false, paint);
            }
        } catch (Throwable ignore) {}
    }

    private static void drawStar(Canvas canvas, float cx, float cy, float r, int color, Paint p) {
        starPath.reset();
        float inner = r * 0.28f;
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(-90 + i * 45);
            float rr = (i % 2 == 0) ? r : inner;
            float x = cx + (float) Math.cos(a) * rr;
            float y = cy + (float) Math.sin(a) * rr;
            if (i == 0) starPath.moveTo(x, y); else starPath.lineTo(x, y);
        }
        starPath.close();
        p.setColor(color);
        canvas.drawPath(starPath, p);
    }
}
