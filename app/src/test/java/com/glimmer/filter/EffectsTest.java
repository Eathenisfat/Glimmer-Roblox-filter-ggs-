package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class EffectsTest {

    @Test public void listsLineUp() {
        assertEquals(Effects.COUNT, Effects.KEYS.length);
        assertEquals(Effects.COUNT, Effects.HELP.length);
        assertEquals(Effects.COUNT, Effects.UNIFORMS.length);
        assertEquals(Effects.COUNT, Effects.DEFAULT.length);
    }

    @Test public void defaultMeansNoChange() {
        float[] v = Effects.map(Effects.DEFAULT);
        assertEquals(0f, v[0], 0f);   // gloss off
        for (int i = 2; i < v.length; i++) assertEquals("effect " + i, 0f, v[i], 1e-6f);
        assertTrue(Effects.isDefault(Effects.DEFAULT));
        int[] other = Effects.DEFAULT.clone();
        other[6] = 20;
        assertFalse(Effects.isDefault(other));
    }

    @Test public void defaultsAreInsideTheirRanges() {
        assertArrayEquals(Effects.DEFAULT, Effects.clamp(Effects.DEFAULT));
    }

    @Test public void extremeValuesAreClamped() {
        int[] wild = {100, 0, 0, 100, 0, 100, 100, 100, 100};
        int[] c = Effects.clamp(wild);
        for (int i = 0; i < c.length; i++) assertTrue(c[i] >= 0 && c[i] <= 100);
        assertTrue(c[1] >= 20 && c[1] <= 80);   // horizon stays on screen
        assertTrue(c[6] <= 60);                 // haze can't hide the game
        assertTrue(c[7] <= 50);                 // grain can't drown it
    }

    @Test public void shortArraysAreFilledWithDefaults() {
        int[] c = Effects.clamp(new int[]{50});
        assertEquals(Effects.COUNT, c.length);
        assertEquals(Effects.DEFAULT[6], c[6]);
    }

    @Test public void jsonUpdatesOnlyTheKeysGiven() throws Exception {
        int[] now = Effects.DEFAULT.clone();
        int[] out = Effects.applyJson(now, new JSONObject("{\"ground_gloss\": 60, \"haze\": 25.6, \"bogus\": 9, \"grain\": \"lots\"}"));
        assertEquals(60, out[0]);
        assertEquals(26, out[6]);
        assertEquals(Effects.DEFAULT[7], out[7]);   // text instead of a number: ignored
        assertEquals(Effects.DEFAULT[1], out[1]);   // not given: unchanged
        assertEquals(0, now[0]);                    // the original isn't changed
    }

    @Test public void jsonValuesArePushedIntoSafeRanges() throws Exception {
        int[] out = Effects.applyJson(Effects.DEFAULT, new JSONObject("{\"haze\": 100, \"horizon\": 0}"));
        assertEquals(60, out[6]);
        assertEquals(20, out[1]);
    }

    @Test public void sliderJsonUsesSliderNames() throws Exception {
        int[] out = Effects.applySliderJson(Presets.PRESETS[0], new JSONObject("{\"contrast\": 70, \"Brightness\": 0}"));
        assertEquals(70, out[1]);
        assertEquals(50, out[6]);   // "Brightness" with a capital B isn't a key, so brightness is unchanged
    }

    @Test public void sliderJsonKeysAreLowerCase() throws Exception {
        int[] out = Effects.applySliderJson(Presets.PRESETS[0], new JSONObject("{\"brightness\": 0, \"warmth\": 55}"));
        assertEquals(35, out[6]);   // pushed up to the safe minimum
        assertEquals(55, out[3]);
    }

    @Test public void nullArgsChangeNothing() {
        assertArrayEquals(Effects.DEFAULT, Effects.applyJson(Effects.DEFAULT, null));
        assertArrayEquals(Presets.PRESETS[1], Effects.applySliderJson(Presets.PRESETS[1], null));
    }
}
