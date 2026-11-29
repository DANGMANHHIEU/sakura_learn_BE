package vn.sakuralearn.service;

import org.springframework.http.HttpHeaders;

/** Giao diện cắm của cổng thanh toán (BE.md §6.3): chữ ký xác minh trên BYTE THÔ trước khi parse. */
public interface PaymentGatewayAdapter {
    record ParsedPayment(String txnId, long amountVnd, String transferContent) {}

    /** → {@code payment_transactions.provider} */
    String provider();

    /** So sánh hằng thời gian. */
    boolean verifySignature(HttpHeaders headers, byte[] rawBody);

    /** @throws IllegalArgumentException nếu payload không đúng định dạng */
    ParsedPayment parse(byte[] rawBody);
}
