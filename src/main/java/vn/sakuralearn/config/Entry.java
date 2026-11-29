package vn.sakuralearn.config;

import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** 401/403 dạng ProblemDetail cho lỗi phát sinh trong filter chain (trước khi tới controller). */
final class Entry {
    private Entry() {}

    static final AuthenticationEntryPoint UNAUTHENTICATED = (req, res, ex) ->
            ProblemWriter.write(req, res, 401, "UNAUTHENTICATED", "Chưa đăng nhập hoặc token không hợp lệ");

    static final AccessDeniedHandler FORBIDDEN = (req, res, ex) ->
            ProblemWriter.write(req, res, 403, "FORBIDDEN", "Không đủ quyền");
}
