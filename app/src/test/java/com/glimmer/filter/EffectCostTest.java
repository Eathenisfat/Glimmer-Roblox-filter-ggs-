package com.glimmer.filter;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class EffectCostTest {
    /** Sample where only effect 0 has a known share. */
    private static EffectCost.Sample s(float hours, float drain, float on0) {
        float[] on = new float[EffectCost.COUNT];
        java.util.Arrays.fill(on, -1f);
        on[0] = on0;
        return new EffectCost.Sample(hours, drain, on);
    }

    @Test public void totalHours() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(1f, 10, 1));
        l.add(s(1.5f, 10, 0));
        assertEquals(2.5f, EffectCost.totalHours(l), 0.001f);
        assertEquals(true, EffectCost.totalHours(l) < EffectCost.MIN_HOURS);
    }

    @Test public void clearPlusFour() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(1f, 14, 1));
        l.add(s(1f, 10, 0));
        assertEquals("Sharpen: about +4% battery per hour (rough)", EffectCost.lines(l)[0]);
        assertEquals("Glow: not enough play with it on", EffectCost.lines(l)[1]);
    }

    @Test public void negative() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(1f, 8, 1));
        l.add(s(1f, 10, 0));
        assertEquals("Sharpen: no extra drain seen", EffectCost.lines(l)[0]);
    }

    @Test public void oneSideTooShort() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(2f, 14, 1));
        l.add(s(0.5f, 10, 0));
        assertEquals("Sharpen: not enough play with it off", EffectCost.lines(l)[0]);
    }

    @Test public void smallDiffNoClearDifference() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(1f, 10.5f, 1));
        l.add(s(1f, 10, 0));
        assertEquals("Sharpen: no clear difference", EffectCost.lines(l)[0]);
    }

    @Test public void weightedByHours() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(3f, 12, 1));
        l.add(s(1f, 20, 1)); // weighted on = (36+20)/4 = 14
        l.add(s(1f, 10, 0));
        assertEquals("Sharpen: about +4% battery per hour (rough)", EffectCost.lines(l)[0]);
    }

    @Test public void middleFractionsIgnored() {
        List<EffectCost.Sample> l = new ArrayList<>();
        l.add(s(1f, 14, 1));
        l.add(s(5f, 50, 0.5f));
        l.add(s(5f, 50, 0.21f));
        l.add(s(5f, 50, 0.79f));
        l.add(s(1f, 10, 0));
        assertEquals("Sharpen: about +4% battery per hour (rough)", EffectCost.lines(l)[0]);
    }
}
