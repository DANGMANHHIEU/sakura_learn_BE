package vn.sakuralearn.service;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.sakuralearn.config.AccessTier;
import vn.sakuralearn.dto.EntitlementsDto;
import vn.sakuralearn.dto.UserDto;

/** Ghép {@code /me}: identity (bắt buộc) + billing (suy giảm được: lỗi ⇒ tier free + X-Degraded). */
@Service
public class MeService {
    public record Subscription(String tier, Instant endsAt) {}
    public record Me(UUID id, String fullName, String email, String avatarUrl, String role, Subscription subscription) {}

    private final IdentityClient identity;
    private final BillingClient billing;
    private final Fanout fan;

    public MeService(IdentityClient identity, BillingClient billing, Fanout fan) {
        this.identity = identity; this.billing = billing; this.fan = fan;
    }

    public Me me(UUID userId, Degraded degraded) {
        var user = fan.call("identity", () -> identity.user(userId));
        var ents = fan.call("billing", () -> billing.entitlements(userId));
        java.util.concurrent.CompletableFuture.allOf(user, ents).join();
        UserDto u = Fanout.required(user.join(), "identity");                  // NOT_FOUND nếu tài khoản không còn ⇒ FE đăng xuất; lỗi khác ⇒ 503
        EntitlementsDto e = Fanout.optional(ents.join(), "billing", EntitlementsDto.none(userId), degraded);
        var pro = e.entitlements().stream().filter(x -> AccessTier.PRO.equals(x.code())).findFirst();
        Subscription sub = pro.isPresent() ? new Subscription(AccessTier.PRO, pro.get().endsAt()) : new Subscription(AccessTier.FREE, null);
        return new Me(u.id(), u.fullName(), u.email(), u.avatarUrl(), u.role(), sub);
    }

}
