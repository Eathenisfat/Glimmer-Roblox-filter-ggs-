package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.junit.Test;

public class BlindTestTest {
    private static final int[] START = {30, 58, 72, 55, 25, 10, 52, 40, 60};

    private static boolean has(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    @Test public void exactlySixRounds() {
        BlindTest t = new BlindTest(START, new Random(1));
        int n = 0;
        while (!t.done()) {
            assertEquals(n + 1, t.round());
            t.pick(BlindTest.LEFT);
            n++;
            assertTrue(n <= 10);
        }
        assertEquals(BlindTest.ROUNDS, n);
    }

    private static int brightnessAfter(boolean pickBrighter) {
        BlindTest t = new BlindTest(START, new Random(1));
        while (!t.done()) {
            int[] l = t.left(), r = t.right();
            if (l[6] == r[6]) t.pick(BlindTest.LEFT);
            else t.pick((l[6] > r[6]) == pickBrighter ? BlindTest.LEFT : BlindTest.RIGHT);
        }
        return t.result()[6];
    }

    @Test public void brighterPicksGiveBrighterResult() {
        assertTrue(brightnessAfter(true) > START[6]);
        assertTrue(brightnessAfter(false) < START[6]);
    }

    @Test public void untouchedValuesStay() {
        Random pr = new Random(7);
        BlindTest t = new BlindTest(START, new Random(3));
        while (!t.done()) {
            for (int i : new int[]{4, 5, 7, 8}) {
                assertEquals(START[i], t.left()[i]);
                assertEquals(START[i], t.right()[i]);
            }
            t.pick(pr.nextInt(3));
        }
        int[] r = t.result();
        for (int i : new int[]{4, 5, 7, 8}) assertEquals(START[i], r[i]);
    }

    @Test public void staysInSafeBoundsAndCandidatesDiffer() {
        for (int seed = 0; seed < 1000; seed++) {
            Random pr = new Random(seed * 31L + 5);
            int[] cur = new int[9];
            for (int i = 0; i < 9; i++) cur[i] = pr.nextInt(101);
            BlindTest t = new BlindTest(cur, new Random(seed));
            while (!t.done()) {
                int[] l = t.left(), r = t.right();
                for (int i : BlindTest.TESTED) {
                    assertTrue(l[i] >= BlindTest.LO[i] && l[i] <= BlindTest.HI[i]);
                    assertTrue(r[i] >= BlindTest.LO[i] && r[i] <= BlindTest.HI[i]);
                }
                for (int i : t.varied()) assertTrue("seed " + seed, Math.abs(l[i] - r[i]) >= 6);
                t.pick(pr.nextInt(3));
            }
            int[] res = t.result();
            // In bounds, or the starting value kept (no clear answer for that value).
            for (int i : BlindTest.TESTED) {
                assertTrue(res[i] == cur[i] || (res[i] >= BlindTest.LO[i] && res[i] <= BlindTest.HI[i]));
            }
        }
    }

    @Test public void valuesNotInRoundSitAtMiddle() {
        BlindTest t = new BlindTest(START, new Random(2));
        int[] v = t.varied();
        for (int i : BlindTest.TESTED) {
            if (has(v, i)) continue;
            assertEquals(t.left()[i], t.right()[i]);
        }
    }

    @Test public void sameKeepsTheMiddle() {
        BlindTest t = new BlindTest(START, new Random(4));
        while (!t.done()) t.pick(BlindTest.SAME);
        int[] r = t.result();
        for (int i : BlindTest.TESTED) assertEquals(START[i], r[i]);
    }

    @Test public void allCantTellKeepsCurrentValues() {
        // Sharpen 0 and brightness 20 (below the safe range) stay exactly as they were.
        int[] cur = {0, 58, 72, 55, 25, 10, 20, 40, 60};
        BlindTest t = new BlindTest(cur, new Random(6));
        while (!t.done()) t.pick(BlindTest.SAME);
        assertTrue(java.util.Arrays.equals(cur, t.result()));
    }

    @Test public void onlyAnsweredValuesChange() {
        // Round 1 varies brightness and contrast: a clear answer there, "Can't tell" for the rest.
        int[] cur = {0, 58, 72, 55, 25, 10, 52, 40, 60};
        BlindTest t = new BlindTest(cur, new Random(8));
        int[] l = t.left(), r = t.right();
        t.pick(l[6] > r[6] ? BlindTest.LEFT : BlindTest.RIGHT);   // the brighter one
        while (!t.done()) t.pick(BlindTest.SAME);
        int[] res = t.result();
        assertTrue(res[6] > cur[6]);
        assertEquals(cur[0], res[0]);
        assertEquals(cur[3], res[3]);
    }

    @Test public void pickAfterDoneDoesNothing() {
        BlindTest t = new BlindTest(START, new Random(5));
        while (!t.done()) t.pick(BlindTest.RIGHT);
        int[] r = t.result();
        t.pick(BlindTest.LEFT);
        t.pick(BlindTest.RIGHT);
        assertTrue(t.done());
        assertEquals(BlindTest.ROUNDS, t.round());
        assertTrue(java.util.Arrays.equals(r, t.result()));
    }

    @Test public void leftIsNotAlwaysHigher() {
        // Over the 12 varied values of one test, the higher value lands on both sides.
        BlindTest t = new BlindTest(START, new Random(1));
        boolean leftHigher = false, rightHigher = false;
        while (!t.done()) {
            int[] l = t.left(), r = t.right();
            for (int i : t.varied()) {
                if (l[i] > r[i]) leftHigher = true;
                if (r[i] > l[i]) rightHigher = true;
            }
            t.pick(BlindTest.SAME);
        }
        assertTrue(leftHigher);
        assertTrue(rightHigher);
    }
}
