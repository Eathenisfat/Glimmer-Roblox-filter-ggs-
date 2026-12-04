package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SceneStatsTest {

    private static byte[] flat(int n, int r, int g, int b) {
        byte[] px = new byte[n * 4];
        for (int i = 0; i < n; i++) { px[i * 4] = (byte) r; px[i * 4 + 1] = (byte) g; px[i * 4 + 2] = (byte) b; px[i * 4 + 3] = (byte) 255; }
        return px;
    }

    @Test public void blackIsDark() {
        SceneStats s = SceneStats.from(flat(576, 0, 0, 0), 576, null);
        assertEquals(0f, s.brightness, 1e-6f);
        assertEquals(0f, s.saturation, 1e-6f);
        assertEquals(0f, s.contrast, 1e-6f);
    }

    @Test public void whiteIsBrightAndNotColorful() {
        SceneStats s = SceneStats.from(flat(576, 255, 255, 255), 576, null);
        assertEquals(1f, s.brightness, 1e-4f);
        assertEquals(0f, s.saturation, 1e-6f);
    }

    @Test public void pureRedIsFullySaturated() {
        SceneStats s = SceneStats.from(flat(576, 255, 0, 0), 576, null);
        assertEquals(1f, s.saturation, 1e-6f);
        assertEquals(0.2126f, s.brightness, 1e-3f);
    }

    @Test public void halfBlackHalfWhiteHasHighContrast() {
        byte[] px = flat(576, 0, 0, 0);
        for (int i = 288; i < 576; i++) { px[i * 4] = (byte) 255; px[i * 4 + 1] = (byte) 255; px[i * 4 + 2] = (byte) 255; }
        float[] l = new float[576];
        SceneStats s = SceneStats.from(px, 576, l);
        assertEquals(0.5f, s.brightness, 0.01f);
        assertTrue(s.contrast > 0.9f);
        assertEquals(1f, l[575], 1e-4f);
        assertEquals(0f, l[0], 1e-6f);
    }

    @Test public void oneTinyLightDoesNotCountAsContrast() {
        byte[] px = flat(576, 40, 40, 40);
        for (int k = 0; k < 6; k++) { px[k * 4] = (byte) 255; px[k * 4 + 1] = (byte) 255; px[k * 4 + 2] = (byte) 255; }
        assertTrue(SceneStats.from(px, 576, null).contrast < 0.05f);
    }

    @Test public void badInputGivesNull() {
        assertNull(SceneStats.from(null, 576, null));
        assertNull(SceneStats.from(new byte[10], 576, null));
        assertNull(SceneStats.from(flat(4, 1, 1, 1), 0, null));
        assertNotNull(SceneStats.neutral());
    }

    @Test public void clampHandlesNaN() {
        assertEquals(0f, SceneStats.clamp01(Float.NaN), 0f);
        assertEquals(1f, SceneStats.clamp01(7f), 0f);
    }
}
