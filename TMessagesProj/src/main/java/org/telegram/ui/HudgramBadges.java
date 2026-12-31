package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocalConfig;
import org.telegram.messenger.R;

import java.util.ArrayList;

/**
 * Hudgram: native verification badges for the local "Owner / Major / Hold" modes
 * plus the "Hudgram developer" badge shown to the right of the nickname.
 */
public final class HudgramBadges {

    public static final String MODE_OWNER = "owner";
    public static final String MODE_MAJOR = "major";
    public static final String MODE_HOLD = "hold";
    public static final String MODE_OFF = "off";

    private HudgramBadges() {
    }

    public static String getSelfVerificationMode(Context context) {
        if (context == null) {
            return MODE_OFF;
        }
        try {
            SharedPreferences sp = context.getSharedPreferences(LocalConfig.PREFS, Context.MODE_PRIVATE);
            String mode = sp.getString("hudgram_verification_mode", MODE_OFF);
            return TextUtils.isEmpty(mode) ? MODE_OFF : mode;
        } catch (Throwable ignore) {
            return MODE_OFF;
        }
    }

    public static boolean isVerificationActive(Context context) {
        String mode = getSelfVerificationMode(context);
        return !TextUtils.isEmpty(mode) && !MODE_OFF.equals(mode);
    }

    /**
     * Blue check (verified2_bg + verified2_fg) - the same assets Telegram uses
     * for the verification badge in profile headers.
     */
    public static Drawable createVerifiedBadge(Context context) {
        if (context == null) {
            return null;
        }
        try {
            Drawable bg = ContextCompat.getDrawable(context, R.drawable.verified2_bg);
            Drawable fg = ContextCompat.getDrawable(context, R.drawable.verified2_fg);
            if (bg == null && fg == null) {
                return null;
            }
            if (bg == null) {
                return fg.mutate();
            }
            if (fg == null) {
                return bg.mutate();
            }
            return new LayerDrawable(new Drawable[]{bg.mutate(), fg.mutate()});
        } catch (Throwable ignore) {
            return null;
        }
    }

    /**
     * Left-of-name badge:
     * hold  = verified check,
     * major = verified check + premium star,
     * owner = verified check + golden crown,
     * off   = null.
     */
    public static Drawable createBadge(Context context, String mode) {
        if (context == null || TextUtils.isEmpty(mode) || MODE_OFF.equals(mode)) {
            return null;
        }
        final Drawable verified = createVerifiedBadge(context);
        if (MODE_HOLD.equals(mode) || !MODE_OWNER.equals(mode) && !MODE_MAJOR.equals(mode)) {
            return verified;
        }
        final ArrayList<Drawable> icons = new ArrayList<>();
        if (verified != null) {
            icons.add(verified);
        }
        if (MODE_OWNER.equals(mode)) {
            Drawable crown = ContextCompat.getDrawable(context, R.drawable.filled_rating_crown);
            if (crown != null) {
                crown = crown.mutate();
                crown.setTint(0xFFFFC107);
                icons.add(crown);
            }
        } else {
            Drawable star = ContextCompat.getDrawable(context, R.drawable.msg_premium_liststar);
            if (star != null) {
                star = star.mutate();
                star.setColorFilter(0xFF8774E1, PorterDuff.Mode.SRC_IN);
                icons.add(star);
            }
        }
        if (icons.isEmpty()) {
            return null;
        }
        return new ModeBadgeDrawable(icons, AndroidUtilities.dp(18), AndroidUtilities.dp(2));
    }

    /**
     * Right-of-name "Hudgram developer" badge: red code sign &lt;/&gt;.
     */
    public static Drawable createDeveloperBadge(Context context) {
        if (context == null) {
            return null;
        }
        try {
            Drawable code = ContextCompat.getDrawable(context, R.drawable.iv_code);
            if (code == null) {
                code = ContextCompat.getDrawable(context, R.drawable.menu_feature_code);
            }
            if (code == null) {
                return null;
            }
            code = code.mutate();
            code.setColorFilter(0xFFE53935, PorterDuff.Mode.SRC_IN);
            return code;
        } catch (Throwable ignore) {
            return null;
        }
    }

    /**
     * Right-of-name "Кодер" verification badge: gradient pill with &lt;/&gt; icon and label.
     */
    public static Drawable createCoderBadge(Context context) {
        if (context == null) return null;
        try {
            return new CoderBadgeDrawable();
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static CharSequence getContentDescription(Context context, String mode) {
        if (MODE_OWNER.equals(mode)) {
            return "Владелец Telegram";
        }
        if (MODE_MAJOR.equals(mode)) {
            return "Major";
        }
        return "Подтверждённый аккаунт";
    }

    private static final class CoderBadgeDrawable extends Drawable {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint codePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float height;
        private final float paddingH;
        private final float gap;
        private final float codeWidth;
        private final float textWidth;
        private final float totalWidth;
        private int alpha = 255;
        private ColorFilter colorFilter;

        CoderBadgeDrawable() {
            height = AndroidUtilities.dp(21);
            paddingH = AndroidUtilities.dp(7);
            gap = AndroidUtilities.dp(4);
            codePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            codePaint.setTextSize(AndroidUtilities.dp(9.5f));
            codePaint.setColor(0xFFFFFFFF);
            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextSize(AndroidUtilities.dp(10));
            textPaint.setColor(0xFFFFFFFF);
            codeWidth = codePaint.measureText("</>");
            textWidth = textPaint.measureText("кодер");
            totalWidth = paddingH * 2 + codeWidth + gap + textWidth;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, AndroidUtilities.dp(1)));
            stroke.setColor(0x80FFFFFF);
        }

        @Override
        public int getIntrinsicWidth() {
            return (int) Math.ceil(totalWidth);
        }

        @Override
        public int getIntrinsicHeight() {
            return (int) Math.ceil(height);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float sx = b.width() / totalWidth;
            float sy = b.height() / height;
            canvas.save();
            canvas.translate(b.left, b.top);
            canvas.scale(sx, sy);
            float r = height / 2f;
            bg.setShader(new LinearGradient(0, 0, totalWidth, 0,
                    new int[]{0xFF7C4DFF, 0xFF5B6CFF, 0xFF00B8D4}, null, Shader.TileMode.CLAMP));
            bg.setAlpha(alpha);
            canvas.drawRoundRect(0, 0, totalWidth, height, r, r, bg);
            canvas.drawRoundRect(stroke.getStrokeWidth() / 2f, stroke.getStrokeWidth() / 2f,
                    totalWidth - stroke.getStrokeWidth() / 2f, height - stroke.getStrokeWidth() / 2f, r, r, stroke);
            Paint.FontMetrics fm = codePaint.getFontMetrics();
            float baseline = height / 2f - (fm.ascent + fm.descent) / 2f;
            canvas.drawText("</>", paddingH, baseline, codePaint);
            fm = textPaint.getFontMetrics();
            baseline = height / 2f - (fm.ascent + fm.descent) / 2f;
            canvas.drawText("кодер", paddingH + codeWidth + gap, baseline, textPaint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            codePaint.setAlpha(alpha);
            textPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            codePaint.setColorFilter(colorFilter);
            textPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class ModeBadgeDrawable extends Drawable {
        private final ArrayList<Drawable> icons;
        private final int size;
        private final int gap;
        private int alpha = 255;
        private ColorFilter colorFilter;

        ModeBadgeDrawable(ArrayList<Drawable> icons, int size, int gap) {
            this.icons = icons;
            this.size = size;
            this.gap = gap;
        }

        @Override
        public int getIntrinsicWidth() {
            return icons.size() * size + Math.max(0, icons.size() - 1) * gap;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void draw(Canvas canvas) {
            final android.graphics.Rect bounds = getBounds();
            final int totalWidth = getIntrinsicWidth();
            int x = bounds.left + (bounds.width() - totalWidth) / 2;
            final int top = bounds.top + (bounds.height() - size) / 2;
            for (int i = 0; i < icons.size(); i++) {
                Drawable icon = icons.get(i);
                icon.setBounds(x, top, x + size, top + size);
                icon.draw(canvas);
                x += size + gap;
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            for (int i = 0; i < icons.size(); i++) {
                icons.get(i).setAlpha(alpha);
            }
            invalidateSelf();
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            this.colorFilter = colorFilter;
            for (int i = 0; i < icons.size(); i++) {
                icons.get(i).setColorFilter(colorFilter);
            }
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
