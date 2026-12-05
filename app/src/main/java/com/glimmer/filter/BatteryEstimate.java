package com.glimmer.filter;

import java.util.Locale;

/** Battery time left from percent and drain per hour. No Android code. */
final class BatteryEstimate {
    /** Longer than this is shown as "more than 24 h". */
    static final float MAX_HOURS = 24f;
    /** A drain below this is too small to trust (would give days). */
    static final float MIN_DRAIN = 0.1f;

    /** Hours until empty, or -1 when percent or drain is unknown (negative, NaN) or the drain is tiny. */
    static float hoursLeft(int percent, float drainPerHour) {
        if (percent < 0 || percent > 100 || !(drainPerHour >= MIN_DRAIN)) return -1f;
        return percent / drainPerHour;
    }

    /** "3h 20m left", "45m left", "24h+ left", or "-- left" when unknown. */
    static String format(float hours) {
        if (!(hours >= 0f)) return "-- left";
        if (hours > MAX_HOURS) return "24h+ left";
        int mins = Math.round(hours * 60f);
        if (mins < 1) return "1m left";
        if (mins < 60) return mins + "m left";
        return (mins / 60) + "h " + (mins % 60) + "m left";
    }

    /** Overlay text: charging wins, then the estimate. */
    static String overlay(boolean charging, int percent, float drainPerHour) {
        if (charging) return "Charging";
        return format(hoursLeft(percent, drainPerHour));
    }

    /** How many hours of play a full charge lasts at this drain, or -1 if unknown. */
    static float fullChargeHours(float drainPerHour) {
        return drainPerHour >= MIN_DRAIN ? 100f / drainPerHour : -1f;
    }

    /** "5.5 h" or "more than 24 h"; empty when unknown. */
    static String fullChargeText(float drainPerHour) {
        float h = fullChargeHours(drainPerHour);
        if (h < 0) return "";
        if (h > MAX_HOURS) return "more than 24 h";
        return String.format(Locale.US, "%.1f h", h);
    }

    /** Whether the two battery lines may be shown for a session. */
    static boolean showForSession(float drainPerHour, int secs) {
        return drainPerHour >= MIN_DRAIN && secs >= 300;
    }

    private BatteryEstimate() {}
}
