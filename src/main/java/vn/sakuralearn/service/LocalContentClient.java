package vn.sakuralearn.service;

import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.sakuralearn.dto.ContentDtos.*;

/** Local: gọi thẳng {@link ContentService} (cùng service mà controller /internal/** dùng); không né được kiểm quyền (M10). */
@Component
class LocalContentClient implements ContentClient {
    private final ContentService content;

    LocalContentClient(ContentService content) { this.content = content; }

    @Override public List<LessonSummary> publishedLessons(String level) { return content.publishedLessons(level); }
    @Override public LessonDetail lesson(UUID id, UUID userId) { return content.lesson(id, userId); }
    @Override public FlashcardPage vocab(String level, UUID userId, String cursor) { return content.vocab(level, userId, cursor); }
    @Override public AccessCheckResult check(AccessCheckRequest request) { return content.check(request); }
    @Override public ExistenceCheckResult exists(ExistenceCheckRequest request) { return content.exists(request); }
    @Override public GradeResult grade(UUID questionId, GradeRequest request) { return content.grade(questionId, request); }
}
