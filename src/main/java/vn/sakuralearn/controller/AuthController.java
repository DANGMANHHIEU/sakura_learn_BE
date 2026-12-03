package vn.sakuralearn.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.service.AuthService;
import vn.sakuralearn.config.IdentityProperties;

/**
 * /api/v1/auth/*. Cookie {@code refresh_token}: HttpOnly; Secure; SameSite=Lax; Path=/api/v1/auth.
 * Chống CSRF cho hai endpoint dùng cookie: SameSite=Lax + kiểm tra Origin thuộc danh sách cho phép (BE.md §3.2).
 */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {
    static final String COOKIE = "refresh_token";
    static final String PATH = "/api/v1/auth";

    record LoginRequest(String email, String password) {}
    record RegisterRequest(String email, String password, String confirmPassword, String fullName) {}
    record AuthResponse(String accessToken, String tokenType, long expiresIn) {}

    private final AuthService auth;
    private final IdentityProperties props;

    AuthController(AuthService auth, IdentityProperties props) { this.auth = auth; this.props = props; }

    @PostMapping("/register")
    ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest b, HttpServletRequest req) {
        return respond(HttpStatus.CREATED, auth.register(b.email(), b.password(), b.confirmPassword(), b.fullName(), client(req)));
    }

    @PostMapping("/login")
    ResponseEntity<AuthResponse> login(@RequestBody LoginRequest b, HttpServletRequest req) {
        return respond(HttpStatus.OK, auth.login(b.email(), b.password(), client(req)));
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthResponse> refresh(@CookieValue(name = COOKIE, required = false) String token, HttpServletRequest req) {
        checkOrigin(req);
        try {
            return respond(HttpStatus.OK, auth.refresh(token, client(req)));
        } catch (ApiException e) {
            if (e.code() == ErrorCode.UNAUTHENTICATED) {
                // token sai/hết hạn/bị tái sử dụng: xóa cookie để FE không thử lại vô ích
                throw new CookieClearingException(e);
            }
            throw e;
        }
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token, HttpServletRequest req) {
        checkOrigin(req);
        auth.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearCookie().toString()).build();
    }

    // ---------------------------------------------------------------------------------------------
    private ResponseEntity<AuthResponse> respond(HttpStatus status, AuthService.Session s) {
        ResponseCookie c = ResponseCookie.from(COOKIE, s.refreshToken()).httpOnly(true).secure(props.cookieSecure())
                .sameSite(props.cookieSameSite()).path(PATH).maxAge(Duration.ofSeconds(s.refreshMaxAgeSeconds())).build();
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, c.toString())
                .body(new AuthResponse(s.accessToken(), "Bearer", s.expiresInSeconds()));
    }

    ResponseCookie clearCookie() {
        return ResponseCookie.from(COOKIE, "").httpOnly(true).secure(props.cookieSecure())
                .sameSite(props.cookieSameSite()).path(PATH).maxAge(0).build();
    }

    private void checkOrigin(HttpServletRequest req) {
        String origin = req.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !props.allowedOrigins().contains(origin)) throw new ApiException(ErrorCode.FORBIDDEN, "Origin không được phép");
    }

    private static AuthService.ClientInfo client(HttpServletRequest req) {
        return new AuthService.ClientInfo(req.getHeader(HttpHeaders.USER_AGENT), req.getRemoteAddr());
    }

    /** Mang 401 UNAUTHENTICATED kèm lệnh xóa cookie. */
    static class CookieClearingException extends RuntimeException {
        final ApiException cause;
        CookieClearingException(ApiException cause) { super(cause.getMessage(), null, false, false); this.cause = cause; }
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(CookieClearingException.class)
    ResponseEntity<Object> clearOn401(CookieClearingException e, HttpServletRequest req) {
        var pd = org.springframework.http.ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
        pd.setProperty("code", ErrorCode.UNAUTHENTICATED.name());
        pd.setProperty("requestId", String.valueOf(req.getAttribute("requestId")));
        return ResponseEntity.status(401).header(HttpHeaders.SET_COOKIE, clearCookie().toString())
                .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

}
