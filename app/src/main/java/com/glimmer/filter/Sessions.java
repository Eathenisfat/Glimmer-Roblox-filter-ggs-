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
 * Records FPS and ping once a second while Roblox is on screen, and keeps the last
 * few sessions so the app can draw a graph afterwards.
 */
final class Sessions {
    static final int KEEP = 10;
    /** Points stored per graph line; longer sessions are averaged down to this. */
    private static final int POINTS = 300;
    /** Stop recording after 4 hours so memory stays small. */
    private static final int MAX_SAMPLES = 4 * 3600;
    /**
     * One background thread for session saves and the v1.0 data files (heat.json, battery-cost.json), so two
     * quick session ends are written in the order they happened, and file reads stay off the main thread.
     */
    static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "glimmer-session");
        t.setDaemon(true);
        return t;
    });

    static final class Session {
        long startMs;
        int secs;
        float avgFps;
        int lowFps;      // the FPS you're at or above 95% of the time
        int avgPing = -1;
        int maxPing = -1;
        float[] fps = new float[0];
        float[] ping = new float[0]; // -1 = unknown
        float[] temp = new float[0]; // battery temperature in deg C, empty for older sessions
        // Stutter details (only when "Record stutter details" was on; absent in older sessions).
        float low1 = -1;             // 1% low FPS
        int hitches = -1;
        float jitter = -1;
        float[] worstMs = new float[0]; // slowest frame of each second, in ms
        /** Average battery drain in % per hour, -1 = unknown (or it was charging). */
        float drain = -1;
        /** Stutter cause guess {hitches, secs, hw0..hw4, sw0..sw4}, or null (off, or older sessions). */
        int[] cause;

        boolean hasFrames() { return low1 >= 0 && hitches >= 0 && worstMs.length > 0; }
    }

    private static final ArrayList<Integer> fpsNow = new ArrayList<>();
    private static final ArrayList<Integer> pingNow = new ArrayList<>();
    /** Battery temperature in tenths of a degree, so it can share the integer averaging. */
    private static final ArrayList<Integer> tempNow = new ArrayList<>();
    private static long startMs;
    private static float lastDrain = -1;
    private static boolean chargedDuring;
    /** Stutter cause guess for this session; null unless "Guess stutter causes" was on. */
    private static StutterCause cause;
    private static long lastHitches;
    /** Battery cost per effect: seconds each effect was on, and seconds counted. Null unless the feature was on. */
    private static int[] effectOnSecs;
    private static int effectSecs;

    static synchronized void begin(Context c) {
        cause = null;
        lastHitches = 0;
        effectOnSecs = null;
        effectSecs = 0;
        HeatPrintFile.sessionStart(c);
        fpsNow.clear();
        pingNow.clear();
        tempNow.clear();
        lastDrain = -1;
        chargedDuring = false;
        FrameTimer.reset();
        startMs = System.currentTimeMillis();
    }

    /** Once a second while playing: the battery drain so far (-1 unknown) and whether the phone is charging. */
    static synchronized void noteBattery(float perHour, boolean charging) {
        if (charging) chargedDuring = true;
        if (perHour >= 0) lastDrain = perHour;
    }

    /** Once a second while Roblox is in front. */
    static synchronized void sample(int fps, int ping, float tempC) {
        if (startMs == 0 || fpsNow.size() >= MAX_SAMPLES) return;
        fpsNow.add(fps);
        pingNow.add(ping);
        tempNow.add(tempC > 0 ? Math.round(tempC * 10) : -1);
        if (Prefs.batteryCost) {
            boolean[] m = EffectCostFile.maskNow();
            if (effectOnSecs == null) effectOnSecs = new int[EffectCost.COUNT];
            for (int i = 0; i < m.length && i < effectOnSecs.length; i++) if (m[i]) effectOnSecs[i]++;
            effectSecs++;
        }
    }

    /**
     * Once a second while playing with "Guess stutter causes" on: the frame timer's total hitch count and
     * what was going on (see PlayContext). The hitches since the last call are counted against those conditions.
     */
    static synchronized void noteCause(long hitchesTotal, boolean[] cond) {
        if (startMs == 0) return;
        long d = hitchesTotal - lastHitches;
        lastHitches = hitchesTotal;
        if (cause == null) { cause = new StutterCause(); d = 0; } // first second: no baseline yet
        cause.onSecond((int) Math.max(0, Math.min(d, 10_000)), cond);
    }

    /** The filter stopped: save the session if it was at least 20 seconds of play. */
    static void end(Context c) {
        Session s;
        synchronized (Sessions.class) {
            if (startMs == 0) return;
            int n = fpsNow.size();
            if (n < 20) {
                startMs = 0;
                // Too short to save as a session, but the heat minutes it added must still reach heat.json.
                final String shortHeat = HeatPrintFile.snapshotJson();
                if (shortHeat != null) {
                    final Context app = c.getApplicationContext();
                    IO.execute(() -> HeatPrintFile.write(app, shortHeat));
                }
                return;
            }
            s = new Session();
            s.startMs = startMs;
            s.secs = n;
            long sum = 0;
            int[] sorted = new int[n];
            for (int i = 0; i < n; i++) { sum += fpsNow.get(i); sorted[i] = fpsNow.get(i); }
            s.avgFps = sum / (float) n;
            java.util.Arrays.sort(sorted);
            s.lowFps = sorted[n / 20];
            long psum = 0; int pc = 0, pmax = -1;
            for (int p : pingNow) if (p >= 0) { psum += p; pc++; pmax = Math.max(pmax, p); }
            if (pc > 0) { s.avgPing = (int) (psum / pc); s.maxPing = pmax; }
            s.fps = shrink(fpsNow);
            s.ping = shrink(pingNow);
            s.temp = shrink(tempNow);
            for (int i = 0; i < s.temp.length; i++) if (s.temp[i] > 0) s.temp[i] /= 10f;
            s.drain = chargedDuring ? -1 : lastDrain;
            FrameTimer.Snapshot fr = FrameTimer.snapshot();
            if (fr != null) {
                s.low1 = fr.lowFps;
                s.hitches = fr.hitches;
                s.jitter = fr.jitter;
                s.worstMs = FrameStats.shrinkMax(fr.worstMs, POINTS);
            }
            if (cause != null && cause.secs > 0) s.cause = cause.toArray();
            startMs = 0;
        }
        final Session done = s;
        final Context app = c.getApplicationContext();
        final String heatJson = HeatPrintFile.snapshotJson();
        final EffectCost.Sample costSample = costSample(done);
        IO.execute(() -> {
            HeatPrintFile.write(app, heatJson);
            if (costSample != null) EffectCostFile.append(app, costSample);
            prepend(app, done);
            DebugLog.log("Session saved: " + done.secs + "s, avg FPS " + Math.round(done.avgFps));
        });
    }

    /** Battery cost sample for a finished session, or null when the feature is off or the drain isn't usable. */
    private static synchronized EffectCost.Sample costSample(Session s) {
        int[] on = effectOnSecs;
        int n = effectSecs;
        effectOnSecs = null;
        effectSecs = 0;
        if (!Prefs.batteryCost || on == null || n <= 0) return null;
        if (!(s.drain >= 0) || !BatteryEstimate.showForSession(s.drain, s.secs)) return null;
        float[] frac = new float[EffectCost.COUNT];
        for (int i = 0; i < frac.length; i++) frac[i] = on[i] / (float) n;
        return new EffectCost.Sample(s.secs / 3600f, s.drain, frac);
    }

    /**
     * Guards sessions.json: load, prepend, save and clear. Separate from the class lock so sample() and
     * noteBattery() (called every second) never wait for file reads and writes.
     */
    private static final Object FILE_LOCK = new Object();

    /** Load, add the new session in front, trim and save, all under one lock so two saves (or a clear) can't mix. */
    private static void prepend(Context app, Session done) {
        synchronized (FILE_LOCK) {
            List<Session> all = load(app);
            all.add(0, done);
            while (all.size() > KEEP) all.remove(all.size() - 1);
            save(app, all);
        }
    }

    /** Averages the samples into at most POINTS buckets. Unknown pings (-1) are skipped. */
    private static float[] shrink(ArrayList<Integer> in) {
        int n = in.size();
        int m = Math.min(n, POINTS);
        float[] out = new float[m];
        for (int b = 0; b < m; b++) {
            int from = (int) ((long) b * n / m), to = (int) ((long) (b + 1) * n / m);
            long sum = 0; int cnt = 0;
            for (int i = from; i < to; i++) {
                int v = in.get(i);
                if (v >= 0) { sum += v; cnt++; }
            }
            out[b] = cnt == 0 ? -1 : sum / (float) cnt;
        }
        return out;
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "sessions.json");
    }

    static List<Session> load(Context c) {
        synchronized (FILE_LOCK) {
            return loadFile(c);
        }
    }

    private static List<Session> loadFile(Context c) {
        List<Session> out = new ArrayList<>();
        try {
            File f = file(c);
            if (!f.exists()) return out;
            JSONArray a = new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Session s = new Session();
                s.startMs = o.getLong("start");
                s.secs = o.getInt("secs");
                s.avgFps = (float) o.getDouble("avgFps");
                s.lowFps = o.getInt("lowFps");
                s.avgPing = o.getInt("avgPing");
                s.maxPing = o.getInt("maxPing");
                s.fps = floats(o.getJSONArray("fps"));
                s.ping = floats(o.getJSONArray("ping"));
                org.json.JSONArray t = o.optJSONArray("temp"); // missing in sessions from older versions
                if (t != null) s.temp = floats(t);
                // Newer fields: missing in older sessions, which then simply show no stutter lines.
                JSONArray w = o.optJSONArray("worstMs");
                if (w != null && o.has("low1") && o.has("hitches")) {
                    s.low1 = (float) o.optDouble("low1", -1);
                    s.hitches = o.optInt("hitches", -1);
                    s.jitter = (float) o.optDouble("jitter", -1);
                    s.worstMs = floats(w);
                }
                s.drain = (float) o.optDouble("drain", -1);
                JSONArray ca = o.optJSONArray("cause"); // v1.0, absent in older sessions
                if (ca != null && ca.length() == 2 + 2 * StutterCause.N) {
                    int[] v = new int[ca.length()];
                    for (int k = 0; k < v.length; k++) v[k] = Math.max(0, ca.optInt(k, 0));
                    s.cause = v;
                }
                out.add(s);
            }
        } catch (Exception e) {
            DebugLog.log("Couldn't read sessions: " + e);
        }
        return out;
    }

    /** Only under FILE_LOCK. */
    private static void save(Context c, List<Session> all) {
        try {
            JSONArray a = new JSONArray();
            for (Session s : all) {
                JSONObject o = new JSONObject();
                o.put("start", s.startMs).put("secs", s.secs).put("avgFps", s.avgFps)
                        .put("lowFps", s.lowFps).put("avgPing", s.avgPing).put("maxPing", s.maxPing);
                JSONArray f = new JSONArray(), p = new JSONArray(), t = new JSONArray();
                for (float v : s.fps) f.put(Math.round(v * 10) / 10.0);
                for (float v : s.ping) p.put(Math.round(v * 10) / 10.0);
                for (float v : s.temp) t.put(Math.round(v * 10) / 10.0);
                o.put("fps", f).put("ping", p).put("temp", t);
                if (s.hasFrames()) {
                    JSONArray w = new JSONArray();
                    for (float v : s.worstMs) w.put(Math.round(v * 10) / 10.0);
                    o.put("low1", Math.round(s.low1 * 10) / 10.0).put("hitches", s.hitches)
                            .put("jitter", Math.round(s.jitter * 1000) / 1000.0).put("worstMs", w);
                }
                if (s.drain >= 0) o.put("drain", Math.round(s.drain * 10) / 10.0);
                if (s.cause != null) {
                    JSONArray ca = new JSONArray();
                    for (int v : s.cause) ca.put(v);
                    o.put("cause", ca);
                }
                a.put(o);
            }
            writeAtomic(file(c), a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            DebugLog.log("Couldn't save sessions: " + e);
        }
    }

    private static float[] floats(JSONArray a) throws org.json.JSONException {
        float[] out = new float[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = (float) a.getDouble(i);
        return out;
    }

    /**
     * Writes {@code data} to a temp file next to {@code f}, syncs it, then renames it over {@code f}, so a crash
     * mid-write leaves either the old file or the new one, never a half-written one.
     */
    static void writeAtomic(File f, byte[] data) throws java.io.IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        try {
            Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException | RuntimeException e) {
            tmp.delete();
            throw e;
        }
    }

    static void clear(Context c) {
        synchronized (FILE_LOCK) {
            file(c).delete();
        }
    }

    private Sessions() {}
}
