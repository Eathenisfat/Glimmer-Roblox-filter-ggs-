package com.glimmer.filter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** The password (token) that Claude must send to use the Glimmer tools. No Android code. */
final class McpAuth {
    private static final SecureRandom RANDOM = new SecureRandom();

    /** A new random token: 32 letters and digits (192 bits), safe to type into a header. */
    static String newToken() {
        byte[] b = new byte[24];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Compares without leaking how much matched. */
    static boolean matches(String given, String expected) {
        if (given == null || expected == null || expected.isEmpty()) return false;
        return MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }

    private McpAuth() {}
}
