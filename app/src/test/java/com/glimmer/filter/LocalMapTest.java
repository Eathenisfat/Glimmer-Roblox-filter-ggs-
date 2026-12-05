package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class LocalMapTest {

    private static float[] fill(float v) {
        float[] a = new float[LocalMap.COUNT];
        Arrays.fill(a, v);
        return a;
    }

    @Test public void startsMidGrey() {
        assertEquals(0.5f, new LocalMap().get(0), 0f);
    }

    @Test public void firstFrameIsTakenAsIs() {
        LocalMap m = new LocalMap();
        m.update(fill(0.2f), 0.1f);
        assertEquals(0.2f, m.get(100), 1e-6f);
    }

    @Test public void changesAreSmoothedOverTime() {
        LocalMap m = new LocalMap();
        m.update(fill(0.2f), 0.1f);
        m.update(fill(0.8f), 0.1f);
        float one = m.get(5);
        assertTrue(one > 0.2f && one < 0.5f);
        for (int i = 0; i < 100; i++) m.update(fill(0.8f), 0.1f);
        assertEquals(0.8f, m.get(5), 0.01f);
    }

    @Test public void aSingleNoisyFrameBarelyMovesIt() {
        LocalMap m = new LocalMap();
        for (int i = 0; i < 50; i++) m.update(fill(0.3f), 0.1f);
        m.update(fill(1f), 0.1f);
        assertTrue(m.get(0) < 0.4f);
    }

    @Test public void bytesAreInRange() {
        LocalMap m = new LocalMap();
        float[] a = fill(0.5f);
        a[0] = 2f; a[1] = -1f; a[2] = Float.NaN;
        m.update(a, 0.1f);
        byte[] out = new byte[LocalMap.COUNT];
        m.toBytes(out);
        assertEquals(0, out[0] & 255);      // 2 is clamped to 1, then the dark neighbour (-1 -> 0) wins
        assertEquals(0, out[1] & 255);
        assertEquals(0, out[2] & 255);      // NaN counts as mid-grey (0.5); its neighbour is 0
        assertEquals(128, out[10 * LocalMap.W + 10] & 255);
    }

    @Test public void badInputIsIgnoredAndResetWorks() {
        LocalMap m = new LocalMap();
        m.update(null, 0.1f);
        m.update(new float[3], 0.1f);
        m.update(fill(0.1f), Float.NaN);
        assertEquals(0.5f, m.get(0), 0f);
        m.update(fill(0.1f), 0.1f);
        m.reset();
        assertEquals(0.5f, m.get(0), 0f);
    }

    @Test public void aDarkCellStaysDarkNextToBrightOnes() {
        LocalMap m = new LocalMap();
        float[] a = fill(0.9f);
        for (int y = 5; y < 10; y++) for (int x = 5; x < 10; x++) a[y * LocalMap.W + x] = 0.1f;   // dark patch
        m.update(a, 0.1f);
        byte[] out = new byte[LocalMap.COUNT];
        m.toBytes(out);
        // the cells just OUTSIDE the patch also become dark (the patch owns its edge) ...
        assertEquals(26, out[4 * LocalMap.W + 7] & 255, 1);
        assertEquals(26, out[7 * LocalMap.W + 10] & 255, 1);
        // ... a cell inside stays dark, and far-away bright cells are untouched
        assertEquals(26, out[7 * LocalMap.W + 7] & 255, 1);
        assertEquals(230, out[15 * LocalMap.W + 25] & 255, 1);
        // ... and the map only gets darker, never brighter
        for (int i = 0; i < LocalMap.COUNT; i++) assertTrue((out[i] & 255) <= Math.round(a[i] * 255f) + 1);
    }

    @Test public void aFlatMapIsUnchangedByTheMinFilter() {
        LocalMap m = new LocalMap();
        m.update(fill(0.4f), 0.1f);
        byte[] out = new byte[LocalMap.COUNT];
        m.toBytes(out);
        for (byte b : out) assertEquals(102, b & 255);
    }
}
