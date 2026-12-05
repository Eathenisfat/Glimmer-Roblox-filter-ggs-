package com.glimmer.filter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * "Remember Wi-Fi networks": lag check results per Wi-Fi network. A network is only ever kept as a
 * salted hash (first 16 hex chars of SHA-256), never its name or address. No Android code.
 */
final class WifiSpots {
    /** Results kept per network. */
    static final int KEEP_RESULTS = 10;
    /** Networks kept (the oldest one is dropped). */
    static final int MAX_SPOTS = 30;

    static final class Spot {
        String hash;
        int[] r = new int[0];   // last results, oldest first; 1 = laggy
        long t;                 // last check time, ms
    }

    /** Scrambled code for a network id: SHA-256 of salt + "|" + id, first 16 hex chars. */
    static String hash(String salt, String id) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((salt + "|" + id).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format(java.util.Locale.US, "%02x", d[i] & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Router id from the gateway address, its prefix length and the DNS servers (order ignored). */
    static String routerId(String gw, int prefix, List<String> dns) {
        List<String> d = new ArrayList<>();
        if (dns != null) for (String s : dns) if (s != null) d.add(s);
        Collections.sort(d);
        return (gw == null ? "" : gw) + "/" + prefix + "|" + String.join(",", d);
    }

    /** Adds one result. Keeps the last KEEP_RESULTS per network and at most MAX_SPOTS networks. */
    static void record(Map<String, Spot> spots, String hash, boolean laggy, long now) {
        Spot s = spots.get(hash);
        if (s == null) {
            s = new Spot();
            s.hash = hash;
            spots.put(hash, s);
        }
        int[] old = s.r == null ? new int[0] : s.r;
        int keep = Math.min(old.length, KEEP_RESULTS - 1);
        int[] r = new int[keep + 1];
        System.arraycopy(old, old.length - keep, r, 0, keep);
        r[keep] = laggy ? 1 : 0;
        s.r = r;
        s.t = now;
        while (spots.size() > MAX_SPOTS) {
            String oldest = null;
            long ot = Long.MAX_VALUE;
            for (Map.Entry<String, Spot> e : spots.entrySet()) {
                if (e.getValue().t < ot) { ot = e.getValue().t; oldest = e.getKey(); }
            }
            if (oldest == null) break;
            spots.remove(oldest);
        }
    }

    /** One line for the lag check result. */
    static String summary(int[] r) {
        int n = r == null ? 0 : r.length;
        if (n <= 1) return "This network: first check here";
        int k = 0;
        for (int x : r) if (x == 1) k++;
        if (k == 0) return "This network: no lag in " + n + " checks";
        return "This network: laggy in " + k + " of " + n + " checks";
    }

    private WifiSpots() {}
}
