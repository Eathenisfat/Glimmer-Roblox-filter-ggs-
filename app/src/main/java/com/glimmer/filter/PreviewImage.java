package com.glimmer.filter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Loads, crops (16:9) and stores the user's screenshot for the preview. */
final class PreviewImage {
    private static final int W = 960, H = 540;

    private static File file(Context c) {
        return new File(c.getFilesDir(), "preview.jpg");
    }

    static Bitmap loadSaved(Context c) {
        File f = file(c);
        return f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
    }

    static Bitmap fromUri(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= W && o.outHeight / (sample * 2) >= H) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap src;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                src = BitmapFactory.decodeStream(in, null, o);
            }
            if (src == null) return null;

            // Center-crop to 16:9, then scale to 960x540.
            int sw = src.getWidth(), sh = src.getHeight();
            int cw = sw, ch = sw * 9 / 16;
            if (ch > sh) { ch = sh; cw = sh * 16 / 9; }
            Bitmap crop = Bitmap.createBitmap(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch);
            Bitmap out = Bitmap.createScaledBitmap(crop, W, H, true);

            try (FileOutputStream fo = new FileOutputStream(file(c))) {
                out.compress(Bitmap.CompressFormat.JPEG, 92, fo);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    static void clear(Context c) {
        file(c).delete();
    }

    private PreviewImage() {}
}
