package com.glimmer.filter;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.RecoverableSecurityException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Lists the clips in Movies/Glimmer: watch, share or delete them. */
public class ClipsActivity extends Activity {

    private static final int REQ_READ = 1;
    private static final int REQ_DELETE = 2;

    private static final class Clip {
        Uri uri;
        String name;
        long dateSecs, durMs, bytes;
    }

    private LinearLayout list;
    private TextView empty;

    @Override
    protected void onCreate(Bundle b) {
        Theme.apply(this); // must run before super.onCreate
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(24), dp(16), dp(24));
        TextView title = new TextView(this);
        title.setText("My clips");
        title.setTextSize(26);
        title.setTextColor(Theme.title);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);
        empty = new TextView(this);
        empty.setTextColor(Theme.small);
        empty.setPadding(0, dp(12), 0, dp(12));
        root.addView(empty);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.bg);
        sv.addView(root);
        setContentView(sv);

        // Glimmer can always see clips it saved itself. Clips from before a reinstall need
        // permission to see your videos; ask once, and work without it if you say no.
        if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences("glimmer", MODE_PRIVATE).getBoolean("askedVideo", false)) {
            getSharedPreferences("glimmer", MODE_PRIVATE).edit().putBoolean("askedVideo", true).apply();
            requestPermissions(new String[]{Manifest.permission.READ_MEDIA_VIDEO}, REQ_READ);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_READ) reload();
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_DELETE) reload();
    }

    private void reload() {
        empty.setText("Loading...");
        new Thread(() -> {
            List<Clip> clips = query();
            runOnUiThread(() -> show(clips));
        }, "glimmer-clips").start();
    }

    private List<Clip> query() {
        List<Clip> out = new ArrayList<>();
        String[] cols = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE};
        try (Cursor c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cols,
                MediaStore.Video.Media.RELATIVE_PATH + " LIKE ?", new String[]{"Movies/Glimmer%"},
                MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                Clip k = new Clip();
                k.uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0));
                k.name = c.getString(1);
                k.dateSecs = c.getLong(2);
                k.durMs = c.getLong(3);
                k.bytes = c.getLong(4);
                out.add(k);
            }
        } catch (RuntimeException e) {
            DebugLog.log("Clip list failed: " + e);
        }
        return out;
    }

    private void show(List<Clip> clips) {
        if (isDestroyed()) return;
        list.removeAllViews();
        empty.setText(clips.isEmpty()
                ? "No clips yet. Turn on clips in Glimmer, play, then tap Clip in the notification."
                : clips.size() + (clips.size() == 1 ? " clip" : " clips") + " in Movies/Glimmer");
        List<ImageView> thumbs = new ArrayList<>();
        for (Clip k : clips) thumbs.add(addRow(k));
        // Thumbnails take a moment each, so load them in the background.
        new Thread(() -> {
            for (int i = 0; i < clips.size(); i++) {
                Bitmap bmp;
                try {
                    bmp = getContentResolver().loadThumbnail(clips.get(i).uri, new Size(320, 180), null);
                } catch (Exception e) {
                    continue;
                }
                ImageView iv = thumbs.get(i);
                runOnUiThread(() -> iv.setImageBitmap(bmp));
            }
        }, "glimmer-thumbs").start();
    }

    private ImageView addRow(Clip k) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(Theme.tile);
        iv.setOnClickListener(v -> play(k));
        int w = getResources().getDisplayMetrics().widthPixels - dp(32);
        row.addView(iv, new LinearLayout.LayoutParams(w, w * 9 / 16));

        TextView info = new TextView(this);
        long secs = Math.round(k.durMs / 1000.0);
        info.setText(DateFormat.format("MMM d, h:mm a", k.dateSecs * 1000L) + "  ·  "
                + secs / 60 + ":" + String.format(java.util.Locale.US, "%02d", secs % 60) + "  ·  "
                + Formatter.formatShortFileSize(this, k.bytes));
        info.setTextColor(Theme.body);
        info.setPadding(0, dp(6), 0, 0);
        row.addView(info);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.addView(button("Watch", () -> play(k)), new LinearLayout.LayoutParams(0, -2, 1f));
        btns.addView(button("Share", () -> share(k)), new LinearLayout.LayoutParams(0, -2, 1f));
        btns.addView(button("Delete", () -> confirmDelete(k)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(btns);
        list.addView(row);
        return iv;
    }

    private void play(Clip k) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(k.uri, "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            Toast.makeText(this, "No app found to play videos.", Toast.LENGTH_LONG).show();
        }
    }

    private void share(Clip k) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("video/mp4")
                .putExtra(Intent.EXTRA_STREAM, k.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Share clip"));
    }

    private void confirmDelete(Clip k) {
        new AlertDialog.Builder(this)
                .setMessage("Delete this clip? This can't be undone.")
                .setPositiveButton("Delete", (d, w) -> delete(k))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void delete(Clip k) {
        try {
            getContentResolver().delete(k.uri, null, null);
            reload();
        } catch (RecoverableSecurityException e) {
            // A clip saved before a reinstall: Android asks you to confirm the delete itself.
            askAndroidToDelete(k);
        } catch (SecurityException e) {
            askAndroidToDelete(k);
        }
    }

    private void askAndroidToDelete(Clip k) {
        try {
            IntentSender is = MediaStore.createDeleteRequest(getContentResolver(),
                    Collections.singletonList(k.uri)).getIntentSender();
            startIntentSenderForResult(is, REQ_DELETE, null, 0, 0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't delete it. Try from your Gallery app.", Toast.LENGTH_LONG).show();
        }
    }

    private Button button(String s, Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
