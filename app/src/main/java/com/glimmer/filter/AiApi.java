package com.glimmer.filter;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Talks to the AI service the player picked, with their own key: Gemini (Google), ChatGPT
 * (OpenAI), Claude (Anthropic), or Ollama running on their own computer. The key goes in a
 * request header, never in the address, and is never logged. No Android classes, so the request
 * and answer handling can be unit tested.
 */
final class AiApi {
    static final int GEMINI = 0, OPENAI = 1, CLAUDE = 2, OLLAMA = 3;
    static final String[] NAMES = {
            "Gemini (Google)", "ChatGPT (OpenAI)", "Claude (Anthropic)", "Ollama (your own computer)"};
    /** Models that can look at pictures. The player can change them. */
    static final String[] DEFAULT_MODEL = {"gemini-flash-latest", "gpt-4o-mini", "claude-haiku-5-5", "llava"};
    /** Where to get a key. */
    static final String[] KEY_WHERE = {
            "aistudio.google.com/apikey", "platform.openai.com/api-keys",
            "console.anthropic.com (API keys)", "no key needed"};

    /** Ollama is the only one that needs no key (it needs the address of your computer instead). */
    static boolean needsKey(int provider) {
        return provider != OLLAMA;
    }

    /** One web request, ready to send. */
    static final class Request {
        String url;
        final Map<String, String> headers = new LinkedHashMap<>();
        String body;
    }

    static final class Reply {
        int code;          // HTTP status, or 0 if the phone couldn't connect
        String body;       // the server's answer, if any
    }

    /** "192.168.1.5:11434" or "http://pc:11434/" -> "http://192.168.1.5:11434". Null if blank. */
    static String ollamaBase(String typed) {
        if (typed == null) return null;
        String s = typed.trim();
        if (s.isEmpty()) return null;
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://" + s;
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /**
     * Builds the request for a provider. {@code jpeg} may be null for a text-only test.
     * @param ollamaUrl only used for Ollama
     */
    static Request build(int provider, String model, String key, String ollamaUrl, String prompt, byte[] jpeg)
            throws JSONException {
        String b64 = jpeg == null ? null : Base64.getEncoder().encodeToString(jpeg);
        model = model == null ? "" : model.trim();
        Request r = new Request();
        r.headers.put("Content-Type", "application/json");
        switch (provider) {
            case OPENAI: {
                r.url = "https://api.openai.com/v1/chat/completions";
                r.headers.put("Authorization", "Bearer " + key);
                JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", prompt));
                if (b64 != null) {
                    content.put(new JSONObject().put("type", "image_url").put("image_url",
                            new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
                }
                r.body = new JSONObject().put("model", model)
                        .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", content)))
                        .put("response_format", new JSONObject().put("type", "json_object"))
                        .toString();
                break;
            }
            case CLAUDE: {
                r.url = "https://api.anthropic.com/v1/messages";
                r.headers.put("x-api-key", key);
                r.headers.put("anthropic-version", "2023-06-01");
                JSONArray content = new JSONArray();
                if (b64 != null) {
                    content.put(new JSONObject().put("type", "image").put("source", new JSONObject()
                            .put("type", "base64").put("media_type", "image/jpeg").put("data", b64)));
                }
                content.put(new JSONObject().put("type", "text").put("text", prompt));
                r.body = new JSONObject().put("model", model).put("max_tokens", 300)
                        .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", content)))
                        .toString();
                break;
            }
            case OLLAMA: {
                String base = ollamaBase(ollamaUrl);
                r.url = (base == null ? "" : base) + "/api/chat";
                JSONObject msg = new JSONObject().put("role", "user").put("content", prompt);
                if (b64 != null) msg.put("images", new JSONArray().put(b64));
                r.body = new JSONObject().put("model", model).put("stream", false).put("format", "json")
                        .put("messages", new JSONArray().put(msg)).toString();
                break;
            }
            default: { // GEMINI
                r.url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
                r.headers.put("x-goog-api-key", key);
                JSONArray parts = new JSONArray().put(new JSONObject().put("text", prompt));
                if (b64 != null) {
                    parts.put(new JSONObject().put("inline_data",
                            new JSONObject().put("mime_type", "image/jpeg").put("data", b64)));
                }
                r.body = new JSONObject()
                        .put("contents", new JSONArray().put(new JSONObject().put("parts", parts)))
                        .put("generationConfig", new JSONObject()
                                .put("responseMimeType", "application/json").put("temperature", 0.4))
                        .toString();
            }
        }
        return r;
    }

    /** The answer text from a reply, or null if there is none (blocked, empty or not JSON). */
    static String answerText(int provider, String json) {
        if (json == null) return null;
        try {
            JSONObject o = new JSONObject(json);
            String s;
            switch (provider) {
                case OPENAI: {
                    JSONArray ch = o.optJSONArray("choices");
                    if (ch == null || ch.length() == 0) return null;
                    JSONObject m = ch.getJSONObject(0).optJSONObject("message");
                    s = m == null ? null : m.optString("content", null);
                    break;
                }
                case CLAUDE: {
                    JSONArray c = o.optJSONArray("content");
                    if (c == null) return null;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < c.length(); i++) sb.append(c.getJSONObject(i).optString("text", ""));
                    s = sb.toString();
                    break;
                }
                case OLLAMA: {
                    JSONObject m = o.optJSONObject("message");
                    s = m == null ? null : m.optString("content", null);
                    break;
                }
                default: { // GEMINI
                    JSONArray cands = o.optJSONArray("candidates");
                    if (cands == null || cands.length() == 0) return null;
                    JSONObject content = cands.getJSONObject(0).optJSONObject("content");
                    JSONArray parts = content == null ? null : content.optJSONArray("parts");
                    if (parts == null) return null;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
                    s = sb.toString();
                }
            }
            if (s == null) return null;
            s = s.trim();
            return s.isEmpty() ? null : s;
        } catch (JSONException e) {
            return null;
        }
    }

    /** A short, kind explanation for a failed call. Never includes the key or the address. */
    static String explainFailure(int provider, Reply r) {
        String who = NAMES[provider];
        if (r.code == 0) {
            return provider == OLLAMA
                    ? "Couldn't reach Ollama. Is it running, on the same Wi-Fi, and is the address right?"
                    : "Couldn't reach " + who + ". Is your internet on?";
        }
        if (r.code == 401 || r.code == 403) return who + " refused the key (" + r.code + "). Check the key.";
        if (r.code == 400) return who + " refused the request (400). Check the model name and the key.";
        if (r.code == 404) return who + " doesn't know that model name. Check the model in AI look setup.";
        if (r.code == 429) return who + " says you're over its limit or out of credit. Try again later.";
        if (r.code >= 500) return who + " is having problems (" + r.code + "). Try again later.";
        return who + " answered with error " + r.code + ".";
    }

    /** Sends the request. Blocks; call it off the main thread. */
    static Reply call(int provider, Request req) {
        Reply r = new Reply();
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(req.url).openConnection();
            h.setRequestMethod("POST");
            h.setConnectTimeout(10_000);
            // A model on your own computer can be slow, especially the first time.
            h.setReadTimeout(provider == OLLAMA ? 120_000 : 40_000);
            h.setDoOutput(true);
            for (Map.Entry<String, String> e : req.headers.entrySet()) h.setRequestProperty(e.getKey(), e.getValue());
            h.getOutputStream().write(req.body.getBytes(StandardCharsets.UTF_8));
            r.code = h.getResponseCode();
            InputStream in = r.code >= 400 ? h.getErrorStream() : h.getInputStream();
            r.body = in == null ? "" : read(in);
        } catch (Exception e) {
            r.code = 0; // (the message is not logged: it could contain the address)
        } finally {
            if (h != null) h.disconnect();
        }
        return r;
    }

    private static String read(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n, total = 0;
        while ((n = in.read(buf)) > 0 && (total += n) < 500_000) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private AiApi() {}
}
