package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Starts the real server on a free local port and talks to it like Claude would. */
public class McpServerTest {
    private static final String TOKEN = "test-token-123";
    private McpServer server;
    private final List<String> log = new ArrayList<>();

    @Before public void start() throws Exception {
        McpProtocol.Host host = new McpProtocol.Host() {
            @Override public JSONArray tools() throws org.json.JSONException {
                return new JSONArray().put(new JSONObject().put("name", "ping2").put("description", "d")
                        .put("inputSchema", new JSONObject().put("type", "object")));
            }
            @Override public JSONObject call(String name, JSONObject args) throws Exception {
                return McpProtocol.text("pong");
            }
        };
        server = new McpServer(host, TOKEN, "1.0", log::add);
        server.start(0);
    }

    @After public void stop() { server.stop(); }

    private int[] code = new int[1];

    private String request(String method, String path, String token, String body) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL("http://127.0.0.1:" + server.port() + path).openConnection();
        h.setRequestMethod(method);
        h.setConnectTimeout(3000);
        h.setReadTimeout(5000);
        if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
        if (body != null) {
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            OutputStream o = h.getOutputStream();
            o.write(body.getBytes(StandardCharsets.UTF_8));
            o.close();
        }
        code[0] = h.getResponseCode();
        InputStream in = code[0] >= 400 ? h.getErrorStream() : h.getInputStream();
        String text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        h.disconnect();
        return text;
    }

    @Test public void goodTokenCanListAndCallTools() throws Exception {
        String r = request("POST", "/mcp", TOKEN, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertEquals(200, code[0]);
        assertEquals("ping2", new JSONObject(r).getJSONObject("result").getJSONArray("tools").getJSONObject(0).getString("name"));
        r = request("POST", "/mcp", TOKEN, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"ping2\"}}");
        assertEquals("pong", new JSONObject(r).getJSONObject("result").getJSONArray("content").getJSONObject(0).getString("text"));
    }

    @Test public void notificationsGet202() throws Exception {
        request("POST", "/mcp", TOKEN, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        assertEquals(202, code[0]);
    }

    @Test public void wrongOrMissingTokenIsRefusedAndNothingRuns() throws Exception {
        request("POST", "/mcp", "wrong", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertEquals(401, code[0]);
        request("POST", "/mcp", null, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        assertEquals(401, code[0]);
        request("GET", "/", null, null);
        assertEquals(401, code[0]);
        assertTrue(log.stream().anyMatch(l -> l.contains("refused")));
        assertFalse(log.stream().anyMatch(l -> l.contains(TOKEN)));   // the token is never logged
    }

    @Test public void otherPathsAndMethods() throws Exception {
        request("GET", "/mcp", TOKEN, null);
        assertEquals(405, code[0]);
        request("GET", "/nothing", TOKEN, null);
        assertEquals(404, code[0]);
        request("GET", "/", TOKEN, null);
        assertEquals(200, code[0]);
    }

    @Test public void tooManyWrongTokensLocksItForAWhile() throws Exception {
        for (int i = 0; i < 12; i++) request("GET", "/", "wrong" + i, null);
        assertEquals(429, code[0]);
        request("GET", "/", TOKEN, null);   // even the right token waits
        assertEquals(429, code[0]);
    }

    @Test public void stoppingClosesThePort() throws Exception {
        int port = server.port();
        assertTrue(server.isRunning());
        server.stop();
        assertFalse(server.isRunning());
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 500);
            org.junit.Assert.fail("the port should be closed");
        } catch (java.io.IOException expected) {
            // good
        }
    }
}
