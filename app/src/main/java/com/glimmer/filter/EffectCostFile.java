package com.glimmer.filter;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Glue for Battery cost per effect: keeps one small sample per usable play session in battery-cost.json.
 * Nothing is read or written unless Prefs.batteryCost is on (or you open / clear the data yourself).
 */
final class EffectCostFile {
    private static final String FILE = "battery-cost.json";
    private static final Object LOCK = new Object();

    /** Which effects are on right now, in EffectCost.IDS order. Reads Prefs only. */
    static boolean[] maskNow() {
        float[] v = Prefs.values, fx = Prefs.fxValues;
        return new boolean[]{
                v[0] > 0f,                                   // sharp
                v[4] > 0f,                                   // glow
                Prefs.hud,                                   // hud
                Prefs.clip,                                  // clip
                Prefs.localContrast,                         // local
                Prefs.edgeSmooth,                            // fxaa
                Prefs.visibilityBoost,                       // vis
                Prefs.autoExposure,                          // autoExp
                Prefs.autoLook,                              // autoLook
                Prefs.lutOn && Prefs.lutLook != 0,           // lut
                fx[0] > 0f,                                  // gloss
                fx[8] > 0f,                                  // fringe
                Prefs.motionSharp && Prefs.motionSharpAmt > 0, // motion
                Prefs.stutterOn};                            // stutter
    }

    /** Appends a sample and keeps the last KEEP (background thread). */
    static void append(Context c, EffectCost.Sample s) {
        synchronized (LOCK) {
            List<EffectCost.Sample> all = loadLocked(c);
            all.add(s);
            while (all.size() > EffectCost.KEEP) all.remove(0);
            try {
                JSONArray a = new JSONArray();
                for (EffectCost.Sample x : all) {
                    JSONObject on = new JSONObject();
                    for (int i = 0; i < EffectCost.COUNT && i < x.on.length; i++) {
                        if (x.on[i] >= 0) on.put(EffectCost.IDS[i], Math.round(x.on[i] * 100) / 100.0);
                    }
                    a.put(new JSONObject().put("h", Math.round(x.hours * 1000) / 1000.0)
                            .put("d", Math.round(x.drain * 10) / 10.0).put("on", on));
                }
                Sessions.writeAtomic(file(c), new JSONObject().put("v", 1).put("s", a).toString()
                        .getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                DebugLog.log("Couldn't save battery cost data: " + e);
            }
        }
    }

    static List<EffectCost.Sample> load(Context c) {
        synchronized (LOCK) {
            return loadLocked(c);
        }
    }

    static void clear(Context c) {
        synchronized (LOCK) {
            file(c).delete();
        }
    }

    private static List<EffectCost.Sample> loadLocked(Context c) {
        List<EffectCost.Sample> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            JSONArray a = o.optJSONArray("s");
            if (a == null) return out;
            for (int i = 0; i < a.length(); i++) {
                JSONObject s = a.optJSONObject(i);
                if (s == null) continue;
                float h = (float) s.optDouble("h", 0), d = (float) s.optDouble("d", -1);
                if (!(h > 0) || !(d >= 0)) continue;
                float[] on = new float[EffectCost.COUNT];
                JSONObject m = s.optJSONObject("on");
                for (int k = 0; k < EffectCost.COUNT; k++) {
                    double v = m == null ? -1 : m.optDouble(EffectCost.IDS[k], -1);
                    on[k] = Double.isNaN(v) ? -1f : (float) v; // missing id = unknown, skipped for that effect
                }
                out.add(new EffectCost.Sample(h, d, on));
            }
        } catch (Exception e) {
            DebugLog.log("Couldn't read battery cost data: " + e);
        }
        return out;
    }

    private static File file(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), FILE);
    }

    private EffectCostFile() {}
}
