package vn.sakuralearn.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** Hợp đồng nội bộ của learning (cả hai bỏ dòng orphaned_at). Sự kiện đến learning đi qua /events (outbox), không qua interface này. */
@HttpExchange("/internal/v1")
public interface LearningClient {
    String AUDIENCE = "learning";
    String SCOPE_READ = "learning:read";

    @GetExchange("/users/{userId}/completed-lessons")
    List<UUID> completedLessons(@PathVariable("userId") UUID userId);

    /** {@code vocabId → "mastered" | "review"} */
    @GetExchange("/users/{userId}/card-statuses")
    Map<UUID, String> cardStatuses(@PathVariable("userId") UUID userId);
}
