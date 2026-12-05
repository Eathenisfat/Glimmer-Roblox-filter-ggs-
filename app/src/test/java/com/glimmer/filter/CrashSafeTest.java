package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class CrashSafeTest {
    // Same values as ApplicationExitInfo.REASON_CRASH / REASON_CRASH_NATIVE / REASON_ANR / REASON_LOW_MEMORY.
    private static final int CRASH = 4, NATIVE = 5, ANR = 6, LOW_MEM = 3, USER = 10;

    @Test public void onlyCrashReasonsCount() {
        assertTrue(CrashSafe.crashedSince(100, new long[]{200}, new int[]{CRASH}, CRASH, NATIVE));
        assertTrue(CrashSafe.crashedSince(100, new long[]{200}, new int[]{NATIVE}, CRASH, NATIVE));
        assertFalse(CrashSafe.crashedSince(100, new long[]{200, 300, 400}, new int[]{ANR, LOW_MEM, USER}, CRASH, NATIVE));
    }

    @Test public void olderTimestampsIgnored() {
        assertFalse(CrashSafe.crashedSince(500, new long[]{200, 500}, new int[]{CRASH, NATIVE}, CRASH, NATIVE));
        assertTrue(CrashSafe.crashedSince(500, new long[]{200, 501}, new int[]{CRASH, NATIVE}, CRASH, NATIVE));
    }

    @Test public void emptyOrFirstRunIsFalse() {
        assertFalse(CrashSafe.crashedSince(100, new long[0], new int[0], CRASH, NATIVE));
        assertFalse(CrashSafe.crashedSince(100, null, null, CRASH, NATIVE));
        assertFalse(CrashSafe.crashedSince(-1, new long[]{200}, new int[]{CRASH}, CRASH, NATIVE));
    }

    @Test public void newestSeenIsMax() {
        assertEquals(900, CrashSafe.newestSeen(100, new long[]{300, 900, 50}));
        assertEquals(1000, CrashSafe.newestSeen(1000, new long[]{300}));
        assertEquals(7, CrashSafe.newestSeen(7, new long[0]));
    }

    @Test public void turnOffListIsSafe() {
        Set<String> seen = new HashSet<>();
        for (String k : CrashSafe.TURN_OFF) {
            assertFalse(k.equals("crashSafe") || k.equals("saver") || k.equals("hud"));
            assertTrue("duplicate " + k, seen.add(k));
        }
    }

    @Test public void accessibilityHelpIsExempt() {
        assertFalse(CrashSafe.shouldTurnOff("colorBlindOn"));
        assertFalse(CrashSafe.shouldTurnOff("visibilityBoost"));
        assertTrue(CrashSafe.shouldTurnOff("autoLook"));
        assertTrue(CrashSafe.shouldTurnOff("wifiMemory"));
    }
}
