package com.glimmer.filter;

import android.content.Context;
import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * The tools Claude can use. They only look at the picture and change Glimmer's own filter
 * settings. There is deliberately nothing here that touches Roblox, other apps, your files,
 * or the game controls.
 */
final class GlimmerTools implements McpProtocol.Host {

    /** What the tools need from the running filter. */
    interface Bridge {
        /** Roblox is in front and the filter is capturing. */
        boolean isActive();

        /** One frame, with or without the filter. Blocks up to a few seconds. The caller recycles it. */
        Bitmap grabFrame(boolean filtered) throws Exception;

        /** Slide the sliders to these values over about this long (on the main thread). */
        void rampTo(int[] sliders, int millis);

        /** The person's own changes made while Claude is connected refresh the notification. */
        void refreshNotification();
    }

    private static final String[] SLIDER_KEYS = new String[Presets.COUNT];
    static {
        for (int i = 0; i < SLIDER_KEYS.length; i++) SLIDER_KEYS[i] = Presets.NAMES[i].toLowerCase(java.util.Locale.US);
    }

    private final Context ctx;
    private final Bridge bridge;
    private int[] lastGrid; // brightness grid of the last picture Claude was given
    private final Object waitLock = new Object();

    GlimmerTools(Context ctx, Bridge bridge) {
        this.ctx = ctx.getApplicationContext();
        this.bridge = bridge;
    }

    // ---- tool list ----

    private static JSONObject tool(String name, String description, JSONObject props) throws JSONException {
        return new JSONObject().put("name", name).put("description", description)
                .put("inputSchema", new JSONObject().put("type", "object").put("properties", props));
    }

    private static JSONObject num(String description, int min, int max) throws JSONException {
        return new JSONObject().put("type", "number").put("description", description).put("minimum", min).put("maximum", max);
    }

    @Override public JSONArray tools() throws JSONException {
        JSONObject sliderProps = new JSONObject();
        String[] sliderHelp = {
                "0 = none", "50 = unchanged", "50 = unchanged, higher = more colorful", "50 = unchanged, higher = warmer",
                "0 = none, bright parts bloom", "0 = none, darkens the edges", "50 = unchanged",
                "50 = unchanged, higher lifts dark areas, lower = deeper shadows",
                "50 = unchanged, higher = stronger bright areas, lower = softer"};
        for (int i = 0; i < SLIDER_KEYS.length; i++) {
            sliderProps.put(SLIDER_KEYS[i], new JSONObject().put("type", "number").put("description",
                    Presets.NAMES[i] + " (0-100): " + sliderHelp[i]));
        }
        sliderProps.put("smooth_seconds", num("Slide to the new look over this many seconds (0-3, default 1).", 0, 3));

        JSONObject fxProps = new JSONObject();
        for (int i = 0; i < Effects.COUNT; i++) {
            fxProps.put(Effects.KEYS[i], new JSONObject().put("type", "number").put("description",
                    Effects.NAMES[i] + " (0-100): " + Effects.HELP[i]));
        }

        JSONArray a = new JSONArray();
        a.put(tool("glimmer_status", "Shows whether Roblox is in front, the current sliders and extra effects, the active "
                + "preset and profile, and battery/temperature.", new JSONObject()));
        a.put(tool("glimmer_controls", "Explains every slider and extra effect: its name, what it does, and the range you can use.",
                new JSONObject()));
        a.put(tool("glimmer_get_frame", "See the game right now as a picture. By default you get the plain game picture "
                + "(no filter), which is best for deciding what look it needs. Use filtered=true afterwards to check "
                + "how your changes look.", new JSONObject()
                .put("filtered", new JSONObject().put("type", "boolean").put("description", "true = with Glimmer's filter on it (default false)"))
                .put("max_side", num("Longest side in pixels (128-1024, default 512). Smaller uses less of your context.", 128, 1024))));
        a.put(tool("glimmer_set_look", "Change the 9 filter sliders. Only the ones you give are changed. Values are kept in "
                + "ranges that stay playable.", sliderProps));
        a.put(tool("glimmer_set_effects", "Change the extra effects (ground gloss, tints, gamma, glow size, haze, film grain, "
                + "color fringe). Only the ones you give are changed. They only change the picture on screen.", fxProps));
        a.put(tool("glimmer_apply_preset", "Switch to a built-in or saved preset by name (see glimmer_status for names).",
                new JSONObject().put("name", new JSONObject().put("type", "string").put("description", "Preset name"))));
        a.put(tool("glimmer_apply_profile", "Switch to a saved game profile by name, or \"none\" to stop using a profile.",
                new JSONObject().put("name", new JSONObject().put("type", "string").put("description", "Profile name or none"))));
        a.put(tool("glimmer_set_options", "Turn Glimmer's battery/heat saver or the stats overlay on or off.", new JSONObject()
                .put("saver", new JSONObject().put("type", "boolean"))
                .put("stats_overlay", new JSONObject().put("type", "boolean"))));
        a.put(tool("glimmer_reset_effects", "Turn all extra effects off.", new JSONObject()));
        a.put(tool("glimmer_wait_for_change", "LIVE MODE: waits until the scene in the game changes (or the time runs out), "
                + "then returns the new picture. Call it again and again, adjusting a little each time, to follow the game "
                + "as the player moves. If nothing changed you get a short text instead of a picture.", new JSONObject()
                .put("timeout_seconds", num("How long to wait (1-25, default 15).", 1, 25))
                .put("sensitivity", new JSONObject().put("type", "string").put("enum", new JSONArray().put("low").put("normal").put("high"))
                        .put("description", "How big a change counts: low = big changes only, high = small changes too (default normal)"))
                .put("max_side", num("Longest side of the returned picture (128-1024, default 384).", 128, 1024))));
        return a;
    }

    // ---- running tools ----

    @Override public JSONObject call(String name, JSONObject args) throws Exception {
        DebugLog.log("Claude tool: " + name);
        switch (name) {
            case "glimmer_status": return McpProtocol.text(status());
            case "glimmer_controls": return McpProtocol.text(controls());
            case "glimmer_get_frame": return getFrame(args.optBoolean("filtered", false), side(args, 512));
            case "glimmer_set_look": return setLook(args);
            case "glimmer_set_effects": return setEffects(args);
            case "glimmer_apply_preset": return applyPreset(args.optString("name", ""));
            case "glimmer_apply_profile": return applyProfile(args.optString("name", ""));
            case "glimmer_set_options": return setOptions(args);
            case "glimmer_reset_effects":
                Prefs.setFx(ctx, Effects.DEFAULT);
                bridge.refreshNotification();
                return McpProtocol.text("All extra effects are off.");
            case "glimmer_wait_for_change": return waitForChange(args);
            default: throw new NoSuchElementException(name);
        }
    }

    private static int side(JSONObject args, int def) {
        return Math.max(128, Math.min(1024, args.optInt("max_side", def)));
    }

    private String valuesText(int[] sliders, int[] fx) {
        StringBuilder sb = new StringBuilder("Sliders: ");
        for (int i = 0; i < Presets.COUNT; i++) sb.append(i > 0 ? ", " : "").append(SLIDER_KEYS[i]).append('=').append(sliders[i]);
        sb.append("\nExtra effects: ");
        for (int i = 0; i < Effects.COUNT; i++) sb.append(i > 0 ? ", " : "").append(Effects.KEYS[i]).append('=').append(fx[i]);
        return sb.toString();
    }

    private String status() {
        StringBuilder sb = new StringBuilder();
        sb.append("Roblox in front and filter capturing: ").append(bridge.isActive() ? "yes" : "NO (no picture available until the player opens Roblox)").append('\n');
        sb.append(valuesText(Prefs.progress, Prefs.fxProgress)).append('\n');
        int b = Prefs.matchBuiltIn(Prefs.progress);
        sb.append("Matches built-in preset: ").append(b >= 0 ? Prefs.PRESET_NAMES[b] : "none").append('\n');
        String profile = Prefs.activeProfileName(ctx);
        sb.append("Active profile: ").append(profile == null ? "none" : profile).append('\n');
        sb.append("Built-in presets: ").append(String.join(", ", Prefs.PRESET_NAMES)).append('\n');
        StringBuilder custom = new StringBuilder();
        for (Prefs.Custom c : Prefs.loadCustom(ctx)) custom.append(custom.length() > 0 ? ", " : "").append(c.name);
        sb.append("Saved presets: ").append(custom.length() == 0 ? "none" : custom).append('\n');
        StringBuilder profiles = new StringBuilder();
        for (Profiles.Profile p : Prefs.loadProfiles(ctx)) profiles.append(profiles.length() > 0 ? ", " : "").append(p.name);
        sb.append("Saved profiles: ").append(profiles.length() == 0 ? "none" : profiles).append('\n');
        sb.append("Battery/heat saver: ").append(Prefs.saver ? "on" : "off")
                .append(", stats overlay: ").append(Prefs.hud ? "on" : "off").append('\n');
        sb.append("Battery: ").append(Saver.batteryPct).append("%, temperature: ")
                .append(String.format(java.util.Locale.US, "%.1f", Saver.batteryTempC)).append(" C");
        if (!Saver.reason.isEmpty() && Prefs.saver) sb.append("\nSaver is reducing effects: ").append(Saver.reason);
        return sb.toString();
    }

    private String controls() {
        StringBuilder sb = new StringBuilder("SLIDERS (glimmer_set_look), each 0-100:\n");
        String[] help = {"sharpen the picture (0 = off)", "contrast (50 = unchanged)", "color strength (50 = unchanged)",
                "warm/cool tone (50 = unchanged, higher = warmer)", "bloom on bright parts (0 = off)",
                "dark edges (0 = off)", "overall brightness (50 = unchanged)",
                "dark areas (50 = unchanged, higher lifts, lower = deeper)", "bright areas (50 = unchanged, lower = softer)"};
        for (int i = 0; i < Presets.COUNT; i++) {
            sb.append("- ").append(SLIDER_KEYS[i]).append(": ").append(help[i]).append(" (usable range ")
                    .append(AiLook.clamp(new int[]{0, 0, 0, 0, 0, 0, 0, 0, 0})[i]).append("-")
                    .append(AiLook.clamp(new int[]{100, 100, 100, 100, 100, 100, 100, 100, 100})[i]).append(")\n");
        }
        sb.append("\nEXTRA EFFECTS (glimmer_set_effects), each 0-100 (they only change the picture on screen):\n");
        int[] lo = Effects.clamp(new int[Effects.COUNT]);
        int[] hi = Effects.clamp(new int[]{100, 100, 100, 100, 100, 100, 100, 100, 100});
        for (int i = 0; i < Effects.COUNT; i++) {
            sb.append("- ").append(Effects.KEYS[i]).append(": ").append(Effects.HELP[i]).append(" (default ")
                    .append(Effects.DEFAULT[i]).append(", usable range ").append(lo[i]).append("-").append(hi[i]).append(")\n");
        }
        sb.append("\nThe filter works on the finished picture, so it cannot add real shadows or reflections; ground_gloss "
                + "fakes a reflection by mirroring what is above the horizon line.");
        return sb.toString();
    }

    private static byte[] jpeg(Bitmap b, int maxSide) {
        int w = b.getWidth(), h = b.getHeight();
        float k = Math.min(1f, maxSide / (float) Math.max(w, h));
        Bitmap small = k < 1f ? Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true) : b;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, 75, out);
        if (small != b) small.recycle();
        return out.toByteArray();
    }

    private static int[] grid(Bitmap b) {
        Bitmap g = Bitmap.createScaledBitmap(b, FrameDiff.GRID_W, FrameDiff.GRID_H, true);
        int[] px = new int[FrameDiff.GRID_W * FrameDiff.GRID_H];
        g.getPixels(px, 0, FrameDiff.GRID_W, 0, 0, FrameDiff.GRID_W, FrameDiff.GRID_H);
        if (g != b) g.recycle();
        for (int i = 0; i < px.length; i++) px[i] = FrameDiff.luma(px[i]);
        return px;
    }

    private JSONObject withImage(String text, byte[] jpeg) throws JSONException {
        return new JSONObject().put("isError", false).put("content", new JSONArray()
                .put(new JSONObject().put("type", "text").put("text", text))
                .put(new JSONObject().put("type", "image").put("data", Base64.getEncoder().encodeToString(jpeg))
                        .put("mimeType", "image/jpeg")));
    }

    private JSONObject getFrame(boolean filtered, int maxSide) throws Exception {
        Bitmap b = bridge.grabFrame(filtered);
        try {
            synchronized (waitLock) { lastGrid = grid(b); }
            return withImage(filtered ? "The game picture WITH Glimmer's filter." : "The plain game picture (no filter).", jpeg(b, maxSide));
        } finally {
            b.recycle();
        }
    }

    private JSONObject setLook(JSONObject args) throws Exception {
        int[] before = Prefs.progress.clone();
        int[] target = Effects.applySliderJson(before, args);
        int ms = (int) Math.round(Math.max(0, Math.min(3, args.optDouble("smooth_seconds", 1))) * 1000);
        bridge.rampTo(target, ms);
        return McpProtocol.text("Look set (" + AiLook.describeChange(before, target) + ").\n" + valuesText(target, Prefs.fxProgress)
                + "\nValues outside the usable ranges were pulled back in. Use glimmer_get_frame with filtered=true to see the result.");
    }

    private JSONObject setEffects(JSONObject args) throws Exception {
        int[] before = Prefs.fxProgress.clone();
        int[] target = Effects.applyJson(before, args);
        Prefs.setFx(ctx, target);
        bridge.refreshNotification();
        StringBuilder changed = new StringBuilder();
        for (int i = 0; i < Effects.COUNT; i++) {
            if (target[i] != before[i]) changed.append(changed.length() > 0 ? ", " : "").append(Effects.KEYS[i]).append(' ').append(before[i]).append("->").append(target[i]);
        }
        return McpProtocol.text("Effects set (" + (changed.length() == 0 ? "no change" : changed) + ").\n" + valuesText(Prefs.progress, target)
                + "\nUse glimmer_get_frame with filtered=true to see the result.");
    }

    private JSONObject applyPreset(String name) throws Exception {
        String n = name.trim();
        if (n.isEmpty()) throw new IllegalArgumentException("Give the preset name (see glimmer_status).");
        for (int i = 0; i < Prefs.PRESET_NAMES.length; i++) {
            if (Prefs.PRESET_NAMES[i].equalsIgnoreCase(n)) {
                bridge.rampTo(Prefs.PRESETS[i].clone(), 1000);
                return McpProtocol.text("Switched to preset " + Prefs.PRESET_NAMES[i] + ".");
            }
        }
        List<Prefs.Custom> list = Prefs.loadCustom(ctx);
        for (Prefs.Custom c : list) {
            if (c.name.equalsIgnoreCase(n)) {
                bridge.rampTo(c.v.clone(), 1000);
                return McpProtocol.text("Switched to saved preset " + c.name + ".");
            }
        }
        throw new IllegalArgumentException("No preset called \"" + n + "\". Use glimmer_status to see the names.");
    }

    private JSONObject applyProfile(String name) throws Exception {
        String n = name.trim();
        if (n.isEmpty()) throw new IllegalArgumentException("Give the profile name, or \"none\".");
        if (n.equalsIgnoreCase("none")) {
            Prefs.selectProfile(ctx, -1);
            bridge.refreshNotification();
            return McpProtocol.text("No profile is active now (changes are no longer remembered by a profile).");
        }
        List<Profiles.Profile> list = Prefs.loadProfiles(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).name.equalsIgnoreCase(n)) {
                Prefs.selectProfile(ctx, i);
                bridge.refreshNotification();
                return McpProtocol.text("Switched to profile " + list.get(i).name + ".");
            }
        }
        throw new IllegalArgumentException("No profile called \"" + n + "\". Use glimmer_status to see the names.");
    }

    private JSONObject setOptions(JSONObject args) throws Exception {
        StringBuilder sb = new StringBuilder();
        if (args.has("saver")) { Prefs.setSaver(ctx, args.optBoolean("saver")); sb.append("Saver ").append(Prefs.saver ? "on" : "off").append(". "); }
        if (args.has("stats_overlay")) { Prefs.setHud(ctx, args.optBoolean("stats_overlay")); sb.append("Stats overlay ").append(Prefs.hud ? "on" : "off").append('.'); }
        if (sb.length() == 0) throw new IllegalArgumentException("Give saver and/or stats_overlay (true or false).");
        bridge.refreshNotification();
        return McpProtocol.text(sb.toString().trim());
    }

    private JSONObject waitForChange(JSONObject args) throws Exception {
        int timeoutMs = Math.max(1, Math.min(25, args.optInt("timeout_seconds", 15))) * 1000;
        String sens = args.optString("sensitivity", "normal");
        float threshold = sens.equals("low") ? 12f : sens.equals("high") ? 3f : FrameDiff.DEFAULT_THRESHOLD;
        int maxSide = side(args, 384);
        long start = System.currentTimeMillis();
        int[] base;
        synchronized (waitLock) { base = lastGrid; }
        while (true) {
            if (!bridge.isActive()) {
                return McpProtocol.text("Roblox isn't in front right now. Ask the player to go back to the game, then call this again.");
            }
            Bitmap b = bridge.grabFrame(false);
            try {
                int[] g = grid(b);
                if (base == null) {              // first call: just remember how it looks now
                    base = g;
                    synchronized (waitLock) { lastGrid = g; }
                } else {
                    float score = FrameDiff.score(base, g);
                    if (score >= threshold) {
                        synchronized (waitLock) { lastGrid = g; }
                        return withImage(String.format(java.util.Locale.US,
                                "The scene changed (score %.1f) after %.1f s. Here is the new plain game picture.",
                                score, (System.currentTimeMillis() - start) / 1000f), jpeg(b, maxSide));
                    }
                }
            } finally {
                b.recycle();
            }
            if (System.currentTimeMillis() - start >= timeoutMs) {
                return McpProtocol.text("The scene did not change in " + timeoutMs / 1000 + " s. Call this again to keep waiting.");
            }
            Thread.sleep(1500);
        }
    }
}
