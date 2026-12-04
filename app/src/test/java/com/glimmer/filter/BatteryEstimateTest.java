package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BatteryEstimateTest {
    @Test public void hoursLeft() {
        assertEquals(5f, BatteryEstimate.hoursLeft(50, 10f), 0.001f);
        assertEquals(10f, BatteryEstimate.hoursLeft(100, 10f), 0.001f);
        assertEquals(0f, BatteryEstimate.hoursLeft(0, 10f), 0.001f);
    }

    @Test public void unknownInputsGiveMinusOne() {
        assertEquals(-1f, BatteryEstimate.hoursLeft(-1, 10f), 0f);
        assertEquals(-1f, BatteryEstimate.hoursLeft(50, -1f), 0f);
        assertEquals(-1f, BatteryEstimate.hoursLeft(50, 0f), 0f);
        assertEquals(-1f, BatteryEstimate.hoursLeft(50, Float.NaN), 0f);
        assertEquals(-1f, BatteryEstimate.hoursLeft(150, 10f), 0f);
    }

    @Test public void formatHoursAndMinutes() {
        assertEquals("3h 20m left", BatteryEstimate.format(3f + 20f / 60f));
        assertEquals("1h 0m left", BatteryEstimate.format(1f));
        assertEquals("1h 5m left", BatteryEstimate.format(1f + 5f / 60f));
    }

    @Test public void formatUnderAnHour() {
        assertEquals("45m left", BatteryEstimate.format(0.75f));
        assertEquals("59m left", BatteryEstimate.format(59f / 60f));
        assertEquals("1m left", BatteryEstimate.format(0.001f));
        assertEquals("1m left", BatteryEstimate.format(0f));
    }

    @Test public void formatUnknownAndHuge() {
        assertEquals("-- left", BatteryEstimate.format(-1f));
        assertEquals("-- left", BatteryEstimate.format(Float.NaN));
        assertEquals("24h 0m left", BatteryEstimate.format(24f));
        assertEquals("24h+ left", BatteryEstimate.format(24.01f));
        assertEquals("24h+ left", BatteryEstimate.format(500f));
    }

    @Test public void roundingNeverShowsSixtyMinutes() {
        assertEquals("1h 0m left", BatteryEstimate.format(59.6f / 60f));
    }

    @Test public void overlayText() {
        assertEquals("Charging", BatteryEstimate.overlay(true, 50, 10f));
        assertEquals("-- left", BatteryEstimate.overlay(false, 50, -1f));
        assertEquals("-- left", BatteryEstimate.overlay(false, -1, 10f));
        assertEquals("5h 0m left", BatteryEstimate.overlay(false, 50, 10f));
    }

    @Test public void fullChargeText() {
        assertEquals("5.5 h", BatteryEstimate.fullChargeText(100f / 5.5f));
        assertEquals("more than 24 h", BatteryEstimate.fullChargeText(2f));
        assertEquals("", BatteryEstimate.fullChargeText(-1f));
        assertEquals("", BatteryEstimate.fullChargeText(0f));
        assertEquals(-1f, BatteryEstimate.fullChargeHours(Float.NaN), 0f);
        assertEquals(5.5f, BatteryEstimate.fullChargeHours(100f / 5.5f), 0.01f);
    }

    @Test public void sessionLinesNeedDrainAndFiveMinutes() {
        assertTrue(BatteryEstimate.showForSession(18f, 300));
        assertFalse(BatteryEstimate.showForSession(18f, 299));
        assertFalse(BatteryEstimate.showForSession(-1f, 3600));
        assertFalse(BatteryEstimate.showForSession(Float.NaN, 3600));
    }
}
