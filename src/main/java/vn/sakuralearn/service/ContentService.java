package vn.sakuralearn.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.sakuralearn.config.AccessTier;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.config.FieldError;
import vn.sakuralearn.entity.JlptLevel;
import vn.sakuralearn.dto.ContentDtos.*;

/**
 * Dịch vụ ứng dụng của content: dùng chung cho controller {@code /internal/**}, {@code /api/v1/levels} và
 * {@code LocalContentClient} — hai chế độ không thể lệch nhau (M5). Mọi đọc ở đây là đọc, không transaction ghi; không gọi
 * module khác bên trong transaction (billing được hỏi qua {@link AccessPolicy} TRƯỚC khi đọc nội dung — B5).
 */
@Service
public class ContentService {
    static final int VOCAB_PAGE_SIZE = 1000;

    private final ContentQueryService repo;
    private final AccessPolicy access;
    private final EntitlementCache entitlements;

    public ContentService(ContentQueryService repo, AccessPolicy access, EntitlementCache entitlements) {
        this.repo = repo; this.access = access; this.entitlements = entitlements;
    }

    public List<LevelMeta> levels() { return repo.levels(); }

    public List<LessonSummary> publishedLessons(String level) {
        String l = level(level);
        return repo.publishedByLevel(l).stream().map(ContentService::summary).toList();
    }

    public LessonDetail lesson(UUID id, UUID userId) {
        access.requireViewable(userId, id);                                  // 404 / 403 LESSON_REQUIRES_PRO / 503
        var row = repo.findPublishedRow(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học"));
        return new LessonDetail(row.id(), row.level(), row.title(), row.description(), new Skill(row.skillId(), row.skillName()),
                row.durationMinutes(), row.accessTier(), row.sortOrder(), row.vocabCount(), row.grammarCount(),
                repo.vocab(id), repo.grammars(id), repo.quizzesPublic(id));
    }

    public FlashcardPage vocab(String level, UUID userId, String cursor) {
        String l = level(level);
        List<String> tiers = new java.util.ArrayList<>(List.of(AccessTier.FREE));
        boolean degraded = false;
        if (repo.hasNonFreePublished(l)) {                                   // chỉ hỏi billing khi thật sự cần, và đúng MỘT lần
            try {
                entitlements.of(userId).entitlements().forEach(e -> tiers.add(e.code()));
            } catch (ApiException e) {
                if (e.code() != ErrorCode.DEPENDENCY_UNAVAILABLE) throw e;
                degraded = true;                                             // đóng-an-toàn: chỉ bài free
            }
        }
        int so = Integer.MIN_VALUE, pos = -1;
        UUID lid = new UUID(0, 0);
        if (cursor != null && !cursor.isBlank()) {
            try {
                String[] p = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(":");
                so = Integer.parseInt(p[0]); lid = UUID.fromString(p[1]); pos = Integer.parseInt(p[2]);
            } catch (RuntimeException e) { throw ApiException.validation("cursor", "cursor không hợp lệ"); }
        }
        var rows = repo.vocabOfLevel(l, tiers, so, lid, pos, VOCAB_PAGE_SIZE + 1);
        boolean more = rows.size() > VOCAB_PAGE_SIZE;
        if (more) rows = rows.subList(0, VOCAB_PAGE_SIZE);
        String next = null;
        if (more) {
            var last = rows.get(rows.size() - 1);
            next = Base64.getUrlEncoder().withoutPadding().encodeToString((last.lessonSortOrder() + ":" + last.lessonId() + ":" + last.vocab().position()).getBytes(StandardCharsets.UTF_8));
        }
        List<Flashcard> cards = rows.stream().map(r -> {
            Vocab v = r.vocab();
            return new Flashcard(v.id(), v.position(), v.kanji(), v.furigana(), v.romaji(), v.hanViet(), v.meaning(), v.exampleJp(),
                    v.exampleVi(), v.tip(), v.audioUrl(), r.lessonId());
        }).toList();
        return new FlashcardPage(cards, next, degraded);
    }

    public AccessCheckResult check(AccessCheckRequest r) {
        if (r == null || r.userId() == null || r.id() == null || r.kind() == null) throw ApiException.validation("kind", "Thiếu userId/kind/id");
        UUID lessonId = switch (r.kind()) {
            case "lesson" -> r.id();
            case "vocab" -> repo.lessonOfVocab(r.id()).map(ContentQueryService.LessonRef::id).orElse(null);
            case "quiz" -> repo.lessonOfQuiz(r.id()).map(ContentQueryService.LessonRef::id).orElse(null);
            default -> throw ApiException.validation("kind", "kind phải là lesson|vocab|quiz");
        };
        if (lessonId == null) return new AccessCheckResult(false, "NOT_FOUND", null);
        var d = access.decide(r.userId(), lessonId);                         // 503 nếu bài không free và billing lỗi
        return new AccessCheckResult(d.allowed(), d.reason() == null ? null : d.reason().name(), d.lessonId());
    }

    public ExistenceCheckResult exists(ExistenceCheckRequest r) {
        if (r == null || r.kind() == null || r.ids() == null) throw ApiException.validation("ids", "Thiếu kind/ids");
        if (r.ids().size() > vn.sakuralearn.service.ContentClient.MAX_EXISTENCE_IDS) {
            throw ApiException.validation(List.of(new FieldError("ids", "Tối đa 500 id mỗi lô")));
        }
        if (r.ids().isEmpty()) return new ExistenceCheckResult(List.of());
        var present = java.util.Set.copyOf(switch (r.kind()) {
            case "lesson" -> repo.existingLessons(r.ids());
            case "vocab" -> repo.existingVocab(r.ids());
            case "quiz" -> repo.existingQuiz(r.ids());
            default -> throw ApiException.validation("kind", "kind phải là lesson|vocab|quiz");
        });
        return new ExistenceCheckResult(r.ids().stream().distinct().filter(id -> !present.contains(id)).toList());
    }

    /** Chấm quiz; KHÔNG ghi gì. Đây là đường DUY NHẤT đáp án rời content (ngoài API admin). */
    public GradeResult grade(UUID questionId, GradeRequest r) {
        if (r == null || r.userId() == null) throw ApiException.validation("userId", "Thiếu userId");
        if (r.selectedIndex() < 0 || r.selectedIndex() > 3) throw ApiException.validation("selectedIndex", "Phải từ 0 đến 3");
        var q = repo.quiz(questionId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi"));
        access.requireViewable(r.userId(), q.lessonId());
        return new GradeResult(r.selectedIndex() == q.correctIndex(), q.correctIndex(), q.explanation() == null ? "" : q.explanation(), q.lessonId());
    }

    private static String level(String s) {
        try { return JlptLevel.valueOf(s == null ? "" : s.toUpperCase()).name(); }
        catch (IllegalArgumentException e) { throw ApiException.validation("level", "Cấp độ phải là N5, N4, N3, N2 hoặc N1"); }
    }

    private static LessonSummary summary(ContentQueryService.LessonRow r) {
        return new LessonSummary(r.id(), r.level(), r.title(), r.description(), new Skill(r.skillId(), r.skillName()), r.durationMinutes(),
                r.accessTier(), r.sortOrder(), r.vocabCount(), r.grammarCount());
    }

}
