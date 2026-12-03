package vn.sakuralearn.service;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.config.FieldError;
import vn.sakuralearn.config.TextNormalizer;
import vn.sakuralearn.config.IdentityProperties;
import vn.sakuralearn.entity.User;
import vn.sakuralearn.entity.UserRole;
import vn.sakuralearn.entity.UserStatus;
import vn.sakuralearn.dao.UserRepository;

/**
 * Đăng ký / đăng nhập / refresh xoay vòng / đăng xuất (BE.md §3). Quy tắc:
 * <ul>
 *   <li>Không bao giờ ném lỗi BÊN TRONG transaction khi lỗi đó cần commit (vd. thu hồi cả family khi phát hiện tái sử dụng) —
 *       transaction trả kết quả, lỗi được ném sau commit.</li>
 *   <li>Cùng một thông báo {@code INVALID_CREDENTIALS} cho sai email và sai mật khẩu; email không tồn tại vẫn chạy một phép
 *       băm giả để cân thời gian.</li>
 * </ul>
 */
@Service
public class AuthService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public record Session(String accessToken, long expiresInSeconds, String refreshToken, long refreshMaxAgeSeconds) {}
    public record ClientInfo(String userAgent, String ip) {}

    private sealed interface Outcome permits Ok, Reuse, Invalid {}
    private record Ok(Session session) implements Outcome {}
    private record Reuse() implements Outcome {}
    private record Invalid() implements Outcome {}

    private final UserRepository users;
    private final RefreshTokenService tokens;
    private final TokenService jwt;
    private final TransactionTemplate tx;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummyHash = encoder.encode("sakuralearn-dummy-password");
    private final IdentityProperties props;
    private final LoginAttemptLimiter limiter;

    public AuthService(UserRepository users, RefreshTokenService tokens, TokenService jwt,
                       PlatformTransactionManager txm, IdentityProperties props, LoginAttemptLimiter limiter) {
        this.users = users; this.tokens = tokens; this.jwt = jwt; this.tx = new TransactionTemplate(txm);
        this.props = props; this.limiter = limiter;
    }

    // ---------------------------------------------------------------- register
    public Session register(String emailRaw, String password, String confirmPassword, String fullNameRaw, ClientInfo ci) {
        String email = TextNormalizer.normalize(emailRaw);
        String fullName = TextNormalizer.normalize(fullNameRaw);
        List<FieldError> errs = new java.util.ArrayList<>();
        if (email == null || email.length() > 254 || !EMAIL.matcher(email).matches()) errs.add(new FieldError("email", "Email không hợp lệ"));
        if (password == null || password.length() < 8) errs.add(new FieldError("password", "Mật khẩu tối thiểu 8 ký tự"));
        else if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) errs.add(new FieldError("password", "Mật khẩu tối đa 72 byte"));
        if (confirmPassword == null || confirmPassword.isEmpty()) errs.add(new FieldError("confirmPassword", "Vui lòng nhập lại mật khẩu"));
        else if (password != null && !password.equals(confirmPassword)) errs.add(new FieldError("confirmPassword", "Mật khẩu xác nhận không khớp"));
        if (fullName == null || fullName.isEmpty()) errs.add(new FieldError("fullName", "Vui lòng nhập họ tên"));
        else if (fullName.length() > 120) errs.add(new FieldError("fullName", "Họ tên tối đa 120 ký tự"));
        if (!errs.isEmpty()) throw ApiException.validation(errs);

        String hash = encoder.encode(password);                    // băm TRƯỚC khi mở transaction
        try {
            return tx.execute(s -> {
                if (users.existsByEmail(email)) throw new ApiException(ErrorCode.EMAIL_TAKEN, "Email đã được đăng ký");
                User u = users.saveAndFlush(User.create(email, hash, fullName, UserRole.STUDENT));
                return newSession(u, UUID.randomUUID(), ci);
            });
        } catch (DataIntegrityViolationException e) {              // đua nhau: UNIQUE (citext) bắt được
            throw new ApiException(ErrorCode.EMAIL_TAKEN, "Email đã được đăng ký");
        }
    }

    // ------------------------------------------------------------------- login
    public Session login(String emailRaw, String password, ClientInfo ci) {
        String email = TextNormalizer.normalize(emailRaw);
        if (email == null || email.isEmpty() || password == null || password.isEmpty()) throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Email hoặc mật khẩu không đúng");
        limiter.check(email);
        User u = users.findByEmail(email).orElse(null);
        boolean ok = u != null && u.passwordHash() != null && encoder.matches(password, u.passwordHash());
        if (u == null || u.passwordHash() == null) encoder.matches(password, dummyHash);      // cân thời gian
        if (!ok || u.status() != UserStatus.ACTIVE) {
            limiter.failed(email);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Email hoặc mật khẩu không đúng");
        }
        limiter.succeeded(email);
        return tx.execute(s -> {
            users.touchLastLogin(u.getId());
            return newSession(u, UUID.randomUUID(), ci);          // đăng nhập tạo family_id mới
        });
    }

    // ----------------------------------------------------------------- refresh
    public Session refresh(String refreshToken, ClientInfo ci) {
        if (refreshToken == null || refreshToken.isBlank()) throw new ApiException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã hết hạn");
        byte[] h = TokenService.hash(refreshToken);
        Outcome o = tx.execute(s -> rotate(h, ci));
        if (o instanceof Ok ok) return ok.session();
        throw new ApiException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã hết hạn");   // sau commit (thu hồi family đã được lưu)
    }

    private Outcome rotate(byte[] hash, ClientInfo ci) {
        var row = tokens.lockByHash(hash).orElse(null);
        if (row == null) return new Invalid();
        if (row.revoked()) {
            boolean grace = props.refreshGraceSeconds() > 0 && row.replaced() && row.revokedSecondsAgo() <= props.refreshGraceSeconds();
            if (!grace) {
                tokens.revokeFamily(row.familyId());              // nghi bị đánh cắp: thu hồi CẢ phiên
                return new Reuse();
            }
            // cửa sổ ân hạn (tùy chọn): nhiều tab refresh cùng lúc — cấp token anh em, KHÔNG thu hồi family
        } else if (row.expired()) {
            return new Invalid();
        }
        User u = users.findById(row.userId()).orElse(null);
        if (u == null || u.status() != UserStatus.ACTIVE) { tokens.revokeFamily(row.familyId()); return new Invalid(); }
        String next = TokenService.newRefreshToken();
        UUID nextId = tokens.insert(u.getId(), row.familyId(), TokenService.hash(next), props.refreshTtl().toSeconds(), ci.userAgent(), ci.ip());
        if (!row.revoked()) tokens.revoke(row.id(), nextId);
        return new Ok(new Session(jwt.accessToken(u), jwt.accessTtl().toSeconds(), next, props.refreshTtl().toSeconds()));
    }

    // ------------------------------------------------------------------ logout
    /** Thu hồi cả family của token đang giữ; không lỗi nếu token không tồn tại (idempotent). */
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) return;
        byte[] h = TokenService.hash(refreshToken);
        tx.executeWithoutResult(s -> tokens.lockByHash(h).ifPresent(r -> tokens.revokeFamily(r.familyId())));
    }

    // ------------------------------------------------------------------ helper
    private Session newSession(User u, UUID family, ClientInfo ci) {
        String rt = TokenService.newRefreshToken();
        tokens.insert(u.getId(), family, TokenService.hash(rt), props.refreshTtl().toSeconds(), ci.userAgent(), ci.ip());
        return new Session(jwt.accessToken(u), jwt.accessTtl().toSeconds(), rt, props.refreshTtl().toSeconds());
    }
}
