package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HeatPrintTest {
    /** Plays `mins` minutes on one key, starting at `start` and rising `perMin` each minute. */
    private static void play(HeatPrint h, String key, float start, float perMin, int mins) {
        h.sessionStart();
        for (int s = 0; s <= mins * 60; s++) h.onSecond(key, start + perMin * s / 60f, false);
    }

    @Test public void underTenMinutesIsLearning() {
        HeatPrint h = new HeatPrint();
        play(h, "A", 33f, 0.2f, 4);
        assertEquals(4, h.entries.get("A").minutes);
        assertEquals("Learning... (4 of 10 min)", HeatPrint.describe(h.entries.get("A"), h.typicalStart()));
        assertEquals("Learning... (0 of 10 min)", HeatPrint.describe(null, 32f));
    }

    @Test public void steadyRiseGivesFortyMinutes() {
        HeatPrint h = new HeatPrint();
        play(h, "A", 33f, 0.2f, 30); // ends at 39, all below 41
        HeatPrint.Entry e = h.entries.get("A");
        assertEquals(30, e.minutes);
        assertEquals(33f, h.typicalStart(), 0.001f);
        assertEquals("about 40 min before it gets hot and slows down", HeatPrint.describe(e, h.typicalStart()));
    }

    @Test public void chargingIgnored() {
        HeatPrint h = new HeatPrint();
        h.sessionStart();
        for (int s = 0; s < 600; s++) h.onSecond("A", 33f + s / 60f, true);
        assertNull(h.entries.get("A"));
        assertEquals(0, h.startN);
    }

    @Test public void keyChangeMidMinuteCountsNothing() {
        HeatPrint h = new HeatPrint();
        h.sessionStart();
        for (int s = 0; s < 40; s++) h.onSecond("A", 33f, false);
        for (int s = 0; s < 40; s++) h.onSecond("B", 33f, false);
        assertNull(h.entries.get("A"));
        assertNull(h.entries.get("B"));
    }

    @Test public void pauseRestartsTheMinute() {
        // 30 s at 33, a 10-minute pause, then 30 s at 38: no fake 5-degree rise in one "minute".
        HeatPrint h = new HeatPrint();
        h.sessionStart();
        long t = 1_000_000;
        for (int s = 0; s < 30; s++, t += 1000) h.onSecond("A", 33f, false, t);
        t += 600_000;
        for (int s = 0; s < 31; s++, t += 1000) h.onSecond("A", 38f, false, t);
        assertNull(h.entries.get("A"));
        // Steady one-second calls still count a minute.
        for (int s = 0; s < 60; s++, t += 1000) h.onSecond("A", 38.2f, false, t);
        assertEquals(1, h.entries.get("A").minutes);
        assertEquals(0.2f, h.entries.get("A").rise, 0.001f);
    }

    @Test public void hotAnchorNotCounted() {
        HeatPrint h = new HeatPrint();
        play(h, "A", 41f, 0.2f, 5);
        assertNull(h.entries.get("A"));
    }

    @Test public void roundingSteps() {
        assertEquals(1, HeatPrint.roundMinutes(0.2f));
        assertEquals(7, HeatPrint.roundMinutes(7.4f));
        assertEquals(15, HeatPrint.roundMinutes(13f));
        assertEquals(55, HeatPrint.roundMinutes(57f));
        assertEquals(60, HeatPrint.roundMinutes(64f));
        assertEquals(70, HeatPrint.roundMinutes(66f));
    }

    @Test public void flatIsStaysCool() {
        HeatPrint h = new HeatPrint();
        play(h, "A", 35f, 0f, 12);
        assertEquals("Stays cool (over 2 h)", HeatPrint.describe(h.entries.get("A"), h.typicalStart()));
        HeatPrint.Entry slow = new HeatPrint.Entry();
        slow.minutes = 10; slow.rise = 0.5f; // 0.05/min from 33 = 160 min
        assertEquals("Stays cool (over 2 h)", HeatPrint.describe(slow, 33f));
    }

    @Test public void hotStart() {
        HeatPrint.Entry e = new HeatPrint.Entry();
        e.minutes = 10; e.rise = 2f;
        assertEquals("Gets hot right away", HeatPrint.describe(e, 41f));
    }

    @Test public void pruneKeepsTop30() {
        HeatPrint h = new HeatPrint();
        for (int i = 0; i < 40; i++) {
            HeatPrint.Entry e = new HeatPrint.Entry();
            e.minutes = i;
            h.entries.put("k" + i, e);
        }
        h.prune();
        assertEquals(30, h.entries.size());
        for (int i = 10; i < 40; i++) assertTrue(h.entries.containsKey("k" + i));
    }
}
