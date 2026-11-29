package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_txn_id", nullable = false, length = 100)
    private String providerTxnId;

    @Column(name = "amount_vnd", nullable = false)
    private long amountVnd;

    @Column(name = "transfer_content")
    private String transferContent;

    @Column(nullable = false, length = 20)
    private String result;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", nullable = false, columnDefinition = "jsonb")
    private String rawPayload;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt = Instant.now();

    public PaymentTransaction() {}
    public PaymentTransaction(UUID orderId, String provider, String providerTxnId, long amountVnd, String transferContent, String result, String rawPayload) {
        this.orderId = orderId;
        this.provider = provider;
        this.providerTxnId = providerTxnId;
        this.amountVnd = amountVnd;
        this.transferContent = transferContent;
        this.result = result;
        this.rawPayload = rawPayload;
        this.receivedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public UUID getOrderId() { return orderId; }
    public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderTxnId() { return providerTxnId; }
    public void setProviderTxnId(String providerTxnId) { this.providerTxnId = providerTxnId; }
    public long getAmountVnd() { return amountVnd; }
    public void setAmountVnd(long amountVnd) { this.amountVnd = amountVnd; }
    public String getTransferContent() { return transferContent; }
    public void setTransferContent(String transferContent) { this.transferContent = transferContent; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getRawPayload() { return rawPayload; }
    public void setRawPayload(String rawPayload) { this.rawPayload = rawPayload; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
}
