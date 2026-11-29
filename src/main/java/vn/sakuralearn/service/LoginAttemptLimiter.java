package vn.sakuralearn.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.config.FieldError;

/** Chống dò mật khẩu theo email (BE.md §3.3): quá số lần thất bại trong cửa sổ ⇒ 429. Trong bộ nhớ (một bản sao). */
public class LoginAttemptLimiter {
    private final int max;
    private final Duration window;
    private final Cache<String, AtomicInteger> fails;

    public LoginAttemptLimiter(int max, Duration window) {
        this.max = max; this.window = window;
        this.fails = Caffeine.newBuilder().maximumSize(200_000).expireAfterWrite(window).build();
    }

    public void check(String email) {
        AtomicInteger c = fails.getIfPresent(email.toLowerCase());
        if (c != null && c.get() >= max) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "Quá nhiều lần đăng nhập sai, thử lại sau", java.util.List.<FieldError>of(), window);
        }
    }

    public void failed(String email) { fails.get(email.toLowerCase(), k -> new AtomicInteger()).incrementAndGet(); }

    public void succeeded(String email) { fails.invalidate(email.toLowerCase()); }
}
