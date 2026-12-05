package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class WifiSpotsTest {
    private static final String SALT = "0123456789abcdef0123456789abcdef";

    @Test public void hashIsStableForSameSalt() {
        assertEquals(WifiSpots.hash(SALT, "s:Home"), WifiSpots.hash(SALT, "s:Home"));
        assertEquals(16, WifiSpots.hash(SALT, "s:Home").length());
        assertNotEquals(WifiSpots.hash(SALT, "s:Home"), WifiSpots.hash(SALT, "s:Cafe"));
    }

    @Test public void differentSaltDifferentHash() {
        assertNotEquals(WifiSpots.hash(SALT, "s:Home"), WifiSpots.hash("ffffffffffffffffffffffffffffffff", "s:Home"));
    }

    @Test public void hashHoldsNoPartOfTheId() {
        String id = "s:MyHomeNetwork";
        String h = WifiSpots.hash(SALT, id);
        assertTrue(h.matches("[0-9a-f]{16}"));
        assertFalse(h.contains("Home"));
        String r = WifiSpots.hash(SALT, "r:" + WifiSpots.routerId("192.168.1.1", 24, Arrays.asList("192.168.1.1")));
        assertFalse(r.contains("192"));
        assertFalse(r.contains("168"));
    }

    @Test public void sameRouterDifferentDnsDiffers() {
        assertNotEquals(WifiSpots.routerId("192.168.1.1", 24, Arrays.asList("192.168.1.1")),
                WifiSpots.routerId("192.168.1.1", 24, Arrays.asList("8.8.8.8")));
        assertNotEquals(WifiSpots.routerId("192.168.1.1", 24, null),
                WifiSpots.routerId("192.168.1.1", 16, null));
    }

    @Test public void dnsOrderDoesNotMatter() {
        assertEquals(WifiSpots.routerId("10.0.0.1", 24, Arrays.asList("1.1.1.1", "8.8.8.8")),
                WifiSpots.routerId("10.0.0.1", 24, Arrays.asList("8.8.8.8", "1.1.1.1")));
    }

    @Test public void keepsLastTenResults() {
        Map<String, WifiSpots.Spot> m = new HashMap<>();
        for (int i = 0; i < 15; i++) WifiSpots.record(m, "a", i >= 10, i);
        int[] r = m.get("a").r;
        assertEquals(10, r.length);
        // Results 5..14: 5 good then 5 laggy.
        assertEquals(0, r[0]);
        assertEquals(1, r[9]);
        assertEquals("This network: laggy in 5 of 10 checks", WifiSpots.summary(r));
    }

    @Test public void capsAtThirtyDroppingOldest() {
        Map<String, WifiSpots.Spot> m = new HashMap<>();
        for (int i = 0; i < 31; i++) WifiSpots.record(m, "n" + i, false, 1000 + i);
        assertEquals(30, m.size());
        assertFalse(m.containsKey("n0"));
        assertTrue(m.containsKey("n30"));
        // A re-check refreshes the time, so it is not the oldest any more.
        WifiSpots.record(m, "n1", true, 5000);
        WifiSpots.record(m, "x", false, 6000);
        assertTrue(m.containsKey("n1"));
        assertFalse(m.containsKey("n2"));
    }

    @Test public void summaryWording() {
        assertEquals("This network: first check here", WifiSpots.summary(new int[]{1}));
        assertEquals("This network: no lag in 4 checks", WifiSpots.summary(new int[]{0, 0, 0, 0}));
        assertEquals("This network: laggy in 3 of 5 checks", WifiSpots.summary(new int[]{1, 0, 1, 0, 1}));
    }
}
