package vn.sakuralearn.service;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.sakuralearn.dto.EntitlementsDto;

/** API quyền: {@code SELECT * FROM active_entitlements(:uid)}; người dùng không có quyền ⇒ danh sách rỗng, không 404. */
@Service
public class EntitlementService {
    private final JdbcClient jdbc;

    public EntitlementService(JdbcClient jdbc) { this.jdbc = jdbc; }

    public EntitlementsDto of(UUID userId) {
        List<EntitlementsDto.Entitlement> list = jdbc.sql("SELECT entitlement, ends_at FROM active_entitlements(:u) ORDER BY entitlement").param("u", userId)
                .query((rs, i) -> new EntitlementsDto.Entitlement(rs.getString(1), rs.getTimestamp(2).toInstant())).list();
        return new EntitlementsDto(userId, list);
    }
}
