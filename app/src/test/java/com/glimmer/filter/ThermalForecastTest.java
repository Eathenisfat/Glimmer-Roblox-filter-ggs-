package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThermalForecastTest {
    @Test public void nanIsUnsupportedAndNeverTrims() {
        ThermalForecast t = new ThermalForecast();
        assertFalse(ThermalForecast.supported(Float.NaN));
        assertFalse(ThermalForecast.supported(Float.POSITIVE_INFINITY));
        assertFalse(ThermalForecast.supported(-1f));
        assertTrue(ThermalForecast.supported(0f));
        assertEquals(0, t.update(Float.NaN));
    }

    @Test public void coolPhoneNoTrim() {
        ThermalForecast t = new ThermalForecast();
        assertEquals(0, t.update(0f));
        assertEquals(0, t.update(0.5f));
        assertEquals(0, t.update(0.84f));
    }

    @Test public void tripsAtLimits() {
        ThermalForecast t = new ThermalForecast();
        assertEquals(1, t.update(0.85f));
        t.reset();
        assertEquals(2, t.update(1.0f));
        t.reset();
        assertEquals(2, t.update(1.5f));
    }

    @Test public void hysteresisKeepsTrimUntilWellBelow() {
        ThermalForecast t = new ThermalForecast();
        assertEquals(1, t.update(0.9f));
        assertEquals(1, t.update(0.8f));    // below trip, above release: stays
        assertEquals(1, t.update(0.71f));
        assertEquals(0, t.update(0.69f));   // below release: off
        assertEquals(0, t.update(0.8f));    // not back on until the trip limit
        assertEquals(1, t.update(0.86f));
    }

    @Test public void throttlingStepsDownGently() {
        ThermalForecast t = new ThermalForecast();
        assertEquals(2, t.update(1.1f));
        assertEquals(1, t.update(0.95f));
        assertEquals(1, t.update(0.75f));
        assertEquals(0, t.update(0.5f));
    }

    @Test public void singleNanKeepsTheLastGoodTrim() {
        ThermalForecast t = new ThermalForecast();
        t.update(1.2f);
        assertEquals(2, t.update(Float.NaN));
        assertEquals(2, t.update(Float.NaN));
        assertEquals(2, t.update(1.1f));        // a good reading resets the NaN count
        assertEquals(2, t.update(Float.NaN));
        assertEquals(2, t.level());
    }

    @Test public void persistentNanClearsTrim() {
        ThermalForecast t = new ThermalForecast();
        t.update(1.2f);
        for (int i = 1; i < ThermalForecast.BAD_READINGS_TO_CLEAR; i++) assertEquals(2, t.update(Float.NaN));
        assertEquals(0, t.update(Float.NaN));
        assertEquals(0, t.level());
    }

    @Test public void feedsTheGuard() {
        HeavyGuard g = new HeavyGuard();
        g.onSecond(true, true, 60);
        g.setTrim(new ThermalForecast().update(1.0f));
        assertFalse(g.heavyOn());
        assertEquals(HeavyGuard.R_RISING, g.reason());
    }
}
