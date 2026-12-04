package com.glimmer.filter;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The "AI look" idea: Gemini looks at one frame of the game and picks Glimmer's own filter
 * sliders to match a mood you chose (shiny ground, darker horror, ...). It only ever returns
 * slider numbers; it never controls the game. No Android code, so it can be unit tested.
 */
final class AiLook {
    static final String[] STYLE_NAMES = {
            "Shiny, reflective ground", "Horror: darker and scarier", "Bright and cheerful",
            "Cinematic", "Realistic and natural", "Custom (write your own)"};
    private static final String[] STYLE_HINTS = {
            "Make ground and surfaces look shiny, glossy or wet, as if they reflect light: stronger "
                    + "highlights, more contrast, a touch of glow, a little cooler and cleaner.",
            "Make it feel like a horror game: much darker and deeper shadows, lower brightness, "
                    + "less saturated colors, a strong vignette, cool tones.",
            "Make it bright, colorful and cheerful: lifted shadows, higher brightness and saturation, "
                    + "warm tones, no vignette.",
            "Make it look like a movie: moody contrast, a soft glow, gentle vignette, slightly "
                    + "desaturated colors, warm highlights.",
            "Make it look natural and realistic: balanced contrast, true colors, a little sharpening."};
    static final int CUSTOM = STYLE_NAMES.length - 1;

    /** Slider order: Sharpen, Contrast, Saturation, Warmth, Glow, Vignette, Brightness, Shadows, Highlights. */
    private static final int[] LO = {0, 35, 20, 20, 0, 0, 35, 20, 20};
    private static final int[] HI = {80, 80, 90, 80, 70, 60, 65, 80, 80};

    static final class Look {
        final String name;
        final int[] values;
        Look(String name, int[] values) { this.name = name; this.values = values; }
    }

    /** How often live mode sends a new picture. */
    static final int[] LIVE_SECS = {10, 20, 30, 60};
    static final String[] LIVE_NAMES = {"every 10 seconds", "every 20 seconds", "every 30 seconds", "every minute"};

    /** One-off look: no knowledge of the current sliders. */
    static String prompt(int styleIndex, String custom) {
        return prompt(styleIndex, custom, null);
    }

    /**
     * What to ask the AI. {@code styleIndex} picks a mood; {@code custom} is used for the last one.
     * @param current the sliders as they are now (live mode), so updates stay steady; may be null
     */
    static String prompt(int styleIndex, String custom, int[] current) {
        String mood;
        if (styleIndex == CUSTOM || styleIndex < 0 || styleIndex >= CUSTOM) {
            mood = custom == null || custom.trim().isEmpty() ? "Make it look good." : custom.trim();
            if (mood.length() > 300) mood = mood.substring(0, 300);
        } else {
            mood = STYLE_HINTS[styleIndex];
        }
        return "You tune a picture filter for a phone game. The image is one frame from the Roblox game "
                + "the player is in, with no filter on it yet. The filter works on the finished picture, "
                + "so it cannot add real reflections or real shadows; approximate the mood with these "
                + "9 sliders, each a whole number from 0 to 100:\n"
                + "1 Sharpen (0 = none)\n"
                + "2 Contrast (50 = unchanged, higher = more)\n"
                + "3 Saturation (50 = unchanged, higher = more colorful)\n"
                + "4 Warmth (50 = unchanged, higher = warmer, lower = cooler)\n"
                + "5 Glow (0 = none, bright parts bloom)\n"
                + "6 Vignette (0 = none, darkens the edges)\n"
                + "7 Brightness (50 = unchanged)\n"
                + "8 Shadows (50 = unchanged, higher = lifts dark areas, lower = deeper shadows)\n"
                + "9 Highlights (50 = unchanged, higher = stronger bright areas, lower = softer)\n\n"
                + "The player wants: " + mood + "\n"
                + "Look at what is really in the picture (indoors or outdoors, bright or dark, the ground "
                + "and surfaces) and choose values that fit it. Keep the game playable and readable. "
                + (current == null ? "" : "The sliders are currently " + java.util.Arrays.toString(current)
                        + " (same order). Change them only as much as the scene needs, so the look stays "
                        + "steady from one update to the next. ")
                + "Answer with only JSON like {\"name\":\"short look name\",\"values\":[0,50,50,50,0,0,50,50,50]} "
                + "with exactly 9 numbers.";
    }

    private static final Pattern VALUES = Pattern.compile("\"values\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern NAME = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*)\"");

    /** Reads Gemini's answer text. Returns null if it doesn't have exactly 9 numbers. Values are kept in safe ranges. */
    static Look parse(String text) {
        if (text == null) return null;
        Matcher m = VALUES.matcher(text);
        if (!m.find()) return null;
        String[] nums = m.group(1).split(",");
        if (nums.length != Presets.COUNT) return null;
        int[] v = new int[Presets.COUNT];
        try {
            for (int i = 0; i < v.length; i++) v[i] = (int) Math.round(Double.parseDouble(nums[i].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
        String name = "AI look";
        Matcher n = NAME.matcher(text);
        if (n.find()) {
            String s = n.group(1).replaceAll("[\\t\\r\\n]+", " ").trim();
            if (!s.isEmpty()) name = s.length() > 24 ? s.substring(0, 24).trim() : s;
        }
        return new Look(name, clamp(v));
    }

    /** "Contrast +12, Glow -8" for the sliders that moved by 2 or more, or "no visible change". */
    static String describeChange(int[] before, int[] after) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(before.length, after.length); i++) {
            int d = after[i] - before[i];
            if (Math.abs(d) < 2) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(Presets.NAMES[i]).append(' ').append(d > 0 ? "+" : "").append(d);
        }
        return sb.length() == 0 ? "no visible change" : sb.toString();
    }

    /** Keeps every slider inside a sensible range so a odd answer can't make the game unreadable. */
    static int[] clamp(int[] v) {
        int[] out = new int[v.length];
        for (int i = 0; i < v.length; i++) out[i] = Math.max(LO[i], Math.min(HI[i], v[i]));
        return out;
    }

    private AiLook() {}
}
