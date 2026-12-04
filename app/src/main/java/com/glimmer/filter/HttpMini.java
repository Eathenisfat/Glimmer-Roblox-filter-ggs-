package com.glimmer.filter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Just enough HTTP/1.1 for the Claude connection: read one request, write one response. No Android code. */
final class HttpMini {
    static final int MAX_HEADER = 16 * 1024;

    static final class Request {
        String method = "", path = "";
        final Map<String, String> headers = new HashMap<>(); // names in lower case
        byte[] body = new byte[0];

        String header(String name) { return headers.get(name.toLowerCase(java.util.Locale.US)); }
        String bodyText() { return new String(body, StandardCharsets.UTF_8); }

        /** The token from "Authorization: Bearer ..." or "X-Glimmer-Token: ...", or null. */
        String token() {
            String a = header("authorization");
            if (a != null && a.regionMatches(true, 0, "Bearer ", 0, 7)) return a.substring(7).trim();
            String t = header("x-glimmer-token");
            return t == null ? null : t.trim();
        }
    }

    static final class BadRequest extends IOException {
        final int status;
        BadRequest(int status, String message) { super(message); this.status = status; }
    }

    /** Reads one request. Throws BadRequest for things that are malformed or too big. */
    static Request parse(InputStream in, int maxBody) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int state = 0; // how many bytes of \r\n\r\n we have seen in a row
        int b;
        while (state < 4) {
            b = in.read();
            if (b < 0) throw new BadRequest(400, "connection closed");
            head.write(b);
            if (head.size() > MAX_HEADER) throw new BadRequest(431, "headers too big");
            boolean match = (state % 2 == 0) ? b == '\r' : b == '\n';
            state = match ? state + 1 : (b == '\r' ? 1 : 0);
        }
        String[] lines = new String(head.toByteArray(), StandardCharsets.ISO_8859_1).split("\r\n");
        String[] first = lines[0].split(" ");
        if (first.length < 2) throw new BadRequest(400, "bad request line");
        Request r = new Request();
        r.method = first[0].toUpperCase(java.util.Locale.US);
        r.path = first[1];
        int q = r.path.indexOf('?');
        if (q >= 0) r.path = r.path.substring(0, q);
        for (int i = 1; i < lines.length; i++) {
            int c = lines[i].indexOf(':');
            if (c <= 0) continue;
            r.headers.put(lines[i].substring(0, c).trim().toLowerCase(java.util.Locale.US), lines[i].substring(c + 1).trim());
        }
        String te = r.header("transfer-encoding");
        if (te != null && te.toLowerCase(java.util.Locale.US).contains("chunked")) {
            // A tunnel or proxy may send the body in chunks with no Content-Length.
            r.body = readChunked(in, maxBody);
            return r;
        }
        String cl = r.header("content-length");
        if (cl != null) {
            int n;
            try { n = Integer.parseInt(cl); } catch (NumberFormatException e) { throw new BadRequest(400, "bad length"); }
            if (n < 0) throw new BadRequest(400, "bad length");
            if (n > maxBody) throw new BadRequest(413, "body too big");
            byte[] body = new byte[n];
            int got = 0;
            while (got < n) {
                int k = in.read(body, got, n - got);
                if (k < 0) throw new BadRequest(400, "body cut short");
                got += k;
            }
            r.body = body;
        }
        return r;
    }

    /** One line (up to the line break), without the line break. */
    private static String readLine(InputStream in, int max) throws IOException {
        StringBuilder sb = new StringBuilder();
        while (true) {
            int b = in.read();
            if (b < 0) throw new BadRequest(400, "connection closed");
            if (b == '\n') break;
            if (b != '\r') sb.append((char) b);
            if (sb.length() > max) throw new BadRequest(400, "line too long");
        }
        return sb.toString();
    }

    /** Reads a body sent as chunks: hex size, data, ..., a zero-size chunk, then optional trailers. */
    private static byte[] readChunked(InputStream in, int maxBody) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readLine(in, 64);
            int semi = sizeLine.indexOf(';');           // chunk extensions are ignored
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi);
            int size;
            try { size = Integer.parseInt(sizeLine.trim(), 16); } catch (NumberFormatException e) { throw new BadRequest(400, "bad chunk size"); }
            if (size < 0) throw new BadRequest(400, "bad chunk size");
            if (size == 0) break;
            if ((long) out.size() + size > maxBody) throw new BadRequest(413, "body too big");
            byte[] chunk = new byte[size];
            int got = 0;
            while (got < size) {
                int k = in.read(chunk, got, size - got);
                if (k < 0) throw new BadRequest(400, "body cut short");
                got += k;
            }
            out.write(chunk);
            readLine(in, 8);                            // the line break after the data
        }
        while (!readLine(in, 8192).isEmpty()) { /* skip trailer lines */ }
        return out.toByteArray();
    }

    /** A complete response (status line, headers and body) that closes the connection afterwards. */
    static byte[] response(int status, String contentType, String body, String... extraHeaders) {
        byte[] data = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n");
        if (data.length > 0 || status != 202) sb.append("Content-Type: ").append(contentType).append("\r\n");
        sb.append("Content-Length: ").append(data.length).append("\r\n");
        sb.append("Connection: close\r\n");
        for (String h : extraHeaders) sb.append(h).append("\r\n");
        sb.append("\r\n");
        byte[] head = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
        byte[] all = new byte[head.length + data.length];
        System.arraycopy(head, 0, all, 0, head.length);
        System.arraycopy(data, 0, all, head.length, data.length);
        return all;
    }

    private static String reason(int s) {
        switch (s) {
            case 200: return "OK";
            case 202: return "Accepted";
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            case 413: return "Payload Too Large";
            case 429: return "Too Many Requests";
            case 431: return "Request Header Fields Too Large";
            case 503: return "Service Unavailable";
            default: return "Error";
        }
    }

    private HttpMini() {}
}
