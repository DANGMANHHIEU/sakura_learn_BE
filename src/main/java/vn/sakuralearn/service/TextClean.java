package vn.sakuralearn.service;

import vn.sakuralearn.config.TextNormalizer;

final class TextClean {
    private TextClean() {}

    /** Chuẩn hóa NFC + trim + bỏ ký tự điều khiển; rỗng ⇒ null (trường tùy chọn). */
    static String opt(String s) { String n = TextNormalizer.normalize(s); return n == null || n.isEmpty() ? null : n; }

    static String req(String s) { String n = TextNormalizer.normalize(s); return n == null ? "" : n; }
}
