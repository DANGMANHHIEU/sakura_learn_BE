package vn.sakuralearn.config;

import java.time.Duration;
import java.util.Arrays;
import org.springframework.core.env.Environment;

/** {@code app.billing.*} (M8: chỉ đọc cấu hình của chính mình). */
public record BillingProperties(String provider, String hmacSecret, String qrUrlTemplate, Duration orderTtl, int maxOrdersPerHour) {
    public static BillingProperties of(Environment env) {
        boolean prod = Arrays.asList(env.getActiveProfiles()).contains("prod");
        String secret = env.getProperty("app.billing.payment.hmac-secret", "");
        if (secret.isBlank()) {
            if (prod) throw new IllegalStateException("Thiếu app.billing.payment.hmac-secret (profile prod — fail-fast)");
            secret = "dev-webhook-secret";
        }
        return new BillingProperties(
                env.getProperty("app.billing.payment.provider", "generic-hmac"),
                secret,
                env.getProperty("app.billing.payment.qr-url-template",
                        "https://img.vietqr.io/image/MOCK-0000-compact.png?amount={amount}&addInfo={content}"),
                env.getProperty("app.billing.order-ttl", Duration.class, Duration.ofMinutes(15)),
                env.getProperty("app.billing.max-orders-per-hour", Integer.class, 5));
    }
}
