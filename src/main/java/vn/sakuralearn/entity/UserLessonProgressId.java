package vn.sakuralearn.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class UserLessonProgressId implements Serializable {
    private UUID userId;
    private UUID lessonId;

    public UserLessonProgressId() {}
    public UserLessonProgressId(UUID userId, UUID lessonId) { this.userId = userId; this.lessonId = lessonId; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getLessonId() { return lessonId; }
    public void setLessonId(UUID lessonId) { this.lessonId = lessonId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserLessonProgressId that)) return false;
        return Objects.equals(userId, that.userId) && Objects.equals(lessonId, that.lessonId);
    }

    @Override
    public int hashCode() { return Objects.hash(userId, lessonId); }
}
