package com.scc.votes.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;

public final class CandidatePhotoHelper {
    private CandidatePhotoHelper() {}

    /**
     * Copies & compresses a gallery-picked image into app internal storage (max 512px JPEG)
     * so it stays lightweight, works offline, and is ready for Supabase Storage upload.
     */
    public static String saveCompressedPhoto(Context context, Uri sourceUri) {
        if (sourceUri == null) return "";
        try (InputStream is = context.getContentResolver().openInputStream(sourceUri)) {
            if (is == null) return "";
            Bitmap original = BitmapFactory.decodeStream(is);
            if (original == null) return "";

            int maxDim = 512;
            int w = original.getWidth();
            int h = original.getHeight();
            Bitmap scaled = original;
            if (w > maxDim || h > maxDim) {
                float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
                scaled = Bitmap.createScaledBitmap(original,
                        Math.max(1, Math.round(w * ratio)),
                        Math.max(1, Math.round(h * ratio)), true);
            }

            File dir = new File(context.getFilesDir(), "candidate_photos");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, "cand_" + UUID.randomUUID().toString() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            }
            if (scaled != original) scaled.recycle();
            original.recycle();
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Renders either the candidate's circular identity photo (via Glide) or their initials fallback.
     */
    public static void bindAvatar(Context context, String photoUrl, String initials,
                                  ImageView ivPhoto, TextView tvInitials) {
        if (photoUrl != null && !photoUrl.trim().isEmpty()) {
            ivPhoto.setVisibility(View.VISIBLE);
            tvInitials.setVisibility(View.GONE);
            Object model = photoUrl.startsWith("http") ? photoUrl : new File(photoUrl);
            Glide.with(context)
                    .load(model)
                    .circleCrop()
                    .into(ivPhoto);
        } else {
            ivPhoto.setVisibility(View.GONE);
            tvInitials.setVisibility(View.VISIBLE);
            tvInitials.setText(initials);
        }
    }
}
