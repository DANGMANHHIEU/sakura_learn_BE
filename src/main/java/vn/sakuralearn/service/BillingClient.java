package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import vn.sakuralearn.dto.EntitlementsDto;

@HttpExchange("/internal/v1")
public interface BillingClient {
    String AUDIENCE = "billing";
    String SCOPE_ENTITLEMENTS_READ = "billing:entitlements:read";

    @GetExchange("/entitlements/{userId}")
    EntitlementsDto entitlements(@PathVariable("userId") UUID userId);
}
