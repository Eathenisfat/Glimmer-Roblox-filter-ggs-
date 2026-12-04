package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeavyGuardTest {

    private static void secs(HeavyGuard g, int n, boolean active, boolean wanted, int fps) {
        for (int i = 0; i < n; i++) g.onSecond(active, wanted, fps);
    }

    @Test public void startsOnAndSilent() {
        HeavyGuard g = new HeavyGuard();
        assertTrue(g.heavyOn());
        assertEquals("", g.reason());
    }

    @Test public void goodFpsNeverTrips() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 300, true, true, 60);
        assertTrue(g.heavyOn());
    }

    @Test public void lowFpsForSeveralSecondsSwitchesHeavyOff() {
        HeavyGuard g = new HeavyGuard();
        secs(g, HeavyGuard.LOW_SECS_TO_TRIP - 1, true, true, 18);
        assertTrue(g.heavyOn());
        g.onSecond(true, true, 18);
        assertFalse(g.heavyOn());
        assertEquals(HeavyGuard.R_LOW_FPS, g.reason());
    }

    @Test public void aShortDipDoesNotTrip() {
        HeavyGuard g = new HeavyGuard();
        for (int i = 0; i < 20; i++) { secs(g, 4, true, true, 15); secs(g, 1, true, true, 60); }
        assertTrue(g.heavyOn());
    }

    @Test public void aStillScreenIsNotLag() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 60, true, true, 3);      // menu / loading screen: almost no changed frames
        assertTrue(g.heavyOn());
        secs(g, 60, false, true, 15);    // game not in front
        assertTrue(g.heavyOn());
    }

    @Test public void nothingWantedMeansNothingHappens() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 60, true, false, 15);
        assertTrue(g.heavyOn());
        assertEquals("", g.reason());
    }

    @Test public void heatSaverSwitchesOffAtOnceWithTheHotReason() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setSaverCause(HeavyGuard.CAUSE_HEAT);
        assertFalse(g.heavyOn());
        assertEquals(HeavyGuard.R_HOT, g.reason());
    }

    @Test public void otherSaverCausesSayWhyToo() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setSaverCause(HeavyGuard.CAUSE_OTHER);
        assertFalse(g.heavyOn());
        assertEquals(HeavyGuard.R_SAVER, g.reason());
    }

    @Test public void thermalForecastTrimSwitchesOffWithTheRisingReason() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setTrim(1);
        assertFalse(g.heavyOn());
        assertEquals(HeavyGuard.R_RISING, g.reason());
    }

    @Test public void reasonPriorityIsHotThenRisingThenLowFps() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 6, true, true, 15);
        assertEquals(HeavyGuard.R_LOW_FPS, g.reason());
        g.setTrim(1);
        assertEquals(HeavyGuard.R_RISING, g.reason());
        g.setSaverCause(HeavyGuard.CAUSE_HEAT);
        assertEquals(HeavyGuard.R_HOT, g.reason());
    }

    @Test public void noTrimAndNoCauseMeansNoSignalFromThermalInputs() {
        HeavyGuard g = new HeavyGuard();
        g.setTrim(0);
        g.setSaverCause(HeavyGuard.CAUSE_NONE);
        secs(g, 100, true, true, 60);
        assertTrue(g.heavyOn());
    }

    @Test public void comesBackOnlyAfterTheHoldTimeAndAClearSpell() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setSaverCause(HeavyGuard.CAUSE_HEAT);
        g.setSaverCause(HeavyGuard.CAUSE_NONE);
        secs(g, HeavyGuard.HOLD_HEAT_SECS - 2, true, true, 60);
        assertFalse(g.heavyOn());
        secs(g, 5, true, true, 60);
        assertTrue(g.heavyOn());
        assertEquals(HeavyGuard.R_BACK, g.reason());
    }

    @Test public void backOnMessageDisappearsAfterAboutFiveSeconds() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 6, true, true, 15);
        secs(g, 100, true, true, 60);
        assertTrue(g.heavyOn());
        secs(g, HeavyGuard.BACK_SHOW_SECS + 1, true, true, 60);
        assertEquals("", g.reason());
    }

    @Test public void aFlickeringSignalKeepsItOffNoFlapping() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setSaverCause(HeavyGuard.CAUSE_HEAT);
        for (int i = 0; i < 100; i++) {
            g.setSaverCause(i % 5 == 0 ? HeavyGuard.CAUSE_HEAT : HeavyGuard.CAUSE_NONE);
            g.onSecond(true, true, 60);
            assertFalse("came back during flicker at " + i, g.heavyOn());
        }
    }

    @Test public void repeatedLowFpsTripsWaitLongerEachTime() {
        HeavyGuard g = new HeavyGuard();
        int[] waits = new int[3];
        for (int round = 0; round < 3; round++) {
            secs(g, 6, true, true, 15);          // trip
            assertFalse(g.heavyOn());
            int n = 0;
            while (!g.heavyOn() && n < 1000) { g.onSecond(true, true, 60); n++; }
            waits[round] = n;
        }
        assertTrue(waits[1] > waits[0]);
        assertTrue(waits[2] > waits[1]);
        assertTrue(waits[2] <= HeavyGuard.HOLD_MAX_SECS + 5);
    }

    @Test public void turningTheHeavyEffectsOffByHandResetsTheGuard() {
        HeavyGuard g = new HeavyGuard();
        secs(g, 6, true, true, 15);
        assertFalse(g.heavyOn());
        g.onSecond(true, false, 15);
        assertTrue(g.heavyOn());
        assertEquals("", g.reason());
    }

    @Test public void resetClearsEverything() {
        HeavyGuard g = new HeavyGuard();
        g.setTrim(2);
        g.reset();
        assertTrue(g.heavyOn());
        assertEquals("", g.reason());
    }
}
