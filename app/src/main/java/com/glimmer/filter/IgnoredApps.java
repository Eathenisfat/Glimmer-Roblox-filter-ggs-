package com.glimmer.filter;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * System panels that take focus for a moment (for example Motorola's Game Mode panel) but are not
 * "another app". Without this, Glimmer thinks you left Roblox and hides the filter every few seconds.
 * No Android code, so it can be unit tested.
 */
final class IgnoredApps {
    private static final Set<String> IGNORED = new HashSet<>(Arrays.asList("com.motorola.gamemode"));

    static boolean isIgnored(String pkg) {
        return pkg != null && IGNORED.contains(pkg);
    }

    private IgnoredApps() {}
}
