package org.telegram.ui.Wallet;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Hudgram: native GramWallet card for profiles.
 * The real WalletCardComponent (2D mode) is embedded in the row; it slides in when it appears,
 * can be dragged sideways like a card and opens the wallet on tap/swipe.
 */
public class WalletProfileCard extends FrameLayout {

    private final WalletCardComponent card;
    private final Runnable onOpen;
    private final int touchSlop;

    private int currentAccount;
    private boolean slideStarted;
    private boolean dragging;
    private float downRawX;
    private float downRawY;
    private float lastRawX;

    public WalletProfileCard(Context context, int currentAccount, Runnable onOpen) {
        super(context);
        this.currentAccount = currentAccount;
        this.onOpen = onOpen;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        setClipChildren(false);
        setClipToPadding(false);
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(4), AndroidUtilities.dp(4), AndroidUtilities.dp(8));

        card = new WalletCardComponent(context, true);
        card.setDiamondOnCard(true);
        card.setCardOnClickListener(v -> openWallet());
        addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        bind(currentAccount);
    }

    public void bind(int account) {
        currentAccount = account;
        try {
            GramWallet wallet = GramWallet.getInstance(account);
            card.listen(account, wallet);
            card.update(wallet);
        } catch (Throwable ignore) {
        }
        if (isAttachedToWindow()) {
            startSlideIn();
        }
    }

    private void openWallet() {
        if (onOpen != null) {
            onOpen.run();
        }
    }

    private void startSlideIn() {
        if (slideStarted) {
            return;
        }
        slideStarted = true;
        card.setAlpha(0f);
        card.setTranslationX(AndroidUtilities.dp(84));
        card.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(480)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    private void applyDrag(float dx) {
        final int width = Math.max(1, getWidth());
        final float clamped = Utilities.clamp(dx, width * 0.42f, -width * 0.42f);
        card.setTranslationX(clamped * 0.72f);
        card.setRotationY(Utilities.clamp(-clamped / width * 16f, 10f, -10f));
        card.setAlpha(1f - Math.min(0.25f, Math.abs(clamped) / Math.max(1, AndroidUtilities.dp(360))));
    }

    private void resetCard(boolean animated) {
        card.animate().cancel();
        if (animated) {
            card.animate()
                    .translationX(0f)
                    .rotationY(0f)
                    .alpha(1f)
                    .setDuration(280)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .start();
        } else {
            card.setTranslationX(0f);
            card.setRotationY(0f);
            card.setAlpha(1f);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startSlideIn();
    }

    @Override
    protected void onDetachedFromWindow() {
        card.animate().cancel();
        card.setTranslationX(0f);
        card.setRotationY(0f);
        card.setAlpha(1f);
        dragging = false;
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = lastRawX = ev.getRawX();
                downRawY = ev.getRawY();
                dragging = false;
                card.animate().cancel();
                break;
            case MotionEvent.ACTION_MOVE: {
                final float dx = ev.getRawX() - downRawX;
                final float dy = ev.getRawY() - downRawY;
                if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                }
                break;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    lastRawX = ev.getRawX();
                    applyDrag(lastRawX - downRawX);
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (dragging) {
                    final float dx = lastRawX - downRawX;
                    final boolean open = ev.getActionMasked() == MotionEvent.ACTION_UP
                            && Math.abs(dx) > AndroidUtilities.dp(72);
                    resetCard(true);
                    if (open) {
                        post(this::openWallet);
                    }
                    dragging = false;
                    return true;
                }
                break;
            }
        }
        return super.onTouchEvent(ev);
    }
}
