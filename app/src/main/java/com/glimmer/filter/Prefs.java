package com.glimmer.filter;

import android.content.Context;
import android.content.SharedPreferences;

/** Filter settings. Sliders are stored as 0..100 and mapped to shader values. */
final class Prefs {
    static final String TARGET_PACKAGE = "com.roblox.client";

    static final String[] NAMES = {
            "Sharpen", "Contrast", "Saturation", "Warmth", "Glow", "Vignette", "Brightness"};
    static final String[] PRESET_NAMES = {"Off", "Vivid", "Crisp", "Cinematic", "Warm"};
    static final int[][] PRESETS = {
            {0, 50, 50, 50, 0, 0, 50},
            {30, 58, 72, 55, 25, 0, 52},
            {75, 56, 58, 50, 0, 0, 50},
            {40, 64, 45, 45, 35, 45, 46},
            {20, 55, 60, 75, 20, 10, 52}};

    static volatile boolean saver = true;
    static volatile boolean hud = true;
    static volatile boolean clip = false;
    static volatile int clipSecs = 30;
    static volatile boolean shotBtn = false;
    static volatile boolean smart = false;
    static volatile boolean floatBtns = false;
    static final int[] progress = PRESETS[0].clone();
    /** Mapped shader values, read by the GL thread. */
    static volatile float[] values = map(progress);

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("glimmer", Context.MODE_PRIVATE);
    }

    static void load(Context c) {
        SharedPreferences s = sp(c);
        for (int i = 0; i < progress.length; i++) {
            progress[i] = s.getInt("p" + i, PRESETS[0][i]);
        }
        saver = s.getBoolean("saver", true);
        hud = s.getBoolean("hud", true);
        clip = s.getBoolean("clip", false);
        clipSecs = s.getInt("clipSecs", 30);
        shotBtn = s.getBoolean("shotBtn", false);
        smart = s.getBoolean("smart", false);
        floatBtns = s.getBoolean("floatBtns", false);
        values = map(progress);
    }

    static void setSaver(Context c, boolean v) {
        saver = v;
        sp(c).edit().putBoolean("saver", v).apply();
    }

    static void setClip(Context c, boolean v) {
        clip = v;
        sp(c).edit().putBoolean("clip", v).apply();
    }

    static void setClipSecs(Context c, int v) {
        clipSecs = v;
        sp(c).edit().putInt("clipSecs", v).apply();
    }

    static void setShotBtn(Context c, boolean v) {
        shotBtn = v;
        sp(c).edit().putBoolean("shotBtn", v).apply();
    }

    static void setFloatBtns(Context c, boolean v) {
        floatBtns = v;
        sp(c).edit().putBoolean("floatBtns", v).apply();
    }

    static void setSmart(Context c, boolean v) {
        smart = v;
        sp(c).edit().putBoolean("smart", v).apply();
    }

    static void setHud(Context c, boolean v) {
        hud = v;
        sp(c).edit().putBoolean("hud", v).apply();
    }

    static void set(Context c, int index, int p) {
        progress[index] = p;
        sp(c).edit().putInt("p" + index, p).apply();
        values = map(progress);
    }

    static void applyPreset(Context c, int preset) {
        applyValues(c, PRESETS[preset]);
    }

    // ---- Custom presets: stored as a JSON array of {"n": name, "v": [7 ints]} ----

    static final int MAX_CUSTOM = 20;

    static final class Custom {
        String name;
        final int[] v;
        Custom(String name, int[] v) { this.name = name; this.v = v; }
    }

    static java.util.List<Custom> loadCustom(Context c) {
        java.util.List<Custom> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(sp(c).getString("custom", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                org.json.JSONArray v = o.getJSONArray("v");
                int[] vals = PRESETS[0].clone();
                for (int k = 0; k < vals.length && k < v.length(); k++) {
                    vals[k] = Math.max(0, Math.min(100, v.getInt(k)));
                }
                out.add(new Custom(o.getString("n"), vals));
            }
        } catch (org.json.JSONException ignored) {
            // Corrupt data: start with an empty list rather than crash.
        }
        return out;
    }

    static void saveCustom(Context c, java.util.List<Custom> list) {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            for (Custom p : list) {
                org.json.JSONArray v = new org.json.JSONArray();
                for (int x : p.v) v.put(x);
                a.put(new org.json.JSONObject().put("n", p.name).put("v", v));
            }
        } catch (org.json.JSONException ignored) {
        }
        sp(c).edit().putString("custom", a.toString()).apply();
    }

    static void applyValues(Context c, int[] vals) {
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < progress.length; i++) {
            progress[i] = vals[i];
            e.putInt("p" + i, progress[i]);
        }
        e.apply();
        values = map(progress);
    }

    private static float[] map(int[] p) {
        float[] v = new float[7];
        v[0] = p[0] / 100f;                 // sharpen 0..1
        v[1] = 0.6f + p[1] / 100f * 0.8f;   // contrast 0.6..1.4
        v[2] = p[2] / 100f * 2f;            // saturation 0..2
        v[3] = (p[3] - 50) / 50f;           // warmth -1..1
        v[4] = p[4] / 100f;                 // glow 0..1
        v[5] = p[5] / 100f;                 // vignette 0..1
        v[6] = 0.7f + p[6] / 100f * 0.6f;   // brightness 0.7..1.3
        return v;
    }

    private Prefs() {}
}
