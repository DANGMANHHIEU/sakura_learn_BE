package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import vn.sakuralearn.dto.ContentDtos.*;

/**
 * Hợp đồng nội bộ của content. Lỗi nghiệp vụ: {@code ApiException(NOT_FOUND | LESSON_REQUIRES_PRO | VALIDATION_FAILED |
 * DEPENDENCY_UNAVAILABLE)} — cùng mã ở local và remote (M5).
 */
@HttpExchange("/internal/v1")
public interface ContentClient {
    String AUDIENCE = "content";
    String SCOPE_READ = "content:read";
    String SCOPE_ACCESS_CHECK = "content:access-check";
    String SCOPE_GRADE = "content:grade";
    String SCOPE_EXISTS = "content:exists";
    int MAX_EXISTENCE_IDS = 500;

    @GetExchange("/levels/{level}/lessons")
    java.util.List<LessonSummary> publishedLessons(@PathVariable("level") String level);

    @GetExchange("/lessons/{id}")
    LessonDetail lesson(@PathVariable("id") UUID id, @RequestParam("userId") UUID userId);

    @GetExchange("/levels/{level}/vocab")
    FlashcardPage vocab(@PathVariable("level") String level, @RequestParam("userId") UUID userId,
                        @RequestParam(value = "cursor", required = false) String cursor);

    @PostExchange("/access-checks")
    AccessCheckResult check(@RequestBody AccessCheckRequest request);

    @PostExchange("/existence-checks")
    ExistenceCheckResult exists(@RequestBody ExistenceCheckRequest request);

    @PostExchange("/quiz-questions/{id}/grade")
    GradeResult grade(@PathVariable("id") UUID questionId, @RequestBody GradeRequest request);
}
