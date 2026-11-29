package vn.sakuralearn.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class UserCardProgressId implements Serializable {
    private UUID userId;
    private UUID vocabId;

    public UserCardProgressId() {}
    public UserCardProgressId(UUID userId, UUID vocabId) { this.userId = userId; this.vocabId = vocabId; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getVocabId() { return vocabId; }
    public void setVocabId(UUID vocabId) { this.vocabId = vocabId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserCardProgressId that)) return false;
        return Objects.equals(userId, that.userId) && Objects.equals(vocabId, that.vocabId);
    }

    @Override
    public int hashCode() { return Objects.hash(userId, vocabId); }
}
