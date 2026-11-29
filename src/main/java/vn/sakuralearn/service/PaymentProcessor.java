package vn.sakuralearn.service;

import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;

/**
 * Xử lý webhook thanh toán trong MỘT transaction với thứ tự khóa cố định <em>order → user-advisory</em> (BE.md §6.3).
 * Idempotent theo {@code (provider, provider_txn_id)} (không bắt exception UNIQUE: lỗi làm Postgres hủy cả transaction).
 * {@code late/amount_mismatch/unmatched} KHÔNG kích hoạt gói; chỉ lưu để đối soát thủ công.
 */
@Service
public class PaymentProcessor {
    private static final Logger log = LoggerFactory.getLogger(PaymentProcessor.class);

    public record Outcome(String result, boolean duplicate) {}

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final BillingMetrics metrics;

    public PaymentProcessor(JdbcClient jdbc, PlatformTransactionManager txm, BillingMetrics metrics) {
        this.jdbc = jdbc; this.tx = new TransactionTemplate(txm); this.metrics = metrics;
    }

    private record OrderRow(UUID id, UUID userId, String status, long amount, boolean expired) {}

    public Outcome process(String provider, String txnId, long amountVnd, String transferContent, String rawJson) {
        Outcome o;
        try {
            o = tx.execute(s -> doProcess(provider, txnId, amountVnd, transferContent, rawJson));
        } catch (RuntimeException e) {
            if (!isExclusionViolation(e)) throw e;
            log.warn("subs_no_overlap vi phạm (hai webhook sát nhau) — thử lại một lần");     // 23P01: tính lại starts_at
            try { o = tx.execute(s -> doProcess(provider, txnId, amountVnd, transferContent, rawJson)); }
            catch (RuntimeException e2) {
                metrics.exclusionFailure();
                log.error("ALERT billing: subs_no_overlap vẫn lỗi sau thử lại, txn={}", txnId, e2);
                throw new ApiException(ErrorCode.INTERNAL_ERROR, "Lỗi xử lý thanh toán");
            }
        }
        metrics.record(o);
        return o;
    }

    private Outcome doProcess(String provider, String txnId, long amount, String content, String rawJson) {
        Optional<String> code = TransferCode.extract(content);
        // 1) khóa dòng đơn
        OrderRow order = code.flatMap(c -> jdbc.sql("SELECT id, user_id, status, amount_vnd, expires_at <= now() AS expired FROM orders WHERE transfer_content = :c FOR UPDATE")
                .param("c", c).query((rs, i) -> new OrderRow(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("status"),
                        rs.getLong("amount_vnd"), rs.getBoolean("expired"))).optional()).orElse(null);
        // 2) phân loại
        String result;
        if (order == null) result = "unmatched";
        else if ("paid".equals(order.status()) || "failed".equals(order.status())) result = "unmatched";                  // thanh toán thừa, gắn order_id
        else if (("pending".equals(order.status()) && order.expired()) || "expired".equals(order.status())) result = "late";
        else if (order.amount() != amount) result = "amount_mismatch";
        else result = "matched";
        // 3) lưu giao dịch; không có dòng trả về = webhook lặp
        Optional<Long> ins = jdbc.sql("INSERT INTO payment_transactions (order_id, provider, provider_txn_id, amount_vnd, transfer_content, result, raw_payload) "
                        + "VALUES (:o, :p, :t, :a, :c, :r, CAST(:raw AS jsonb)) ON CONFLICT (provider, provider_txn_id) DO NOTHING RETURNING id")
                .param("o", order == null ? null : order.id()).param("p", provider).param("t", txnId).param("a", amount)
                .param("c", content).param("r", result).param("raw", rawJson).query(Long.class).optional();
        if (ins.isEmpty()) return new Outcome(result, true);
        // 4) kích hoạt
        if ("matched".equals(result)) {
            jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:u, 0))").param("u", order.userId().toString()).query().singleRow();   // tuần tự hóa các kỳ của cùng user
            int paid = jdbc.sql("UPDATE orders SET status = 'paid', paid_at = now() WHERE id = :o AND status = 'pending'").param("o", order.id()).update();
            if (paid == 1) {
                jdbc.sql("INSERT INTO subscriptions (user_id, plan_id, order_id, entitlement, starts_at, ends_at) "
                                + "SELECT o.user_id, o.plan_id, o.id, p.entitlement, s.st, s.st + make_interval(days => p.duration_days) "
                                + "FROM orders o JOIN plans p ON p.id = o.plan_id "
                                + "CROSS JOIN LATERAL (SELECT GREATEST(now(), COALESCE((SELECT max(ends_at) FROM subscriptions "
                                + "WHERE user_id = o.user_id AND entitlement = p.entitlement AND status = 'active'), now())) AS st) s WHERE o.id = :o")
                        .param("o", order.id()).update();
            }
        }
        return new Outcome(result, false);
    }

    static boolean isExclusionViolation(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException s && "23P01".equals(s.getSQLState())) return true;
            if (c.getCause() == c) break;
        }
        return false;
    }
}
