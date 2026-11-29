package vn.sakuralearn.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sakuralearn.config.BillingProperties;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;

/**
 * Đơn hàng (BE.md §6.2). {@code userId} luôn lấy từ JWT, không từ body. Idempotent theo {@code (user, plan)} nhờ chỉ mục
 * {@code uq_orders_one_pending}; {@code qrImageUrl} tính lúc trả lời, không lưu DB.
 */
@Service
public class OrderService {
    public record OrderView(UUID id, UUID planId, long amountVnd, String status, String transferContent, String qrImageUrl, Instant expiresAt) {}

    private record Row(UUID id, UUID planId, long amount, String status, String code, Instant expiresAt) {}

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final BillingProperties props;

    public OrderService(JdbcClient jdbc, PlatformTransactionManager txm, BillingProperties props) {
        this.jdbc = jdbc; this.tx = new TransactionTemplate(txm); this.props = props;
    }

    public record CreateResult(OrderView order, boolean created) {}

    public CreateResult create(UUID userId, UUID planId) {
        if (planId == null) throw ApiException.validation("planId", "Thiếu planId");
        return tx.execute(s -> {
            var plan = jdbc.sql("SELECT price_vnd FROM plans WHERE id = :p AND is_active AND is_purchasable").param("p", planId).query(Long.class).optional();
            if (plan.isEmpty()) throw new ApiException(ErrorCode.PLAN_NOT_PURCHASABLE, "Gói không thể mua");

            // đơn pending còn hạn ⇒ trả lại (idempotent)
            Optional<Row> pending = pendingOf(userId, planId);
            if (pending.isPresent() && !isExpired(pending.get().id())) return new CreateResult(view(pending.get()), false);
            // quá hạn mà job chưa kịp: đánh dấu rồi mới tạo mới
            jdbc.sql("UPDATE orders SET status = 'expired' WHERE user_id = :u AND plan_id = :p AND status = 'pending' AND expires_at <= now()")
                    .param("u", userId).param("p", planId).update();

            long recent = jdbc.sql("SELECT count(*) FROM orders WHERE user_id = :u AND created_at > now() - interval '1 hour'").param("u", userId).query(Long.class).single();
            if (recent >= props.maxOrdersPerHour()) {
                throw new ApiException(ErrorCode.RATE_LIMITED, "Tạo đơn quá nhanh, thử lại sau", java.util.List.of(), java.time.Duration.ofMinutes(10));
            }

            for (int attempt = 0; attempt < 5; attempt++) {
                String code = TransferCode.generate();
                Optional<UUID> id = jdbc.sql("INSERT INTO orders (user_id, plan_id, amount_vnd, transfer_content, expires_at) "
                                + "VALUES (:u, :p, :a, :c, now() + make_interval(secs => :ttl)) ON CONFLICT DO NOTHING RETURNING id")
                        .param("u", userId).param("p", planId).param("a", plan.get()).param("c", code).param("ttl", props.orderTtl().toSeconds())
                        .query(UUID.class).optional();
                if (id.isPresent()) return new CreateResult(view(row(id.get())), true);
                Optional<Row> raced = pendingOf(userId, planId);                          // đua nhau: chỉ mục chặn ⇒ SELECT lại
                if (raced.isPresent()) return new CreateResult(view(raced.get()), false);
                // còn lại: trùng mã chuyển khoản ⇒ thử mã khác
            }
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Không tạo được mã đơn");
        });
    }

    /** Chỉ chủ đơn (khác ⇒ 404 — chống IDOR); pending quá hạn ⇒ trả {@code expired} ngay, không đợi job. */
    public OrderView get(UUID userId, UUID orderId) {
        Row r = jdbc.sql("SELECT id, plan_id, amount_vnd, CASE WHEN status = 'pending' AND expires_at <= now() THEN 'expired' ELSE status END AS status, "
                        + "transfer_content, expires_at FROM orders WHERE id = :id AND user_id = :u")
                .param("id", orderId).param("u", userId).query(ROW).optional().orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn hàng"));
        return view(r);
    }

    // ------------------------------------------------------------------
    private Optional<Row> pendingOf(UUID userId, UUID planId) {
        return jdbc.sql("SELECT id, plan_id, amount_vnd, status, transfer_content, expires_at FROM orders WHERE user_id = :u AND plan_id = :p AND status = 'pending'")
                .param("u", userId).param("p", planId).query(ROW).optional();
    }

    private boolean isExpired(UUID id) {
        return jdbc.sql("SELECT expires_at <= now() FROM orders WHERE id = :id").param("id", id).query(Boolean.class).single();
    }

    private Row row(UUID id) {
        return jdbc.sql("SELECT id, plan_id, amount_vnd, status, transfer_content, expires_at FROM orders WHERE id = :id").param("id", id).query(ROW).single();
    }

    private OrderView view(Row r) {
        String qr = props.qrUrlTemplate().replace("{amount}", Long.toString(r.amount()))
                .replace("{content}", URLEncoder.encode(r.code(), StandardCharsets.UTF_8));
        return new OrderView(r.id(), r.planId(), r.amount(), r.status(), r.code(), qr, r.expiresAt());
    }

    private static final org.springframework.jdbc.core.RowMapper<Row> ROW = (rs, i) -> new Row(rs.getObject("id", UUID.class), rs.getObject("plan_id", UUID.class),
            rs.getLong("amount_vnd"), rs.getString("status"), rs.getString("transfer_content"), rs.getTimestamp("expires_at").toInstant());
}
