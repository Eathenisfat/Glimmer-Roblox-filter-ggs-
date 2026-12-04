package com.glimmer.filter;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * The Model Context Protocol (MCP) messages Claude sends, as JSON-RPC. Glimmer plays the server:
 * Claude asks what tools exist and calls them. Only plain request/response is supported
 * (no streaming). No Android code, so it can be unit tested.
 */
final class McpProtocol {
    static final String SERVER_NAME = "glimmer";
    private static final List<String> SUPPORTED = Arrays.asList("2025-06-18", "2025-03-26", "2024-11-05");

    /** What the tools actually do. */
    interface Host {
        /** The tool list (each with name, description and inputSchema). */
        JSONArray tools() throws JSONException;

        /**
         * Runs a tool and returns an MCP result like {"content":[...]}.
         * Throw IllegalArgumentException for bad input (shown to Claude as a tool error),
         * NoSuchElementException for an unknown tool.
         */
        JSONObject call(String name, JSONObject arguments) throws Exception;
    }

    /** Short text Claude gets on connecting: how to use the tools well. */
    static final String INSTRUCTIONS =
            "These tools control Glimmer, a picture filter on the user's Android phone while they play Roblox. "
            + "Glimmer only changes the picture shown on the screen; it never touches Roblox itself and you cannot "
            + "control the game. Use glimmer_get_frame to see the game, glimmer_set_look and glimmer_set_effects to "
            + "change the filter, and glimmer_wait_for_change to follow along live: call it again and again, and "
            + "adjust only a little each time so the look stays steady. Ask the user about the mood they want first.";

    /**
     * Handles one HTTP body.
     * @return the JSON to send back, or null when there is nothing to send (notifications)
     */
    static String handle(String body, Host host, String version) {
        Object parsed;
        try {
            parsed = new org.json.JSONTokener(body == null ? "" : body).nextValue();
        } catch (JSONException e) {
            return error(JSONObject.NULL, -32700, "Parse error").toString();
        }
        try {
            if (parsed instanceof JSONArray) { // a batch
                JSONArray in = (JSONArray) parsed, out = new JSONArray();
                for (int i = 0; i < in.length(); i++) {
                    JSONObject r = one(in.optJSONObject(i), host, version);
                    if (r != null) out.put(r);
                }
                return out.length() == 0 ? null : out.toString();
            }
            JSONObject r = one(parsed instanceof JSONObject ? (JSONObject) parsed : null, host, version);
            return r == null ? null : r.toString();
        } catch (JSONException e) {
            return error(JSONObject.NULL, -32603, "Internal error").toString();
        }
    }

    private static JSONObject one(JSONObject req, Host host, String version) throws JSONException {
        if (req == null) return error(JSONObject.NULL, -32600, "Invalid Request");
        boolean notification = !req.has("id");
        Object id = req.opt("id");
        String method = req.optString("method", "");
        if (method.isEmpty()) {
            // A response to something we sent, or garbage. We send nothing, so ignore it.
            return notification ? null : error(id == null ? JSONObject.NULL : id, -32600, "Invalid Request");
        }
        if (notification) return null; // e.g. notifications/initialized
        JSONObject params = req.optJSONObject("params");
        try {
            switch (method) {
                case "initialize": {
                    String asked = params == null ? "" : params.optString("protocolVersion", "");
                    return result(id, new JSONObject()
                            .put("protocolVersion", SUPPORTED.contains(asked) ? asked : SUPPORTED.get(0))
                            .put("capabilities", new JSONObject().put("tools", new JSONObject().put("listChanged", false)))
                            .put("serverInfo", new JSONObject().put("name", SERVER_NAME).put("version", version))
                            .put("instructions", INSTRUCTIONS));
                }
                case "ping":
                    return result(id, new JSONObject());
                case "tools/list":
                    return result(id, new JSONObject().put("tools", host.tools()));
                case "resources/list":
                    return result(id, new JSONObject().put("resources", new JSONArray()));
                case "prompts/list":
                    return result(id, new JSONObject().put("prompts", new JSONArray()));
                case "tools/call": {
                    String name = params == null ? "" : params.optString("name", "");
                    JSONObject args = params == null ? null : params.optJSONObject("arguments");
                    if (name.isEmpty()) return error(id, -32602, "Missing tool name");
                    try {
                        return result(id, host.call(name, args == null ? new JSONObject() : args));
                    } catch (NoSuchElementException e) {
                        return error(id, -32602, "Unknown tool: " + name);
                    } catch (IllegalArgumentException e) {
                        return result(id, toolError(e.getMessage()));
                    } catch (Exception e) {
                        return result(id, toolError("The tool failed: " + e.getClass().getSimpleName()
                                + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")")));
                    }
                }
                default:
                    return error(id, -32601, "Method not found: " + method);
            }
        } catch (JSONException e) {
            return error(id, -32603, "Internal error");
        }
    }

    /** A tool result that says something went wrong (Claude sees the message and can react). */
    static JSONObject toolError(String message) throws JSONException {
        return new JSONObject().put("isError", true)
                .put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", message)));
    }

    /** A normal text result. */
    static JSONObject text(String message) throws JSONException {
        return new JSONObject().put("isError", false)
                .put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", message)));
    }

    private static JSONObject result(Object id, JSONObject result) throws JSONException {
        return new JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result);
    }

    private static JSONObject error(Object id, int code, String message) {
        try {
            return new JSONObject().put("jsonrpc", "2.0").put("id", id)
                    .put("error", new JSONObject().put("code", code).put("message", message));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private McpProtocol() {}
}
