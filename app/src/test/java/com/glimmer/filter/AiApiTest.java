package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class AiApiTest {
    private static final byte[] IMG = {1, 2, 3}; // base64 "AQID"
    private static final String LOOK = "{\"name\":\"A\",\"values\":[0,50,50,50,0,0,50,50,50]}";

    @Test public void geminiRequest() throws Exception {
        AiApi.Request r = AiApi.build(AiApi.GEMINI, " gem-model ", "KEY", "", "hello", IMG);
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gem-model:generateContent", r.url);
        assertEquals("KEY", r.headers.get("x-goog-api-key"));
        assertFalse(r.url.contains("KEY")); // never in the address
        JSONArray parts = new JSONObject(r.body).getJSONArray("contents").getJSONObject(0).getJSONArray("parts");
        assertEquals("hello", parts.getJSONObject(0).getString("text"));
        assertEquals("AQID", parts.getJSONObject(1).getJSONObject("inline_data").getString("data"));
        assertEquals("application/json",
                new JSONObject(r.body).getJSONObject("generationConfig").getString("responseMimeType"));
    }

    @Test public void openAiRequest() throws Exception {
        AiApi.Request r = AiApi.build(AiApi.OPENAI, "gpt-x", "KEY", "", "hello", IMG);
        assertEquals("https://api.openai.com/v1/chat/completions", r.url);
        assertEquals("Bearer KEY", r.headers.get("Authorization"));
        JSONObject o = new JSONObject(r.body);
        assertEquals("gpt-x", o.getString("model"));
        assertEquals("json_object", o.getJSONObject("response_format").getString("type"));
        JSONArray content = o.getJSONArray("messages").getJSONObject(0).getJSONArray("content");
        assertEquals("text", content.getJSONObject(0).getString("type"));
        assertEquals("data:image/jpeg;base64,AQID",
                content.getJSONObject(1).getJSONObject("image_url").getString("url"));
    }

    @Test public void claudeRequest() throws Exception {
        AiApi.Request r = AiApi.build(AiApi.CLAUDE, "claude-x", "KEY", "", "hello", IMG);
        assertEquals("https://api.anthropic.com/v1/messages", r.url);
        assertEquals("KEY", r.headers.get("x-api-key"));
        assertEquals("2023-06-01", r.headers.get("anthropic-version"));
        JSONObject o = new JSONObject(r.body);
        assertTrue(o.getInt("max_tokens") > 0);
        JSONArray content = o.getJSONArray("messages").getJSONObject(0).getJSONArray("content");
        JSONObject img = content.getJSONObject(0);
        assertEquals("image", img.getString("type"));
        assertEquals("image/jpeg", img.getJSONObject("source").getString("media_type"));
        assertEquals("AQID", img.getJSONObject("source").getString("data"));
        assertEquals("hello", content.getJSONObject(1).getString("text"));
    }

    @Test public void ollamaRequestUsesYourAddressAndNoKey() throws Exception {
        AiApi.Request r = AiApi.build(AiApi.OLLAMA, "llava", "", "192.168.1.5:11434/", "hello", IMG);
        assertEquals("http://192.168.1.5:11434/api/chat", r.url);
        assertNull(r.headers.get("Authorization"));
        JSONObject o = new JSONObject(r.body);
        assertFalse(o.getBoolean("stream"));
        assertEquals("json", o.getString("format"));
        assertEquals("AQID", o.getJSONArray("messages").getJSONObject(0).getJSONArray("images").getString(0));
    }

    @Test public void textOnlyRequestsHaveNoPicture() throws Exception {
        for (int p = 0; p < AiApi.NAMES.length; p++) {
            AiApi.Request r = AiApi.build(p, "m", "K", "pc:11434", "ping", null);
            assertFalse("provider " + p, r.body.contains("AQID") || r.body.contains("base64"));
        }
    }

    @Test public void ollamaAddressTidying() {
        assertEquals("http://pc:11434", AiApi.ollamaBase("pc:11434"));
        assertEquals("http://pc:11434", AiApi.ollamaBase("  http://pc:11434// "));
        assertEquals("https://x.example", AiApi.ollamaBase("https://x.example/"));
        assertNull(AiApi.ollamaBase("  "));
        assertNull(AiApi.ollamaBase(null));
    }

    @Test public void onlyOllamaNeedsNoKey() {
        assertTrue(AiApi.needsKey(AiApi.GEMINI));
        assertTrue(AiApi.needsKey(AiApi.OPENAI));
        assertTrue(AiApi.needsKey(AiApi.CLAUDE));
        assertFalse(AiApi.needsKey(AiApi.OLLAMA));
        assertEquals(AiApi.NAMES.length, AiApi.DEFAULT_MODEL.length);
        assertEquals(AiApi.NAMES.length, AiApi.KEY_WHERE.length);
    }

    private static String q(String s) { return JSONObject.quote(s); }

    @Test public void readsEachProvidersAnswer() {
        String gemini = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + q(LOOK) + "}]}}]}";
        String openai = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":" + q(LOOK) + "}}]}";
        String claude = "{\"content\":[{\"type\":\"text\",\"text\":" + q(LOOK) + "}]}";
        String ollama = "{\"message\":{\"role\":\"assistant\",\"content\":" + q(LOOK) + "},\"done\":true}";
        String[] replies = {gemini, openai, claude, ollama};
        for (int p = 0; p < replies.length; p++) {
            String text = AiApi.answerText(p, replies[p]);
            assertNotNull("provider " + p, text);
            AiLook.Look look = AiLook.parse(text); // the whole chain works on a realistic reply
            assertNotNull("provider " + p, look);
            assertEquals("A", look.name);
        }
    }

    @Test public void blockedEmptyOrBrokenRepliesGiveNull() {
        for (int p = 0; p < AiApi.NAMES.length; p++) {
            assertNull(AiApi.answerText(p, null));
            assertNull(AiApi.answerText(p, "not json"));
            assertNull(AiApi.answerText(p, "{}"));
        }
        assertNull(AiApi.answerText(AiApi.GEMINI, "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));
        assertNull(AiApi.answerText(AiApi.OPENAI, "{\"choices\":[]}"));
        assertNull(AiApi.answerText(AiApi.CLAUDE, "{\"content\":[]}"));
        assertNull(AiApi.answerText(AiApi.OLLAMA, "{\"message\":{\"content\":\"  \"}}"));
    }

    @Test public void failureMessagesAreHelpfulAndNeverShowSecrets() {
        AiApi.Reply r = new AiApi.Reply();
        for (int p = 0; p < AiApi.NAMES.length; p++) {
            for (int code : new int[]{0, 400, 401, 403, 404, 429, 500, 503, 418}) {
                r.code = code;
                r.body = "secret-key-123 http://192.168.1.5";
                String msg = AiApi.explainFailure(p, r);
                assertFalse(msg.isEmpty());
                assertFalse(msg.contains("secret-key-123"));
                assertFalse(msg.contains("192.168.1.5"));
            }
        }
        r.code = 0;
        assertTrue(AiApi.explainFailure(AiApi.OLLAMA, r).contains("Ollama"));
        r.code = 429;
        assertTrue(AiApi.explainFailure(AiApi.OPENAI, r).contains("credit"));
    }
}
