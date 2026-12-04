package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class AutoExposureTest {

    private static void run(AutoExposure a, float b, float secs, float strength) {
        for (float t = 0; t < secs; t += 0.1f) a.update(b, 0.1f, strength);
    }

    @Test public void startsAtNoChange() {
        AutoExposure a = new AutoExposure();
        assertTrue(a.isIdle());
    }

    @Test public void darkSceneBrightensAndLiftsShadows() {
        AutoExposure a = new AutoExposure();
        run(a, 0.1f, 20f, 1f);
        assertTrue(a.dBright > 0.1f);
        assertTrue(a.dShadow > 0.2f);
    }

    @Test public void veryBrightSceneIsCalmedDown() {
        AutoExposure a = new AutoExposure();
        run(a, 0.9f, 20f, 1f);
        assertTrue(a.dBright < -0.1f);
        assertTrue(a.dShadow <= 0f);
    }

    @Test public void sceneAtTargetChangesNothing() {
        AutoExposure a = new AutoExposure();
        run(a, AutoExposure.TARGET, 10f, 1f);
        assertEquals(0f, a.dBright, 1e-6f);
        assertEquals(0f, a.dShadow, 1e-6f);
    }

    @Test public void strengthZeroMeansNoChange() {
        AutoExposure a = new AutoExposure();
        run(a, 0.05f, 20f, 0f);
        assertTrue(a.isIdle());
    }

    @Test public void strengthScalesTheEffect() {
        AutoExposure lo = new AutoExposure(), hi = new AutoExposure();
        run(lo, 0.1f, 30f, 0.3f);
        run(hi, 0.1f, 30f, 1f);
        assertTrue(hi.dBright > lo.dBright * 2f);
    }

    @Test public void resetGoesBackToNoChange() {
        AutoExposure a = new AutoExposure();
        run(a, 0.1f, 10f, 1f);
        a.reset();
        assertTrue(a.isIdle());
    }

    @Test public void neverMovesFasterThanTheRateLimit() {
        AutoExposure a = new AutoExposure();
        a.update(0.1f, 0.1f, 1f);
        float prevB = a.dBright, prevS = a.dShadow, prevC = a.dContrast;
        for (int i = 0; i < 300; i++) {
            float b = (i / 50) % 2 == 0 ? 0.05f : 0.95f;   // violent scene changes
            a.update(b, 0.1f, 1f);
            assertTrue(Math.abs(a.dBright - prevB) <= AutoExposure.RATE_BRIGHT * 0.1f + 1e-6f);
            assertTrue(Math.abs(a.dShadow - prevS) <= AutoExposure.RATE_SHADOW * 0.1f + 1e-6f);
            assertTrue(Math.abs(a.dContrast - prevC) <= AutoExposure.RATE_CONTRAST * 0.1f + 1e-6f);
            prevB = a.dBright; prevS = a.dShadow; prevC = a.dContrast;
        }
    }

    @Test public void outputsStayInsideTheirLimits() {
        AutoExposure a = new AutoExposure();
        for (int i = 0; i < 2000; i++) {
            a.update(i % 400 < 200 ? 0f : 1f, 0.1f, 1f);
            assertTrue(Math.abs(a.dBright) <= AutoExposure.MAX_BRIGHT + 1e-6f);
            assertTrue(a.dShadow <= AutoExposure.MAX_SHADOW + 1e-6f && a.dShadow >= -AutoExposure.MAX_SHADOW);
            assertTrue(Math.abs(a.dContrast) <= AutoExposure.MAX_CONTRAST + 1e-6f);
        }
    }

    @Test public void noisyInputDoesNotFlicker() {
        AutoExposure a = new AutoExposure();
        Random r = new Random(7);
        run(a, 0.2f, 30f, 1f);               // settle on a dark scene
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int i = 0; i < 600; i++) {      // 60 s of sensor-like noise around the same brightness
            a.update(0.2f + (r.nextFloat() - 0.5f) * 0.05f, 0.1f, 1f);
            lo = Math.min(lo, a.dBright); hi = Math.max(hi, a.dBright);
        }
        assertTrue("brightness offset wobbled by " + (hi - lo), hi - lo < 0.01f);
    }

    @Test public void smallChangesInsideTheDeadBandAreIgnored() {
        AutoExposure a = new AutoExposure();
        run(a, 0.2f, 30f, 1f);
        float settled = a.dBright;
        run(a, 0.2f + AutoExposure.DEAD_BAND * 0.6f, 30f, 1f);
        assertEquals(settled, a.dBright, 1e-6f);
        run(a, 0.2f + AutoExposure.DEAD_BAND * 3f, 30f, 1f);   // a real change moves it
        assertTrue(a.dBright < settled - 0.01f);
    }

    @Test public void badNumbersAreIgnored() {
        AutoExposure a = new AutoExposure();
        run(a, 0.1f, 5f, 1f);
        float b = a.dBright;
        a.update(Float.NaN, 0.1f, 1f);
        a.update(0.5f, Float.NaN, 1f);
        a.update(0.5f, -1f, 1f);
        assertEquals(b, a.dBright, 0f);
    }

    @Test public void aHugeTimeGapDoesNotJump() {
        AutoExposure a = new AutoExposure();
        a.update(0.1f, 0.1f, 1f);
        a.update(0.1f, 100f, 1f);             // phone was asleep: treated as at most 0.5 s
        assertTrue(a.dBright <= AutoExposure.RATE_BRIGHT * 0.5f + 0.011f);
    }

    @Test public void aBlackScreenIsIgnored() {
        AutoExposure a = new AutoExposure();
        for (int i = 0; i < 300; i++) a.update(0.0f, 0.0f, 0.1f, 1f);   // loading screen
        assertTrue(a.isIdle());
        run(a, 0.1f, 10f, 1f);                                           // a real dark scene still works
        float lifted = a.dBright;
        assertTrue(lifted > 0.05f);
        for (int i = 0; i < 100; i++) a.update(0.0f, 0.0f, 0.1f, 1f);
        assertEquals(lifted, a.dBright, 0f);                             // black frames change nothing
    }

    @Test public void nanStrengthAndContrastAreSafe() {
        AutoExposure a = new AutoExposure();
        a.update(0.1f, 0.5f, 0.1f, Float.NaN);
        a.update(0.1f, Float.NaN, 0.1f, 1f);
        assertTrue(a.isIdle());
    }
}
