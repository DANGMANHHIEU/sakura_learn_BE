package vn.sakuralearn.service;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ghi tiến độ / XP / streak bằng SQL tường minh và hàm DB ({@code award_xp}, {@code touch_streak}).
 * <p>
 * Vì sao KHÔNG dùng "đọc entity → cộng trong Java → lưu": hai request cùng người dùng chạy song song sẽ ghi đè nhau
 * (mất XP/streak, hoặc trùng khóa ⇒ 409/500). {@code award_xp} và các câu UPSERT làm việc đó nguyên tử trong DB và idempotent.
 * Mọi hàm PHẢI chạy trong transaction của người gọi (JdbcClient dùng chung connection với JpaTransactionManager).
 * Thứ tự gọi cố định: ghi tiến độ → touch_streak → award_xp (tránh deadlock giữa các request cùng người dùng).
 */
@Service
@Transactional
public class LearningWriteService {

    public record Stats(long xp, int streakDays, int cardsDone, int listeningMinutes, int cardsGoal, int listeningGoal) {}
    public record Settings(int dailyCardsGoal, int dailyListeningGoalMin, String lastLevel) {}

    private final JdbcClient jdbc;

    public LearningWriteService(JdbcClient jdbc) { this.jdbc = jdbc; }

    public void insertQuizAttempt(UUID user, UUID question, int selected, boolean correct) {
        jdbc.sql("INSERT INTO quiz_attempts (user_id, question_id, selected_index, is_correct) VALUES (:u, :q, :s, :c)")
                .param("u", user).param("q", question).param("s", selected).param("c", correct).update();
    }

    /** @return true nếu vừa chèn dòng mới (hoặc gỡ dấu mồ côi); false nếu đã hoàn thành trước đó */
    public boolean upsertLessonCompleted(UUID user, UUID lesson) {
        return jdbc.sql("INSERT INTO user_lesson_progress (user_id, lesson_id) VALUES (:u, :l) "
                        + "ON CONFLICT (user_id, lesson_id) DO UPDATE SET orphaned_at = NULL WHERE user_lesson_progress.orphaned_at IS NOT NULL")
                .param("u", user).param("l", lesson).update() > 0;
    }

    public int deleteLessonProgress(UUID user, UUID lesson) {
        return jdbc.sql("DELETE FROM user_lesson_progress WHERE user_id = :u AND lesson_id = :l").param("u", user).param("l", lesson).update();
    }

    public void upsertCard(UUID user, UUID vocab, String status) {
        jdbc.sql("INSERT INTO user_card_progress (user_id, vocab_id, status, correct_count, wrong_count, last_reviewed_at) "
                        + "VALUES (:u, :v, :s, CASE WHEN :s = 'mastered' THEN 1 ELSE 0 END, CASE WHEN :s = 'review' THEN 1 ELSE 0 END, now()) "
                        + "ON CONFLICT (user_id, vocab_id) DO UPDATE SET status = EXCLUDED.status, "
                        + "correct_count = user_card_progress.correct_count + EXCLUDED.correct_count, "
                        + "wrong_count = user_card_progress.wrong_count + EXCLUDED.wrong_count, last_reviewed_at = now(), orphaned_at = NULL")
                .param("u", user).param("v", vocab).param("s", status).update();
    }

    public void bumpCardsReviewed(UUID user) {
        jdbc.sql("INSERT INTO user_daily_activity (user_id, activity_date, cards_reviewed) VALUES (:u, vn_today(), 1) "
                        + "ON CONFLICT (user_id, activity_date) DO UPDATE SET cards_reviewed = user_daily_activity.cards_reviewed + 1")
                .param("u", user).update();
    }

    public int touchStreak(UUID user) {
        return jdbc.sql("SELECT touch_streak(:u)").param("u", user).query(Integer.class).single();
    }

    /** @return số XP VỪA cộng (0 nếu nguồn này đã được cộng trước đó — idempotent theo (user, source, ref)) */
    public int awardXp(UUID user, String source, UUID ref, int points) {
        return jdbc.sql("SELECT award_xp(:u, :s, :r, :p)").param("u", user).param("s", source).param("r", ref).param("p", points)
                .query(Integer.class).single();
    }

    @Transactional(readOnly = true)
    public long totalXp(UUID user) {
        return jdbc.sql("SELECT COALESCE((SELECT total_xp FROM user_stats WHERE user_id = :u), 0)").param("u", user).query(Long.class).single();
    }

    /** MỘT câu SQL; streak quy đổi theo giờ VN: bỏ lỡ một ngày trở lên ⇒ hiển thị 0. */
    @Transactional(readOnly = true)
    public Stats stats(UUID user) {
        return jdbc.sql("SELECT COALESCE(s.total_xp, 0) AS xp, "
                        + "CASE WHEN s.last_active_date >= vn_today() - 1 THEN s.current_streak ELSE 0 END AS streak, "
                        + "COALESCE(d.cards_reviewed, 0) AS cards, COALESCE(d.listening_seconds, 0) / 60 AS listening, "
                        + "COALESCE(us.daily_cards_goal, 20) AS cards_goal, COALESCE(us.daily_listening_goal_min, 10) AS listening_goal "
                        + "FROM (SELECT CAST(:u AS uuid) AS uid) x LEFT JOIN user_stats s ON s.user_id = x.uid "
                        + "LEFT JOIN user_daily_activity d ON d.user_id = x.uid AND d.activity_date = vn_today() "
                        + "LEFT JOIN user_settings us ON us.user_id = x.uid")
                .param("u", user.toString())
                .query((rs, i) -> new Stats(rs.getLong("xp"), rs.getInt("streak"), rs.getInt("cards"), rs.getInt("listening"),
                        rs.getInt("cards_goal"), rs.getInt("listening_goal"))).single();
    }

    @Transactional(readOnly = true)
    public Settings settings(UUID user) {
        return jdbc.sql("SELECT COALESCE(us.daily_cards_goal, 20), COALESCE(us.daily_listening_goal_min, 10), COALESCE(us.last_level, 'N5') "
                        + "FROM (SELECT CAST(:u AS uuid) AS uid) x LEFT JOIN user_settings us ON us.user_id = x.uid")
                .param("u", user.toString())
                .query((rs, i) -> new Settings(rs.getInt(1), rs.getInt(2), rs.getString(3))).single();
    }

    public Settings updateSettings(UUID user, Integer cards, Integer listening, String level) {
        String lv = level == null || level.isBlank() ? null : level.toUpperCase();
        jdbc.sql("INSERT INTO user_settings (user_id, daily_cards_goal, daily_listening_goal_min, last_level) "
                        + "VALUES (:u, COALESCE(:c, 20), COALESCE(:l, 10), COALESCE(:lv, 'N5')) "
                        + "ON CONFLICT (user_id) DO UPDATE SET daily_cards_goal = COALESCE(:c, user_settings.daily_cards_goal), "
                        + "daily_listening_goal_min = COALESCE(:l, user_settings.daily_listening_goal_min), "
                        + "last_level = COALESCE(:lv, user_settings.last_level)")
                .param("u", user).param("c", cards).param("l", listening).param("lv", lv).update();
        return jdbc.sql("SELECT daily_cards_goal, daily_listening_goal_min, last_level FROM user_settings WHERE user_id = :u").param("u", user)
                .query((rs, i) -> new Settings(rs.getInt(1), rs.getInt(2), rs.getString(3))).single();
    }

    /** Xóa dữ liệu học tập của người dùng ở cả 7 bảng, gồm {@code xp_events} (idempotent). */
    public int deleteAllForUser(UUID user) {
        int n = 0;
        for (String t : List.of("user_settings", "user_lesson_progress", "user_card_progress", "quiz_attempts", "xp_events", "user_stats", "user_daily_activity")) {
            n += jdbc.sql("DELETE FROM " + t + " WHERE user_id = :u").param("u", user).update();
        }
        return n;
    }
}
