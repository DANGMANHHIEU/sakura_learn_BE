package vn.sakuralearn.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/** Chặn sớm body quá lớn dựa trên Content-Length (webhook ≤ 64 KB, admin ≤ 2 MB, import ≤ 10 MB). */
public class BodySizeLimitFilter extends OncePerRequestFilter {
    private final long defaultLimit;
    private final long adminLimit;
    private final long importLimit;
    private final long webhookLimit;

    public BodySizeLimitFilter(long defaultLimit, long adminLimit, long importLimit, long webhookLimit) {
        this.defaultLimit = defaultLimit; this.adminLimit = adminLimit;
        this.importLimit = importLimit; this.webhookLimit = webhookLimit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long len = req.getContentLengthLong();
        if (len > limitFor(req.getRequestURI())) {
            ProblemWriter.write(req, res, 413, "PAYLOAD_TOO_LARGE", "Nội dung gửi lên quá lớn");
            return;
        }
        chain.doFilter(req, res);
    }

    long limitFor(String uri) {
        if (uri.startsWith("/api/v1/payments/webhook")) return webhookLimit;
        if (uri.startsWith("/api/v1/admin/lessons/import")) return importLimit;
        if (uri.startsWith("/api/v1/admin/")) return adminLimit;
        return defaultLimit;
    }
}
