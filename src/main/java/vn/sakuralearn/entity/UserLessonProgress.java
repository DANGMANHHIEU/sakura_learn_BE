package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_lesson_progress")
@IdClass(UserLessonProgressId.class)
public class UserLessonProgress {
    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Id
    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt = Instant.now();

    @Column(name = "orphaned_at")
    private Instant orphanedAt;

    public UserLessonProgress() {}
    public UserLessonProgress(UUID userId, UUID lessonId) {
        this.userId = userId;
        this.lessonId = lessonId;
        this.completedAt = Instant.now();
    }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getLessonId() { return lessonId; }
    public void setLessonId(UUID lessonId) { this.lessonId = lessonId; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getOrphanedAt() { return orphanedAt; }
    public void setOrphanedAt(Instant orphanedAt) { this.orphanedAt = orphanedAt; }
}
