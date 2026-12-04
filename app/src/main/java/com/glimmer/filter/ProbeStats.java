package com.glimmer.filter;

import java.util.Arrays;

/** The tries against one target: round-trip times in ms (-1 = no answer). Median, jitter and loss. No Android code. */
final class ProbeStats {
    static final ProbeStats NONE = new ProbeStats(new int[0]);

    private final int[] ok;   // sorted answers
    private final int sent;

    /** @param results one value per try: round-trip ms, or any negative number for "no answer". */
    ProbeStats(int[] results) {
        int n = results == null ? 0 : results.length;
        int good = 0;
        for (int i = 0; i < n; i++) if (results[i] >= 0) good++;
        ok = new int[good];
        int k = 0;
        for (int i = 0; i < n; i++) if (results[i] >= 0) ok[k++] = results[i];
        sent = n;
        // jitter needs the original order, so keep an unsorted copy for it
        order = Arrays.copyOf(ok, ok.length);
        Arrays.sort(ok);
    }

    private final int[] order;

    int sent() { return sent; }

    int answered() { return ok.length; }

    int lost() { return sent - ok.length; }

    /** Share of tries without an answer, 0..1. 0 when nothing was sent. */
    float loss() { return sent == 0 ? 0f : lost() / (float) sent; }

    /** Median round trip in ms, or -1 when nothing answered. */
    int medianMs() {
        int n = ok.length;
        if (n == 0) return -1;
        if (n % 2 == 1) return ok[n / 2];
        return Math.round((ok[n / 2 - 1] + ok[n / 2]) / 2f);
    }

    /** Jitter = average change between two answers in a row, in ms. -1 with fewer than 2 answers. */
    float jitterMs() {
        if (order.length < 2) return -1f;
        long sum = 0;
        for (int i = 1; i < order.length; i++) sum += Math.abs(order[i] - order[i - 1]);
        return sum / (float) (order.length - 1);
    }
}
