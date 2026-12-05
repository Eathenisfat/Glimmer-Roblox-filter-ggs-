package com.glimmer.filter;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.os.PowerManager;

/**
 * What was going on at a moment of play, for the stutter cause guess: hot, Android battery saver, charging,
 * weak Wi-Fi signal, effects held back by Glimmer's saver (any reason: heat, low FPS or low battery). Only built while "Guess stutter causes" is on.
 * Reads the Wi-Fi signal strength only (no network name, no location).
 */
final class PlayContext {
    private static final int WIFI_EVERY_SECS = 5;
    private final PowerManager power;
    private final ConnectivityManager cm;
    private int tick;
    private boolean wifiWeak;

    PlayContext(Context c) {
        Context app = c.getApplicationContext();
        power = app.getSystemService(PowerManager.class);
        cm = app.getSystemService(ConnectivityManager.class);
    }

    /** Called once a second. Indexes are StutterCause.HOT ... HELD_BACK. */
    boolean[] now() {
        if (tick++ % WIFI_EVERY_SECS == 0) wifiWeak = readWifiWeak();
        boolean[] c = new boolean[StutterCause.N];
        c[StutterCause.HOT] = Saver.hot;
        try { c[StutterCause.SAVER_MODE] = power != null && power.isPowerSaveMode(); } catch (RuntimeException ignored) {}
        c[StutterCause.CHARGING] = Saver.isCharging();
        c[StutterCause.WIFI_WEAK] = wifiWeak;
        c[StutterCause.HELD_BACK] = Prefs.saver && !Saver.reason.isEmpty();
        return c;
    }

    /** True only when on Wi-Fi with a known signal at or below LagVerdict.RSSI_WEAK. */
    private boolean readWifiWeak() {
        try {
            if (cm == null) return false;
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return false;
            if (!(caps.getTransportInfo() instanceof WifiInfo)) return false;
            int rssi = ((WifiInfo) caps.getTransportInfo()).getRssi();
            // -127 (and anything this low) means "unknown".
            return rssi > -127 && rssi <= LagVerdict.RSSI_WEAK;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
