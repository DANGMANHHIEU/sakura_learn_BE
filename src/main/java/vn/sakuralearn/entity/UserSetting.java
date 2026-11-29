package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_settings")
public class UserSetting {
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "daily_cards_goal", nullable = false)
    private short dailyCardsGoal = 20;

    @Column(name = "daily_listening_goal_min", nullable = false)
    private short dailyListeningGoalMin = 10;

    @Column(name = "last_level", nullable = false, length = 2)
    private String lastLevel = "N5";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public UserSetting() {}
    public UserSetting(UUID userId) { this.userId = userId; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public short getDailyCardsGoal() { return dailyCardsGoal; }
    public void setDailyCardsGoal(short dailyCardsGoal) { this.dailyCardsGoal = dailyCardsGoal; }
    public short getDailyListeningGoalMin() { return dailyListeningGoalMin; }
    public void setDailyListeningGoalMin(short dailyListeningGoalMin) { this.dailyListeningGoalMin = dailyListeningGoalMin; }
    public String getLastLevel() { return lastLevel; }
    public void setLastLevel(String lastLevel) { this.lastLevel = lastLevel; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
