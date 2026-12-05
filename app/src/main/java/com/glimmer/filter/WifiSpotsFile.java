package com.glimmer.filter;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Glue for "Remember Wi-Fi networks": wifi-spots.json = {"v":1,"n":{hash:{"r":[0,1],"t":ms}}}.
 * Holds only salted hashes, never a network name or address. Used only from a lag check (background
 * thread) and the "Clear Wi-Fi history" button, and only when the feature is on.
 */
final class WifiSpotsFile {
    private static final String FILE = "wifi-spots.json";

    /** Records one result and returns the network's summary line. Background thread. */
    static synchronized String record(Context c, String hash, boolean laggy) {
        Map<String, WifiSpots.Spot> m = read(c);
        WifiSpots.record(m, hash, laggy, System.currentTimeMillis());
        write(c, m);
        WifiSpots.Spot s = m.get(hash);
        return WifiSpots.summary(s == null ? null : s.r);
    }

    /** Deletes all saved results. */
    static synchronized void clear(Context c) {
        file(c).delete();
    }

    private static Map<String, WifiSpots.Spot> read(Context c) {
        Map<String, WifiSpots.Spot> m = new HashMap<>();
        File f = file(c);
        if (!f.exists()) return m;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            JSONObject n = o.optJSONObject("n");
            if (n == null) return m;
            for (Iterator<String> it = n.keys(); it.hasNext(); ) {
                String h = it.next();
                JSONObject e = n.optJSONObject(h);
                if (e == null) continue;
                JSONArray a = e.optJSONArray("r");
                WifiSpots.Spot s = new WifiSpots.Spot();
                s.hash = h;
                int len = a == null ? 0 : Math.min(a.length(), WifiSpots.KEEP_RESULTS);
                int from = a == null ? 0 : a.length() - len;
                s.r = new int[len];
                for (int i = 0; i < len; i++) s.r[i] = a.optInt(from + i) == 1 ? 1 : 0;
                s.t = e.optLong("t", 0L);
                m.put(h, s);
            }
        } catch (Exception e) {
            DebugLog.log("Wi-Fi memory: saved data was unreadable, starting fresh");
        }
        return m;
    }

    private static void write(Context c, Map<String, WifiSpots.Spot> m) {
        try {
            JSONObject n = new JSONObject();
            for (WifiSpots.Spot s : m.values()) {
                JSONArray a = new JSONArray();
                for (int x : s.r) a.put(x);
                n.put(s.hash, new JSONObject().put("r", a).put("t", s.t));
            }
            String json = new JSONObject().put("v", 1).put("n", n).toString();
            Sessions.writeAtomic(file(c), json.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            DebugLog.log("Wi-Fi memory: couldn't save (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static File file(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), FILE);
    }

    private WifiSpotsFile() {}
}
