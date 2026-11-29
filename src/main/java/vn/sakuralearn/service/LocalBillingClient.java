package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.sakuralearn.dto.EntitlementsDto;

/** Local: gọi thẳng {@link EntitlementService} (cùng service mà controller /internal/** dùng). */
@Component
class LocalBillingClient implements BillingClient {
    private final EntitlementService entitlements;

    LocalBillingClient(EntitlementService entitlements) { this.entitlements = entitlements; }

    @Override public EntitlementsDto entitlements(UUID userId) { return entitlements.of(userId); }
}
