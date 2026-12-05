package com.glimmer.filter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Heat fingerprint (v1.0): learns, per look (preset + heavy effects), how fast the battery warms up while
 * playing, and turns that into "about N min before it gets hot". No Android code.
 */
final class HeatPrint {
    /** Battery temperature where the Saver starts cutting effects. */
    static final float HOT_C = 41f;
    /** Minutes of data needed per look before an estimate is shown. */
    static final int MIN_MIN = 10;
    static final int MAX_KEYS = 30;
    /** Below this rise per minute the phone counts as staying cool. */
    static final float COOL_RATE = 0.02f;
    /** A gap longer than this between two onSecond calls (a pause, shade open, Roblox in the background) restarts the minute. */
    static final long MAX_GAP_MS = 3000;

    static final class Entry {
        int minutes;
        float rise;
    }

    final Map<String, Entry> entries = new HashMap<>();
    float startSum;
    int startN;

    private String anchorKey;
    private float anchorTemp;
    private int anchorSecs;
    private boolean sessionStartSeen;
    private long lastMs = -1;

    /** A new play session: forget the minute anchor (the first reading of this session counts as a start temp). */
    void sessionStart() {
        anchorKey = null;
        anchorSecs = 0;
        sessionStartSeen = false;
        lastMs = -1;
    }

    /** Once a second while playing, without a timestamp (no gap check). */
    void onSecond(String key, float tempC, boolean charging) {
        onSecond(key, tempC, charging, -1);
    }

    /**
     * Once a second while playing. {@code nowMs} is a monotonic clock (or -1 if unknown); a gap over MAX_GAP_MS
     * since the last call drops the minute anchor so a pause isn't counted as a one-minute rise.
     */
    void onSecond(String key, float tempC, boolean charging, long nowMs) {
        if (nowMs >= 0 && lastMs >= 0 && nowMs - lastMs > MAX_GAP_MS) anchorKey = null;
        lastMs = nowMs;
        if (charging || !(tempC > 0f) || key == null) { anchorKey = null; return; }
        if (!sessionStartSeen) {
            sessionStartSeen = true;
            startSum += tempC;
            startN++;
        }
        if (!key.equals(anchorKey)) {
            anchorKey = key;
            anchorTemp = tempC;
            anchorSecs = 0;
            return;
        }
        anchorSecs++;
        if (anchorSecs < 60) return;
        if (anchorTemp < HOT_C) {
            Entry e = entries.get(key);
            if (e == null) { e = new Entry(); entries.put(key, e); }
            e.rise += tempC - anchorTemp;
            e.minutes++;
        }
        anchorTemp = tempC;
        anchorSecs = 0;
    }

    /** Keeps the MAX_KEYS entries with the most minutes. */
    void prune() {
        if (entries.size() <= MAX_KEYS) return;
        List<Map.Entry<String, Entry>> l = new ArrayList<>(entries.entrySet());
        l.sort((a, b) -> Integer.compare(b.getValue().minutes, a.getValue().minutes));
        entries.clear();
        for (int i = 0; i < MAX_KEYS; i++) entries.put(l.get(i).getKey(), l.get(i).getValue());
    }

    /** Usual battery temperature when play starts (capped at 38), or 32 before anything is known. */
    float typicalStart() {
        return startN > 0 ? Math.min(startSum / startN, 38f) : 32f;
    }

    static String describe(Entry e, float typicalStart) {
        int mins = e == null ? 0 : e.minutes;
        if (mins < MIN_MIN) return "Learning... (" + mins + " of " + MIN_MIN + " min)";
        float rate = e.rise / e.minutes;
        if (rate < COOL_RATE) return "Stays cool (over 2 h)";
        if (typicalStart >= HOT_C) return "Gets hot right away";
        float m = (HOT_C - typicalStart) / rate;
        if (m > 120f) return "Stays cool (over 2 h)";
        return "about " + roundMinutes(m) + " min before it gets hot and slows down";
    }

    /** Nearest 1 under 10, nearest 5 under 60, else nearest 10; at least 1. */
    static int roundMinutes(float m) {
        int r;
        if (m < 10f) r = Math.round(m);
        else if (m < 60f) r = Math.round(m / 5f) * 5;
        else r = Math.round(m / 10f) * 10;
        return Math.max(1, r);
    }
}
