package org.telegram.messenger;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;

import org.telegram.ui.HudgramMod;

public class HudgramNames {
    public static boolean showUsername() {
        return "1".equals(HudgramMod.get("hudgram_show_username", "1"));
    }

    public static CharSequence appendUsername(CharSequence name, String username, int color) {
        return appendUsername(name, username, 0, color, 0.82f);
    }

    public static CharSequence appendUsername(CharSequence name, String username, int color, float scale) {
        return appendUsername(name, username, 0, color, scale);
    }

    public static CharSequence appendUsername(CharSequence name, String username, long id, int color) {
        return appendUsername(name, username, id, color, 0.82f);
    }

    public static CharSequence appendUsername(CharSequence name, String username, long id, int color, float scale) {
        try {
            if (TextUtils.isEmpty(name) || !showUsername()) return name;
            String suffix;
            if (!TextUtils.isEmpty(username)) {
                suffix = "  @" + username;
            } else if (id != 0) {
                suffix = "  #" + Math.abs(id);
            } else {
                return name;
            }
            if (name.toString().contains(suffix.trim())) return name;
            SpannableStringBuilder sb = new SpannableStringBuilder(name);
            int start = sb.length();
            sb.append(suffix);
            sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new RelativeSizeSpan(scale), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return sb;
        } catch (Throwable t) {
            return name;
        }
    }
}
