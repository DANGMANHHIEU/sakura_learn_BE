package vn.sakuralearn.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mỗi phút: đơn pending quá hạn ⇒ expired. Idempotent nên KHÔNG cần khóa phân tán khi nhiều bản sao (M9). */
@Component
public class OrderExpiryJob {
    private final JdbcClient jdbc;

    public OrderExpiryJob(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Scheduled(fixedDelayString = "${app.billing.expiry-poll-ms:60000}")
    public int run() {
        return jdbc.sql("UPDATE orders SET status = 'expired' WHERE status = 'pending' AND expires_at < now()").update();
    }
}
