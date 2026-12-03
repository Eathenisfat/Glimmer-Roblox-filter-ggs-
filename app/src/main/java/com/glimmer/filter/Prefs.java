package com.glimmer.filter;

import android.content.Context;
import android.content.SharedPreferences;

/** Filter settings. Sliders are stored as 0..100 and mapped to shader values. */
final class Prefs {
    static final String TARGET_PACKAGE = "com.roblox.client";

    static final String[] NAMES = {
            "Sharpen", "Contrast", "Saturation", "Warmth", "Glow", "Vignette", "Brightness",
            "Shadows", "Highlights"};
    static final int COUNT = NAMES.length;
    static final String[] PRESET_NAMES = {"Off", "Vivid", "Crisp", "Cinematic", "Warm"};
    static final int[][] PRESETS = {
            {0, 50, 50, 50, 0, 0, 50, 50, 50},
            {30, 58, 72, 55, 25, 0, 52, 50, 50},
            {75, 56, 58, 50, 0, 0, 50, 50, 50},
            {40, 64, 45, 45, 35, 45, 46, 50, 50},
            {20, 55, 60, 75, 20, 10, 52, 50, 50}};

    /** Render quality: share of full resolution the filter draws at. */
    static final String[] QUALITY_NAMES = {"Full", "High", "Medium", "Low"};
    static final float[] QUALITY_SCALE = {1f, 0.85f, 0.7f, 0.5f};
    static volatile int quality = 0;

    // Clip quality
    static final String[] CLIP_RES_NAMES = {"720p", "1080p"};
    static final int[] CLIP_RES_MAX = {1280, 1920};
    static final int[] CLIP_FPS = {30, 60};
    static volatile int clipRes = 0;      // index into CLIP_RES_*
    static volatile int clipFpsIdx = 1;   // index into CLIP_FPS

    // Save feedback and extra screenshot
    static volatile boolean vibrate = true;
    static volatile boolean sound = false;
    static volatile boolean rawShot = false;

    // Stats overlay layout
    static final String[] HUD_ITEMS = {"Ping", "FPS", "Battery", "Temperature", "Time played"};
    static final boolean[] hudItem = {true, true, true, true, true};
    static final String[] HUD_POS_NAMES = {"Top left", "Top right", "Bottom left", "Bottom right"};
    static volatile int hudPos = 1;
    static final String[] HUD_SIZE_NAMES = {"Small", "Medium", "Large"};
    static final int[] HUD_SIZE_SP = {9, 11, 14};
    static volatile int hudSize = 1;
    static volatile int hudBg = 60; // background darkness 0..100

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
        quality = Math.max(0, Math.min(QUALITY_NAMES.length - 1, s.getInt("quality", 0)));
        clipRes = Math.max(0, Math.min(1, s.getInt("clipRes", 0)));
        clipFpsIdx = Math.max(0, Math.min(1, s.getInt("clipFps", 1)));
        vibrate = s.getBoolean("vibrate", true);
        sound = s.getBoolean("sound", false);
        rawShot = s.getBoolean("rawShot", false);
        for (int i = 0; i < hudItem.length; i++) hudItem[i] = s.getBoolean("hudItem" + i, true);
        hudPos = Math.max(0, Math.min(3, s.getInt("hudPos", 1)));
        hudSize = Math.max(0, Math.min(2, s.getInt("hudSize", 1)));
        hudBg = Math.max(0, Math.min(100, s.getInt("hudBg", 60)));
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
        ClipRecorder cr = ClipRecorder.current;
        if (cr != null) cr.setSeconds(v);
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

    static void setInt(Context c, String key, int v) {
        switch (key) {
            case "clipRes": clipRes = v; break;
            case "clipFps": clipFpsIdx = v; break;
            case "hudPos": hudPos = v; break;
            case "hudSize": hudSize = v; break;
            case "hudBg": hudBg = v; break;
            default: return;
        }
        sp(c).edit().putInt(key, v).apply();
    }

    static void setBool(Context c, String key, boolean v) {
        switch (key) {
            case "vibrate": vibrate = v; break;
            case "sound": sound = v; break;
            case "rawShot": rawShot = v; break;
            default:
                if (!key.startsWith("hudItem")) return;
                hudItem[Integer.parseInt(key.substring(7))] = v;
        }
        sp(c).edit().putBoolean(key, v).apply();
    }

    static void setQuality(Context c, int v) {
        quality = v;
        sp(c).edit().putInt("quality", v).apply();
    }

    static boolean guideDone(Context c) {
        return sp(c).getBoolean("guideDone", false);
    }

    static void setGuideDone(Context c) {
        sp(c).edit().putBoolean("guideDone", true).apply();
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

    /** Index of the built-in preset matching these values, or -1. */
    static int matchBuiltIn(int[] vals) {
        for (int i = 0; i < PRESETS.length; i++) {
            if (java.util.Arrays.equals(PRESETS[i], vals)) return i;
        }
        return -1;
    }

    // ---- Preset codes, e.g. "GLIMMER:Sunset:30,58,72,55,25,0,52,55,50" ----

    static String toCode(String name, int[] vals) {
        StringBuilder sb = new StringBuilder("GLIMMER:");
        sb.append(name.replace(":", "").replace("\n", " ").trim()).append(':');
        for (int i = 0; i < vals.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(vals[i]);
        }
        return sb.toString();
    }

    /** Reads a preset code. Returns null if it isn't one. Older 7-number codes work too. */
    static Custom fromCode(String code) {
        if (code == null) return null;
        code = code.trim();
        int start = code.indexOf("GLIMMER:");
        if (start < 0) return null;
        String[] parts = code.substring(start + 8).split(":");
        if (parts.length < 2) return null;
        String name = parts[0].trim();
        String[] nums = parts[1].trim().split("\\s*,\\s*");
        if (nums.length < 7 || nums.length > COUNT) return null;
        int[] vals = PRESETS[0].clone();
        try {
            for (int i = 0; i < nums.length; i++) {
                int x = Integer.parseInt(nums[i].replaceAll("[^0-9-]", ""));
                if (x < 0 || x > 100) return null;
                vals[i] = x;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (name.isEmpty()) name = "Shared preset";
        if (name.length() > 20) name = name.substring(0, 20);
        return new Custom(name, vals);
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
        float[] v = new float[COUNT];
        v[0] = p[0] / 100f;                 // sharpen 0..1
        v[1] = 0.6f + p[1] / 100f * 0.8f;   // contrast 0.6..1.4
        v[2] = p[2] / 100f * 2f;            // saturation 0..2
        v[3] = (p[3] - 50) / 50f;           // warmth -1..1
        v[4] = p[4] / 100f;                 // glow 0..1
        v[5] = p[5] / 100f;                 // vignette 0..1
        v[6] = 0.7f + p[6] / 100f * 0.6f;   // brightness 0.7..1.3
        v[7] = (p[7] - 50) / 50f;           // shadows -1..1 (up = brighter dark areas)
        v[8] = (p[8] - 50) / 50f;           // highlights -1..1 (down = softer bright areas)
        return v;
    }

    private Prefs() {}
}
