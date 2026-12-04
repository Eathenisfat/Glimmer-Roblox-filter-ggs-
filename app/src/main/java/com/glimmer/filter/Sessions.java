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
    }

    private static final ArrayList<Integer> fpsNow = new ArrayList<>();
    private static final ArrayList<Integer> pingNow = new ArrayList<>();
    /** Battery temperature in tenths of a degree, so it can share the integer averaging. */
    private static final ArrayList<Integer> tempNow = new ArrayList<>();
    private static long startMs;

    static synchronized void begin() {
        fpsNow.clear();
        pingNow.clear();
        tempNow.clear();
        startMs = System.currentTimeMillis();
    }

    /** Once a second while Roblox is in front. */
    static synchronized void sample(int fps, int ping, float tempC) {
        if (startMs == 0 || fpsNow.size() >= MAX_SAMPLES) return;
        fpsNow.add(fps);
        pingNow.add(ping);
        tempNow.add(tempC > 0 ? Math.round(tempC * 10) : -1);
    }

    /** The filter stopped: save the session if it was at least 20 seconds of play. */
    static void end(Context c) {
        Session s;
        synchronized (Sessions.class) {
            if (startMs == 0) return;
            int n = fpsNow.size();
            if (n < 20) { startMs = 0; return; }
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
            startMs = 0;
        }
        final Session done = s;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            List<Session> all = load(app);
            all.add(0, done);
            while (all.size() > KEEP) all.remove(all.size() - 1);
            save(app, all);
            DebugLog.log("Session saved: " + done.secs + "s, avg FPS " + Math.round(done.avgFps));
        }, "glimmer-session").start();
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

    static synchronized List<Session> load(Context c) {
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
                out.add(s);
            }
        } catch (Exception e) {
            DebugLog.log("Couldn't read sessions: " + e);
        }
        return out;
    }

    private static synchronized void save(Context c, List<Session> all) {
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
                a.put(o);
            }
            Files.write(file(c).toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            DebugLog.log("Couldn't save sessions: " + e);
        }
    }

    private static float[] floats(JSONArray a) throws org.json.JSONException {
        float[] out = new float[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = (float) a.getDouble(i);
        return out;
    }

    static synchronized void clear(Context c) {
        file(c).delete();
    }

    private Sessions() {}
}
