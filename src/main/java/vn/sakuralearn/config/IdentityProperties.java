package vn.sakuralearn.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

/** {@code app.identity.*} — giá trị khởi điểm (BE.md §8): access 15', refresh 30 ngày, token dịch vụ 5'. */
public record IdentityProperties(Duration accessTtl, Duration refreshTtl, Duration serviceTokenTtl, int refreshGraceSeconds,
                                 boolean cookieSecure, String cookieSameSite, List<String> allowedOrigins,
                                 int loginMaxAttempts, Duration loginWindow, String issuer) {
    public static IdentityProperties of(Environment env) {
        Binder b = Binder.get(env);
        return new IdentityProperties(
                b.bind("app.identity.access-token-ttl", Duration.class).orElse(Duration.ofMinutes(15)),
                b.bind("app.identity.refresh-token-ttl", Duration.class).orElse(Duration.ofDays(30)),
                b.bind("app.identity.service-token-ttl", Duration.class).orElse(Duration.ofMinutes(5)),
                b.bind("app.identity.refresh-grace-seconds", Integer.class).orElse(0),
                b.bind("app.identity.cookie-secure", Boolean.class).orElse(true),
                b.bind("app.identity.cookie-same-site", String.class).orElse("Lax"),
                b.bind("app.cors.allowed-origins", String[].class).map(List::of).orElse(List.of("http://localhost:5173")),
                b.bind("app.identity.login-max-attempts", Integer.class).orElse(10),
                b.bind("app.identity.login-window", Duration.class).orElse(Duration.ofMinutes(15)),
                env.getProperty("app.security.jwt.issuer", "sakuralearn"));
    }

    public record ServiceClient(String id, String secret, List<String> allowed) {}

    public static List<ServiceClient> serviceClients(Environment env) {
        return Binder.get(env).bind("app.identity.service-clients", org.springframework.boot.context.properties.bind.Bindable.listOf(ServiceClient.class))
                .orElse(List.of()).stream().filter(c -> c.secret() != null && !c.secret().isBlank()).toList();   // secret trống ⇒ client vô hiệu
    }
}
