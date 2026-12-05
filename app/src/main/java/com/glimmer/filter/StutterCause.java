package com.glimmer.filter;

import java.util.ArrayList;
import java.util.List;

/**
 * Stutter cause guess (v1.0): counts what was going on at each hitch and during play, then says which
 * condition clearly goes with the hitches. Only a guess. No Android code.
 */
final class StutterCause {
    static final int HOT = 0, SAVER_MODE = 1, CHARGING = 2, WIFI_WEAK = 3, HELD_BACK = 4, N = 5;
    static final int MIN_HITCHES = 5;
    static final float MIN_SHARE = 0.6f;
    /** The share of hitches must be this much above the share of play time the condition was true. */
    static final float MIN_LIFT = 0.2f;

    static final String[] PHRASE = {
            "when the phone was hot",
            "when Android's battery saver was on",
            "while charging",
            "when the Wi-Fi signal was weak",
            "while effects were held back by Glimmer's saver"};
    static final String[] TIP = {
            "Try a lighter preset, or take the case off.",
            "Battery saver slows the phone. Turn it off while playing.",
            "Some phones run slower while charging and hot.",
            "Move closer to the router.",
            "Turn off the heavy effects."};

    int hitches, secs;
    final int[] hitchesWith = new int[N];
    final int[] secsWith = new int[N];

    /** Once a second while playing: hitches since the last call, and which conditions are true now. */
    void onSecond(int newHitches, boolean[] cond) {
        if (newHitches < 0) newHitches = 0;
        secs++;
        hitches += newHitches;
        for (int i = 0; i < N; i++) {
            if (cond == null || i >= cond.length || !cond[i]) continue;
            secsWith[i]++;
            hitchesWith[i] += newHitches;
        }
    }

    /** As stored in a session: {hitches, secs, hw0..hw4, sw0..sw4}. */
    int[] toArray() {
        int[] a = new int[2 + 2 * N];
        a[0] = hitches;
        a[1] = secs;
        System.arraycopy(hitchesWith, 0, a, 2, N);
        System.arraycopy(secsWith, 0, a, 2 + N, N);
        return a;
    }

    /** Index of each cause that has a line, best first (at most 2). */
    static int[] causes(int hitches, int secs, int[] hw, int[] sw) {
        if (hitches < MIN_HITCHES) return new int[0];
        List<int[]> c = new ArrayList<>();
        List<Float> lift = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            float share = hw[i] / (float) hitches;
            float timeShare = secs > 0 ? sw[i] / (float) secs : 0f;
            float l = share - timeShare;
            if (share >= MIN_SHARE && l >= MIN_LIFT) {
                int at = 0;
                while (at < lift.size() && lift.get(at) >= l) at++;
                lift.add(at, l);
                c.add(at, new int[]{i});
            }
        }
        int n = Math.min(2, c.size());
        int[] out = new int[n];
        for (int k = 0; k < n; k++) out[k] = c.get(k)[0];
        return out;
    }

    static List<String> lines(int hitches, int secs, int[] hw, int[] sw) {
        List<String> out = new ArrayList<>();
        if (hitches < MIN_HITCHES) { out.add("Too few hitches to guess a cause."); return out; }
        for (int i : causes(hitches, secs, hw, sw)) out.add(hw[i] + " of " + hitches + " hitches happened " + PHRASE[i]);
        if (out.isEmpty()) out.add("No clear pattern.");
        return out;
    }

    /** Tip for the top cause, or null when there is none. */
    static String tip(int hitches, int secs, int[] hw, int[] sw) {
        int[] c = causes(hitches, secs, hw, sw);
        return c.length == 0 ? null : TIP[c[0]];
    }

    /** Splits a stored 12-int array; null if it has the wrong length. */
    static int[][] split(int[] a) {
        if (a == null || a.length != 2 + 2 * N) return null;
        int[] hw = new int[N], sw = new int[N];
        System.arraycopy(a, 2, hw, 0, N);
        System.arraycopy(a, 2 + N, sw, 0, N);
        return new int[][]{{a[0], a[1]}, hw, sw};
    }
}
