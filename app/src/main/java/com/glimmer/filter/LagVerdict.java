package com.glimmer.filter;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the lag-check measurements into a plain-language verdict. No Android code.
 * Priority: no network, mobile data, weak Wi-Fi, slow router, slow internet, slow Roblox website, all fine.
 */
final class LagVerdict {
    static final int UNKNOWN = Integer.MIN_VALUE;
    static final int GOOD = 0, WARN = 1, BAD = 2;
    /** Fact colour only (plain small text): information that is neither good nor bad. Never a verdict severity. */
    static final int NEUTRAL = 3;

    static final int NO_NETWORK = 1, MOBILE = 2, WIFI_WEAK = 3, ROUTER = 4, INTERNET = 5, ROBLOX = 6, FINE = 7;

    /**
     * RSSI limits (dBm): Strong from -60, OK -61..-74, Weak at -75 and below. Link speed is shown for
     * information only; it never changes the verdict.
     */
    static final int RSSI_STRONG = -60, RSSI_WEAK = -75;
    /** Median limits in ms: up to the first = good, up to the second = OK, above = slow. */
    static final int GW_GREAT = 10, GW_OK = 30;
    static final int NET_GOOD = 40, NET_OK = 100;
    static final int RBX_GOOD = 60, RBX_OK = 120;
    /** Lost tries overall (percent): up to 1 none, up to 5 some, above lots. */
    static final float LOSS_NONE_PCT = 1f, LOSS_SOME_PCT = 5f;
    /** A single target counts as "lossy" for the verdict when a quarter of its tries got no answer. */
    static final float TARGET_LOSSY = 0.25f;

    static final class Input {
        boolean noNetwork;
        boolean onWifi;
        int rssiDbm = UNKNOWN;
        int linkMbps = -1;
        ProbeStats gateway = ProbeStats.NONE;
        ProbeStats internet = ProbeStats.NONE;
        ProbeStats roblox = ProbeStats.NONE;
    }

    /** One line of the result: bullet + lead + coloured status + tail. */
    static final class Fact {
        final String lead, status, tail;
        final int severity;
        Fact(String lead, String status, String tail, int severity) {
            this.lead = lead; this.status = status; this.tail = tail; this.severity = severity;
        }
        String plain() { return "• " + lead + status + tail; }
    }

    static final class Result {
        int kind;
        String headline = "", tryText = "", noFacts = "";
        int severity;
        final List<Fact> facts = new ArrayList<>();
        /** "Remember Wi-Fi networks" line ("" when off or not on Wi-Fi). Never holds a name or address. */
        String spotLine = "";
        /** The network name was wanted but not available (Location off), so the router address was used. */
        boolean spotFallback;
    }

    static final String FOOTNOTE = "Measured just now. Results change from minute to minute. "
            + "This is a simple test, not a perfect one.";

    static Result evaluate(Input in) {
        Result r = new Result();
        if (in.noNetwork) {
            r.kind = NO_NETWORK;
            r.headline = "No internet connection";
            r.noFacts = "Glimmer couldn't find a network.";
            r.tryText = "Turn on Wi-Fi or mobile data, then run the check again.";
            r.severity = BAD;
            return r;
        }
        ProbeStats gw = in.gateway == null ? ProbeStats.NONE : in.gateway;
        ProbeStats net = in.internet == null ? ProbeStats.NONE : in.internet;
        ProbeStats rbx = in.roblox == null ? ProbeStats.NONE : in.roblox;

        int netSev = netSeverity(net), rbxSev = rbxSeverity(rbx);
        int lossSev = lossSeverity(lostAll(in), sentAll(in));
        int wifiSev = in.onWifi ? wifiSeverity(in.rssiDbm) : GOOD;
        int gwSev = gwSeverity(gw);

        // Facts
        if (in.onWifi) {
            r.facts.add(wifiFact(in.rssiDbm, wifiSev));
            if (in.linkMbps > 0) {
                r.facts.add(new Fact("Wi-Fi speed to router: ", in.linkMbps + " Mbps", " (info only)", GOOD));
            }
            if (gw.sent() > 0) r.facts.add(gatewayFact(gw, gwSev, net));
        } else {
            r.facts.add(new Fact("Connection: ", "Mobile data", " (no Wi-Fi check)", GOOD));
        }
        r.facts.add(timeFact("Internet: ", net, netSev));
        r.facts.add(timeFact("Roblox website: ", rbx, rbxSev));
        r.facts.add(lossFact(lostAll(in), sentAll(in), lossSev));

        boolean netBad = net.sent() > 0 && (net.answered() == 0 || net.medianMs() > NET_OK || net.loss() >= TARGET_LOSSY);
        boolean rbxBad = rbx.sent() > 0 && (rbx.answered() == 0 || rbx.medianMs() > RBX_OK || rbx.loss() >= TARGET_LOSSY);

        if (!in.onWifi) {
            r.kind = MOBILE;
            r.headline = "You're on mobile data";
            r.tryText = (netBad || rbxBad || netSev == BAD || rbxSev == BAD || lossSev == BAD)
                    ? "Move to Wi-Fi if you can, or find a spot with better signal."
                    : "Looks fine for mobile data.";
            r.severity = Math.max(Math.max(netSev, rbxSev), lossSev);
            return r;
        }
        boolean weak = in.rssiDbm != UNKNOWN && in.rssiDbm <= RSSI_WEAK;   // signal only, never link speed
        if (weak) {
            r.kind = WIFI_WEAK;
            r.headline = "Your Wi-Fi signal is weak";
            r.tryText = "Move closer to your router, or take a different room. Fewer walls helps a lot.";
            r.severity = BAD;
            return r;
        }
        // A router that never answers is normal for some routers, so only blame it when the internet is dead too.
        boolean gwBad = gw.sent() > 0 && ((gw.answered() > 0 && (gw.medianMs() > GW_OK || gw.loss() >= TARGET_LOSSY))
                || (gw.answered() == 0 && net.sent() > 0 && net.answered() == 0));
        if (gwBad) {
            r.kind = ROUTER;
            r.headline = "Your router or home network is slow";
            r.tryText = "Restart your router, and ask others to pause big downloads or videos.";
            r.severity = BAD;
            return r;
        }
        if (netBad) {
            r.kind = INTERNET;
            r.headline = "Your internet is slow right now";
            r.tryText = "Wait a bit and try again, or restart your router. If it keeps happening, "
                    + "tell whoever pays for the internet.";
            r.severity = BAD;
            return r;
        }
        if (rbxBad) {
            r.kind = ROBLOX;
            r.headline = "Roblox's website was slow to answer";
            r.tryText = "Your internet looks fine. We can't test Roblox's game servers directly, so they may be "
                    + "fine or slow. Try a different server or wait a few minutes.";
            r.severity = BAD;
            return r;
        }
        r.kind = FINE;
        r.headline = "Your network looks fine";
        r.tryText = "If it still lags, the cause is likely the game itself or your phone. Try lowering the "
                + "Roblox graphics level, or use Glimmer's Quality setting and the heat saver.";
        // Good, unless some tries were lost.
        r.severity = lossSev == GOOD ? GOOD : WARN;
        return r;
    }

    // ---- thresholds ----

    /** From the signal only. Unknown signal = WARN, never BAD. */
    static int wifiSeverity(int rssi) {
        if (rssi == UNKNOWN) return WARN;
        return rssi >= RSSI_STRONG ? GOOD : rssi > RSSI_WEAK ? WARN : BAD;
    }

    static int gwSeverity(ProbeStats p) {
        if (p.sent() == 0) return GOOD;
        if (p.answered() == 0) return BAD;
        int m = p.medianMs();
        return m <= GW_GREAT ? GOOD : m <= GW_OK ? WARN : BAD;
    }

    private static int netSeverity(ProbeStats p) {
        if (p.sent() == 0) return GOOD;
        if (p.answered() == 0) return BAD;
        int m = p.medianMs();
        return m <= NET_GOOD ? GOOD : m <= NET_OK ? WARN : BAD;
    }

    private static int rbxSeverity(ProbeStats p) {
        if (p.sent() == 0) return GOOD;
        if (p.answered() == 0) return BAD;
        int m = p.medianMs();
        return m <= RBX_GOOD ? GOOD : m <= RBX_OK ? WARN : BAD;
    }

    static int lossSeverity(int lost, int sent) {
        if (sent <= 0) return GOOD;
        float pct = 100f * lost / sent;
        return pct <= LOSS_NONE_PCT ? GOOD : pct <= LOSS_SOME_PCT ? WARN : BAD;
    }

    /**
     * The router never answered but the internet did: many routers just ignore this test, so it is shown
     * as neutral information and its tries are left out of "Lost tries".
     */
    static boolean routerSilent(ProbeStats gw, ProbeStats net) {
        gw = n(gw);
        net = n(net);
        return gw.sent() > 0 && gw.answered() == 0 && net.answered() > 0;
    }

    private static boolean countRouter(Input in) {
        return in.onWifi && !routerSilent(in.gateway, in.internet);
    }

    private static int lostAll(Input in) {
        return (countRouter(in) ? n(in.gateway).lost() : 0) + n(in.internet).lost() + n(in.roblox).lost();
    }

    private static int sentAll(Input in) {
        return (countRouter(in) ? n(in.gateway).sent() : 0) + n(in.internet).sent() + n(in.roblox).sent();
    }

    private static ProbeStats n(ProbeStats p) {
        return p == null ? ProbeStats.NONE : p;
    }

    // ---- fact lines ----

    private static Fact wifiFact(int rssi, int sev) {
        if (rssi == UNKNOWN) return new Fact("Wi-Fi signal: ", "Unknown", "", WARN);
        String word = sev == GOOD ? "Strong" : sev == WARN ? "OK" : "Weak";
        return new Fact("Wi-Fi signal: ", word, " (" + rssi + " dBm)", sev);
    }

    private static Fact gatewayFact(ProbeStats gw, int sev, ProbeStats net) {
        if (gw.answered() == 0) {
            // Many routers ignore this kind of probe. Only call it bad when the internet failed as well.
            if (routerSilent(gw, net)) return new Fact("Router: ", "didn't answer test", " (normal for many routers)", NEUTRAL);
            boolean netDead = net.sent() > 0 && net.answered() == 0;
            return netDead ? new Fact("Router: ", "no answer", "", BAD)
                    : new Fact("Router: ", "no answer", " (some routers don't reply to this test)", WARN);
        }
        String word = sev == GOOD ? "Great" : sev == WARN ? "OK" : "Slow";
        return new Fact("Router: " + gw.medianMs() + " ms - ", word, "", sev);
    }

    private static Fact timeFact(String name, ProbeStats p, int sev) {
        if (p.sent() == 0 || p.answered() == 0) return new Fact(name, "no answer", "", BAD);
        String word = sev == GOOD ? "Good" : sev == WARN ? "OK" : "Slow";
        return new Fact(name + p.medianMs() + " ms - ", word, "", sev);
    }

    private static Fact lossFact(int lost, int sent, int sev) {
        String word = sev == GOOD ? "None" : sev == WARN ? "Some" : "Lots";
        return new Fact("Lost tries: " + lost + " of " + sent + " - ", word, "", sev);
    }
}
