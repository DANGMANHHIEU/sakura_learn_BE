package vn.sakuralearn.service;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import vn.sakuralearn.dto.EntitlementsDto;

/**
 * Cache quyền theo userId với TTL BẤT ĐỐI XỨNG (ARCHITECTURE §9.3): có quyền → 60 s; không có → 3 s. Đúng dù nhiều bản
 * sao, không cần hủy cache. Lỗi gọi billing KHÔNG được cache (Caffeine không lưu khi loader ném lỗi).
 */
@Component
public class EntitlementCache {
    static final long WITH_RIGHTS_SECONDS = 60;
    static final long NO_RIGHTS_SECONDS = 3;

    private final LoadingCache<UUID, EntitlementsDto> cache;

    @org.springframework.beans.factory.annotation.Autowired
    public EntitlementCache(BillingClient billing) { this(billing, com.github.benmanes.caffeine.cache.Ticker.systemTicker()); }

    EntitlementCache(BillingClient billing, com.github.benmanes.caffeine.cache.Ticker ticker) {
        this.cache = Caffeine.newBuilder().maximumSize(100_000).ticker(ticker).expireAfter(new Expiry<UUID, EntitlementsDto>() {
            @Override public long expireAfterCreate(UUID k, EntitlementsDto v, long now) {
                return TimeUnit.SECONDS.toNanos(v.entitlements().isEmpty() ? NO_RIGHTS_SECONDS : WITH_RIGHTS_SECONDS);
            }
            @Override public long expireAfterUpdate(UUID k, EntitlementsDto v, long now, long cur) { return cur; }
            @Override public long expireAfterRead(UUID k, EntitlementsDto v, long now, long cur) { return cur; }
        }).build(billing::entitlements);
    }

    /** @throws vn.sakuralearn.config.ApiException DEPENDENCY_UNAVAILABLE nếu billing lỗi/mạch hở */
    public EntitlementsDto of(UUID userId) { return cache.get(userId); }
}
