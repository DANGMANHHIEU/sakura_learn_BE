package vn.sakuralearn.controller;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.service.OrderService;
import vn.sakuralearn.service.PlanService;
import vn.sakuralearn.config.AuthUser;

@RestController
@RequestMapping("/api/v1")
class BillingController {
    record CreateOrderRequest(UUID planId) {}

    private final PlanService plans;
    private final OrderService orders;

    BillingController(PlanService plans, OrderService orders) { this.plans = plans; this.orders = orders; }

    @GetMapping("/plans")
    ResponseEntity<List<PlanService.PlanView>> plans() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate()).body(plans.plans());
    }

    @PostMapping("/orders")
    ResponseEntity<OrderService.OrderView> create(AuthUser user, @RequestBody CreateOrderRequest b) {
        var r = orders.create(user.id(), b.planId());
        return ResponseEntity.status(r.created() ? 201 : 200).body(r.order());
    }

    @GetMapping("/orders/{id}")
    OrderService.OrderView get(AuthUser user, @PathVariable UUID id) { return orders.get(user.id(), id); }
}
