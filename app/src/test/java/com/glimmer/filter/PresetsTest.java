package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PresetsTest {

    @Test public void everyBuiltInPresetHasOneValuePerSlider() {
        for (int[] p : Presets.PRESETS) assertEquals(Presets.COUNT, p.length);
        assertEquals(Presets.PRESETS.length, Presets.PRESET_NAMES.length);
    }

    @Test public void brightnessIndexIsBrightness() {
        assertEquals("Brightness", Presets.NAMES[Presets.BRIGHTNESS]);
    }

    @Test public void codeRoundTrips() {
        int[] v = {30, 58, 72, 55, 25, 0, 52, 55, 50};
        String code = Presets.encode("Sunset", v);
        assertEquals("GLIMMER:Sunset:30,58,72,55,25,0,52,55,50", code);
        Presets.Decoded d = Presets.decode(code);
        assertNotNull(d);
        assertEquals("Sunset", d.name);
        assertArrayEquals(v, d.values);
    }

    @Test public void encodeCleansTheName() {
        String code = Presets.encode("A:B\nC", Presets.PRESETS[1]);
        assertEquals(3, code.split(":").length); // GLIMMER, name, numbers
        assertEquals("AB C", Presets.decode(code).name);
    }

    @Test public void oldSevenNumberCodesStillWork() {
        Presets.Decoded d = Presets.decode("GLIMMER:Old:30,58,72,55,25,0,52");
        assertNotNull(d);
        assertEquals(Presets.COUNT, d.values.length);
        assertEquals(50, d.values[7]); // missing sliders get the neutral value
        assertEquals(50, d.values[8]);
    }

    @Test public void codeInsideOtherTextIsFound() {
        Presets.Decoded d = Presets.decode("  try this! GLIMMER:Cool:1,2,3,4,5,6,7,8,9  ");
        assertNotNull(d);
        assertEquals("Cool", d.name);
        assertEquals(9, d.values[8]);
    }

    @Test public void badCodesAreRejected() {
        assertNull(Presets.decode(null));
        assertNull(Presets.decode(""));
        assertNull(Presets.decode("hello"));
        assertNull(Presets.decode("GLIMMER:NoNumbers"));
        assertNull(Presets.decode("GLIMMER:Few:1,2,3"));                 // under 7 numbers
        assertNull(Presets.decode("GLIMMER:Many:1,2,3,4,5,6,7,8,9,10")); // over 9 numbers
        assertNull(Presets.decode("GLIMMER:High:1,2,3,4,5,6,101"));      // out of range
        assertNull(Presets.decode("GLIMMER:Neg:1,2,3,4,5,6,-1"));
        assertNull(Presets.decode("GLIMMER:Text:1,2,3,4,5,6,x"));
    }

    @Test public void emptyNameGetsADefaultAndLongNamesAreCut() {
        assertEquals("Shared preset", Presets.decode("GLIMMER: :1,2,3,4,5,6,7").name);
        assertEquals(20, Presets.decode("GLIMMER:" + "x".repeat(40) + ":1,2,3,4,5,6,7").name.length());
    }

    @Test public void indexOfFindsAnExactMatchOnly() {
        List<int[]> all = new ArrayList<>(java.util.Arrays.asList(Presets.PRESETS));
        assertEquals(2, Presets.indexOf(all, Presets.PRESETS[2].clone()));
        int[] other = Presets.PRESETS[2].clone();
        other[0]++;
        assertEquals(-1, Presets.indexOf(all, other));
    }

    @Test public void cycleWrapsBothWays() {
        assertEquals(1, Presets.cycle(5, 0, 1));
        assertEquals(0, Presets.cycle(5, 4, 1));   // forward past the end
        assertEquals(4, Presets.cycle(5, 0, -1));  // back past the start
        assertEquals(3, Presets.cycle(5, 4, -1));
    }

    @Test public void cycleFromNoMatchStartsAtTheEnds() {
        assertEquals(0, Presets.cycle(5, -1, 1));
        assertEquals(4, Presets.cycle(5, -1, -1));
    }

    @Test public void cycleWithNothingToCycle() {
        assertEquals(-1, Presets.cycle(0, -1, 1));
        assertEquals(0, Presets.cycle(1, 0, 1));
        assertEquals(0, Presets.cycle(1, 0, -1));
    }

    @Test public void stepStaysInRange() {
        assertEquals(54, Presets.step(50, 4));
        assertEquals(46, Presets.step(50, -4));
        assertEquals(100, Presets.step(98, 4));
        assertEquals(0, Presets.step(2, -4));
    }
}
