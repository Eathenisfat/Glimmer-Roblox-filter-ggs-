package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EffectsTest {

    @Test public void listsLineUp() {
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
}
