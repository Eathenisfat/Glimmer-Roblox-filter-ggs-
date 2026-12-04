package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.NoSuchElementException;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class McpProtocolTest {

    /** A stand-in for the real tools. */
    private static final McpProtocol.Host HOST = new McpProtocol.Host() {
        @Override public JSONArray tools() throws org.json.JSONException {
            return new JSONArray().put(new JSONObject().put("name", "echo").put("description", "d")
                    .put("inputSchema", new JSONObject().put("type", "object")));
        }
        @Override public JSONObject call(String name, JSONObject args) throws Exception {
            switch (name) {
                case "echo": return McpProtocol.text("hi " + args.optString("who", "nobody"));
                case "bad": throw new IllegalArgumentException("that value is wrong");
                case "boom": throw new IllegalStateException("kaboom");
                default: throw new NoSuchElementException(name);
            }
        }
    };

    private static JSONObject run(String body) throws Exception {
        return new JSONObject(McpProtocol.handle(body, HOST, "9.9"));
    }

    @Test public void initializeAnswersWithTheClientsVersionAndToolsCapability() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-03-26\"}}");
        JSONObject res = r.getJSONObject("result");
        assertEquals("2025-03-26", res.getString("protocolVersion"));
        assertEquals("glimmer", res.getJSONObject("serverInfo").getString("name"));
        assertEquals("9.9", res.getJSONObject("serverInfo").getString("version"));
        assertTrue(res.getJSONObject("capabilities").has("tools"));
        assertTrue(res.getString("instructions").contains("never touches Roblox"));
        assertEquals(1, r.getInt("id"));
    }

    @Test public void unknownVersionGetsOurNewest() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"1999-01-01\"}}");
        assertEquals("2025-06-18", r.getJSONObject("result").getString("protocolVersion"));
    }

    @Test public void notificationsGetNoAnswer() {
        assertNull(McpProtocol.handle("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", HOST, "1"));
    }

    @Test public void listsTools() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"tools/list\"}");
        assertEquals("a", r.getString("id"));   // string ids are echoed back as they came
        assertEquals("echo", r.getJSONObject("result").getJSONArray("tools").getJSONObject(0).getString("name"));
    }

    @Test public void callsATool() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"who\":\"Claude\"}}}");
        JSONObject res = r.getJSONObject("result");
        assertFalse(res.getBoolean("isError"));
        assertEquals("hi Claude", res.getJSONArray("content").getJSONObject(0).getString("text"));
    }

    @Test public void missingArgumentsAreFine() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\"}}");
        assertEquals("hi nobody", r.getJSONObject("result").getJSONArray("content").getJSONObject(0).getString("text"));
    }

    @Test public void badInputIsAToolErrorClaudeCanReadAndFix() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"bad\"}}");
        JSONObject res = r.getJSONObject("result");
        assertTrue(res.getBoolean("isError"));
        assertEquals("that value is wrong", res.getJSONArray("content").getJSONObject(0).getString("text"));
    }

    @Test public void aCrashingToolDoesNotBreakTheServer() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"boom\"}}");
        assertTrue(r.getJSONObject("result").getBoolean("isError"));
    }

    @Test public void unknownToolsAndMethodsAreErrors() throws Exception {
        JSONObject r = run("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\",\"params\":{\"name\":\"nope\"}}");
        assertEquals(-32602, r.getJSONObject("error").getInt("code"));
        r = run("{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"does/not/exist\"}");
        assertEquals(-32601, r.getJSONObject("error").getInt("code"));
        r = run("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\",\"params\":{}}");
        assertEquals(-32602, r.getJSONObject("error").getInt("code"));
    }

    @Test public void garbageGivesAParseError() throws Exception {
        JSONObject r = new JSONObject(McpProtocol.handle("{not json", HOST, "1"));
        assertEquals(-32700, r.getJSONObject("error").getInt("code"));
        r = new JSONObject(McpProtocol.handle("42", HOST, "1"));
        assertEquals(-32600, r.getJSONObject("error").getInt("code"));
    }

    @Test public void batchesAreAnsweredTogether() throws Exception {
        String out = McpProtocol.handle("[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"},"
                + "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}]", HOST, "1");
        JSONArray a = new JSONArray(out);
        assertEquals(1, a.length());   // the notification gets no answer
        assertEquals(1, a.getJSONObject(0).getInt("id"));
    }

    @Test public void probesForOtherFeaturesGetEmptyLists() throws Exception {
        assertEquals(0, run("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"resources/list\"}")
                .getJSONObject("result").getJSONArray("resources").length());
        assertEquals(0, run("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"prompts/list\"}")
                .getJSONObject("result").getJSONArray("prompts").length());
    }
}
