package com.glimmer.filter;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Version comparison and GitHub reply reading for the update check. No Android code. */
final class Versions {
    private static final Pattern TAG = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern URL = Pattern.compile("\"html_url\"\\s*:\\s*\"([^\"]*)\"");

    /** The numbers in a version like "v0.3.1" or "0.3.1-beta" as {0, 3, 1}. */
    static int[] parse(String v) {
        if (v == null) return new int[0];
        v = v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int dash = v.indexOf('-');
        if (dash >= 0) v = v.substring(0, dash);
        String[] parts = v.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try { out[i] = Integer.parseInt(parts[i].trim()); } catch (NumberFormatException e) { return new int[0]; }
        }
        return out;
    }

    /** True if {@code remote} is a higher version than {@code local}. Unreadable versions are never newer. */
    static boolean isNewer(String remote, String local) {
        int[] r = parse(remote), l = parse(local);
        if (r.length == 0 || l.length == 0) return false;
        for (int i = 0; i < Math.max(r.length, l.length); i++) {
            int a = i < r.length ? r[i] : 0, b = i < l.length ? l[i] : 0;
            if (a != b) return a > b;
        }
        return false;
    }

    /** "tag_name" from GitHub's latest-release reply, or null. */
    static String tagFromJson(String json) {
        if (json == null) return null;
        Matcher m = TAG.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    /** The release page address ("html_url") from the same reply, or null. */
    static String pageFromJson(String json) {
        if (json == null) return null;
        Matcher m = URL.matcher(json);
        return m.find() ? m.group(1).replace("\\/", "/") : null;
    }

    private Versions() {}
}
