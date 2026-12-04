package com.glimmer.filter;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Asks GitHub whether a newer Glimmer release exists. It only reads the public "latest release"
 * page for this project; nothing about you or your phone is sent.
 */
final class UpdateCheck {
    private static final String API_URL =
            "https://api.github.com/repos/Eathenisfat/Glimmer-Roblox-filter-ggs-/releases/latest";

    static final class Info {
        boolean ok;      // false: couldn't reach GitHub or read the answer
        boolean newer;   // a higher version than this one exists
        String tag;      // e.g. "v0.3.0"
        String page;     // the release page to open
        String current;  // this app's version
    }

    interface Callback {
        /** Runs on the main thread. */
        void done(Info info);
    }

    static String localVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "0";
        }
    }

    static void run(Context c, Callback cb) {
        final String current = localVersion(c);
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Info info = new Info();
            info.current = current;
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(API_URL).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setRequestProperty("Accept", "application/vnd.github+json");
                h.setRequestProperty("User-Agent", "Glimmer-update-check");
                int code = h.getResponseCode();
                if (code == 404) {            // no release published yet: nothing newer
                    info.ok = true;
                } else if (code == 200) {
                    String json = read(h.getInputStream());
                    info.tag = Versions.tagFromJson(json);
                    info.page = Versions.pageFromJson(json);
                    info.ok = info.tag != null;
                    info.newer = info.ok && Versions.isNewer(info.tag, current);
                }
            } catch (Exception e) {
                DebugLog.log("Update check failed: " + e);
            } finally {
                if (h != null) h.disconnect();
            }
            DebugLog.log("Update check: ok=" + info.ok + ", latest=" + info.tag + ", this=" + current);
            main.post(() -> cb.done(info));
        }, "glimmer-update").start();
    }

    private static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n, total = 0;
        while ((n = in.read(buf)) > 0 && (total += n) < 200_000) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private UpdateCheck() {}
}
