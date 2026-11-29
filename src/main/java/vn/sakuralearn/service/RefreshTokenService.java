package vn.sakuralearn.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh token xoay vòng bằng SQL tường minh (khóa dòng FOR UPDATE, thu hồi theo family, cột inet/bytea).
 * Thời gian (hết hạn, tuổi của token đã thu hồi) tính bằng {@code now()} của DB — không trộn giờ JVM với giờ DB.
 * Chạy trong transaction của người gọi (JdbcClient dùng chung connection với JpaTransactionManager).
 */
@Service
@Transactional
public class RefreshTokenService {
    public record Row(UUID id, UUID userId, UUID familyId, boolean expired, boolean revoked, boolean replaced, double revokedSecondsAgo) {}

    private final JdbcClient jdbc;

    public RefreshTokenService(JdbcClient jdbc) { this.jdbc = jdbc; }

    public UUID insert(UUID userId, UUID familyId, byte[] hash, long ttlSeconds, String userAgent, String ip) {
        return jdbc.sql("INSERT INTO refresh_tokens (user_id, family_id, token_hash, expires_at, user_agent, ip) "
                        + "VALUES (:u, :f, :h, now() + make_interval(secs => :ttl), :ua, CAST(:ip AS inet)) RETURNING id")
                .param("u", userId).param("f", familyId).param("h", hash).param("ttl", ttlSeconds)
                .param("ua", truncate(userAgent, 300)).param("ip", validIp(ip)).query(UUID.class).single();
    }

    /** SELECT … FOR UPDATE — tuần tự hóa hai lần refresh đồng thời cùng một token. */
    public Optional<Row> lockByHash(byte[] hash) {
        return jdbc.sql("SELECT id, user_id, family_id, expires_at <= now() AS expired, revoked_at IS NOT NULL AS revoked, "
                        + "replaced_by IS NOT NULL AS replaced, COALESCE(EXTRACT(EPOCH FROM now() - revoked_at), 0) AS ago "
                        + "FROM refresh_tokens WHERE token_hash = :h FOR UPDATE")
                .param("h", hash)
                .query((rs, i) -> new Row(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                        rs.getObject("family_id", UUID.class), rs.getBoolean("expired"), rs.getBoolean("revoked"),
                        rs.getBoolean("replaced"), rs.getDouble("ago"))).optional();
    }

    public void revoke(UUID id, UUID replacedBy) {
        jdbc.sql("UPDATE refresh_tokens SET revoked_at = COALESCE(revoked_at, now()), replaced_by = COALESCE(:r, replaced_by) WHERE id = :id")
                .param("r", replacedBy).param("id", id).update();
    }

    public int revokeFamily(UUID familyId) {
        return jdbc.sql("UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = :f AND revoked_at IS NULL")
                .param("f", familyId).update();
    }

    public int deleteAllForUser(UUID userId) {
        return jdbc.sql("DELETE FROM refresh_tokens WHERE user_id = :u").param("u", userId).update();
    }

    public int deleteExpired() {
        return jdbc.sql("DELETE FROM refresh_tokens WHERE expires_at < now()").update();
    }

    private static String truncate(String s, int n) { return s == null ? null : s.length() > n ? s.substring(0, n) : s; }

    private static String validIp(String ip) {
        if (ip == null) return null;
        return ip.matches("[0-9a-fA-F:.]{3,45}") ? ip : null;
    }
}
