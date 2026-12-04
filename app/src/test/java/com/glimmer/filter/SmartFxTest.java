package com.glimmer.filter;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SmartFxTest {

    private final float[] out = new float[SmartFx.COUNT];
    private final float[] cb = new float[9];

    @Test public void everythingOffIsAllZeroAndTheIdentityMatrix() {
        SmartFx.compute(false, 50, false, false, 1, 70, false, 2, 100, false, 50, true, out, cb);
        for (float v : out) assertEquals(0f, v, 0f);
        for (int i = 0; i < 9; i++) assertEquals(i % 4 == 0 ? 1f : 0f, cb[i], 0f);
    }

    @Test public void switchesTurnThingsOn() {
        SmartFx.compute(true, 50, true, true, 2, 70, true, 2, 100, true, 40, true, out, cb);
        assertEquals(0.5f, out[SmartFx.LOCAL], 1e-6f);
        assertEquals(1f, out[SmartFx.FXAA], 0f);
        assertEquals(0.4f, out[SmartFx.VIS], 1e-6f);
        assertEquals(0.7f, out[SmartFx.LUT], 1e-6f);
        assertEquals(1f, out[SmartFx.CB], 0f);
    }

    @Test public void heavyGuardZeroesOnlyTheHeavyOnes() {
        SmartFx.compute(true, 50, true, true, 2, 70, true, 2, 100, true, 40, false, out, cb);
        assertEquals(0f, out[SmartFx.LOCAL], 0f);
        assertEquals(0f, out[SmartFx.FXAA], 0f);
        assertEquals(0f, out[SmartFx.VIS], 0f);
        assertEquals(0.7f, out[SmartFx.LUT], 1e-6f);
        assertEquals(1f, out[SmartFx.CB], 0f);
    }

    @Test public void lookOffOrModeOffMeansNoChangeEvenWithTheSwitchOn() {
        SmartFx.compute(false, 50, false, true, 0, 70, true, 0, 100, false, 50, true, out, cb);
        assertEquals(0f, out[SmartFx.LUT], 0f);
        assertEquals(0f, out[SmartFx.CB], 0f);
    }
}
