package com.glimmer.filter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AiLookTest {

    @Test public void readsAGoodAnswer() {
        AiLook.Look l = AiLook.parse("{\"name\":\"Wet floor\",\"values\":[40,60,55,45,30,10,52,55,60]}");
        assertNotNull(l);
        assertEquals("Wet floor", l.name);
        assertArrayEquals(new int[]{40, 60, 55, 45, 30, 10, 52, 55, 60}, l.values);
    }

    @Test public void toleratesCodeFencesSpacesAndDecimals() {
        String text = "```json\n{ \"name\" : \"Dim\", \"values\" : [ 10.4, 49.6, 50, 50, 0, 20, 50, 50, 50 ] }\n```";
        AiLook.Look l = AiLook.parse(text);
        assertNotNull(l);
        assertEquals(10, l.values[0]);
        assertEquals(50, l.values[1]); // 49.6 rounds up
    }

    @Test public void extremeValuesAreKeptInSafeRanges() {
        AiLook.Look l = AiLook.parse("{\"name\":\"x\",\"values\":[100,0,100,0,100,100,0,0,100]}");
        assertNotNull(l);
        for (int i = 0; i < l.values.length; i++) {
            assertTrue("slider " + i, l.values[i] >= 0 && l.values[i] <= 100);
        }
        assertTrue(l.values[1] >= 35);   // contrast can't go flat
        assertTrue(l.values[6] >= 35);   // brightness can't go black
        assertTrue(l.values[5] <= 60);   // vignette can't swallow the screen
    }

    @Test public void wrongCountOrGarbageIsRejected() {
        assertNull(AiLook.parse(null));
        assertNull(AiLook.parse(""));
        assertNull(AiLook.parse("sorry, I can't see an image"));
        assertNull(AiLook.parse("{\"name\":\"a\",\"values\":[1,2,3]}"));
        assertNull(AiLook.parse("{\"name\":\"a\",\"values\":[1,2,3,4,5,6,7,8,9,10]}"));
        assertNull(AiLook.parse("{\"name\":\"a\",\"values\":[a,b,c,d,e,f,g,h,i]}"));
    }

    @Test public void missingOrLongNameGetsTidied() {
        assertEquals("AI look", AiLook.parse("{\"values\":[0,50,50,50,0,0,50,50,50]}").name);
        AiLook.Look l = AiLook.parse("{\"name\":\"" + "x".repeat(60) + "\",\"values\":[0,50,50,50,0,0,50,50,50]}");
        assertEquals(24, l.name.length());
    }

    @Test public void promptHasTheMoodAndTheFormat() {
        String p = AiLook.prompt(1, "");
        assertTrue(p.contains("horror"));
        assertTrue(p.contains("exactly 9 numbers"));
        assertTrue(AiLook.prompt(AiLook.CUSTOM, "  spooky swamp ").contains("spooky swamp"));
        assertTrue(AiLook.prompt(AiLook.CUSTOM, "").contains("look good"));
        assertTrue(AiLook.prompt(AiLook.CUSTOM, "y".repeat(1000)).length() < 3000);
    }

    @Test public void livePromptMentionsTheCurrentLookOnlyWhenGiven() {
        String once = AiLook.prompt(0, "");
        String live = AiLook.prompt(0, "", new int[]{1, 2, 3, 4, 5, 6, 7, 8, 9});
        assertTrue(!once.contains("currently"));
        assertTrue(live.contains("currently [1, 2, 3, 4, 5, 6, 7, 8, 9]"));
        assertTrue(live.contains("exactly 9 numbers"));
    }

    @Test public void describesWhatChanged() {
        int[] before = {0, 50, 50, 50, 0, 0, 50, 50, 50};
        int[] after = {0, 62, 50, 49, 20, 0, 50, 38, 50};
        assertEquals("Contrast +12, Glow +20, Shadows -12", AiLook.describeChange(before, after));
        assertEquals("no visible change", AiLook.describeChange(before, before.clone()));
    }

    @Test public void liveIntervalsLineUp() {
        assertEquals(AiLook.LIVE_SECS.length, AiLook.LIVE_NAMES.length);
        for (int s : AiLook.LIVE_SECS) assertTrue(s >= 10); // never faster than every 10 seconds
    }

    @Test public void styleListsLineUp() {
        assertEquals(AiLook.CUSTOM + 1, AiLook.STYLE_NAMES.length);
    }
}
