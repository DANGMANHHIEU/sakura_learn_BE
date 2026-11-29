package vn.sakuralearn.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "user_daily_activity")
@IdClass(UserDailyActivityId.class)
public class UserDailyActivity {
    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Id
    @Column(name = "activity_date", nullable = false)
    private LocalDate activityDate;

    @Column(name = "cards_reviewed", nullable = false)
    private int cardsReviewed = 0;

    @Column(name = "listening_seconds", nullable = false)
    private int listeningSeconds = 0;

    @Column(name = "xp_earned", nullable = false)
    private int xpEarned = 0;

    public UserDailyActivity() {}
    public UserDailyActivity(UUID userId, LocalDate activityDate) { this.userId = userId; this.activityDate = activityDate; }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public LocalDate getActivityDate() { return activityDate; }
    public void setActivityDate(LocalDate activityDate) { this.activityDate = activityDate; }
    public int getCardsReviewed() { return cardsReviewed; }
    public void setCardsReviewed(int cardsReviewed) { this.cardsReviewed = cardsReviewed; }
    public int getListeningSeconds() { return listeningSeconds; }
    public void setListeningSeconds(int listeningSeconds) { this.listeningSeconds = listeningSeconds; }
    public int getListeningMinutes() { return listeningSeconds / 60; }
    public void addListeningMinutes(int deltaMinutes) { this.listeningSeconds += deltaMinutes * 60; }
    public int getXpEarned() { return xpEarned; }
    public void setXpEarned(int xpEarned) { this.xpEarned = xpEarned; }
}
