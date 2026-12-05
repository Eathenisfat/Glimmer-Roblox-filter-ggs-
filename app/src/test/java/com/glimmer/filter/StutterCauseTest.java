package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class StutterCauseTest {
    private static int[] at(int i, int v) { int[] a = new int[StutterCause.N]; a[i] = v; return a; }

    @Test public void fourHitchesTooFew() {
        assertEquals(Arrays.asList("Too few hitches to guess a cause."),
                StutterCause.lines(4, 100, at(0, 4), at(0, 10)));
    }

    @Test public void hotLine() {
        List<String> l = StutterCause.lines(10, 100, at(StutterCause.HOT, 8), at(StutterCause.HOT, 30));
        assertEquals(Arrays.asList("8 of 10 hitches happened when the phone was hot"), l);
        assertEquals(StutterCause.TIP[StutterCause.HOT], StutterCause.tip(10, 100, at(0, 8), at(0, 30)));
    }

    @Test public void chargingAllGameNoLine() {
        assertEquals(Arrays.asList("No clear pattern."),
                StutterCause.lines(10, 100, at(StutterCause.CHARGING, 8), at(StutterCause.CHARGING, 100)));
        assertNull(StutterCause.tip(10, 100, at(StutterCause.CHARGING, 8), at(StutterCause.CHARGING, 100)));
    }

    @Test public void fiftyNinePercentNoLine() {
        assertEquals(Arrays.asList("No clear pattern."), StutterCause.lines(100, 1000, at(0, 59), at(0, 0)));
        assertEquals(1, StutterCause.lines(100, 1000, at(0, 60), at(0, 0)).size());
        assertEquals("60 of 100 hitches happened when the phone was hot",
                StutterCause.lines(100, 1000, at(0, 60), at(0, 0)).get(0));
    }

    @Test public void twoCausesSortedMaxTwo() {
        int[] hw = {7, 9, 8, 0, 10};
        int[] sw = {10, 10, 10, 0, 90}; // lift: 0.6, 0.8, 0.7, -, 0.1
        List<String> l = StutterCause.lines(10, 100, hw, sw);
        assertEquals(2, l.size());
        assertEquals("9 of 10 hitches happened when Android's battery saver was on", l.get(0));
        assertEquals("8 of 10 hitches happened while charging", l.get(1));
    }

    @Test public void zeroSecsSafe() {
        assertEquals(1, StutterCause.lines(10, 0, at(3, 9), at(3, 0)).size());
    }

    @Test public void onSecondCounts() {
        StutterCause c = new StutterCause();
        boolean[] hot = {true, false, false, false, false};
        c.onSecond(3, hot);
        c.onSecond(2, new boolean[StutterCause.N]);
        c.onSecond(-4, hot);
        int[] a = c.toArray();
        assertEquals(12, a.length);
        assertEquals(5, a[0]);
        assertEquals(3, a[1]);
        assertEquals(3, a[2]);
        assertEquals(2, a[7]);
        int[][] s = StutterCause.split(a);
        assertEquals(5, s[0][0]);
        assertNull(StutterCause.split(new int[11]));
    }
}
