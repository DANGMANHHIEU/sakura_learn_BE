package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.sakuralearn.config.AccessTier;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;

/**
 * MỘT chính sách duy nhất cho mọi đường vào nội dung (chi tiết, vocab, access-check, grade) — BE.md §4.3.
 * Bài free KHÔNG gọi billing ⇒ không bị ảnh hưởng khi billing lỗi. Bài không free mà billing lỗi ⇒ 503 (đóng-an-toàn).
 */
@Component
public class AccessPolicy {
    public enum Reason { NOT_FOUND, REQUIRES_PRO }
    public record Decision(boolean allowed, Reason reason, UUID lessonId) {}

    private final ContentQueryService repo;
    private final EntitlementCache entitlements;

    public AccessPolicy(ContentQueryService repo, EntitlementCache entitlements) {
        this.repo = repo; this.entitlements = entitlements;
    }

    /** Quyết định (không ném 403/404) cho một bài cụ thể. */
    public Decision decide(UUID userId, UUID lessonId) {
        var l = repo.findPublishedLesson(lessonId).orElse(null);
        if (l == null) return new Decision(false, Reason.NOT_FOUND, null);
        if (!AccessTier.FREE.equals(l.accessTier()) && !entitlements.of(userId).has(l.accessTier())) {
            return new Decision(false, Reason.REQUIRES_PRO, l.id());
        }
        return new Decision(true, null, l.id());
    }

    /** Ném cùng mã lỗi cho mọi chế độ (M5): NOT_FOUND / LESSON_REQUIRES_PRO / DEPENDENCY_UNAVAILABLE. */
    public UUID requireViewable(UUID userId, UUID lessonId) {
        Decision d = decide(userId, lessonId);
        if (d.allowed()) return d.lessonId();
        throw switch (d.reason()) {
            case NOT_FOUND -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học");
            case REQUIRES_PRO -> new ApiException(ErrorCode.LESSON_REQUIRES_PRO, "Bài học này thuộc gói Pro.");
        };
    }
}
