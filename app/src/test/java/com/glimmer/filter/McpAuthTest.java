package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class McpAuthTest {

    @Test public void tokensAreLongRandomAndSafeToType() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String t = McpAuth.newToken();
            assertEquals(32, t.length());
            assertTrue(t.matches("[A-Za-z0-9_-]+"));
            assertTrue(seen.add(t)); // never the same twice
        }
    }

    @Test public void matchingIsExact() {
        String t = McpAuth.newToken();
        assertTrue(McpAuth.matches(t, t));
        assertFalse(McpAuth.matches(t + "x", t));
        assertFalse(McpAuth.matches(t.substring(1), t));
        assertFalse(McpAuth.matches(t.toLowerCase().equals(t) ? t.toUpperCase() : t.toLowerCase(), t));
        assertNotEquals(McpAuth.newToken(), McpAuth.newToken());
    }

    @Test public void emptyOrMissingNeverMatches() {
        assertFalse(McpAuth.matches(null, "abc"));
        assertFalse(McpAuth.matches("abc", null));
        assertFalse(McpAuth.matches("", ""));        // an empty saved token must not let everyone in
        assertFalse(McpAuth.matches(null, null));
    }
}
