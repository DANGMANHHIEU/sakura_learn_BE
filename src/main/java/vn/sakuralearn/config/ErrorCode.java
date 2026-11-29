package vn.sakuralearn.config;

/** Mã lỗi công khai (BE.md §1.4). Cùng một mã ở chế độ local và remote (M5). */
public enum ErrorCode {
    VALIDATION_FAILED(422),
    LESSON_REQUIRES_PRO(403),
    VERSION_CONFLICT(409),
    UNAUTHENTICATED(401),
    INVALID_CREDENTIALS(401),
    FORBIDDEN(403),
    NOT_FOUND(404),
    EMAIL_TAKEN(409),
    PLAN_NOT_PURCHASABLE(422),
    RATE_LIMITED(429),
    DEPENDENCY_UNAVAILABLE(503),
    INTERNAL_ERROR(500);

    private final int httpStatus;

    ErrorCode(int httpStatus) { this.httpStatus = httpStatus; }

    public int httpStatus() { return httpStatus; }

    public static ErrorCode fromString(String s) {
        if (s != null) {
            for (ErrorCode c : values()) if (c.name().equals(s)) return c;
        }
        return null;
    }
}
