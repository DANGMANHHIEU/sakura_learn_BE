package vn.sakuralearn.service;

import java.security.SecureRandom;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mã chuyển khoản: {@code SAKURA} + 8 ký tự không nhầm lẫn, KHÔNG dấu cách (BE.md §6.2); khớp nội dung ngân hàng đã bị biến dạng (§6.3). */
public final class TransferCode {
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final Pattern IN_CONTENT = Pattern.compile("SAKURA[A-Z2-9]{8}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private TransferCode() {}

    public static String generate() {
        StringBuilder b = new StringBuilder("SAKURA");
        for (int i = 0; i < 8; i++) b.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return b.toString();
    }

    /** Chuẩn hóa (bỏ ký tự không phải chữ-số, in hoa) rồi tìm {@code SAKURA[A-Z2-9]{8}}. */
    public static Optional<String> extract(String content) {
        if (content == null) return Optional.empty();
        String norm = content.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        Matcher m = IN_CONTENT.matcher(norm);
        return m.find() ? Optional.of(m.group()) : Optional.empty();
    }
}
