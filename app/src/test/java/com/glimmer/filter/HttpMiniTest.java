package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class HttpMiniTest {

    private static HttpMini.Request parse(String raw, int max) throws Exception {
        return HttpMini.parse(new ByteArrayInputStream(raw.getBytes(StandardCharsets.ISO_8859_1)), max);
    }

    @Test public void readsARequestWithABody() throws Exception {
        String body = "{\"a\":1}";
        HttpMini.Request r = parse("POST /mcp?x=1 HTTP/1.1\r\nHost: phone\r\nContent-Length: " + body.length()
                + "\r\nAuthorization: Bearer tok123\r\n\r\n" + body, 1000);
        assertEquals("POST", r.method);
        assertEquals("/mcp", r.path);           // the ?x=1 part is dropped
        assertEquals(body, r.bodyText());
        assertEquals("phone", r.header("HOST")); // header names don't care about case
        assertEquals("tok123", r.token());
    }

    @Test public void readsARequestWithoutABody() throws Exception {
        HttpMini.Request r = parse("GET / HTTP/1.1\r\nHost: x\r\n\r\n", 1000);
        assertEquals("GET", r.method);
        assertEquals(0, r.body.length);
        assertNull(r.token());
    }

    @Test public void tokenCanComeFromEitherHeader() throws Exception {
        assertEquals("abc", parse("GET / HTTP/1.1\r\nauthorization: bearer abc\r\n\r\n", 10).token());
        assertEquals("def", parse("GET / HTTP/1.1\r\nX-Glimmer-Token: def\r\n\r\n", 10).token());
        assertNull(parse("GET / HTTP/1.1\r\nAuthorization: Basic abc\r\n\r\n", 10).token());
    }

    @Test public void tooBigBodiesAreRefusedBeforeReading() throws Exception {
        try {
            parse("POST /mcp HTTP/1.1\r\nContent-Length: 5000\r\n\r\nx", 100);
            fail();
        } catch (HttpMini.BadRequest e) {
            assertEquals(413, e.status);
        }
    }

    @Test public void brokenRequestsAreRefused() throws Exception {
        for (String bad : new String[]{"", "GARBAGE\r\n\r\n", "POST / HTTP/1.1\r\nContent-Length: abc\r\n\r\n",
                "POST / HTTP/1.1\r\nContent-Length: -1\r\n\r\n", "POST / HTTP/1.1\r\nContent-Length: 10\r\n\r\nabc"}) {
            try {
                parse(bad, 1000);
                fail("should refuse: " + bad);
            } catch (HttpMini.BadRequest e) {
                assertTrue(e.status >= 400);
            }
        }
    }

    @Test public void hugeHeadersAreRefused() throws Exception {
        StringBuilder sb = new StringBuilder("GET / HTTP/1.1\r\n");
        for (int i = 0; i < 2000; i++) sb.append("X-Pad").append(i).append(": aaaaaaaaaaaa\r\n");
        sb.append("\r\n");
        try {
            parse(sb.toString(), 1000);
            fail();
        } catch (HttpMini.BadRequest e) {
            assertEquals(431, e.status);
        }
    }

    @Test public void responsesAreWellFormed() {
        String s = new String(HttpMini.response(200, "application/json", "{}", "X-A: b"), StandardCharsets.UTF_8);
        assertTrue(s.startsWith("HTTP/1.1 200 OK\r\n"));
        assertTrue(s.contains("Content-Length: 2\r\n"));
        assertTrue(s.contains("Connection: close\r\n"));
        assertTrue(s.contains("X-A: b\r\n"));
        assertTrue(s.endsWith("\r\n\r\n{}"));
        String accepted = new String(HttpMini.response(202, "application/json", ""), StandardCharsets.UTF_8);
        assertTrue(accepted.startsWith("HTTP/1.1 202 Accepted"));
        assertTrue(accepted.contains("Content-Length: 0"));
    }
}
