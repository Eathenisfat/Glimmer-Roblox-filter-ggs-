package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneLookTest {

    private static float sum(float[] w) {
        float s = 0;
        for (float x : w) s += x;
        return s;
    }

    private static void run(SceneLook l, SceneStats s, float secs) {
        for (float t = 0; t < secs; t += 0.1f) l.update(s, 0.1f);
    }

    @Test public void anAverageSceneChangesNothing() {
        float[] w = SceneLook.rules(0.45f, 0.45f, 0.3f);
        assertEquals(1f, w[0], 1e-6f);
    }

    @Test public void weightsAlwaysAddUpToOne() {
        for (float b = 0; b <= 1f; b += 0.1f)
            for (float s = 0; s <= 1f; s += 0.1f)
                for (float c = 0; c <= 1f; c += 0.1f) {
                    float[] w = SceneLook.rules(b, s, c);
                    assertEquals(1f, sum(w), 1e-4f);
                    for (float x : w) assertTrue(x >= -1e-6f && x <= 1f + 1e-6f);
                }
    }

    @Test public void darkSceneLeansWarm() {
        float[] w = SceneLook.rules(0.05f, 0.4f, 0.3f);
        assertTrue(w[4] > 0.5f);
    }

    @Test public void dullSceneLeansVivid() {
        assertTrue(SceneLook.rules(0.45f, 0.05f, 0.3f)[1] > 0.5f);
    }

    @Test public void flatSceneLeansCrisp() {
        assertTrue(SceneLook.rules(0.45f, 0.45f, 0.02f)[2] > 0.5f);
    }

    @Test public void brightColorfulSceneLeansCinematic() {
        assertTrue(SceneLook.rules(0.9f, 0.8f, 0.4f)[3] > 0.5f);
    }

    @Test public void changesSlowlyAndNeverJumps() {
        SceneLook l = new SceneLook();
        SceneStats dark = new SceneStats(0.05f, 0.4f, 0.3f);
        l.update(dark, 0.1f);
        assertTrue(l.weights[4] <= 0.06f * 0.1f + 1e-6f);
        run(l, dark, 3f);
        assertTrue(l.weights[4] < 0.25f);          // after 3 s still only a little
        run(l, dark, 40f);
        assertEquals(0.7f, l.weights[4], 0.02f);    // but it gets there
        assertEquals(1f, sum(l.weights), 1e-4f);
    }

    @Test public void noisyScenesDoNotMakeItWobble() {
        SceneLook l = new SceneLook();
        run(l, new SceneStats(0.2f, 0.4f, 0.3f), 30f);
        float before = l.weights[4];
        for (int i = 0; i < 200; i++) l.update(new SceneStats(i % 2 == 0 ? 0.15f : 0.25f, 0.4f, 0.3f), 0.1f);
        assertTrue(Math.abs(l.weights[4] - before) < 0.05f);
    }

    @Test public void applyWithNoWeightKeepsTheUsersValues() {
        SceneLook l = new SceneLook();
        float[] eff = Presets.toShader(new float[]{40, 64, 45, 45, 35, 45, 46, 50, 50});
        float[] copy = eff.clone();
        l.apply(eff, 1f);
        assertArrayEquals(copy, eff, 0f);
    }

    @Test public void applyMovesTowardThePresetsAndLeavesGlowAlone() {
        SceneLook l = new SceneLook();
        run(l, new SceneStats(0.45f, 0.02f, 0.3f), 60f);     // dull: Vivid
        float[] eff = Presets.toShader(toF(Presets.PRESETS[0]));
        l.apply(eff, 1f);
        assertTrue(eff[2] > 1.0f + 0.1f);                     // saturation went up (Off = 1.0)
        assertEquals(0f, eff[4], 0f);                          // glow untouched
        float[] half = Presets.toShader(toF(Presets.PRESETS[0]));
        l.apply(half, 0.5f);
        assertTrue(half[2] > 1.0f && half[2] < eff[2]);
        float[] none = Presets.toShader(toF(Presets.PRESETS[0]));
        l.apply(none, 0f);
        assertEquals(1.0f, none[2], 1e-6f);
    }

    @Test public void slidersStayInRange() {
        SceneLook l = new SceneLook();
        run(l, new SceneStats(0.05f, 0.02f, 0.01f), 60f);
        for (float v : l.sliders()) assertTrue(v >= 0f && v <= 100f);
    }

    @Test public void badInputIsIgnored() {
        SceneLook l = new SceneLook();
        l.update(null, 0.1f);
        l.update(SceneStats.neutral(), Float.NaN);
        assertEquals(1f, l.weights[0], 0f);
    }

    private static float[] toF(int[] a) {
        float[] f = new float[a.length];
        for (int i = 0; i < a.length; i++) f[i] = a[i];
        return f;
    }
}
