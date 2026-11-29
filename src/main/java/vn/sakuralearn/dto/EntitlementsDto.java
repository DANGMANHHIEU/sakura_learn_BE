package vn.sakuralearn.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Quyền đang hiệu lực của một người dùng (rỗng nếu không có — KHÔNG phải 404). */
public record EntitlementsDto(UUID userId, List<Entitlement> entitlements) {
    public record Entitlement(String code, Instant endsAt) {}

    public boolean has(String code) { return entitlements.stream().anyMatch(e -> e.code().equals(code)); }

    public static EntitlementsDto none(UUID userId) { return new EntitlementsDto(userId, List.of()); }
}
