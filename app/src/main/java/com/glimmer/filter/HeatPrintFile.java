package com.glimmer.filter;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Glue for the Heat fingerprint: keeps the learned data in heat.json and works out the current look.
 * Does nothing (no reads, no writes, no work) unless Prefs.heatPrint is on.
 */
final class HeatPrintFile {
    private static final String FILE = "heat.json";
    /** In memory once loaded; the source of truth while the app runs. Guarded by the class lock. */
    private static HeatPrint data;
    private static final Object FILE_LOCK = new Object();
    /** A load is queued on Sessions.IO. Guarded by the class lock. */
    private static boolean loading;

    // Cached look key, recomputed only when the sliders or heavy effects change.
    private static float[] keyValues;
    private static float[] keyFx;
    private static int keyHeavyBits = -1;
    private static String key;

    /**
     * A play session starts (Sessions.begin, main thread). If the file isn't loaded yet it is read on Sessions.IO;
     * a freshly loaded HeatPrint already starts a new session. Only if the feature is on.
     */
    static synchronized void sessionStart(Context c) {
        if (!Prefs.heatPrint) return;
        if (data == null) loadLater(c); else data.sessionStart();
    }

    /** Once a second while Roblox is in front and the shade is closed, only when Prefs.heatPrint is on. */
    static synchronized void onSecond(Context c, float tempC, boolean charging) {
        if (data == null) { loadLater(c); return; }   // seconds before the file is loaded are skipped
        data.onSecond(keyNow(c), tempC, charging, android.os.SystemClock.elapsedRealtime());
    }

    /** The JSON to save at the end of a session, or null when there is nothing to save. Main thread. */
    static synchronized String snapshotJson() {
        if (data == null || !Prefs.heatPrint) return null;
        data.prune();
        try {
            JSONObject k = new JSONObject();
            for (Map.Entry<String, HeatPrint.Entry> e : data.entries.entrySet()) {
                k.put(e.getKey(), new JSONObject().put("m", e.getValue().minutes)
                        .put("r", Math.round(e.getValue().rise * 100) / 100.0));
            }
            return new JSONObject().put("v", 1).put("ss", Math.round(data.startSum * 10) / 10.0)
                    .put("sn", data.startN).put("k", k).toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Writes a snapshot (on Sessions.IO, so writes keep their order). */
    static void write(Context c, String json) {
        if (json == null) return;
        synchronized (FILE_LOCK) {
            try {
                Sessions.writeAtomic(file(c), json.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                DebugLog.log("Couldn't save heat data: " + e);
            }
        }
    }

    /** Forget heat data: memory now, the file on Sessions.IO (after any write already queued). */
    static void forget(Context c) {
        synchronized (HeatPrintFile.class) { data = new HeatPrint(); }
        Sessions.IO.execute(() -> { synchronized (FILE_LOCK) { file(c).delete(); } });
    }

    /** One line per learned look, sorted by minutes recorded (background thread). Empty when nothing is learned. */
    static List<String> summary(Context c) {
        List<String> out = new ArrayList<>();
        ensure(c);
        synchronized (HeatPrintFile.class) {
            List<Map.Entry<String, HeatPrint.Entry>> l = new ArrayList<>(data.entries.entrySet());
            l.sort((a, b) -> Integer.compare(b.getValue().minutes, a.getValue().minutes));
            float start = data.typicalStart();
            for (Map.Entry<String, HeatPrint.Entry> e : l) {
                out.add(label(e.getKey()) + ": " + HeatPrint.describe(e.getValue(), start));
            }
        }
        return out;
    }

    /** "Current look (label): ..." for the settings screen (background thread). */
    static String currentLine(Context c) {
        ensure(c);
        synchronized (HeatPrintFile.class) {
            String k = keyNow(c);
            return "Current look (" + label(k) + "): " + HeatPrint.describe(data.entries.get(k), data.typicalStart());
        }
    }

    /** "look|heavy names" -> "look + heavy names". */
    static String label(String k) {
        int i = k.lastIndexOf('|');
        if (i < 0) return k;
        String look = k.substring(0, i), heavy = k.substring(i + 1);
        return heavy.isEmpty() ? look : look + " + " + heavy;
    }

    /** Only under the class lock. */
    private static String keyNow(Context c) {
        float[] v = Prefs.values, fx = Prefs.fxValues;
        int bits = (Prefs.localContrast ? 1 : 0) | (Prefs.edgeSmooth ? 2 : 0) | (Prefs.visibilityBoost ? 4 : 0);
        if (key != null && v == keyValues && fx == keyFx && bits == keyHeavyBits) return key;
        keyValues = v;
        keyFx = fx;
        keyHeavyBits = bits;
        int[] p = Prefs.progress.clone();
        String look = null;
        int bi = Prefs.matchBuiltIn(p);
        if (bi >= 0) look = Prefs.PRESET_NAMES[bi];
        else {
            for (Prefs.Custom cu : Prefs.loadCustom(c)) {
                if (java.util.Arrays.equals(cu.v, p)) { look = cu.name; break; }
            }
        }
        if (look == null) look = "Your own sliders";
        look = look.replace('|', '/');
        // Heavy effects, in a fixed (sorted) order.
        List<String> heavy = new ArrayList<>();
        if (fx[8] > 0f) heavy.add("Color fringe");
        if (fx[0] > 0f) heavy.add("Ground gloss");
        if (Prefs.localContrast) heavy.add("Lift dark areas");
        if (Prefs.edgeSmooth) heavy.add("Smooth jagged edges");
        if (Prefs.visibilityBoost) heavy.add("Visibility boost");
        key = look + "|" + String.join(", ", heavy);
        return key;
    }

    /** Under the class lock: queue one load on Sessions.IO. */
    private static void loadLater(Context c) {
        if (loading) return;
        loading = true;
        Context app = c.getApplicationContext();
        Sessions.IO.execute(() -> ensure(app));
    }

    /** Background thread, not under the class lock: loads the file once (the read happens outside the class lock). */
    private static void ensure(Context c) {
        synchronized (HeatPrintFile.class) { if (data != null) { loading = false; return; } }
        HeatPrint h = read(c);
        synchronized (HeatPrintFile.class) {
            if (data == null) data = h;
            loading = false;
        }
    }

    private static HeatPrint read(Context c) {
        HeatPrint data = new HeatPrint();
        synchronized (FILE_LOCK) {
            try {
                File f = file(c);
                if (!f.exists()) return data;
                JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                data.startSum = (float) o.optDouble("ss", 0);
                data.startN = Math.max(0, o.optInt("sn", 0));
                if (data.startN == 0 || !(data.startSum > 0)) { data.startSum = 0; data.startN = 0; }
                JSONObject k = o.optJSONObject("k");
                if (k == null) return data;
                for (Iterator<String> it = k.keys(); it.hasNext(); ) {
                    String name = it.next();
                    JSONObject e = k.optJSONObject(name);
                    if (e == null) continue;
                    HeatPrint.Entry en = new HeatPrint.Entry();
                    en.minutes = Math.max(0, e.optInt("m", 0));
                    en.rise = (float) e.optDouble("r", 0);
                    if (Float.isNaN(en.rise)) en.rise = 0;
                    if (en.minutes > 0) data.entries.put(name, en);
                }
            } catch (Exception e) {
                DebugLog.log("Couldn't read heat data: " + e);
            }
        }
        return data;
    }

    private static File file(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), FILE);
    }

    private HeatPrintFile() {}
}
