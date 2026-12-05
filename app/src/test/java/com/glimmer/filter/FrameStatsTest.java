package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FrameStatsTest {
    private static final long MS = 1_000_000L;

    /** n frames at a constant interval (ms), starting at t0 ns. Returns the next timestamp. */
    private static long feed(FrameStats f, long t0, int n, double ms) {
        long t = t0;
        for (int i = 0; i < n; i++) { f.addTimestamp(t); t += (long) (ms * MS); }
        return t;
    }

    @Test public void emptyIsSafe() {
        FrameStats f = new FrameStats();
        assertEquals(-1f, f.lowFps(), 0f);
        assertEquals(-1f, f.jitter(), 0f);
        assertEquals(-1f, f.avgFps(), 0f);
        assertEquals(0, f.hitches());
        assertFalse(f.hasData());
        assertEquals(0, f.worstPerSecond().length);
    }

    @Test public void constant60Fps() {
        FrameStats f = new FrameStats();
        feed(f, 5_000_000_000L, 601, 1000.0 / 60);
        assertEquals(600, f.frames());
        assertEquals(60f, f.lowFps(), 1f);
        assertEquals(60f, f.avgFps(), 0.5f);
        assertEquals(0, f.hitches());
        assertTrue(f.jitter() < 0.02f);
        assertEquals(0, FrameStats.pacingLevel(f.jitter()));
        float[] w = f.worstPerSecond();
        assertEquals(10, w.length);
        for (float v : w) assertEquals(16.7f, v, 0.2f);
    }

    @Test public void firstFrameIsIgnored() {
        FrameStats f = new FrameStats();
        f.addTimestamp(123_456_789L);
        assertEquals(0, f.frames());
        f.addTimestamp(123_456_789L + 16 * MS);
        assertEquals(1, f.frames());
    }

    @Test public void oneHitchIsCountedAndLowersTheOnePercentLow() {
        FrameStats f = new FrameStats();
        long t = feed(f, 0, 300, 16.67);
        long hit = t - (long) (16.67 * MS) + 100 * MS;
        f.addTimestamp(hit);                   // one 100 ms frame
        feed(f, hit + 16 * MS, 300, 16.67);
        assertEquals(1, f.hitches());
        // 600 frames: the slowest 1% is 6 frames, but only one is slow, so the 99th percentile is still ~60 FPS
        assertEquals(60f, f.lowFps(), 1.5f);
        assertTrue(f.jitter() > 0.1f);
        float max = 0;
        for (float v : f.worstPerSecond()) max = Math.max(max, v);
        assertEquals(100f, max, 0.5f);
    }

    @Test public void manyHitchesDragTheLowDown() {
        FrameStats f = new FrameStats();
        long t = 0;
        for (int i = 0; i < 200; i++) {            // every 20th frame takes 80 ms
            f.addTimestamp(t);
            t += (i % 20 == 19 ? 80 : 16) * MS;
        }
        assertEquals(9, f.hitches());   // the last timestamp has no frame after it
        assertEquals(12.5f, f.lowFps(), 0.5f);     // 1000 / 80
        assertEquals(2, FrameStats.pacingLevel(f.jitter()));
    }

    @Test public void hitchLimitIsOver50ms() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 3; i++) f.addFrameTime(16f);
        f.addFrameTime(50f);
        f.addFrameTime(50.5f);
        assertEquals(1, f.hitches());
    }

    @Test public void onePercentLowWithFewerThan100FramesIsTheWorstFrame() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 40; i++) f.addFrameTime(10f);
        f.addFrameTime(40f);
        assertEquals(25f, f.lowFps(), 0.6f);
        assertTrue(f.hasData());
    }

    @Test public void onePercentLowOf100FramesIsTheWorstFrame() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 99; i++) f.addFrameTime(10f);
        f.addFrameTime(25f);
        assertEquals(40f, f.lowFps(), 1f);
    }

    @Test public void onePercentLowOf200FramesIsTheSecondWorst() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 198; i++) f.addFrameTime(10f);
        f.addFrameTime(20f);
        f.addFrameTime(40f);
        assertEquals(50f, f.lowFps(), 1f);     // worst 2 frames = 1%, the 2nd worst is 20 ms
    }

    @Test public void tooFewFramesHasNoData() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < FrameStats.MIN_FRAMES - 1; i++) f.addFrameTime(16f);
        assertFalse(f.hasData());
        f.addFrameTime(16f);
        assertTrue(f.hasData());
    }

    @Test public void backwardsTimestampRestartsWithoutCounting() {
        FrameStats f = new FrameStats();
        f.addTimestamp(1000 * MS);
        f.addTimestamp(1016 * MS);
        f.addTimestamp(500 * MS);              // went backwards: not a frame
        assertEquals(1, f.frames());
        f.addTimestamp(516 * MS);              // continues from the new time
        assertEquals(2, f.frames());
        assertEquals(0, f.hitches());
    }

    @Test public void sameTimestampTwiceIsNotAFrame() {
        FrameStats f = new FrameStats();
        f.addTimestamp(100 * MS);
        f.addTimestamp(100 * MS);
        f.addTimestamp(116 * MS);
        assertEquals(1, f.frames());
    }

    @Test public void pauseIsIgnoredNotAHitch() {
        FrameStats f = new FrameStats();
        f.addTimestamp(0);
        f.addTimestamp(16 * MS);
        f.addTimestamp(16 * MS + 30_000 * MS);   // 30 s gap
        f.addTimestamp(16 * MS + 30_000 * MS + 16 * MS);
        assertEquals(2, f.frames());
        assertEquals(0, f.hitches());
    }

    @Test public void gapForgetsThePreviousTimestamp() {
        FrameStats f = new FrameStats();
        f.addTimestamp(0);
        f.addTimestamp(16 * MS);
        f.gap();
        f.addTimestamp(10_000 * MS);             // first frame after the gap: not counted
        f.addTimestamp(10_016 * MS);
        assertEquals(2, f.frames());
        assertEquals(0, f.hitches());
    }

    @Test public void slowFramesOnAStillScreenAreNotHitches() {
        FrameStats f = new FrameStats();
        long t = feed(f, 0, 200, 16.67);       // steady 60 FPS
        // Still screen: frames now only come every few hundred ms. The first gap can't be told from a freeze
        // (one hitch); it lifts the average over 33 ms, so the rest are idle pauses, left out.
        t += 300 * MS; f.addTimestamp(t);
        t += 400 * MS; f.addTimestamp(t);
        t += 260 * MS; f.addTimestamp(t);
        t += 600 * MS; f.addTimestamp(t);
        assertEquals(1, f.hitches());
        long before = f.frames();
        feed(f, t + 16 * MS, 200, 16.67);       // drawing again
        assertEquals(1, f.hitches());
        assertEquals(before + 200, f.frames());
    }

    @Test public void verySlowFrameRightAfterStartOrGapIsAPause() {
        FrameStats f = new FrameStats();
        f.addFrameTime(300f);                   // no average yet: can't be told from a still screen
        assertEquals(0, f.hitches());
        assertEquals(0, f.frames());
        f.addFrameTime(80f);                    // a normal slow frame is counted, even first
        assertEquals(1, f.hitches());
        assertEquals(1, f.frames());
        for (int i = 0; i < 10; i++) f.addFrameTime(16f);
        f.gap();                                // capture paused: the average is forgotten
        f.addFrameTime(300f);
        assertEquals(1, f.hitches());
        assertEquals(11, f.frames());
    }

    @Test public void stillScreenDoesNotDragTheOnePercentLow() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 300; i++) f.addFrameTime(16.67f);
        for (int i = 0; i < 20; i++) f.addFrameTime(400f);   // idle: one frame now and then
        for (int i = 0; i < 300; i++) f.addFrameTime(16.67f);
        assertEquals(1, f.hitches());          // only the first 400 ms frame (looks like a freeze) is counted
        assertEquals(601, f.frames());
        assertEquals(60f, f.lowFps(), 1.5f);
    }

    @Test public void steady15FpsHasData() {
        FrameStats f = new FrameStats();
        feed(f, 0, 301, 1000.0 / 15);
        assertEquals(300, f.frames());
        assertTrue(f.hasData());
        assertEquals(15f, f.lowFps(), 0.5f);
        assertEquals(15f, f.avgFps(), 0.5f);
    }

    @Test public void burstsOfSlowFramesCountEveryHitch() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 200; i++) f.addFrameTime(16.7f);
        for (int i = 0; i < 5; i++) f.addFrameTime(120f);
        for (int i = 0; i < 200; i++) f.addFrameTime(16.7f);
        assertEquals(5, f.hitches());
        assertEquals(405, f.frames());
    }

    @Test public void singleLongGapDuring60FpsIsNotAHitch() {
        FrameStats f = new FrameStats();
        long t = feed(f, 0, 300, 16.67);
        t += 1500 * MS - (long) (16.67 * MS);
        f.addTimestamp(t);                      // one 1500 ms gap
        feed(f, t + 16 * MS, 300, 16.67);
        assertEquals(0, f.hitches());
        assertEquals(60f, f.lowFps(), 1.5f);
    }

    /** A gap of {@code gapMs} in the middle of steady 60 FPS (300 frames before and after). */
    private static FrameStats freezeAt60(double gapMs) {
        FrameStats f = new FrameStats();
        long t = feed(f, 0, 300, 16.67);
        t += (long) (gapMs * MS) - (long) (16.67 * MS);
        f.addTimestamp(t);
        feed(f, t + 16 * MS, 300, 16.67);
        return f;
    }

    @Test public void freeze300MsDuring60FpsIsAHitch() {
        FrameStats f = freezeAt60(300);
        assertEquals(1, f.hitches());
        assertEquals(600, f.frames());
        float max = 0;
        for (float v : f.worstPerSecond()) max = Math.max(max, v);
        assertEquals(300f, max, 0.5f);
    }

    @Test public void freeze1000MsDuring60FpsIsAHitch() {
        FrameStats f = freezeAt60(1000);
        assertEquals(1, f.hitches());
        assertEquals(600, f.frames());
    }

    @Test public void freezeInTheOnePercentLow() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 99; i++) f.addFrameTime(16.67f);
        f.addFrameTime(300f);
        assertEquals(1, f.hitches());
        assertEquals(3.3f, f.lowFps(), 0.1f);   // 100 frames: the worst one is the 1%
    }

    @Test public void gap1500MsDuring60FpsIsSkipped() {
        FrameStats f = freezeAt60(1500);
        assertEquals(0, f.hitches());
        assertEquals(599, f.frames());
    }

    @Test public void menuRedrawingEvery300MsHasNoHitches() {
        FrameStats f = new FrameStats();
        feed(f, 0, 200, 300);                   // still menu from the start: one frame every 300 ms
        assertEquals(0, f.hitches());
        assertEquals(0, f.frames());
        assertEquals(-1f, f.lowFps(), 0f);
    }

    @Test public void menuAfterPlayingHasOnlyTheFirstGapAsAHitch() {
        FrameStats f = new FrameStats();
        long t = feed(f, 0, 300, 16.67);        // playing at 60 FPS
        t = feed(f, t + 284 * MS, 200, 300);    // then a still menu, one frame every 300 ms
        assertEquals(1, f.hitches());           // the first 300 ms gap looks like a freeze; the rest are pauses
        assertEquals(300, f.frames());
    }

    @Test public void alternating40And60MsGivesTheSlowFramesAsTheLow() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 400; i++) f.addFrameTime(i % 2 == 0 ? 40f : 60f);
        assertEquals(400, f.frames());
        assertEquals(200, f.hitches());
        assertEquals(16.7f, f.lowFps(), 0.2f);
    }

    @Test public void badFrameTimesAreIgnored() {
        FrameStats f = new FrameStats();
        f.addFrameTime(Float.NaN);
        f.addFrameTime(-5f);
        f.addFrameTime(0f);
        f.addFrameTime(Float.POSITIVE_INFINITY);
        f.addFrameTime(5000f);
        assertEquals(0, f.frames());
        assertEquals(-1f, f.lowFps(), 0f);
    }

    @Test public void jitterThresholds() {
        assertEquals(0, FrameStats.pacingLevel(0.19f));
        assertEquals(1, FrameStats.pacingLevel(0.20f));
        assertEquals(1, FrameStats.pacingLevel(0.45f));
        assertEquals(2, FrameStats.pacingLevel(0.46f));
        assertEquals(-1, FrameStats.pacingLevel(-1f));
        assertEquals(-1, FrameStats.pacingLevel(Float.NaN));
        assertEquals("Smooth", FrameStats.pacingWord(0));
        assertEquals("Slightly uneven", FrameStats.pacingWord(1));
        assertEquals("Uneven", FrameStats.pacingWord(2));
    }

    @Test public void alternatingFrameTimesAreUneven() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 200; i++) f.addFrameTime(i % 2 == 0 ? 8f : 33f);
        // mean 20.5, std 12.5 -> jitter about 0.61
        assertEquals(0.61f, f.jitter(), 0.02f);
        assertEquals(2, FrameStats.pacingLevel(f.jitter()));
    }

    @Test public void worstPerSecondFollowsStreamTime() {
        FrameStats f = new FrameStats();
        // 3 seconds of 20 ms frames (50 per second) with a 60 ms frame in the 2nd second
        for (int i = 0; i < 50; i++) f.addFrameTime(20f);
        for (int i = 0; i < 24; i++) f.addFrameTime(20f);
        f.addFrameTime(60f);
        for (int i = 0; i < 25; i++) f.addFrameTime(20f);
        for (int i = 0; i < 50; i++) f.addFrameTime(20f);
        float[] w = f.worstPerSecond();
        assertEquals(3, w.length);
        assertEquals(20f, w[0], 0.01f);
        assertEquals(60f, w[1], 0.01f);
        assertEquals(20f, w[2], 0.01f);
    }

    @Test public void unfinishedSecondCountsOnlyWhenOverHalfDone() {
        FrameStats f = new FrameStats();
        for (int i = 0; i < 20; i++) f.addFrameTime(20f);    // 0.4 s
        assertEquals(0, f.worstPerSecond().length);
        for (int i = 0; i < 10; i++) f.addFrameTime(20f);    // 0.6 s
        assertEquals(1, f.worstPerSecond().length);
    }

    @Test public void seriesIsCappedAtFourHours() {
        FrameStats f = new FrameStats();
        // 50 frames of 20 ms = one second; go past the cap
        for (int i = 0; i < (FrameStats.MAX_SECONDS + 500) * 50; i++) f.addFrameTime(20f);
        assertEquals(FrameStats.MAX_SECONDS, f.worstPerSecond().length);
        assertTrue(f.full());
        long before = f.frames();
        f.addFrameTime(10f);
        assertEquals(before, f.frames());       // nothing more is recorded
    }

    @Test public void resetClearsEverything() {
        FrameStats f = new FrameStats();
        feed(f, 0, 100, 16);
        f.reset();
        assertEquals(0, f.frames());
        assertEquals(-1f, f.lowFps(), 0f);
        assertEquals(0, f.worstPerSecond().length);
        f.addTimestamp(5 * MS);                 // first frame again, not counted
        assertEquals(0, f.frames());
    }

    @Test public void shrinkMaxKeepsSpikes() {
        float[] in = new float[1000];
        java.util.Arrays.fill(in, 10f);
        in[777] = 90f;
        float[] out = FrameStats.shrinkMax(in, 100);
        assertEquals(100, out.length);
        float max = 0;
        for (float v : out) max = Math.max(max, v);
        assertEquals(90f, max, 0f);
    }

    @Test public void shrinkMaxShortAndEmpty() {
        assertArrayEquals(new float[]{1f, 2f}, FrameStats.shrinkMax(new float[]{1f, 2f}, 300), 0f);
        assertEquals(0, FrameStats.shrinkMax(new float[0], 300).length);
        assertEquals(0, FrameStats.shrinkMax(null, 300).length);
    }
}
