package vn.sakuralearn.controller;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.service.BillingMetrics;
import vn.sakuralearn.service.PaymentGatewayAdapter;
import vn.sakuralearn.service.PaymentProcessor;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;

/**
 * {@code POST /api/v1/payments/webhook}: nhận BYTE THÔ; xác minh chữ ký TRƯỚC khi parse. Chữ ký sai ⇒ 401 và KHÔNG ghi DB
 * (nếu ghi, kẻ tấn công chiếm trước {@code txnId} thật). Trả 200 cho mọi webhook hợp lệ về chữ ký; 5xx chỉ khi lỗi nội bộ.
 */
@RestController
@RequestMapping("/api/v1/payments")
class PaymentWebhookController {
    private static final Logger security = LoggerFactory.getLogger("security.billing");
    private final PaymentGatewayAdapter adapter;
    private final PaymentProcessor processor;
    private final BillingMetrics metrics;

    PaymentWebhookController(PaymentGatewayAdapter adapter, PaymentProcessor processor, BillingMetrics metrics) {
        this.adapter = adapter; this.processor = processor; this.metrics = metrics;
    }

    @PostMapping("/webhook")
    ResponseEntity<Map<String, Object>> webhook(@RequestBody byte[] raw, @RequestHeader HttpHeaders headers) {
        if (!adapter.verifySignature(headers, raw)) {
            metrics.badSignature();
            security.warn("Webhook chữ ký sai (provider={}, {} byte)", adapter.provider(), raw == null ? 0 : raw.length);
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Chữ ký không hợp lệ");
        }
        PaymentGatewayAdapter.ParsedPayment p;
        try { p = adapter.parse(raw); }
        catch (IllegalArgumentException e) { throw ApiException.validation("body", "Payload không hợp lệ"); }
        var out = processor.process(adapter.provider(), p.txnId(), p.amountVnd(), p.transferContent(), new String(raw, StandardCharsets.UTF_8));
        return ResponseEntity.ok(Map.of("status", "ok", "result", out.result(), "duplicate", out.duplicate()));
    }
}
