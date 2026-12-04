package com.glimmer.filter;

import java.util.ArrayList;
import java.util.List;

/**
 * Game profiles: a name plus the filter sliders and the stats overlay choice. The active
 * profile saves any change you make, so switching profiles switches the whole look.
 * No Android code here, so it can be unit tested on a computer.
 */
final class Profiles {
    static final int MAX = 20;
    static final int NAME_MAX = 20;

    static final class Profile {
        String name;
        final int[] v;
        boolean hud;
        Profile(String name, int[] v, boolean hud) { this.name = name; this.v = v; this.hud = hud; }
    }

    /** Tabs, line breaks and extra spaces removed; at most 20 characters; never empty. */
    static String cleanName(String name) {
        String n = name == null ? "" : name.replaceAll("[\\t\\r\\n]+", " ").trim();
        if (n.length() > NAME_MAX) n = n.substring(0, NAME_MAX).trim();
        return n.isEmpty() ? "Profile" : n;
    }

    /** One profile per line: name TAB 9 comma-separated numbers TAB 1 or 0 (stats overlay). */
    static String serialize(List<Profile> list) {
        StringBuilder sb = new StringBuilder();
        for (Profile p : list) {
            sb.append(cleanName(p.name)).append('\t');
            for (int i = 0; i < p.v.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(p.v[i]);
            }
            sb.append('\t').append(p.hud ? '1' : '0').append('\n');
        }
        return sb.toString();
    }

    /** Reads what {@link #serialize} wrote. Damaged lines are skipped. */
    static List<Profile> parse(String text) {
        List<Profile> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 3) continue;
            String[] nums = f[1].split(",");
            if (nums.length != Presets.COUNT) continue;
            int[] v = new int[Presets.COUNT];
            try {
                for (int i = 0; i < v.length; i++) {
                    v[i] = Math.max(0, Math.min(100, Integer.parseInt(nums[i].trim())));
                }
            } catch (NumberFormatException e) {
                continue;
            }
            out.add(new Profile(cleanName(f[0]), v, "1".equals(f[2].trim())));
            if (out.size() >= MAX) break;
        }
        return out;
    }

    /** Where the active index goes after the profile at {@code removed} is deleted. */
    static int activeAfterDelete(int active, int removed) {
        if (active == removed) return -1;
        return active > removed ? active - 1 : active;
    }

    private Profiles() {}
}
