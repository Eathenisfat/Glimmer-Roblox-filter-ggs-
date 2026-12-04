package com.glimmer.filter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A tiny web server that lets Claude use the Glimmer tools (see McpProtocol). It only answers
 * requests that carry the right token. It is started and stopped by the user, never on its own.
 * No Android classes, so it can be tested with a real connection on a computer.
 */
final class McpServer {
    private static final int MAX_BODY = 64 * 1024;
    private static final int MAX_CONNECTIONS = 4;
    private static final int READ_TIMEOUT_MS = 60_000;
    private static final int MAX_BAD_TRIES = 10;
    private static final long BAD_TRIES_WINDOW_MS = 60_000;

    private final McpProtocol.Host host;
    private final String token;
    private final String version;
    private final Consumer<String> log;
    private ServerSocket server;
    private ExecutorService pool;
    private final AtomicInteger active = new AtomicInteger();

    // Guessing protection: too many wrong tokens in a minute and we stop answering for a minute.
    private long windowStart;
    private int badTries;

    McpServer(McpProtocol.Host host, String token, String version, Consumer<String> log) {
        this.host = host;
        this.token = token;
        this.version = version;
        this.log = log;
    }

    /** Starts listening. Port 0 picks a free one (for tests). */
    synchronized void start(int port) throws IOException {
        if (server != null) return;
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new java.net.InetSocketAddress((InetAddress) null, port)); // all network interfaces
        server = s;
        pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "glimmer-mcp");
            t.setDaemon(true);
            return t;
        });
        Thread t = new Thread(this::acceptLoop, "glimmer-mcp-accept");
        t.setDaemon(true);
        t.start();
        log.accept("MCP server started");
    }

    synchronized int port() {
        return server == null ? -1 : server.getLocalPort();
    }

    synchronized boolean isRunning() {
        return server != null;
    }

    synchronized void stop() {
        if (server == null) return;
        try { server.close(); } catch (IOException ignored) { }
        server = null;
        if (pool != null) pool.shutdownNow();
        pool = null;
        log.accept("MCP server stopped");
    }

    private void acceptLoop() {
        while (true) {
            ServerSocket s;
            ExecutorService p;
            synchronized (this) { s = server; p = pool; }
            if (s == null || p == null) return;
            try {
                final Socket c = s.accept();
                if (active.get() >= MAX_CONNECTIONS) {
                    reply(c, HttpMini.response(503, "text/plain", "Busy"));
                    continue;
                }
                active.incrementAndGet();
                p.execute(() -> {
                    try { serve(c); } finally { active.decrementAndGet(); }
                });
            } catch (IOException e) {
                return; // closed
            } catch (RuntimeException e) {
                return; // pool shut down
            }
        }
    }

    private synchronized boolean blocked() {
        long now = System.currentTimeMillis();
        if (now - windowStart > BAD_TRIES_WINDOW_MS) { windowStart = now; badTries = 0; }
        return badTries >= MAX_BAD_TRIES;
    }

    private synchronized void noteBadTry() {
        long now = System.currentTimeMillis();
        if (now - windowStart > BAD_TRIES_WINDOW_MS) { windowStart = now; badTries = 0; }
        badTries++;
    }

    private void serve(Socket c) {
        try {
            c.setSoTimeout(READ_TIMEOUT_MS);
            InputStream in = c.getInputStream();
            byte[] out;
            try {
                out = handle(HttpMini.parse(in, MAX_BODY));
            } catch (HttpMini.BadRequest e) {
                out = HttpMini.response(e.status, "text/plain", e.getMessage());
            }
            reply(c, out);
        } catch (IOException ignored) {
            // the client went away
        } finally {
            try { c.close(); } catch (IOException ignored) { }
        }
    }

    /** Turns one request into one response, and notes it in the log (never the token or the contents). */
    byte[] handle(HttpMini.Request r) {
        byte[] out = handleInner(r);
        String ua = r.header("user-agent");
        log.accept("MCP: " + r.method + " " + r.path + " -> " + statusOf(out) + " (" + r.body.length + " bytes in"
                + (r.header("transfer-encoding") != null ? ", chunked" : "") + ")"
                + (ua == null ? "" : ", from " + ua.replaceAll("[^A-Za-z0-9 ._/()-]", "?").substring(0, Math.min(40, ua.length()))));
        return out;
    }

    private static String statusOf(byte[] response) {
        String head = new String(response, 0, Math.min(response.length, 20), java.nio.charset.StandardCharsets.ISO_8859_1);
        String[] p = head.split(" ");
        return p.length > 1 ? p[1] : "?";
    }

    private byte[] handleInner(HttpMini.Request r) {
        if (blocked()) return HttpMini.response(429, "text/plain", "Too many wrong tokens. Wait a minute.");
        if (!McpAuth.matches(r.token(), token)) {
            noteBadTry();
            return HttpMini.response(401, "text/plain", "Missing or wrong token", "WWW-Authenticate: Bearer");
        }
        boolean mcp = r.path.equals("/mcp") || r.path.equals("/mcp/");
        if (mcp && r.method.equals("POST")) {
            String body = McpProtocol.handle(r.bodyText(), host, version);
            return body == null ? HttpMini.response(202, "application/json", "")
                    : HttpMini.response(200, "application/json", body);
        }
        if (mcp && r.method.equals("GET")) return HttpMini.response(405, "text/plain", "Use POST", "Allow: POST, DELETE");
        if (mcp && r.method.equals("DELETE")) return HttpMini.response(200, "text/plain", "Bye");
        if (r.path.equals("/") && r.method.equals("GET")) {
            return HttpMini.response(200, "text/plain", "Glimmer connection is on. MCP address: /mcp");
        }
        return HttpMini.response(404, "text/plain", "Not found");
    }

    private static void reply(Socket c, byte[] data) {
        try {
            OutputStream o = c.getOutputStream();
            o.write(data);
            o.flush();
        } catch (IOException ignored) {
        } finally {
            try { c.close(); } catch (IOException ignored) { }
        }
    }
}
