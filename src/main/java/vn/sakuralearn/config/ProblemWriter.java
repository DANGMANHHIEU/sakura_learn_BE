package vn.sakuralearn.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Ghi RFC 7807 từ tầng filter (nơi không có HttpMessageConverter). */
public final class ProblemWriter {
    private ProblemWriter() {}

    public static void write(HttpServletRequest req, HttpServletResponse res, int status, String code, String message)
            throws IOException {
        write(req, res, status, code, message, null);
    }

    public static void write(HttpServletRequest req, HttpServletResponse res, int status, String code, String message,
                             Long retryAfterSeconds) throws IOException {
        if (res.isCommitted()) return;
        res.setStatus(status);
        res.setContentType("application/problem+json;charset=UTF-8");
        if (retryAfterSeconds != null) res.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        Object rid = req.getAttribute(RequestIdFilter.ATTR);
        String body = "{\"type\":\"about:blank\",\"title\":" + json(message) + ",\"status\":" + status
                + ",\"detail\":" + json(message) + ",\"code\":" + json(code)
                + ",\"requestId\":" + (rid == null ? "null" : json(rid.toString())) + "}";
        res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }
}
