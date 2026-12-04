package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VersionsTest {

    @Test public void newerVersionsAreDetected() {
        assertTrue(Versions.isNewer("0.3.0", "0.2.0"));
        assertTrue(Versions.isNewer("v0.2.1", "0.2.0"));
        assertTrue(Versions.isNewer("1.0.0", "0.9.9"));
        assertTrue(Versions.isNewer("0.10.0", "0.9.0")); // numbers, not text order
        assertTrue(Versions.isNewer("0.2.0.1", "0.2.0"));
    }

    @Test public void sameOrOlderIsNotNewer() {
        assertFalse(Versions.isNewer("0.2.0", "0.2.0"));
        assertFalse(Versions.isNewer("v0.2.0", "0.2.0"));
        assertFalse(Versions.isNewer("0.2", "0.2.0"));
        assertFalse(Versions.isNewer("0.1.0", "0.2.0"));
    }

    @Test public void unreadableVersionsAreNeverNewer() {
        assertFalse(Versions.isNewer(null, "0.2.0"));
        assertFalse(Versions.isNewer("latest", "0.2.0"));
        assertFalse(Versions.isNewer("0.3.0", null));
        assertFalse(Versions.isNewer("", ""));
    }

    @Test public void suffixesAreIgnored() {
        assertTrue(Versions.isNewer("0.3.0-beta", "0.2.0"));
        assertFalse(Versions.isNewer("0.2.0-beta", "0.2.0"));
    }

    @Test public void readsTheGitHubReply() {
        String json = "{\"url\":\"x\",\"html_url\":\"https:\\/\\/github.com\\/o\\/r\\/releases\\/tag\\/v0.3.0\","
                + "\"tag_name\": \"v0.3.0\",\"name\":\"Glimmer\"}";
        assertEquals("v0.3.0", Versions.tagFromJson(json));
        assertEquals("https://github.com/o/r/releases/tag/v0.3.0", Versions.pageFromJson(json));
    }

    @Test public void badRepliesGiveNull() {
        assertNull(Versions.tagFromJson("{\"message\":\"Not Found\"}"));
        assertNull(Versions.tagFromJson(null));
        assertNull(Versions.pageFromJson("nothing here"));
    }
}
