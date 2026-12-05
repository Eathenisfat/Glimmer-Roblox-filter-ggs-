package com.glimmer.filter;

import java.util.List;

/**
 * Battery cost per effect (v1.0): compares the battery drain of play sessions with each effect on and off.
 * A rough guess: the game, screen brightness and signal change drain too. No Android code.
 */
final class EffectCost {
    static final String[] IDS = {"sharp", "glow", "hud", "clip", "local", "fxaa", "vis", "autoExp", "autoLook",
            "lut", "gloss", "fringe", "motion", "stutter"};
    static final String[] NAMES = {"Sharpen", "Glow", "Stats overlay", "Clips (instant replay)", "Lift dark areas",
            "Smooth jagged edges", "Visibility boost", "Auto brightness", "Auto look", "Color look", "Ground gloss",
            "Color fringe", "Sharpen less while moving", "Record stutter details"};
    static final int COUNT = IDS.length;
    static final float MIN_HOURS = 3f;
    /** Each side (on / off) needs this much play. */
    static final float MIN_SIDE_HOURS = 0.75f;
    static final int KEEP = 100;
    static final float ON = 0.8f, OFF = 0.2f;

    static final class Sample {
        float hours, drain;
        /** Share of the session each effect was on (0..1), or a negative value when unknown. */
        float[] on;

        Sample(float hours, float drain, float[] on) { this.hours = hours; this.drain = drain; this.on = on; }
    }

    static float totalHours(List<Sample> s) {
        float h = 0;
        for (Sample x : s) h += Math.max(0f, x.hours);
        return h;
    }

    static String[] lines(List<Sample> samples) {
        String[] out = new String[COUNT];
        for (int e = 0; e < COUNT; e++) {
            float hOn = 0, dOn = 0, hOff = 0, dOff = 0;
            for (Sample s : samples) {
                if (s.on == null || e >= s.on.length || !(s.hours > 0)) continue;
                float f = s.on[e];
                if (f < 0) continue; // unknown
                if (f >= ON) { hOn += s.hours; dOn += s.drain * s.hours; }
                else if (f <= OFF) { hOff += s.hours; dOff += s.drain * s.hours; }
            }
            if (hOn < MIN_SIDE_HOURS) { out[e] = NAMES[e] + ": not enough play with it on"; continue; }
            if (hOff < MIN_SIDE_HOURS) { out[e] = NAMES[e] + ": not enough play with it off"; continue; }
            float diff = dOn / hOn - dOff / hOff;
            if (diff >= 1f) out[e] = NAMES[e] + ": about +" + Math.round(diff) + "% battery per hour (rough)";
            else if (diff <= -1f) out[e] = NAMES[e] + ": no extra drain seen";
            else out[e] = NAMES[e] + ": no clear difference";
        }
        return out;
    }

    private EffectCost() {}
}
