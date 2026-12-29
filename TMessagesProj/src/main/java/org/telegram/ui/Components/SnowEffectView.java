package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Random;

public class SnowEffectView extends View {
    private static class Flake {
        float x,y,r,speed,drift,phase;
    }
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Flake[] flakes = new Flake[0];
    private final Random rnd = new Random();
    private int mode = 0; // 0 off,1 light,2 strong,3 blizzard
    private long last;

    public SnowEffectView(Context context) {
        super(context);
        paint.setColor(0xCCFFFFFF);
    }

    public void setMode(int mode) {
        if (this.mode == mode) return;
        this.mode = mode;
        int count = mode == 1 ? 60 : mode == 2 ? 140 : mode == 3 ? 260 : 0;
        flakes = new Flake[count];
        for (int i = 0; i < count; i++) flakes[i] = make(true);
        setVisibility(count == 0 ? GONE : VISIBLE);
        invalidate();
    }

    private Flake make(boolean randomY) {
        Flake f = new Flake();
        f.x = rnd.nextFloat();
        f.y = randomY ? rnd.nextFloat() : -rnd.nextFloat() * 0.1f;
        f.r = 1.5f + rnd.nextFloat() * (mode >= 3 ? 4.5f : 3f);
        f.speed = (mode == 1 ? 0.03f : mode == 2 ? 0.06f : 0.10f) + rnd.nextFloat() * 0.05f;
        f.drift = (rnd.nextFloat() - 0.5f) * (mode >= 3 ? 0.02f : 0.01f);
        f.phase = rnd.nextFloat() * 10f;
        return f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mode == 0 || flakes.length == 0) return;
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 16f : Math.min(48f, now - last);
        last = now;
        int w = getWidth();
        int h = getHeight();
        for (int i = 0; i < flakes.length; i++) {
            Flake f = flakes[i];
            f.phase += dt * 0.002f;
            f.y += f.speed * dt / 1000f;
            f.x += (f.drift + (float)Math.sin(f.phase) * 0.003f) * dt / 16f;
            if (f.y > 1.05f || f.x < -0.1f || f.x > 1.1f) flakes[i] = f = make(false);
            paint.setAlpha(mode == 1 ? 150 : mode == 2 ? 190 : 220);
            canvas.drawCircle(f.x * w, f.y * h, f.r * getResources().getDisplayMetrics().density, paint);
        }
        invalidate();
    }
}
