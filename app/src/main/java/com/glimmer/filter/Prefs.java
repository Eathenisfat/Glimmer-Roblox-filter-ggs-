package com.glimmer.filter;

import android.content.Context;
import android.content.SharedPreferences;

/** Filter settings. Sliders are stored as 0..100 and mapped to shader values. */
final class Prefs {
    static final String TARGET_PACKAGE = "com.roblox.client";

    static final String[] NAMES = Presets.NAMES;
    static final int COUNT = Presets.COUNT;
    static final String[] PRESET_NAMES = Presets.PRESET_NAMES;
    static final int[][] PRESETS = Presets.PRESETS;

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
    static final String[] HUD_ITEMS = {"Ping", "FPS", "Battery", "Temperature", "Time played",
            "Battery drain per hour"};
    /** Drain per hour is new, so it starts off; the rest start on. */
    static final boolean[] HUD_DEFAULT = {true, true, true, true, true, false};
    static final boolean[] hudItem = HUD_DEFAULT.clone();
    /** Show only the FPS, in big text. */
    static volatile boolean hudMinimal = false;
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
    /** Look for a newer Glimmer on GitHub when the app opens (at most once a day). */
    static volatile boolean autoUpdate = true;
    /** The "Advanced settings" section is open. */
    static volatile boolean advOpen = false;
    // AI look. Needs the player's own key for the chosen service (Ollama needs an address instead).
    // Keys stay on this phone and are never logged or put in bug reports.
    static volatile int aiProvider = 0;
    static final String[] aiKeys = {"", "", "", ""};
    static final String[] aiModels = AiApi.DEFAULT_MODEL.clone();
    /** Address of your Ollama computer, e.g. 192.168.1.5:11434. */
    static volatile String aiUrl = "";
    static volatile int aiStyle = 0;
    /** Index into AiLook.LIVE_SECS: how often live mode sends a new picture. */
    static volatile int aiLiveIdx = 2;
    static volatile String aiCustom = "";
    /** The player has read the notice that a picture is sent to the chosen service when they tap. */
    static volatile boolean aiConsent = false;
    // Claude connection (MCP). Off until the player allows it; the server only runs while the filter does.
    static volatile boolean mcpAllowed = false;
    static volatile String mcpToken = "";
    static volatile int mcpPort = 8765;
    /** Index of the active game profile, or -1 for none. */
    static volatile int activeProfile = -1;
    /** Extra effects (see Effects), stored as 0..100. */
    static final int[] fxProgress = Effects.DEFAULT.clone();
    static volatile float[] fxValues = Effects.map(fxProgress);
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
        for (int i = 0; i < hudItem.length; i++) hudItem[i] = s.getBoolean("hudItem" + i, HUD_DEFAULT[i]);
        hudMinimal = s.getBoolean("hudMinimal", false);
        autoUpdate = s.getBoolean("autoUpdate", true);
        advOpen = s.getBoolean("advOpen", false);
        activeProfile = s.getInt("activeProfile", -1);
        aiProvider = Math.max(0, Math.min(AiApi.NAMES.length - 1, s.getInt("aiProvider", 0)));
        for (int i = 0; i < aiKeys.length; i++) {
            aiKeys[i] = s.getString("aiKey" + i, "");
            aiModels[i] = s.getString("aiModel" + i, AiApi.DEFAULT_MODEL[i]);
        }
        aiUrl = s.getString("aiUrl", "");
        aiStyle = Math.max(0, Math.min(AiLook.CUSTOM, s.getInt("aiStyle", 0)));
        aiLiveIdx = Math.max(0, Math.min(AiLook.LIVE_SECS.length - 1, s.getInt("aiLiveIdx", 2)));
        aiCustom = s.getString("aiCustom", "");
        aiConsent = s.getBoolean("aiConsent", false);
        mcpAllowed = s.getBoolean("mcpAllowed", false);
        mcpToken = s.getString("mcpToken", "");
        mcpPort = Math.max(1024, Math.min(65535, s.getInt("mcpPort", 8765)));
        hudPos = Math.max(0, Math.min(3, s.getInt("hudPos", 1)));
        hudSize = Math.max(0, Math.min(2, s.getInt("hudSize", 1)));
        hudBg = Math.max(0, Math.min(100, s.getInt("hudBg", 60)));
        for (int i = 0; i < Effects.COUNT; i++) fxProgress[i] = s.getInt("fx" + i, Effects.DEFAULT[i]);
        fxValues = Effects.map(Effects.clamp(fxProgress));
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
            case "hudMinimal": hudMinimal = v; break;
            case "autoUpdate": autoUpdate = v; break;
            case "advOpen": advOpen = v; break;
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

    /** 0 = follow the phone, 1 = light, 2 = dark. */
    static int themeMode(Context c) {
        return Math.max(0, Math.min(2, sp(c).getInt("theme", 0)));
    }

    static void setThemeMode(Context c, int v) {
        sp(c).edit().putInt("theme", v).apply();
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
        saveToActiveProfile(c);
    }

    static void set(Context c, int index, int p) {
        progress[index] = p;
        sp(c).edit().putInt("p" + index, p).apply();
        values = map(progress);
        saveToActiveProfile(c);
    }

    /** Sets all extra effects at once (kept in safe ranges). */
    static synchronized void setFx(Context c, int[] v) {
        int[] ok = Effects.clamp(v);
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < Effects.COUNT; i++) {
            fxProgress[i] = ok[i];
            e.putInt("fx" + i, ok[i]);
        }
        e.apply();
        fxValues = Effects.map(fxProgress);
    }

    static void setFxOne(Context c, int index, int v) {
        int[] now = fxProgress.clone();
        now[index] = v;
        setFx(c, now);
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
        return Presets.encode(name, vals);
    }

    /** Reads a preset code. Returns null if it isn't one. Older 7-number codes work too. */
    static Custom fromCode(String code) {
        Presets.Decoded d = Presets.decode(code);
        return d == null ? null : new Custom(d.name, d.values);
    }

    static void applyValues(Context c, int[] vals) {
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < progress.length; i++) {
            progress[i] = vals[i];
            e.putInt("p" + i, progress[i]);
        }
        e.apply();
        values = map(progress);
        saveToActiveProfile(c);
    }

    // ---- Game profiles ----

    static java.util.List<Profiles.Profile> loadProfiles(Context c) {
        return Profiles.parse(sp(c).getString("profiles", ""));
    }

    private static void saveProfiles(Context c, java.util.List<Profiles.Profile> list) {
        sp(c).edit().putString("profiles", Profiles.serialize(list)).apply();
    }

    private static void setActiveProfile(Context c, int idx) {
        activeProfile = idx;
        sp(c).edit().putInt("activeProfile", idx).apply();
    }

    /** The active profile remembers every change to the sliders and the stats overlay switch. */
    private static synchronized void saveToActiveProfile(Context c) {
        int a = activeProfile;
        if (a < 0) return;
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        if (a >= list.size()) { setActiveProfile(c, -1); return; }
        Profiles.Profile p = list.get(a);
        System.arraycopy(progress, 0, p.v, 0, p.v.length);
        p.hud = hud;
        saveProfiles(c, list);
    }

    /** Switch to a profile (or -1 for none): its sliders and stats overlay choice take over. */
    static synchronized void selectProfile(Context c, int idx) {
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        if (idx < 0 || idx >= list.size()) { setActiveProfile(c, -1); return; }
        activeProfile = -1; // so applying the values doesn't write them back
        Profiles.Profile p = list.get(idx);
        applyValues(c, p.v);
        hud = p.hud;
        sp(c).edit().putBoolean("hud", hud).apply();
        setActiveProfile(c, idx);
    }

    /** Makes a profile from the current settings and switches to it. False if there are too many. */
    static synchronized boolean addProfile(Context c, String name) {
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        if (list.size() >= Profiles.MAX) return false;
        list.add(new Profiles.Profile(Profiles.cleanName(name), progress.clone(), hud));
        saveProfiles(c, list);
        setActiveProfile(c, list.size() - 1);
        return true;
    }

    static synchronized void renameProfile(Context c, int idx, String name) {
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        if (idx < 0 || idx >= list.size()) return;
        list.get(idx).name = Profiles.cleanName(name);
        saveProfiles(c, list);
    }

    static synchronized void deleteProfile(Context c, int idx) {
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        if (idx < 0 || idx >= list.size()) return;
        list.remove(idx);
        saveProfiles(c, list);
        setActiveProfile(c, Profiles.activeAfterDelete(activeProfile, idx));
    }

    /** Name of the active profile, or null if none is active. */
    static String activeProfileName(Context c) {
        int a = activeProfile;
        if (a < 0) return null;
        java.util.List<Profiles.Profile> list = loadProfiles(c);
        return a < list.size() ? list.get(a).name : null;
    }

    // ---- AI look ----

    static String aiKey() { return aiKeys[aiProvider]; }

    static String aiModel() { return aiModels[aiProvider]; }

    /** Ready = the notice was accepted, and there's a key (or an address, for Ollama). */
    static boolean aiReady() {
        if (!aiConsent) return false;
        return AiApi.needsKey(aiProvider) ? !aiKey().isEmpty() : AiApi.ollamaBase(aiUrl) != null;
    }

    /**
     * @param newKeys one per service; null or blank entries keep the key already saved
     * @param models  one per service; blank entries fall back to the default model
     */
    static void setAi(Context c, int provider, String[] newKeys, String[] models, String url,
            int style, String custom, int liveIdx) {
        aiProvider = Math.max(0, Math.min(AiApi.NAMES.length - 1, provider));
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < aiKeys.length; i++) {
            if (newKeys != null && newKeys[i] != null && !newKeys[i].trim().isEmpty()) {
                aiKeys[i] = newKeys[i].replaceAll("\\s", "");
            }
            String m = models != null && models[i] != null ? models[i].trim() : "";
            aiModels[i] = m.isEmpty() ? AiApi.DEFAULT_MODEL[i] : m;
            e.putString("aiKey" + i, aiKeys[i]).putString("aiModel" + i, aiModels[i]);
        }
        aiUrl = url == null ? "" : url.trim();
        aiStyle = Math.max(0, Math.min(AiLook.CUSTOM, style));
        aiCustom = custom == null ? "" : custom.trim();
        aiLiveIdx = Math.max(0, Math.min(AiLook.LIVE_SECS.length - 1, liveIdx));
        e.putInt("aiLiveIdx", aiLiveIdx).putInt("aiProvider", aiProvider).putString("aiUrl", aiUrl).putInt("aiStyle", aiStyle)
                .putString("aiCustom", aiCustom).apply();
    }

    static void setAiConsent(Context c, boolean v) {
        aiConsent = v;
        sp(c).edit().putBoolean("aiConsent", v).apply();
    }

    /** Forgets every saved key (and the Ollama address) and turns AI look off. */
    static void removeAiKeys(Context c) {
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < aiKeys.length; i++) { aiKeys[i] = ""; e.remove("aiKey" + i); }
        aiUrl = "";
        aiConsent = false;
        e.remove("aiUrl").putBoolean("aiConsent", false).apply();
    }

    // ---- Claude connection (MCP) ----

    static void setMcpAllowed(Context c, boolean v) {
        mcpAllowed = v;
        sp(c).edit().putBoolean("mcpAllowed", v).apply();
        if (v) ensureMcpToken(c);
    }

    /** Makes a token the first time one is needed. */
    static synchronized String ensureMcpToken(Context c) {
        if (mcpToken.isEmpty()) {
            mcpToken = McpAuth.newToken();
            sp(c).edit().putString("mcpToken", mcpToken).apply();
        }
        return mcpToken;
    }

    static synchronized void regenerateMcpToken(Context c) {
        mcpToken = McpAuth.newToken();
        sp(c).edit().putString("mcpToken", mcpToken).apply();
    }

    static void setMcpPort(Context c, int port) {
        mcpPort = Math.max(1024, Math.min(65535, port));
        sp(c).edit().putInt("mcpPort", mcpPort).apply();
    }

    // ---- Update check ----

    static long lastUpdateCheck(Context c) { return sp(c).getLong("lastUpdateCheck", 0L); }

    static void setLastUpdateCheck(Context c, long ms) { sp(c).edit().putLong("lastUpdateCheck", ms).apply(); }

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
