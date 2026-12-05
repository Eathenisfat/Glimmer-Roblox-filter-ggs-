package com.glimmer.filter;

/**
 * Crash-safe mode (v1.0): decides whether the app crashed since the last exit we looked at. No Android code,
 * so the exit reasons are passed in as plain arrays (from ApplicationExitInfo).
 */
final class CrashSafe {
    /**
     * Switches that "Turn off" switches off: the Smart picture switches plus the v1.0 switches. Color-blind help
     * and Visibility boost are left alone on purpose (they are an accessibility need, see MainActivity).
     */
    static final String[] TURN_OFF = {"autoExposure", "localContrast", "autoLook", "edgeSmooth", "lutOn",
            "colorBlindOn", "visibilityBoost", "heatPrint", "stutterCause", "batteryCost", "motionSharp", "wifiMemory"};

    /** Keys in TURN_OFF that "Turn off" must not touch (accessibility). Overseer decision 3. */
    static final String[] EXEMPT = {"colorBlindOn", "visibilityBoost"};

    /** True if TURN_OFF key k should really be switched off. */
    static boolean shouldTurnOff(String k) {
        for (String e : EXEMPT) if (e.equals(k)) return false;
        return true;
    }

    /**
     * True if any exit newer than lastSeen has one of the two crash reasons. A negative lastSeen means
     * "never looked before" (first run of v1.0): nothing counts, so crashes from before the update are not reported.
     */
    static boolean crashedSince(long lastSeen, long[] ts, int[] reasons, int crash, int crashNative) {
        if (lastSeen < 0 || ts == null || reasons == null) return false;
        int n = Math.min(ts.length, reasons.length);
        for (int i = 0; i < n; i++) {
            if (ts[i] > lastSeen && (reasons[i] == crash || reasons[i] == crashNative)) return true;
        }
        return false;
    }

    /** The newest timestamp seen (any reason), or lastSeen if none is newer. */
    static long newestSeen(long lastSeen, long[] ts) {
        long m = lastSeen;
        if (ts != null) for (long t : ts) m = Math.max(m, t);
        return m;
    }

    private CrashSafe() {}
}
