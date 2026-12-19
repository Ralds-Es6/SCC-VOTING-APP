package com.scc.votes.utils;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;
import com.scc.votes.R;

/**
 * Sonner-style floating notification helper for one-time action results
 * (success, warning, error, info). Anchors cleanly above BottomNavigationView
 * when present, with symmetric margins and zero clipping.
 */
public final class AppNotifier {

    public enum Type {
        SUCCESS, WARNING, ERROR, INFO
    }

    private AppNotifier() {}

    public static void success(@NonNull Activity activity, @NonNull String title) {
        show(activity, Type.SUCCESS, title, null, Snackbar.LENGTH_SHORT);
    }

    public static void success(@NonNull Activity activity, @NonNull String title, @Nullable String message) {
        show(activity, Type.SUCCESS, title, message, Snackbar.LENGTH_SHORT);
    }

    public static void warning(@NonNull Activity activity, @NonNull String title, @Nullable String message) {
        show(activity, Type.WARNING, title, message, Snackbar.LENGTH_LONG);
    }

    public static void error(@NonNull Activity activity, @NonNull String title, @Nullable String message) {
        show(activity, Type.ERROR, title, message, Snackbar.LENGTH_LONG);
    }

    public static void info(@NonNull Activity activity, @NonNull String title, @Nullable String message) {
        show(activity, Type.INFO, title, message, Snackbar.LENGTH_SHORT);
    }

    /**
     * Subtle horizontal nudge on an already-visible inline offline banner
     * so we draw attention to it instead of stacking duplicate offline toasts.
     */
    public static void pulseBanner(@Nullable View banner) {
        if (banner == null) return;
        banner.setVisibility(View.VISIBLE);
        ObjectAnimator animator = ObjectAnimator.ofFloat(
                banner, "translationX", 0f, -10f, 10f, -6f, 6f, 0f);
        animator.setDuration(360);
        animator.start();
    }

    public static void show(@NonNull Activity activity,
                            @NonNull Type type,
                            @NonNull String title,
                            @Nullable String message,
                            int duration) {
        View root = activity.findViewById(android.R.id.content);
        if (root == null) return;
        show(root, activity.findViewById(R.id.bottomNav), type, title, message, duration);
    }

    public static void show(@NonNull View anchorRoot,
                            @Nullable View anchorAbove,
                            @NonNull Type type,
                            @NonNull String title,
                            @Nullable String message,
                            int duration) {
        Snackbar snackbar = Snackbar.make(anchorRoot, "", duration);
        if (anchorAbove != null && anchorAbove.getVisibility() == View.VISIBLE) {
            snackbar.setAnchorView(anchorAbove);
        }

        ViewGroup snackbarLayout = (ViewGroup) snackbar.getView();
        snackbarLayout.removeAllViews();
        snackbarLayout.setBackground(null);
        snackbarLayout.setBackgroundColor(Color.TRANSPARENT);
        snackbarLayout.setBackgroundTintList(null);
        snackbarLayout.setPadding(0, 0, 0, 0);
        snackbarLayout.setElevation(0f);
        snackbarLayout.setClipToPadding(false);
        snackbarLayout.setClipChildren(false);

        ViewGroup.LayoutParams lp = snackbarLayout.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(0, 0, 0, 0);
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            snackbarLayout.setLayoutParams(lp);
        }

        View custom = LayoutInflater.from(anchorRoot.getContext())
                .inflate(R.layout.view_sonner_toast, snackbarLayout, false);

        MaterialCardView card = custom.findViewById(R.id.sonnerCard);
        TextView tvBadge = custom.findViewById(R.id.tvSonnerBadge);
        TextView tvTitle = custom.findViewById(R.id.tvSonnerTitle);
        TextView tvMessage = custom.findViewById(R.id.tvSonnerMessage);
        View btnDismiss = custom.findViewById(R.id.btnSonnerDismiss);

        int badgeColor;
        int strokeColor;
        String symbol;
        switch (type) {
            case SUCCESS:
                badgeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.scc_green);
                strokeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.scc_mint_border);
                symbol = "✓";
                break;
            case WARNING:
                badgeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.scc_gold_dark);
                strokeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.scc_gold_border);
                symbol = "!";
                break;
            case ERROR:
                badgeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.danger_red);
                strokeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.danger_red_tint);
                symbol = "!";
                break;
            case INFO:
            default:
                badgeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.text_primary);
                strokeColor = ContextCompat.getColor(anchorRoot.getContext(), R.color.border_subtle);
                symbol = "i";
                break;
        }

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(badgeColor);
        tvBadge.setBackground(circle);
        tvBadge.setText(symbol);
        card.setCardBackgroundColor(ContextCompat.getColor(anchorRoot.getContext(), R.color.surface_white));
        card.setStrokeColor(strokeColor);

        tvTitle.setText(title);
        if (message != null && !message.trim().isEmpty()) {
            tvMessage.setText(message);
            tvMessage.setVisibility(View.VISIBLE);
        } else {
            tvMessage.setVisibility(View.GONE);
        }

        btnDismiss.setOnClickListener(v -> snackbar.dismiss());

        FrameLayout.LayoutParams childLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        snackbarLayout.addView(custom, childLp);
        snackbar.show();
    }
}
