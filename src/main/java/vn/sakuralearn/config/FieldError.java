package vn.sakuralearn.config;

/** Lỗi theo trường; {@code field} là đường dẫn JSON (vd. {@code vocab[0].kanji}). */
public record FieldError(String field, String message) {}
