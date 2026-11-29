package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "xp_events")
public class XpEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)   // DB: bigint GENERATED ALWAYS AS IDENTITY
    private Long id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String source;

    @Column(name = "source_ref", nullable = false)
    private UUID sourceRef;

    @Column(name = "points", nullable = false)
    private int amount;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)   // DB default now()
    private Instant createdAt;

    public XpEvent() {}
    public XpEvent(UUID userId, String source, UUID sourceRef, int amount) {
        this.userId = userId;
        this.source = source;
        this.sourceRef = sourceRef;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public UUID getSourceRef() { return sourceRef; }
    public void setSourceRef(UUID sourceRef) { this.sourceRef = sourceRef; }
    public int getAmount() { return amount; }
    public void setAmount(int amount) { this.amount = amount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
