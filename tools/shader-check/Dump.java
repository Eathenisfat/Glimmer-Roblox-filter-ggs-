package com.glimmer.filter;

import java.util.Base64;

/** Prints the real color-look images and color-blind matrices as JSON, so check.js tests the same numbers the app uses. */
public class Dump {
    public static void main(String[] a) {
        StringBuilder sb = new StringBuilder("{\"luts\":[");
        for (int i = 0; i < LutBuilder.COUNT; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(Base64.getEncoder().encodeToString(LutBuilder.build(i))).append('"');
        }
        sb.append("],\"cb\":[");
        for (int m = 0; m <= 3; m++) {
            if (m > 0) sb.append(',');
            float[] g = ColorBlind.glMatrix(m, 1f);
            sb.append('[');
            for (int i = 0; i < 9; i++) sb.append(i > 0 ? "," : "").append(g[i]);
            sb.append(']');
        }
        sb.append("],\"lutNames\":[");
        for (int i = 0; i < LutBuilder.COUNT; i++) sb.append(i > 0 ? "," : "").append('"').append(LutBuilder.NAMES[i]).append('"');
        sb.append("]}");
        System.out.println(sb);
    }
}
