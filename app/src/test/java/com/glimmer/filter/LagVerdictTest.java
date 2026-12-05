package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LagVerdictTest {
    private static ProbeStats p(int ms, int n) {
        int[] r = new int[n];
        java.util.Arrays.fill(r, ms);
        return new ProbeStats(r);
    }

    /** n tries at ms, of which the first `lost` got no answer. */
    private static ProbeStats lossy(int ms, int n, int lost) {
        int[] r = new int[n];
        for (int i = 0; i < n; i++) r[i] = i < lost ? -1 : ms;
        return new ProbeStats(r);
    }

    /** A healthy Wi-Fi measurement; tests change one thing at a time. */
    private static LagVerdict.Input good() {
        LagVerdict.Input in = new LagVerdict.Input();
        in.onWifi = true;
        in.rssiDbm = -52;
        in.linkMbps = 433;
        in.gateway = p(4, 5);
        in.internet = p(28, 8);
        in.roblox = p(45, 7);
        return in;
    }

    private static int kind(LagVerdict.Input in) {
        return LagVerdict.evaluate(in).kind;
    }

    private static String facts(LagVerdict.Result r) {
        StringBuilder sb = new StringBuilder();
        for (LagVerdict.Fact f : r.facts) sb.append(f.plain()).append('\n');
        return sb.toString();
    }

    // ---- ProbeStats ----

    @Test public void medianOddEvenAndUnsorted() {
        assertEquals(30, new ProbeStats(new int[]{50, 10, 30}).medianMs());
        assertEquals(25, new ProbeStats(new int[]{40, 10, 20, 30}).medianMs());
        assertEquals(15, new ProbeStats(new int[]{10, 20}).medianMs());   // 15
        assertEquals(7, new ProbeStats(new int[]{7}).medianMs());
    }

    @Test public void medianIgnoresLostTries() {
        ProbeStats s = new ProbeStats(new int[]{-1, 10, -1, 30, 20});
        assertEquals(20, s.medianMs());
        assertEquals(3, s.answered());
        assertEquals(2, s.lost());
        assertEquals(5, s.sent());
    }

    @Test public void lossShare() {
        assertEquals(0.4f, new ProbeStats(new int[]{-1, 10, -1, 30, 20}).loss(), 0.0001f);
        assertEquals(0f, p(10, 5).loss(), 0f);
        assertEquals(1f, new ProbeStats(new int[]{-1, -1}).loss(), 0f);
    }

    @Test public void emptyAndNullProbeStatsAreSafe() {
        assertEquals(-1, ProbeStats.NONE.medianMs());
        assertEquals(0f, ProbeStats.NONE.loss(), 0f);
        assertEquals(-1f, ProbeStats.NONE.jitterMs(), 0f);
        assertEquals(0, new ProbeStats(null).sent());
        assertEquals(-1, new ProbeStats(new int[]{-1, -1}).medianMs());
    }

    @Test public void jitterIsAverageChangeBetweenAnswers() {
        assertEquals(10f, new ProbeStats(new int[]{10, 20, 10, 20}).jitterMs(), 0.001f);
        assertEquals(0f, p(15, 6).jitterMs(), 0f);
        assertEquals(-1f, new ProbeStats(new int[]{10}).jitterMs(), 0f);
        assertEquals(10f, new ProbeStats(new int[]{10, -1, 20}).jitterMs(), 0.001f);   // lost tries skipped
    }

    // ---- verdict cases ----

    @Test public void everythingFine() {
        LagVerdict.Result r = LagVerdict.evaluate(good());
        assertEquals(LagVerdict.FINE, r.kind);
        assertEquals("Your network looks fine", r.headline);
        assertEquals(LagVerdict.GOOD, r.severity);
        assertTrue(r.tryText.startsWith("If it still lags"));
        String f = facts(r);
        assertTrue(f, f.contains("• Wi-Fi signal: Strong (-52 dBm)"));
        assertTrue(f, f.contains("• Wi-Fi speed to router: 433 Mbps (info only)"));
        assertTrue(f, f.contains("• Router: 4 ms - Great"));
        assertTrue(f, f.contains("• Internet: 28 ms - Good"));
        assertTrue(f, f.contains("• Roblox website: 45 ms - Good"));
        assertTrue(f, f.contains("• Lost tries: 0 of 20 - None"));
    }

    @Test public void noNetworkWinsOverEverything() {
        LagVerdict.Input in = good();
        in.noNetwork = true;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.NO_NETWORK, r.kind);
        assertEquals("No internet connection", r.headline);
        assertEquals("Glimmer couldn't find a network.", r.noFacts);
        assertEquals("Turn on Wi-Fi or mobile data, then run the check again.", r.tryText);
        assertEquals(LagVerdict.BAD, r.severity);
        assertTrue(r.facts.isEmpty());
    }

    @Test public void mobileDataFine() {
        LagVerdict.Input in = good();
        in.onWifi = false;
        in.rssiDbm = -90;        // must not matter on mobile data
        in.gateway = ProbeStats.NONE;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.MOBILE, r.kind);
        assertEquals("You're on mobile data", r.headline);
        assertEquals("Looks fine for mobile data.", r.tryText);
        assertEquals(LagVerdict.GOOD, r.severity);
        String f = facts(r);
        assertTrue(f, f.contains("• Connection: Mobile data (no Wi-Fi check)"));
        assertFalse(f, f.contains("Wi-Fi signal"));
        assertFalse(f, f.contains("Router"));
    }

    @Test public void mobileDataSlowSuggestsWifi() {
        LagVerdict.Input in = good();
        in.onWifi = false;
        in.roblox = p(200, 10);
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.MOBILE, r.kind);
        assertEquals("Move to Wi-Fi if you can, or find a spot with better signal.", r.tryText);
        assertEquals(LagVerdict.BAD, r.severity);
    }

    @Test public void mobileDataLossySuggestsWifi() {
        LagVerdict.Input in = good();
        in.onWifi = false;
        in.internet = lossy(30, 10, 5);
        assertEquals("Move to Wi-Fi if you can, or find a spot with better signal.",
                LagVerdict.evaluate(in).tryText);
    }

    @Test public void mobileDataOkSpeedIsWarnSeverity() {
        LagVerdict.Input in = good();
        in.onWifi = false;
        in.internet = p(80, 10);
        assertEquals(LagVerdict.WARN, LagVerdict.evaluate(in).severity);
    }

    @Test public void weakWifiBySignal() {
        LagVerdict.Input in = good();
        in.rssiDbm = -75;
        in.internet = p(300, 8);   // worse things lower down must not win
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.WIFI_WEAK, r.kind);
        assertEquals("Your Wi-Fi signal is weak", r.headline);
        assertEquals("Move closer to your router, or take a different room. Fewer walls helps a lot.", r.tryText);
        assertEquals(LagVerdict.BAD, r.severity);
        assertTrue(facts(r), facts(r).contains("Wi-Fi signal: Weak (-75 dBm)"));
    }

    @Test public void slowLinkSpeedAloneIsNeverWeak() {
        LagVerdict.Input in = good();
        in.linkMbps = 6;                  // far from the router, idle radio: info only
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertEquals(LagVerdict.GOOD, r.severity);
        assertTrue(facts(r), facts(r).contains("• Wi-Fi signal: Strong (-52 dBm)"));
        assertTrue(facts(r), facts(r).contains("• Wi-Fi speed to router: 6 Mbps (info only)"));
        for (LagVerdict.Fact f : r.facts) {
            if (f.lead.startsWith("Wi-Fi speed")) assertEquals(LagVerdict.GOOD, f.severity);
        }
    }

    @Test public void wifiSignalBoundaries() {
        LagVerdict.Input in = good();
        in.rssiDbm = -60;
        assertEquals(LagVerdict.GOOD, LagVerdict.wifiSeverity(-60));
        assertEquals(LagVerdict.WARN, LagVerdict.wifiSeverity(-61));
        assertEquals(LagVerdict.WARN, LagVerdict.wifiSeverity(-74));
        assertEquals(LagVerdict.BAD, LagVerdict.wifiSeverity(-75));
        assertEquals(LagVerdict.WARN, LagVerdict.wifiSeverity(LagVerdict.UNKNOWN));
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Wi-Fi signal: Strong (-60 dBm"));
        in.rssiDbm = -61;
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Wi-Fi signal: OK (-61 dBm"));
        assertEquals(LagVerdict.FINE, kind(in));
        in.rssiDbm = -74;
        assertEquals(LagVerdict.FINE, kind(in));
        in.rssiDbm = -75;
        assertEquals(LagVerdict.WIFI_WEAK, kind(in));
    }

    @Test public void unknownWifiNumbersAreHandled() {
        LagVerdict.Input in = good();
        in.rssiDbm = LagVerdict.UNKNOWN;
        in.linkMbps = -1;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertTrue(facts(r), facts(r).contains("Wi-Fi signal: Unknown"));
        assertFalse(facts(r), facts(r).contains("Wi-Fi speed"));
        assertEquals(LagVerdict.WARN, r.facts.get(0).severity);
        in.linkMbps = 300;       // only the speed known: signal stays Unknown (WARN), speed is info
        r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertTrue(facts(r), facts(r).contains("Wi-Fi signal: Unknown"));
        assertTrue(facts(r), facts(r).contains("Wi-Fi speed to router: 300 Mbps (info only)"));
        assertEquals(LagVerdict.WARN, r.facts.get(0).severity);
        in.linkMbps = -1;
        in.rssiDbm = -55;        // only the signal known
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Wi-Fi signal: Strong (-55 dBm)"));
    }

    @Test public void slowRouterByTime() {
        LagVerdict.Input in = good();
        in.gateway = p(31, 5);
        in.internet = p(300, 8);
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.ROUTER, r.kind);
        assertEquals("Your router or home network is slow", r.headline);
        assertEquals("Restart your router, and ask others to pause big downloads or videos.", r.tryText);
        assertTrue(facts(r), facts(r).contains("Router: 31 ms - Slow"));
    }

    @Test public void routerTimeBoundaries() {
        LagVerdict.Input in = good();
        in.gateway = p(30, 5);
        assertEquals(LagVerdict.FINE, kind(in));
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Router: 30 ms - OK"));
        in.gateway = p(10, 5);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Router: 10 ms - Great"));
        in.gateway = p(11, 5);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Router: 11 ms - OK"));
    }

    @Test public void routerLostTries() {
        LagVerdict.Input in = good();
        in.gateway = lossy(4, 5, 2);
        assertEquals(LagVerdict.ROUTER, kind(in));
        in.gateway = lossy(4, 5, 1);   // one in five is below the "lossy" limit
        assertEquals(LagVerdict.FINE, kind(in));
    }

    @Test public void routerThatNeverAnswersIsNotBlamedWhenTheInternetWorks() {
        LagVerdict.Input in = good();
        in.gateway = new ProbeStats(new int[]{-1, -1, -1, -1, -1});
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertTrue(facts(r), facts(r).contains("• Router: didn't answer test (normal for many routers)"));
        LagVerdict.Fact gwFact = r.facts.get(2);
        assertEquals("Router: ", gwFact.lead);
        assertEquals(LagVerdict.NEUTRAL, gwFact.severity);
        // the silent router's tries are left out of "Lost tries" (8 internet + 7 Roblox website)
        assertTrue(facts(r), facts(r).contains("Lost tries: 0 of 15 - None"));
        assertEquals(LagVerdict.GOOD, r.severity);
    }

    @Test public void routerNoAnswerAndNoInternetBlamesTheRouter() {
        LagVerdict.Input in = good();
        in.gateway = new ProbeStats(new int[]{-1, -1, -1});
        in.internet = new ProbeStats(new int[]{-1, -1, -1});
        in.roblox = new ProbeStats(new int[]{-1, -1, -1});
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.ROUTER, r.kind);
        assertTrue(facts(r), facts(r).contains("Router: no answer"));
        assertEquals(LagVerdict.BAD, r.facts.get(2).severity);
        assertTrue(facts(r), facts(r).contains("Lost tries: 9 of 9"));   // router tries count here
    }

    @Test public void missingGatewayIsSkipped() {
        LagVerdict.Input in = good();
        in.gateway = ProbeStats.NONE;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertFalse(facts(r), facts(r).contains("Router"));
    }

    @Test public void slowInternet() {
        LagVerdict.Input in = good();
        in.internet = p(101, 8);
        in.roblox = p(500, 7);
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.INTERNET, r.kind);
        assertEquals("Your internet is slow right now", r.headline);
        assertEquals("Wait a bit and try again, or restart your router. If it keeps happening, "
                + "tell whoever pays for the internet.", r.tryText);
        assertTrue(facts(r), facts(r).contains("Internet: 101 ms - Slow"));
    }

    @Test public void internetBoundaries() {
        LagVerdict.Input in = good();
        in.internet = p(100, 8);
        assertEquals(LagVerdict.FINE, kind(in));
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Internet: 100 ms - OK"));
        in.internet = p(40, 8);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Internet: 40 ms - Good"));
        in.internet = p(41, 8);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Internet: 41 ms - OK"));
    }

    @Test public void internetNoAnswerWithWorkingRouter() {
        LagVerdict.Input in = good();
        in.internet = new ProbeStats(new int[]{-1, -1, -1, -1});
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.INTERNET, r.kind);
        assertTrue(facts(r), facts(r).contains("Internet: no answer"));
    }

    @Test public void internetLossy() {
        LagVerdict.Input in = good();
        in.internet = lossy(30, 8, 2);   // 25%
        assertEquals(LagVerdict.INTERNET, kind(in));
        in.internet = lossy(30, 8, 1);
        assertEquals(LagVerdict.FINE, kind(in));
    }

    @Test public void slowRobloxOnly() {
        LagVerdict.Input in = good();
        in.roblox = p(121, 7);
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.ROBLOX, r.kind);
        assertEquals("Roblox's website was slow to answer", r.headline);
        assertEquals("Your internet looks fine. We can't test Roblox's game servers directly, so they may be "
                + "fine or slow. Try a different server or wait a few minutes.", r.tryText);
        assertTrue(facts(r), facts(r).contains("Roblox website: 121 ms - Slow"));
    }

    @Test public void robloxBoundariesAndNoAnswer() {
        LagVerdict.Input in = good();
        in.roblox = p(120, 7);
        assertEquals(LagVerdict.FINE, kind(in));
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Roblox website: 120 ms - OK"));
        in.roblox = p(60, 7);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Roblox website: 60 ms - Good"));
        in.roblox = p(61, 7);
        assertTrue(facts(LagVerdict.evaluate(in)).contains("Roblox website: 61 ms - OK"));
        in.roblox = new ProbeStats(new int[]{-1, -1, -1});
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.ROBLOX, r.kind);
        assertTrue(facts(r), facts(r).contains("Roblox website: no answer"));
    }

    @Test public void priorityOrder() {
        // weak Wi-Fi beats slow router beats slow internet beats slow Roblox
        LagVerdict.Input in = good();
        in.rssiDbm = -80;
        in.gateway = p(100, 5);
        in.internet = p(300, 8);
        in.roblox = p(300, 7);
        assertEquals(LagVerdict.WIFI_WEAK, kind(in));
        in.rssiDbm = -50;
        assertEquals(LagVerdict.ROUTER, kind(in));
        in.gateway = p(5, 5);
        assertEquals(LagVerdict.INTERNET, kind(in));
        in.internet = p(20, 8);
        assertEquals(LagVerdict.ROBLOX, kind(in));
        in.roblox = p(40, 7);
        assertEquals(LagVerdict.FINE, kind(in));
        in.onWifi = false;
        in.roblox = p(300, 7);
        assertEquals(LagVerdict.MOBILE, kind(in));
        in.noNetwork = true;
        assertEquals(LagVerdict.NO_NETWORK, kind(in));
    }

    // ---- lost tries ----

    @Test public void lostTriesBoundaries() {
        assertEquals(LagVerdict.GOOD, LagVerdict.lossSeverity(0, 20));
        assertEquals(LagVerdict.WARN, LagVerdict.lossSeverity(1, 20));    // 5%
        assertEquals(LagVerdict.GOOD, LagVerdict.lossSeverity(1, 100));   // 1% is still "none"
        assertEquals(LagVerdict.WARN, LagVerdict.lossSeverity(5, 100));   // 5% is "some"
        assertEquals(LagVerdict.BAD, LagVerdict.lossSeverity(6, 100));
        assertEquals(LagVerdict.BAD, LagVerdict.lossSeverity(2, 20));     // 10%
        assertEquals(LagVerdict.GOOD, LagVerdict.lossSeverity(0, 0));
    }

    @Test public void lostTriesFactAndFineSeverity() {
        LagVerdict.Input in = good();
        in.roblox = lossy(45, 7, 1);       // 1 of 20 lost = 5% -> "Some"
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertEquals(LagVerdict.FINE, r.kind);
        assertTrue(facts(r), facts(r).contains("Lost tries: 1 of 20 - Some"));
        assertEquals(LagVerdict.WARN, r.severity);
    }

    @Test public void lostTriesCountTheRouterOnlyOnWifi() {
        LagVerdict.Input in = good();
        in.onWifi = false;
        in.gateway = lossy(4, 5, 5);   // ignored on mobile data
        assertTrue(facts(LagVerdict.evaluate(in)), facts(LagVerdict.evaluate(in)).contains("Lost tries: 0 of 15"));
    }

    @Test public void nullProbesDoNotCrash() {
        LagVerdict.Input in = new LagVerdict.Input();
        in.onWifi = true;
        in.gateway = null;
        in.internet = null;
        in.roblox = null;
        LagVerdict.Result r = LagVerdict.evaluate(in);
        assertTrue(r.kind > 0);
    }

    @Test public void factStatusSitsInsideTheText() {
        LagVerdict.Fact f = LagVerdict.evaluate(good()).facts.get(2);   // after Wi-Fi signal and Wi-Fi speed
        assertEquals("Router: 4 ms - ", f.lead);
        assertEquals("Great", f.status);
        assertEquals(LagVerdict.GOOD, f.severity);
    }
}
