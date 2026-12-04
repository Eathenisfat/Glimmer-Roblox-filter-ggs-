package com.glimmer.filter;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DrainTrackerTest {
    private static final long MIN = 60_000;

    @Test public void noDataAtFirst() {
        DrainTracker d = new DrainTracker();
        d.sample(0, 80, false);
        assertEquals(-1f, d.perHour(), 0f);
    }

    @Test public void measuresBetweenPercentSteps() {
        DrainTracker d = new DrainTracker();
        d.sample(0, 80, false);
        d.sample(10 * MIN, 79, false);   // first step: starts the clock
        assertEquals(-1f, d.perHour(), 0f);
        d.sample(20 * MIN, 78, false);   // one more %, ten minutes later
        assertEquals(6f, d.perHour(), 0.01f);   // 1 % per 10 min = 6 %/h
        d.sample(30 * MIN, 77, false);
        assertEquals(6f, d.perHour(), 0.01f);
    }

    @Test public void tooShortAWindowIsNotTrusted() {
        DrainTracker d = new DrainTracker();
        d.sample(0, 80, false);
        d.sample(1000, 79, false);
        d.sample(20_000, 78, false); // 19 seconds between steps
        assertEquals(-1f, d.perHour(), 0f);
    }

    @Test public void chargingResetsEverything() {
        DrainTracker d = new DrainTracker();
        d.sample(0, 80, false);
        d.sample(10 * MIN, 79, false);
        d.sample(20 * MIN, 78, false);
        d.sample(21 * MIN, 78, true);
        assertEquals(-1f, d.perHour(), 0f);
    }

    @Test public void percentGoingUpResets() {
        DrainTracker d = new DrainTracker();
        d.sample(0, 50, false);
        d.sample(10 * MIN, 49, false);
        d.sample(20 * MIN, 48, false);
        d.sample(21 * MIN, 60, false);   // charged in between
        assertEquals(-1f, d.perHour(), 0f);
    }

    @Test public void unknownBatteryIsIgnored() {
        DrainTracker d = new DrainTracker();
        d.sample(0, -1, false);
        assertEquals(-1f, d.perHour(), 0f);
    }
}
