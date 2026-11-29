package vn.sakuralearn.controller;

import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.AuthUser;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.dao.OrderRepository;
import vn.sakuralearn.dao.SubscriptionRepository;
import vn.sakuralearn.entity.Order;
import vn.sakuralearn.service.PaymentProcessor;

/** CHỈ profile dev (bean không tồn tại ở prod): giả lập thanh toán/hạ gói để thử luồng mà không cần cổng thật. */
@RestController
@RequestMapping("/api/v1/dev")
@Profile("dev")
class DevBillingController {
    private final PaymentProcessor processor;
    private final OrderRepository orderRepository;
    private final SubscriptionRepository subscriptionRepository;

    DevBillingController(PaymentProcessor processor,
                         OrderRepository orderRepository,
                         SubscriptionRepository subscriptionRepository) {
        this.processor = processor;
        this.orderRepository = orderRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    /** Đánh dấu đơn của CHÍNH người gọi là đã thanh toán (đi qua đúng đường xử lý webhook). */
    @PostMapping("/orders/{id}/mark-paid")
    Map<String, Object> markPaid(AuthUser u, @PathVariable UUID id) {
        Order order = orderRepository.findByIdAndUserId(id, u.id())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn hàng"));

        String txn = "dev-" + UUID.randomUUID();
        var out = processor.process("dev", txn, order.getAmountVnd(), order.getTransferContent(), "{\"dev\":true}");
        return Map.of("result", out.result());
    }

    @PostMapping("/me/downgrade")
    @Transactional
    Map<String, Object> downgrade(AuthUser u) {
        int n = subscriptionRepository.cancelActiveByUser(u.id());
        return Map.of("canceled", n);
    }
}
