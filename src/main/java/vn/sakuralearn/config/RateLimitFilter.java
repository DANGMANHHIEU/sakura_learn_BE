package vn.sakuralearn.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limit trong bộ nhớ theo IP.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    public record Rule(String name, String pathPrefix, String method, long capacity, Duration period) {}

    private final List<Rule> rules;
    private final long globalPerMinute;
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(100_000).expireAfterAccess(Duration.ofMinutes(10)).build();

    public RateLimitFilter(List<Rule> rules, long globalPerMinute) {
        this.rules = rules; this.globalPerMinute = globalPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return !req.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String ip = clientIp(req);
        for (Rule r : rules) {
            if (req.getRequestURI().startsWith(r.pathPrefix()) && (r.method() == null || r.method().equals(req.getMethod()))) {
                if (!tryConsume(r.name() + "|" + ip, r.capacity(), r.period(), req, res)) return;
            }
        }
        if (globalPerMinute > 0 && !tryConsume("global|" + ip, globalPerMinute, Duration.ofMinutes(1), req, res)) return;
        chain.doFilter(req, res);
    }

    private boolean tryConsume(String key, long capacity, Duration period, HttpServletRequest req, HttpServletResponse res)
            throws IOException {
        Bucket b = buckets.get(key, k -> Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(capacity).refillGreedy(capacity, period).build()).build());
        ConsumptionProbe p = b.tryConsumeAndReturnRemaining(1);
        if (p.isConsumed()) return true;
        long wait = Math.max(1, Duration.ofNanos(p.getNanosToWaitForRefill()).toSeconds());
        ProblemWriter.write(req, res, 429, "RATE_LIMITED", "Quá nhiều yêu cầu, thử lại sau", wait);
        return false;
    }

    static String clientIp(HttpServletRequest req) { return req.getRemoteAddr(); }
}
