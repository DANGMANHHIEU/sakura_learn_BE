package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
public class Subscription {
    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "plan_id", nullable = false)
    private UUID planId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(nullable = false, length = 30)
    private String entitlement;

    @Column(nullable = false, length = 20)
    private String status = "active";

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Subscription() {}
    public Subscription(UUID id, UUID userId, UUID planId, UUID orderId, String entitlement, String status, Instant startsAt, Instant endsAt) {
        this.id = id; this.userId = userId; this.planId = planId; this.orderId = orderId;
        this.entitlement = entitlement; this.status = status; this.startsAt = startsAt; this.endsAt = endsAt;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getPlanId() { return planId; }
    public void setPlanId(UUID planId) { this.planId = planId; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public String getEntitlement() { return entitlement; }
    public void setEntitlement(String entitlement) { this.entitlement = entitlement; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getStartsAt() { return startsAt; }
    public void setStartsAt(Instant startsAt) { this.startsAt = startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public void setEndsAt(Instant endsAt) { this.endsAt = endsAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
