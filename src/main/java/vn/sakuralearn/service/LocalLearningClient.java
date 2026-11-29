package vn.sakuralearn.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
@Component
class LocalLearningClient implements LearningClient {
    private final ProgressService progress;

    LocalLearningClient(ProgressService progress) { this.progress = progress; }

    @Override public List<UUID> completedLessons(UUID userId) { return progress.completedLessons(userId); }
    @Override public Map<UUID, String> cardStatuses(UUID userId) { return progress.cardStatuses(userId); }
}
