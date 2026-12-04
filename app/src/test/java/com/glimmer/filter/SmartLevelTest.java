package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmartLevelTest {

    /** Runs the same second many times; returns how many times the level changed. */
    private static int run(SmartLevel s, int secs, boolean active, int fps, boolean warm) {
        int changes = 0;
        for (int i = 0; i < secs; i++) if (s.onSecond(active, fps, warm)) changes++;
        return changes;
    }

    private static SmartLevel steady60() {
        SmartLevel s = new SmartLevel();
        run(s, 10, true, 60, true); // learn that 60 FPS is normal
        return s;
    }

    @Test public void warmnessUsesTemperatureOrThermalStatus() {
        assertFalse(SmartLevel.isWarm(30f, 0));
        assertTrue(SmartLevel.isWarm(38f, 0));
        assertTrue(SmartLevel.isWarm(30f, SmartLevel.THERMAL_LIGHT));
        assertFalse(SmartLevel.isWarm(37.9f, 0));
    }

    @Test public void warmPhoneWithLowFpsLowersEffects() {
        SmartLevel s = steady60();
        run(s, 3, true, 30, true);
        assertEquals(0, s.level);       // needs 4 low seconds in a row
        assertTrue(s.onSecond(true, 30, true));
        assertEquals(1, s.level);
    }

    @Test public void coolPhoneWithLowFpsDoesNothing() {
        SmartLevel s = steady60();
        assertEquals(0, run(s, 60, true, 30, false));
        assertEquals(0, s.level);
    }

    @Test public void levelNeverPassesTheMaximum() {
        SmartLevel s = steady60();
        for (int i = 0; i < 10; i++) { run(s, 4, true, 20, true); run(s, 4, true, 60, true); s.onSecond(true, 60, true); }
        run(s, 200, true, 20, true);
        assertTrue(s.level <= SmartLevel.MAX);
    }

    @Test public void stillScreensAreIgnored() {
        SmartLevel s = steady60();
        assertEquals(0, run(s, 60, true, 5, true));   // menu / loading: FPS under 15
        assertEquals(0, run(s, 60, false, 20, true)); // Roblox not in front
        assertEquals(0, s.level);
    }

    @Test public void recoversAfterThirtyGoodSecondsWhileWarm() {
        SmartLevel s = steady60();
        run(s, 4, true, 30, true);
        assertEquals(1, s.level);
        run(s, 29, true, 60, true);
        assertEquals(1, s.level);
        s.onSecond(true, 60, true);
        assertEquals(0, s.level);
    }

    @Test public void recoversAfterThirtyCoolSeconds() {
        SmartLevel s = steady60();
        run(s, 4, true, 30, true);
        assertEquals(1, s.level);
        run(s, 29, true, 60, false);
        assertEquals(1, s.level);
        s.onSecond(true, 60, false);
        assertEquals(0, s.level);
    }

    @Test public void resetClearsEverything() {
        SmartLevel s = steady60();
        run(s, 4, true, 30, true);
        s.reset();
        assertEquals(0, s.level);
    }
}
