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
            "Battery drain per hour", "1% low FPS", "Battery left"};
    /** The newer items start off; the first five start on. A missing saved key means the default. */
    static final boolean[] HUD_DEFAULT = {true, true, true, true, true, false, false, false};
    /** Index of the "1% low FPS" item (it needs frame timing). */
    static final int HUD_LOW_FPS = 6;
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
    /** Index of the active game profile, or -1 for none. */
    static volatile int activeProfile = -1;
    /** Extra effects (see Effects), stored as 0..100. */
    static final int[] fxProgress = Effects.DEFAULT.clone();
    static volatile float[] fxValues = Effects.map(fxProgress);
    // Smart picture (all off by default). Strengths are 0..100.
    static volatile boolean autoExposure = false;
    static volatile int autoExposureAmt = 50;
    static volatile boolean localContrast = false;
    static volatile int localContrastAmt = 50;
    static volatile boolean autoLook = false;
    static volatile int autoLookAmt = 60;
    static volatile boolean edgeSmooth = false;
    static volatile boolean lutOn = false;
    static volatile int lutLook = 1;          // 0 = Off, see LutBuilder.NAMES
    static volatile int lutAmt = 70;
    static volatile boolean colorBlindOn = false;
    static volatile int colorBlindMode = 2;   // 0 off, 1 protan, 2 deutan, 3 tritan
    static volatile int colorBlindAmt = 100;
    static volatile boolean visibilityBoost = false;
    static volatile int visibilityAmt = 50;
    // Performance and network (off by default).
    static volatile boolean stutterOn = false;
    static volatile boolean heatPredict = false;
    // v1.0 features. All off by default, except Crash-safe mode (it only acts after a crash, and always asks).
    static volatile boolean crashSafe = true;      // F16
    static volatile boolean heatPrint = false;     // F1 Heat fingerprint
    static volatile boolean stutterCause = false;  // F2 Guess stutter causes (needs stutterOn)
    static volatile boolean batteryCost = false;   // F8 Battery cost per effect
    static volatile boolean motionSharp = false;   // F5 Sharpen less while moving
    static volatile int motionSharpAmt = 60;       // F5 strength 0..100
    static volatile boolean wifiMemory = false;    // F13 Remember Wi-Fi networks
    /** F13: 0 = not chosen yet, 1 = network name (Location permission), 2 = router address. */
    static volatile int wifiMode = 0;

    /**
     * Frame timing is recorded only when "Record stutter details" is on (the "1% low FPS" overlay item turns
     * it on, and is turned off with it). Otherwise it costs nothing.
     */
    static boolean recordStutter() {
        return stutterOn;
    }

    /** True if any heavy effect (costs GPU) is switched on. */
    static boolean anyHeavy() {
        return localContrast || edgeSmooth || visibilityBoost || fxValues[0] > 0f || fxValues[8] > 0f;
    }

    static final int[] progress = PRESETS[0].clone();
    /** Mapped shader values, read by the GL thread. */
    static volatile float[] values = map(progress);

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("glimmer", Context.MODE_PRIVATE);
    }

    /**
     * Older versions had AI look (API keys) and the Claude connection (a secret token). Those features
     * are gone, so wipe anything they saved once, instead of leaving keys sitting on the phone.
     */
    private static void removeOldFeatureData(SharedPreferences s) {
        if (s.getBoolean("removedAiMcp", false)) return;
        SharedPreferences.Editor e = s.edit();
        for (int i = 0; i < 4; i++) { e.remove("aiKey" + i); e.remove("aiModel" + i); }
        for (String k : new String[]{"aiKey", "aiModel", "aiProvider", "aiUrl", "aiStyle", "aiCustom", "aiConsent",
                "aiLiveIdx", "mcpAllowed", "mcpToken", "mcpPort"}) {
            e.remove(k);
        }
        e.putBoolean("removedAiMcp", true).apply();
    }

    static void load(Context c) {
        SharedPreferences s = sp(c);
        removeOldFeatureData(s);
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
        hudPos = Math.max(0, Math.min(3, s.getInt("hudPos", 1)));
        hudSize = Math.max(0, Math.min(2, s.getInt("hudSize", 1)));
        hudBg = Math.max(0, Math.min(100, s.getInt("hudBg", 60)));
        for (int i = 0; i < Effects.COUNT; i++) fxProgress[i] = s.getInt("fx" + i, Effects.DEFAULT[i]);
        fxValues = Effects.map(Effects.clamp(fxProgress));
        values = map(progress);
        autoExposure = s.getBoolean("autoExposure", false);
        autoExposureAmt = pct(s.getInt("autoExposureAmt", 50));
        localContrast = s.getBoolean("localContrast", false);
        localContrastAmt = pct(s.getInt("localContrastAmt", 50));
        autoLook = s.getBoolean("autoLook", false);
        autoLookAmt = pct(s.getInt("autoLookAmt", 60));
        edgeSmooth = s.getBoolean("edgeSmooth", false);
        lutOn = s.getBoolean("lutOn", false);
        lutLook = Math.max(0, Math.min(LutBuilder.COUNT - 1, s.getInt("lutLook", 1)));
        lutAmt = pct(s.getInt("lutAmt", 70));
        colorBlindOn = s.getBoolean("colorBlindOn", false);
        colorBlindMode = Math.max(0, Math.min(3, s.getInt("colorBlindMode", 2)));
        colorBlindAmt = pct(s.getInt("colorBlindAmt", 100));
        visibilityBoost = s.getBoolean("visibilityBoost", false);
        visibilityAmt = pct(s.getInt("visibilityAmt", 50));
        stutterOn = s.getBoolean("stutterOn", false);
        if (hudItem[HUD_LOW_FPS] && !stutterOn) {
            // The "1% low FPS" overlay item needs frame timing (an older version could leave it ticked with
            // stutter details off, showing "--" forever). Same rule as ticking the item in the app.
            stutterOn = true;
            s.edit().putBoolean("stutterOn", true).apply();
        }
        heatPredict = s.getBoolean("heatPredict", false);
        crashSafe = s.getBoolean("crashSafe", true);
        heatPrint = s.getBoolean("heatPrint", false);
        stutterCause = s.getBoolean("stutterCause", false);
        if (stutterCause && !stutterOn) {
            // Stutter causes are worked out from frame timing, so they need stutter details on.
            stutterOn = true;
            s.edit().putBoolean("stutterOn", true).apply();
        }
        batteryCost = s.getBoolean("batteryCost", false);
        motionSharp = s.getBoolean("motionSharp", false);
        motionSharpAmt = pct(s.getInt("motionSharpAmt", 60));
        wifiMemory = s.getBoolean("wifiMemory", false);
        wifiMode = Math.max(0, Math.min(2, s.getInt("wifiMode", 0)));
    }

    private static int pct(int v) {
        return Math.max(0, Math.min(100, v));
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
            case "autoExposureAmt": v = pct(v); autoExposureAmt = v; break;
            case "localContrastAmt": v = pct(v); localContrastAmt = v; break;
            case "autoLookAmt": v = pct(v); autoLookAmt = v; break;
            case "lutLook": v = Math.max(0, Math.min(LutBuilder.COUNT - 1, v)); lutLook = v; break;
            case "lutAmt": v = pct(v); lutAmt = v; break;
            case "colorBlindMode": v = Math.max(0, Math.min(3, v)); colorBlindMode = v; break;
            case "colorBlindAmt": v = pct(v); colorBlindAmt = v; break;
            case "visibilityAmt": v = pct(v); visibilityAmt = v; break;
            case "motionSharpAmt": v = pct(v); motionSharpAmt = v; break;
            case "wifiMode": v = Math.max(0, Math.min(2, v)); wifiMode = v; break;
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
            case "autoExposure": autoExposure = v; break;
            case "localContrast": localContrast = v; break;
            case "autoLook": autoLook = v; break;
            case "edgeSmooth": edgeSmooth = v; break;
            case "lutOn": lutOn = v; break;
            case "colorBlindOn": colorBlindOn = v; break;
            case "visibilityBoost": visibilityBoost = v; break;
            case "stutterOn": stutterOn = v; break;
            case "heatPredict": heatPredict = v; break;
            case "crashSafe": crashSafe = v; break;
            case "heatPrint": heatPrint = v; break;
            case "stutterCause": stutterCause = v; break;
            case "batteryCost": batteryCost = v; break;
            case "motionSharp": motionSharp = v; break;
            case "wifiMemory": wifiMemory = v; break;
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

    // ---- Update check ----

    static long lastUpdateCheck(Context c) { return sp(c).getLong("lastUpdateCheck", 0L); }

    static void setLastUpdateCheck(Context c, long ms) { sp(c).edit().putLong("lastUpdateCheck", ms).apply(); }

    // ---- Crash-safe mode (F16): newest app-exit timestamp already looked at. ----

    /** -1 if never stored (first run of v1.0). */
    static long lastExitSeenMs(Context c) { return sp(c).getLong("lastExitSeenMs", -1L); }

    static void setLastExitSeenMs(Context c, long ms) { sp(c).edit().putLong("lastExitSeenMs", ms).apply(); }

    // ---- Wi-Fi memory (F13): random per-install salt for the network codes. ----

    /** The salt (32 hex chars), made on first use. Never logged or put in bug reports. */
    static synchronized String wifiSalt(Context c) {
        String s = sp(c).getString("wifiSalt", null);
        if (s == null || s.length() != 32) {
            s = newSaltHex();
            sp(c).edit().putString("wifiSalt", s).apply();
        }
        return s;
    }

    /** Replaces the salt, so old network codes can never be matched again (used by Clear Wi-Fi history). */
    static synchronized void newWifiSalt(Context c) {
        sp(c).edit().putString("wifiSalt", newSaltHex()).apply();
    }

    private static String newSaltHex() {
        byte[] b = new byte[16];
        new java.security.SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder(32);
        for (byte x : b) sb.append(String.format(java.util.Locale.US, "%02x", x & 0xff));
        return sb.toString();
    }

    private static float[] map(int[] p) {
        float[] f = new float[COUNT];
        for (int i = 0; i < COUNT; i++) f[i] = p[i];
        return Presets.toShader(f);
    }

    private Prefs() {}
}
