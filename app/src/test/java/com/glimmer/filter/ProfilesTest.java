package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ProfilesTest {

    private static Profiles.Profile p(String name, boolean hud) {
        return new Profiles.Profile(name, Presets.PRESETS[1].clone(), hud);
    }

    @Test public void saveAndLoadKeepsEverything() {
        List<Profiles.Profile> in = new ArrayList<>();
        in.add(p("Blox Fruits", true));
        in.add(p("Adopt Me", false));
        List<Profiles.Profile> out = Profiles.parse(Profiles.serialize(in));
        assertEquals(2, out.size());
        assertEquals("Blox Fruits", out.get(0).name);
        assertArrayEquals(Presets.PRESETS[1], out.get(0).v);
        assertTrue(out.get(0).hud);
        assertEquals("Adopt Me", out.get(1).name);
        assertFalse(out.get(1).hud);
    }

    @Test public void namesWithTabsAndNewlinesDoNotBreakTheFormat() {
        List<Profiles.Profile> in = new ArrayList<>();
        in.add(p("a\tb\nc", true));
        in.add(p("second", true));
        List<Profiles.Profile> out = Profiles.parse(Profiles.serialize(in));
        assertEquals(2, out.size());
        assertEquals("a b c", out.get(0).name);
    }

    @Test public void cleanNameLimitsAndDefaults() {
        assertEquals("Profile", Profiles.cleanName("   "));
        assertEquals("Profile", Profiles.cleanName(null));
        assertEquals(20, Profiles.cleanName("x".repeat(50)).length());
        assertEquals("Hi there", Profiles.cleanName("  Hi\tthere "));
    }

    @Test public void damagedLinesAreSkippedAndValuesClamped() {
        String text = "Good\t1,2,3,4,5,6,7,8,9\t1\n"
                + "TooFew\t1,2,3\t1\n"
                + "NotNumbers\ta,b,c,d,e,f,g,h,i\t0\n"
                + "NoFields\n"
                + "Big\t500,-5,3,4,5,6,7,8,9\t0\n";
        List<Profiles.Profile> out = Profiles.parse(text);
        assertEquals(2, out.size());
        assertEquals("Good", out.get(0).name);
        assertEquals(100, out.get(1).v[0]);
        assertEquals(0, out.get(1).v[1]);
    }

    @Test public void emptyOrNullGivesNoProfiles() {
        assertEquals(0, Profiles.parse(null).size());
        assertEquals(0, Profiles.parse("").size());
    }

    @Test public void atMostTwentyProfilesAreRead() {
        List<Profiles.Profile> in = new ArrayList<>();
        for (int i = 0; i < 30; i++) in.add(p("P" + i, true));
        assertEquals(Profiles.MAX, Profiles.parse(Profiles.serialize(in)).size());
    }

    @Test public void activeIndexAfterDeleting() {
        assertEquals(-1, Profiles.activeAfterDelete(2, 2));  // deleted the active one
        assertEquals(1, Profiles.activeAfterDelete(2, 0));   // one before it: shifts down
        assertEquals(1, Profiles.activeAfterDelete(1, 3));   // one after it: unchanged
        assertEquals(-1, Profiles.activeAfterDelete(-1, 0)); // none active stays none
    }
}
