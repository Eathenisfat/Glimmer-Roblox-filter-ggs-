package com.glimmer.filter;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Creates entries in the gallery (Movies/Glimmer and Pictures/Glimmer). */
final class MediaOut {
    static Uri createVideo(Context c) {
        return create(c, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ".mp4", "video/mp4",
                Environment.DIRECTORY_MOVIES + "/Glimmer");
    }

    static Uri createImage(Context c, String suffix) {
        return create(c, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, suffix + ".jpg", "image/jpeg",
                Environment.DIRECTORY_PICTURES + "/Glimmer");
    }

    private static Uri create(Context c, Uri collection, String ext, String mime, String dir) {
        // Milliseconds in the name so two saves in the same second don't clash.
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date());
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "Glimmer_" + stamp + ext);
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        return c.getContentResolver().insert(collection, v);
    }

    static void publish(Context c, Uri u) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        c.getContentResolver().update(u, v, null, null);
    }

    static void discard(Context c, Uri u) {
        try { c.getContentResolver().delete(u, null, null); } catch (RuntimeException ignored) {}
    }

    private MediaOut() {}
}
