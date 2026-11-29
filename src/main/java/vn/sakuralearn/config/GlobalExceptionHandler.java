package vn.sakuralearn.config;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

/** RFC 7807 khớp FE.md §10.2: ProblemDetail + code, fieldErrors, requestId. */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> api(ApiException e, HttpServletRequest req) {
        return build(e.code(), e.getMessage(), e.fieldErrors(), e.retryAfter() == null ? null : e.retryAfter().toSeconds(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> invalid(MethodArgumentNotValidException e, HttpServletRequest req) {
        List<FieldError> fe = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldError(f.getField(), f.getDefaultMessage() == null ? "không hợp lệ" : f.getDefaultMessage()))
                .toList();
        return build(ErrorCode.VALIDATION_FAILED, "Dữ liệu không hợp lệ", fe, null, req);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ProblemDetail> malformed(Exception e, HttpServletRequest req) {
        return build(ErrorCode.VALIDATION_FAILED, "Yêu cầu không hợp lệ", List.of(), null, req);
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> mediaType(Exception e, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Kiểu nội dung không được hỗ trợ");
        decorate(pd, "UNSUPPORTED_MEDIA_TYPE", List.of(), req);
        return ResponseEntity.status(415).contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler({org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class, org.springframework.web.bind.MissingPathVariableException.class})
    public ResponseEntity<ProblemDetail> missingPart(Exception e, HttpServletRequest req) {
        return build(ErrorCode.VALIDATION_FAILED, "Thiếu thành phần bắt buộc của yêu cầu", List.of(), null, req);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> tooLarge(Exception e, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "Nội dung gửi lên quá lớn");
        decorate(pd, "PAYLOAD_TOO_LARGE", List.of(), req);
        return ResponseEntity.status(413).contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> unauthenticated(AuthenticationException e, HttpServletRequest req) {
        return build(ErrorCode.UNAUTHENTICATED, "Chưa đăng nhập", List.of(), null, req);
    }

    @ExceptionHandler({AccessDeniedException.class, AuthenticationCredentialsNotFoundException.class})
    public ResponseEntity<ProblemDetail> denied(Exception e, HttpServletRequest req) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        boolean anon = a == null || a instanceof AnonymousAuthenticationToken || !a.isAuthenticated();
        return anon ? build(ErrorCode.UNAUTHENTICATED, "Chưa đăng nhập", List.of(), null, req)
                    : build(ErrorCode.FORBIDDEN, "Không đủ quyền", List.of(), null, req);
    }

    @ExceptionHandler({NoResourceFoundException.class})
    public ResponseEntity<ProblemDetail> notFound(Exception e, HttpServletRequest req) {
        return build(ErrorCode.NOT_FOUND, "Không tìm thấy", List.of(), null, req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> method(HttpRequestMethodNotSupportedException e, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức không được hỗ trợ");
        decorate(pd, "METHOD_NOT_ALLOWED", List.of(), req);
        return ResponseEntity.status(405).body(pd);
    }

    /** Lỗi lúc COMMIT (ràng buộc DEFERRABLE, trigger xuất bản) — BE.md §1.4. */
    @ExceptionHandler({TransactionSystemException.class, DataIntegrityViolationException.class,
            PessimisticLockingFailureException.class, CannotAcquireLockException.class,
            org.springframework.orm.jpa.JpaSystemException.class, org.springframework.orm.ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ProblemDetail> db(Exception e, HttpServletRequest req) {
        if (e instanceof org.springframework.orm.ObjectOptimisticLockingFailureException) {
            return build(ErrorCode.VERSION_CONFLICT, "Dữ liệu đã được người khác sửa", List.of(), null, req);   // khóa lạc quan @Version
        }
        String state = sqlState(e);
        if (state != null) {
            switch (state) {
                case "23505": return build(ErrorCode.VERSION_CONFLICT, "Xung đột dữ liệu (trùng)", List.of(), null, req);
                case "23514": case "P0001": case "23502": case "23503": case "22001":
                    return build(ErrorCode.VALIDATION_FAILED, "Dữ liệu vi phạm ràng buộc", List.of(), null, req);
                case "40001": case "40P01":
                    return build(ErrorCode.DEPENDENCY_UNAVAILABLE, "Hệ thống bận, thử lại sau", List.of(), 1L, req);
                default: break;
            }
        }
        log.error("Lỗi cơ sở dữ liệu không ánh xạ (sqlState={})", state, e);
        return build(ErrorCode.INTERNAL_ERROR, "Lỗi hệ thống", List.of(), null, req);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> other(Exception e, HttpServletRequest req) {
        log.error("Lỗi không xác định", e);
        return build(ErrorCode.INTERNAL_ERROR, "Lỗi hệ thống", List.of(), null, req); // không lộ chi tiết
    }

    static String sqlState(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException s && s.getSQLState() != null) return s.getSQLState();
            if (c.getCause() == c) break;
        }
        return null;
    }

    private static ResponseEntity<ProblemDetail> build(ErrorCode code, String message, List<FieldError> fe,
                                                       Long retryAfter, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(code.httpStatus()), message);
        decorate(pd, code.name(), fe, req);
        ResponseEntity.BodyBuilder b = ResponseEntity.status(code.httpStatus());
        if (retryAfter != null) b.header(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        return b.contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    private static void decorate(ProblemDetail pd, String code, List<FieldError> fe, HttpServletRequest req) {
        pd.setProperty("code", code);
        if (!fe.isEmpty()) {
            pd.setProperty("fieldErrors", fe.stream().map(f -> Map.of("field", f.field(), "message", f.message())).toList());
        }
        pd.setProperty("requestId", String.valueOf(req.getAttribute(RequestIdFilter.ATTR)));
    }
}
