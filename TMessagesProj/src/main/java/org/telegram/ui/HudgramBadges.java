package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocalConfig;
import org.telegram.messenger.R;

import java.util.ArrayList;

/**
 * Hudgram: native verification badges for the local "Owner / Major / Hold" modes.
 * Uses Telegram's own drawables instead of server emoji statuses so the badge is always visible offline.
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

    /**
     * Builds a small composite badge:
     * owner  = verified check + golden crown,
     * major  = verified check + premium star,
     * hold   = verified check,
     * off    = null.
     */
    public static Drawable createBadge(Context context, String mode) {
        if (context == null || TextUtils.isEmpty(mode) || MODE_OFF.equals(mode)) {
            return null;
        }
        final ArrayList<Drawable> icons = new ArrayList<>();
        final Drawable verified = ContextCompat.getDrawable(context, R.drawable.verified_profile);
        if (verified != null) {
            icons.add(verified.mutate());
        }
        if (MODE_OWNER.equals(mode)) {
            Drawable crown = ContextCompat.getDrawable(context, R.drawable.filled_rating_crown);
            if (crown != null) {
                crown = crown.mutate();
                crown.setTint(0xFFFFC107);
                icons.add(crown);
            }
        } else if (MODE_MAJOR.equals(mode)) {
            Drawable star = ContextCompat.getDrawable(context, R.drawable.msg_premium_liststar);
            if (star != null) {
                star = star.mutate();
                star.setColorFilter(0xFF8774E1, PorterDuff.Mode.SRC_IN);
                icons.add(star);
            }
        } else if (!MODE_HOLD.equals(mode)) {
            return null;
        }
        if (icons.isEmpty()) {
            return null;
        }
        return new ModeBadgeDrawable(icons, AndroidUtilities.dp(20), AndroidUtilities.dp(2));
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
