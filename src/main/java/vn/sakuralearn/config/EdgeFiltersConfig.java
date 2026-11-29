package vn.sakuralearn.config;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
public class EdgeFiltersConfig {

    @Bean FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
        return reg(new RequestIdFilter(), Ordered.HIGHEST_PRECEDENCE + 10);
    }

    @Bean FilterRegistrationBean<BodySizeLimitFilter> bodySizeLimitFilter() {
        return reg(new BodySizeLimitFilter(256 * 1024, 2L * 1024 * 1024, 10L * 1024 * 1024, 64 * 1024), Ordered.HIGHEST_PRECEDENCE + 20);
    }

    @Bean FilterRegistrationBean<SecurityHeadersFilter> securityHeadersFilter() {
        return reg(new SecurityHeadersFilter(), Ordered.HIGHEST_PRECEDENCE + 30);
    }

    @Bean FilterRegistrationBean<RateLimitFilter> rateLimitFilter(
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.global-per-minute:600}") long global,
            @Value("${app.rate-limit.auth-per-minute:20}") long auth) {
        List<RateLimitFilter.Rule> rules = List.of(
                new RateLimitFilter.Rule("login", "/api/v1/auth/login", "POST", auth, Duration.ofMinutes(1)),
                new RateLimitFilter.Rule("register", "/api/v1/auth/register", "POST", Math.max(3, auth / 4), Duration.ofMinutes(1)),
                new RateLimitFilter.Rule("refresh", "/api/v1/auth/refresh", "POST", auth * 3, Duration.ofMinutes(1)),
                new RateLimitFilter.Rule("orders", "/api/v1/orders", "POST", 10, Duration.ofMinutes(1)));
        FilterRegistrationBean<RateLimitFilter> r = reg(new RateLimitFilter(rules, global), -50);
        r.setEnabled(enabled);
        return r;
    }

    private static <T extends jakarta.servlet.Filter> FilterRegistrationBean<T> reg(T f, int order) {
        FilterRegistrationBean<T> r = new FilterRegistrationBean<>(f);
        r.setOrder(order);
        return r;
    }
}
