package vn.sakuralearn.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Metric webhook theo {@code result} (ARCHITECTURE §10): cảnh báo khi {@code unmatched/late/amount_mismatch > 0}, chữ ký sai tăng đột biến,
 * hoặc {@code subs_no_overlap} vẫn lỗi sau thử lại. Nhãn {@code module=billing}.
 */
@Component
public class BillingMetrics {
    private final MeterRegistry registry;

    public BillingMetrics(ObjectProvider<MeterRegistry> registry) { this.registry = registry.getIfAvailable(SimpleMeterRegistry::new); }

    private Counter webhook(String result) { return Counter.builder("billing.webhook").tag("module", "billing").tag("result", result).register(registry); }

    void record(PaymentProcessor.Outcome o) {
        if (o.duplicate()) { webhook("duplicate").increment(); return; }
        webhook(switch (o.result()) { case "matched", "late", "amount_mismatch" -> o.result(); default -> "unmatched"; }).increment();
    }

    public void badSignature() { Counter.builder("billing.webhook.bad_signature").tag("module", "billing").register(registry).increment(); }

    void exclusionFailure() { Counter.builder("billing.subscription.exclusion_failure").tag("module", "billing").register(registry).increment(); }

    /** Dùng cho test. */
    public double count(String result) { return webhook(result).count(); }
}
