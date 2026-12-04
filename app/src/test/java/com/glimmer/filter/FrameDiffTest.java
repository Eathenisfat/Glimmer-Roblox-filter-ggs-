package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FrameDiffTest {

    @Test public void lumaOfBlackWhiteAndColors() {
        assertEquals(0, FrameDiff.luma(0xFF000000));
        assertEquals(255, FrameDiff.luma(0xFFFFFFFF));
        assertTrue(FrameDiff.luma(0xFF00FF00) > FrameDiff.luma(0xFFFF0000)); // green looks brighter than red
        assertTrue(FrameDiff.luma(0xFFFF0000) > FrameDiff.luma(0xFF0000FF));
    }

    @Test public void identicalGridsScoreZero() {
        int[] a = new int[FrameDiff.GRID_W * FrameDiff.GRID_H];
        java.util.Arrays.fill(a, 100);
        assertEquals(0f, FrameDiff.score(a, a.clone()), 0f);
    }

    @Test public void scoreIsTheAverageDifference() {
        int[] a = {0, 0, 0, 0};
        int[] b = {10, 10, 10, 10};
        assertEquals(10f, FrameDiff.score(a, b), 0.001f);
        int[] c = {40, 0, 0, 0};
        assertEquals(10f, FrameDiff.score(a, c), 0.001f);
    }

    @Test public void mismatchedOrMissingGridsCountAsAChange() {
        assertEquals(255f, FrameDiff.score(null, new int[]{1}), 0f);
        assertEquals(255f, FrameDiff.score(new int[]{1, 2}, new int[]{1}), 0f);
        assertEquals(255f, FrameDiff.score(new int[0], new int[0]), 0f);
    }

    @Test public void smallNoiseStaysUnderTheDefaultThreshold() {
        int[] a = new int[144], b = new int[144];
        for (int i = 0; i < a.length; i++) { a[i] = 100; b[i] = 100 + (i % 2 == 0 ? 3 : -3); }
        assertTrue(FrameDiff.score(a, b) < FrameDiff.DEFAULT_THRESHOLD);
    }
}
