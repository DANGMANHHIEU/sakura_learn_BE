package vn.sakuralearn.config;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

public final class CurrentUser {
    private CurrentUser() {}

    public static AuthUser require() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof Jwt jwt)) throw new ApiException(ErrorCode.UNAUTHENTICATED);
        String sub = jwt.getSubject();
        if (sub == null || sub.startsWith("service:")) throw new ApiException(ErrorCode.UNAUTHENTICATED);
        try {
            return new AuthUser(UUID.fromString(sub), jwt.getClaimAsString("role"));
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
    }
}
