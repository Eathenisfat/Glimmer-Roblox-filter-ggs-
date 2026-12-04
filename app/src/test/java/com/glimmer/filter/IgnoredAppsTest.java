package com.glimmer.filter;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IgnoredAppsTest {
    @Test public void motorolaGameModeIsIgnored() {
        assertTrue(IgnoredApps.isIgnored("com.motorola.gamemode"));
    }

    @Test public void realAppsAndNullAreNotIgnored() {
        assertFalse(IgnoredApps.isIgnored("com.roblox.client"));
        assertFalse(IgnoredApps.isIgnored("com.android.systemui"));
        assertFalse(IgnoredApps.isIgnored("com.motorola.launcher3"));
        assertFalse(IgnoredApps.isIgnored(null));
    }
}
