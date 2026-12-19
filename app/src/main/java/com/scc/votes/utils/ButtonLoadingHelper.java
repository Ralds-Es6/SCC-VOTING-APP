package com.scc.votes.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.swiperefreshlayout.widget.CircularProgressDrawable;

import com.google.android.material.button.MaterialButton;
import com.scc.votes.R;

/**
 * Adds a crisp, animated CircularProgressDrawable spinner inside any MaterialButton
 * while preserving bright text contrast (using setClickable(false) instead of
 * Material's washed-out disabled state) and a brief ~400ms minimum visual spin.
 */
public final class ButtonLoadingHelper {
    public static final long MIN_LOADING_MS = 400L;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static final class SavedState {
        final CharSequence text;
        final Drawable icon;
        final ColorStateList iconTint;
        final int iconGravity;
        final int iconSize;
        final float alpha;
        final CircularProgressDrawable spinner;
        final long startTimeMs;

        SavedState(MaterialButton btn, CircularProgressDrawable spinner) {
            this.text = btn.getText();
            this.icon = btn.getIcon();
            this.iconTint = btn.getIconTint();
            this.iconGravity = btn.getIconGravity();
            this.iconSize = btn.getIconSize();
            this.alpha = btn.getAlpha();
            this.spinner = spinner;
            this.startTimeMs = SystemClock.elapsedRealtime();
        }
    }

    private ButtonLoadingHelper() {}

    public static void start(@NonNull MaterialButton button,
                             @NonNull String loadingText,
                             @ColorInt int spinnerColor) {
        if (button.getTag(R.id.btn_loading_state_tag) instanceof SavedState) {
            button.setText(loadingText);
            return;
        }

        Context ctx = button.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;

        CircularProgressDrawable spinner = new CircularProgressDrawable(ctx);
        spinner.setStrokeWidth(2.6f * dp);
        spinner.setCenterRadius(7.5f * dp);
        spinner.setStrokeCap(Paint.Cap.ROUND);
        spinner.setColorSchemeColors(spinnerColor);

        int sizePx = (int) (20 * dp);
        spinner.setBounds(0, 0, sizePx, sizePx);

        button.setTag(R.id.btn_loading_state_tag, new SavedState(button, spinner));

        // Keep button enabled so text stays crisp white/colored, block clicks with setClickable(false)
        button.setClickable(false);
        button.setAlpha(0.90f);
        button.setIconTint(null);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconSize(sizePx);
        button.setIconPadding((int) (10 * dp));
        button.setIcon(spinner);
        button.setText(loadingText);

        spinner.start();
        button.invalidate();
    }

    public static void updateText(@NonNull MaterialButton button, @NonNull String loadingText) {
        button.setText(loadingText);
    }

    public static void finish(@NonNull MaterialButton button, @NonNull Runnable afterMinDelay) {
        Object tag = button.getTag(R.id.btn_loading_state_tag);
        long elapsed = (tag instanceof SavedState)
                ? (SystemClock.elapsedRealtime() - ((SavedState) tag).startTimeMs)
                : MIN_LOADING_MS;
        long remaining = Math.max(0L, MIN_LOADING_MS - elapsed);

        if (remaining == 0L) {
            restore(button);
            afterMinDelay.run();
        } else {
            MAIN_HANDLER.postDelayed(() -> {
                restore(button);
                afterMinDelay.run();
            }, remaining);
        }
    }

    public static void restore(@NonNull MaterialButton button) {
        Object tag = button.getTag(R.id.btn_loading_state_tag);
        if (tag instanceof SavedState) {
            SavedState state = (SavedState) tag;
            if (state.spinner != null) {
                state.spinner.stop();
            }
            button.setIcon(state.icon);
            button.setIconTint(state.iconTint);
            button.setIconGravity(state.iconGravity);
            button.setIconSize(state.iconSize);
            button.setText(state.text);
            button.setAlpha(state.alpha);
            button.setTag(R.id.btn_loading_state_tag, null);
        }
        button.setClickable(true);
        button.setEnabled(true);
    }
}
