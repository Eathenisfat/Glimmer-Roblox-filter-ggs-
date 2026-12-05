package com.glimmer.filter;

import android.content.Context;
import android.net.ConnectivityManager;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.TransportInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.net.ConnectException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The "Run lag check" measurements: Wi-Fi signal, then TCP-connect round trips to your router, to
 * public DNS (1.1.1.1 and 8.8.8.8) and to www.roblox.com. Runs on its own thread, takes about 15 seconds,
 * can be cancelled, and never throws. Only connects (no data is sent); nothing is saved except the
 * headline of the last result for the bug report and, only when "Remember Wi-Fi networks" is on, a
 * salted hash of the network with the result. Addresses and Wi-Fi names are never logged or saved.
 */
final class LagCheck {
    interface Listener {
        /** 0 = Wi-Fi signal, 1 = router, 2 = internet, 3 = Roblox's website. Main thread. */
        void onStep(int step);
        /** Main thread. */
        void onResult(LagVerdict.Result result);
        /** Something unexpected went wrong. Main thread. */
        void onFailed();
    }

    static final String[] STEP_TEXT = {"Checking your Wi-Fi signal...", "Checking your router...",
            "Checking the internet...", "Checking Roblox's website..."};

    /** Headline of the last finished check, for the bug report ("" if none). No network details. */
    static volatile String lastHeadline = "";

    private static final int[] GW_PORTS = {80, 443, 53};
    private static final int GW_TRIES = 5, NET_TRIES = 8, RBX_TRIES = 7;
    private static final int GW_TIMEOUT_MS = 300, NET_TIMEOUT_MS = 800, RBX_TIMEOUT_MS = 1200;
    /** Pause between tries so the whole check takes about 15 seconds and sees a stretch of time. */
    private static final int GAP_MS = 600;
    private static final long DEADLINE_MS = 24_000;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private Thread thread;

    LagCheck(Context c) {
        app = c.getApplicationContext();
    }

    /** True if some network with internet is connected right now. */
    static boolean hasNetwork(Context c) {
        try {
            ConnectivityManager cm = c.getApplicationContext().getSystemService(ConnectivityManager.class);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (RuntimeException e) {
            return false;
        }
    }

    void start(Listener l) {
        cancel();
        cancelled = false;
        thread = new Thread(() -> {
            try {
                LagVerdict.Result r = run(l);
                if (r != null && !cancelled) {
                    lastHeadline = r.headline;
                    main.post(() -> { if (!cancelled) l.onResult(r); });
                }
            } catch (Throwable t) {
                DebugLog.log("Lag check failed: " + t.getClass().getSimpleName());
                if (!cancelled) main.post(() -> { if (!cancelled) l.onFailed(); });
            }
        }, "glimmer-lagcheck");
        thread.setDaemon(true);
        thread.start();
    }

    /** Stops the work. No callback is made after this. */
    void cancel() {
        cancelled = true;
        Thread t = thread;
        if (t != null) t.interrupt();
    }

    private void step(Listener l, int s) {
        main.post(() -> { if (!cancelled) l.onStep(s); });
    }

    private LagVerdict.Result run(Listener l) throws InterruptedException {
        long t0 = System.currentTimeMillis();
        LagVerdict.Input in = new LagVerdict.Input();
        ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
        Network net = cm.getActiveNetwork();
        NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            in.noNetwork = true;
            return LagVerdict.evaluate(in);
        }
        in.onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);

        String spotId = null;
        boolean spotByName = false, spotFallback = false;
        if (in.onWifi) {
            step(l, 0);
            readWifi(in, caps);
            // "Remember Wi-Fi networks": only when it is on. The id never leaves this method unhashed.
            if (Prefs.wifiMemory) {
                if (Prefs.wifiMode == 1) {
                    String ssid = locationGranted() ? ssidNow(cm, net) : null;
                    if (ssid != null) { spotId = "s:" + ssid; spotByName = true; }
                    else spotFallback = true;
                }
                if (spotId == null) {
                    String rid = routerIdNow(cm.getLinkProperties(net));
                    if (rid != null) spotId = "r:" + rid;
                }
            }
            // Re-read the signal a few times over 1.5 s and keep the median (it jumps around).
            int[] rssi = new int[3];
            int n = 0;
            for (int i = 0; i < 3; i++) {
                if (i > 0) sleep(500);
                int v = currentRssi(net, cm);
                if (v != LagVerdict.UNKNOWN) rssi[n++] = v;
            }
            if (n > 0) {
                int[] got = Arrays.copyOf(rssi, n);
                Arrays.sort(got);
                in.rssiDbm = got[n / 2];
            }
            step(l, 1);
            InetAddress gw = gateway(cm.getLinkProperties(net));
            if (gw != null) {
                int[] res = new int[GW_TRIES];
                int sent = 0;
                for (; sent < GW_TRIES && !late(t0); sent++) {
                    res[sent] = gatewayTry(net, gw);
                    sleep(GAP_MS);
                }
                in.gateway = new ProbeStats(Arrays.copyOf(res, sent));
            }
        }

        step(l, 2);
        int netTries = in.onWifi ? NET_TRIES : 10, rbxTries = in.onWifi ? RBX_TRIES : 10;
        InetSocketAddress[] pub = {new InetSocketAddress("1.1.1.1", 443), new InetSocketAddress("8.8.8.8", 443)};
        int[] res = new int[netTries];
        int sent = 0;
        for (; sent < netTries && !late(t0); sent++) {
            res[sent] = tcpTime(net, pub[sent % 2], NET_TIMEOUT_MS, false);
            sleep(GAP_MS);
        }
        in.internet = new ProbeStats(Arrays.copyOf(res, sent));

        step(l, 3);
        InetAddress rb = resolve(net, "www.roblox.com", 3000);
        res = new int[rbxTries];
        sent = 0;
        for (; sent < rbxTries && !late(t0); sent++) {
            res[sent] = rb == null ? -1 : tcpTime(net, new InetSocketAddress(rb, 443), RBX_TIMEOUT_MS, false);
            sleep(rb == null ? 50 : GAP_MS);
        }
        in.roblox = new ProbeStats(Arrays.copyOf(res, sent));

        // Wi-Fi link speed drops when the radio idles, so read it again now that there was traffic and
        // keep the higher one. It is shown for information only.
        if (in.onWifi) {
            LagVerdict.Input after = wifiNow(net, cm);
            if (after.linkMbps > in.linkMbps) in.linkMbps = after.linkMbps;
        }

        if (cancelled) return null;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        if (spotId != null && Prefs.wifiMemory) {
            String hash = WifiSpots.hash(Prefs.wifiSalt(app), spotId);
            spotId = null;
            r.spotLine = WifiSpotsFile.record(app, hash, r.severity == LagVerdict.BAD);
            r.spotFallback = spotFallback;
            DebugLog.log("Wi-Fi memory: recorded (" + (spotByName ? "location" : "router") + ")");
        }
        return r;
    }

    // ---- Wi-Fi spot memory (only when "Remember Wi-Fi networks" is on) ----

    private boolean locationGranted() {
        return app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The Wi-Fi name of the active network, without quotes, or null (Location off, no permission, no answer
     * within 2 s). Android only shares it through a callback that asks for location info.
     */
    private static String ssidNow(ConnectivityManager cm, Network net) throws InterruptedException {
        final String[] out = new String[1];
        final CountDownLatch got = new CountDownLatch(1);
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback(
                ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
            @Override
            public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) {
                if (net != null && !net.equals(n)) return;
                TransportInfo ti = nc.getTransportInfo();
                if (!(ti instanceof WifiInfo)) return;
                out[0] = ((WifiInfo) ti).getSSID();
                got.countDown();
            }
        };
        boolean registered = false;
        try {
            cm.registerNetworkCallback(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb);
            registered = true;
            got.await(2, TimeUnit.SECONDS);
        } catch (RuntimeException e) {
            return null;
        } finally {
            if (registered) {
                try { cm.unregisterNetworkCallback(cb); } catch (RuntimeException ignored) {}
            }
        }
        String s = out[0];
        if (s == null) return null;
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        if (s.isEmpty() || s.equals(WifiManager.UNKNOWN_SSID) || s.equals("<unknown ssid>")) return null;
        return s;
    }

    /** Router address, its prefix length and the DNS servers, or null when there is nothing to tell by. */
    private static String routerIdNow(LinkProperties lp) {
        if (lp == null) return null;
        try {
            InetAddress gw = gateway(lp);
            int prefix = 0;
            if (gw != null) {
                for (LinkAddress la : lp.getLinkAddresses()) {
                    if (la.getAddress().getClass() == gw.getClass()) { prefix = la.getPrefixLength(); break; }
                }
            }
            List<String> dns = new ArrayList<>();
            for (InetAddress a : lp.getDnsServers()) dns.add(a.getHostAddress());
            if (gw == null && dns.isEmpty()) return null;
            return WifiSpots.routerId(gw == null ? null : gw.getHostAddress(), prefix, dns);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean late(long t0) {
        return cancelled || System.currentTimeMillis() - t0 > DEADLINE_MS;
    }

    private void sleep(long ms) throws InterruptedException {
        if (cancelled) throw new InterruptedException();
        Thread.sleep(ms);
    }

    // ---- Wi-Fi ----

    /** Signal and link speed without needing the location permission (name and address stay hidden). */
    private void readWifi(LagVerdict.Input in, NetworkCapabilities caps) {
        try {
            TransportInfo ti = caps.getTransportInfo();
            if (ti instanceof WifiInfo) {
                WifiInfo wi = (WifiInfo) ti;
                in.rssiDbm = rssiOf(wi);
                in.linkMbps = wi.getLinkSpeed() > 0 ? wi.getLinkSpeed() : -1;
            }
        } catch (RuntimeException ignored) {
        }
        if (in.rssiDbm == LagVerdict.UNKNOWN || in.linkMbps <= 0) {
            try {
                @SuppressWarnings("deprecation")
                WifiInfo wi = app.getApplicationContext().getSystemService(WifiManager.class).getConnectionInfo();
                if (wi != null) {
                    if (in.rssiDbm == LagVerdict.UNKNOWN) in.rssiDbm = rssiOf(wi);
                    if (in.linkMbps <= 0) in.linkMbps = wi.getLinkSpeed() > 0 ? wi.getLinkSpeed() : -1;
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    private int currentRssi(Network net, ConnectivityManager cm) {
        return wifiNow(net, cm).rssiDbm;
    }

    /** A fresh read of the Wi-Fi signal and link speed (UNKNOWN / -1 when not available). */
    private LagVerdict.Input wifiNow(Network net, ConnectivityManager cm) {
        LagVerdict.Input tmp = new LagVerdict.Input();
        try {
            readWifi(tmp, cm.getNetworkCapabilities(net));
        } catch (RuntimeException ignored) {
        }
        return tmp;
    }

    private static int rssiOf(WifiInfo wi) {
        int r = wi.getRssi();
        return (r >= 0 || r <= -127) ? LagVerdict.UNKNOWN : r;   // INVALID_RSSI is -127
    }

    // ---- Router ----

    private static InetAddress gateway(LinkProperties lp) {
        if (lp == null) return null;
        InetAddress v6 = null;
        try {
            for (RouteInfo r : lp.getRoutes()) {
                if (!r.isDefaultRoute() || r.getGateway() == null || r.getGateway().isAnyLocalAddress()) continue;
                if (r.getGateway() instanceof Inet4Address) return r.getGateway();
                if (v6 == null) v6 = r.getGateway();
            }
        } catch (RuntimeException ignored) {
        }
        return v6;
    }

    /** One router try: the fastest answer among a few ports (a "refused" counts, the router did answer). */
    private int gatewayTry(Network net, InetAddress gw) {
        int best = -1;
        for (int port : GW_PORTS) {
            if (cancelled) return -1;
            int ms = tcpTime(net, new InetSocketAddress(gw, port), GW_TIMEOUT_MS, true);
            if (ms >= 0 && (best < 0 || ms < best)) best = ms;
        }
        return best;
    }

    // ---- Internet ----

    private static InetAddress resolve(Network net, String host, int timeoutMs) {
        final InetAddress[] out = new InetAddress[1];
        Thread t = new Thread(() -> {
            try {
                InetAddress[] all = net.getAllByName(host);
                for (InetAddress a : all) if (a instanceof Inet4Address) { out[0] = a; return; }
                if (all.length > 0) out[0] = all[0];
            } catch (Exception ignored) {
            }
        }, "glimmer-lagcheck-dns");
        t.setDaemon(true);
        t.start();
        try {
            t.join(timeoutMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out[0];
    }

    /**
     * Time to open a TCP connection, in ms, or -1 for no answer. Nothing is sent.
     * @param refusedCounts a refused connection still means the machine answered
     */
    private static int tcpTime(Network net, InetSocketAddress addr, int timeoutMs, boolean refusedCounts) {
        Socket s = new Socket();
        long t0 = System.nanoTime();
        try {
            try {
                net.bindSocket(s);
            } catch (Exception ignored) {
                // fall back to the default route
            }
            s.connect(addr, timeoutMs);
            return (int) Math.max(0, (System.nanoTime() - t0) / 1_000_000L);
        } catch (ConnectException e) {
            String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.US);
            if (refusedCounts && m.contains("refused")) return (int) Math.max(0, (System.nanoTime() - t0) / 1_000_000L);
            return -1;
        } catch (Exception e) {
            return -1;
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }
}
