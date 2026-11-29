package vn.sakuralearn.config;

import java.time.Duration;
import java.util.List;

/** Lỗi nghiệp vụ duy nhất đi qua ranh giới module (M5). Không mang stack của dịch vụ khác. */
public class ApiException extends RuntimeException {
    private final ErrorCode code;
    private final List<FieldError> fieldErrors;
    private final Duration retryAfter;

    public ApiException(ErrorCode code) { this(code, code.name(), List.of(), null); }

    public ApiException(ErrorCode code, String message) { this(code, message, List.of(), null); }

    public ApiException(ErrorCode code, String message, List<FieldError> fieldErrors, Duration retryAfter) {
        super(message, null, false, false); // không cần stack: lỗi nghiệp vụ, rẻ khi ném
        this.code = code;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
        this.retryAfter = retryAfter;
    }

    public static ApiException validation(String field, String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message, List.of(new FieldError(field, message)), null);
    }

    public static ApiException validation(List<FieldError> errors) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, "Dữ liệu không hợp lệ", errors, null);
    }

    public static ApiException dependencyUnavailable(String dependency) {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Dịch vụ phụ thuộc không khả dụng: " + dependency,
                List.of(), Duration.ofSeconds(5));
    }

    public ErrorCode code() { return code; }

    public List<FieldError> fieldErrors() { return fieldErrors; }

    public Duration retryAfter() { return retryAfter; }
}
