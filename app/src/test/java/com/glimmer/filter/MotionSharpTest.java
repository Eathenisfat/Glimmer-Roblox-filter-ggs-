package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotionSharpTest {

    private static float[] flat(float v) {
        float[] a = new float[SceneStats.COUNT];
        java.util.Arrays.fill(a, v);
        return a;
    }

    /** A stripe pattern; {@code shift} moves it sideways (a camera turn). */
    private static float[] stripes(int shift) {
        float[] a = new float[SceneStats.COUNT];
        for (int y = 0; y < SceneStats.H; y++)
            for (int x = 0; x < SceneStats.W; x++)
                a[y * SceneStats.W + x] = ((x + shift) / 2) % 2 == 0 ? 0.2f : 0.8f;
        return a;
    }

    @Test public void identicalFramesStayFull() {
        MotionSharp m = new MotionSharp();
        for (int i = 0; i < 20; i++) m.update(stripes(0), 0.1f, 1f);
        assertEquals(1f, m.scale(), 1e-6f);
    }

    @Test public void firstFrameIsFull() {
        MotionSharp m = new MotionSharp();
        assertEquals(1f, m.update(stripes(0), 0.1f, 1f), 1e-6f);
    }

    @Test public void bigShiftGoesTowardMinimum() {
        MotionSharp m = new MotionSharp();
        for (int i = 0; i < 40; i++) m.update(stripes(i), 0.1f, 1f);
        assertEquals(0.3f, m.scale(), 0.02f);
    }

    @Test public void uniformBrightnessChangeIsNotMotion() {
        MotionSharp m = new MotionSharp();
        m.update(flat(0.3f), 0.1f, 1f);
        m.update(flat(0.5f), 0.1f, 1f);
        assertEquals(1f, m.scale(), 1e-6f);
        MotionSharp s = new MotionSharp();
        float[] a = stripes(0), b = stripes(0);
        for (int i = 0; i < b.length; i++) b[i] += 0.2f;
        s.update(a, 0.1f, 1f);
        s.update(b, 0.1f, 1f);
        assertEquals(1f, s.scale(), 1e-5f);
    }

    @Test public void amountZeroIsIdentity() {
        MotionSharp m = new MotionSharp();
        for (int i = 0; i < 40; i++) m.update(stripes(i), 0.1f, 0f);
        assertEquals(1f, m.scale(), 1e-6f);
    }

    @Test public void dropsFasterThanItRecovers() {
        MotionSharp m = new MotionSharp();
        m.update(stripes(0), 0.1f, 1f);
        m.update(stripes(1), 0.1f, 1f);
        float drop = 1f - m.scale();
        // Hold it at the bottom, then go still for one step.
        for (int i = 2; i < 40; i++) m.update(stripes(i), 0.1f, 1f);
        float low = m.scale();
        m.update(stripes(39), 0.1f, 1f);
        float rise = m.scale() - low;
        assertTrue("drop " + drop + " rise " + rise, drop > rise * 1.5f);
    }

    @Test public void alternatingFramesSwingLessThanTarget() {
        MotionSharp m = new MotionSharp();
        float min = 1f, max = 0f;
        int shift = 0;
        m.update(stripes(0), 0.1f, 1f);
        for (int i = 0; i < 60; i++) {
            if (i % 2 == 0) shift++;      // moving, then still, then moving...
            m.update(stripes(shift), 0.1f, 1f);
            if (i > 20) { min = Math.min(min, m.scale()); max = Math.max(max, m.scale()); }
        }
        assertTrue("swing " + (max - min), max - min < 0.7f * 0.8f);
    }

    @Test public void dtIsClamped() {
        MotionSharp a = new MotionSharp(), b = new MotionSharp();
        a.update(stripes(0), 0.1f, 1f);
        b.update(stripes(0), 0.1f, 1f);
        a.update(stripes(1), 100f, 1f);
        b.update(stripes(1), MotionSharp.DT_MAX, 1f);
        assertEquals(b.scale(), a.scale(), 1e-6f);
        MotionSharp c = new MotionSharp(), d = new MotionSharp();
        c.update(stripes(0), 0.1f, 1f);
        d.update(stripes(0), 0.1f, 1f);
        c.update(stripes(1), 0f, 1f);
        d.update(stripes(1), MotionSharp.DT_MIN, 1f);
        assertEquals(d.scale(), c.scale(), 1e-6f);
        assertTrue(c.scale() < 1f);
    }

    @Test public void resetGoesBackToFull() {
        MotionSharp m = new MotionSharp();
        for (int i = 0; i < 10; i++) m.update(stripes(i), 0.1f, 1f);
        m.reset();
        assertEquals(1f, m.scale(), 0f);
        assertEquals(1f, m.update(stripes(5), 0.1f, 1f), 0f);
    }

    @Test public void sizeMismatchGivesNoMotion() {
        MotionSharp m = new MotionSharp();
        m.update(new float[10], 0.1f, 1f);
        m.update(stripes(3), 0.1f, 1f);
        assertEquals(1f, m.scale(), 0f);
    }
}
