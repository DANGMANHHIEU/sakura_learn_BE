package vn.sakuralearn.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adapter CHUNG cho đến khi chốt cổng: header {@code X-Signature} = hex(HMAC-SHA256(secret, bodyThô)); payload
 * {@code {"txnId":"…","amountVnd":149000,"content":"…SAKURA8F3K2QZ4…"}}.
 */
public class HmacGatewayAdapter implements PaymentGatewayAdapter {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final String provider;
    private final byte[] secret;

    public HmacGatewayAdapter(String provider, String secret) {
        this.provider = provider; this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override public String provider() { return provider; }

    @Override
    public boolean verifySignature(HttpHeaders headers, byte[] rawBody) {
        String sig = headers.getFirst("X-Signature");
        if (sig == null || rawBody == null) return false;
        return MessageDigest.isEqual(hex(hmac(rawBody)).getBytes(StandardCharsets.UTF_8), sig.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public ParsedPayment parse(byte[] rawBody) {
        try {
            JsonNode n = JSON.readTree(rawBody);
            String txn = n.path("txnId").asString("");
            JsonNode amt = n.path("amountVnd");
            if (txn.isBlank() || txn.length() > 100 || !amt.isIntegralNumber() || amt.asLong() <= 0) throw new IllegalArgumentException("payload không hợp lệ");
            return new ParsedPayment(txn, amt.asLong(), n.path("content").asString(""));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("payload không hợp lệ", e);
        }
    }

    /** Dùng cho test/dev để ký payload. */
    public String sign(byte[] body) { return hex(hmac(body)); }

    private byte[] hmac(byte[] data) {
        try { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(secret, "HmacSHA256")); return m.doFinal(data); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }
}
