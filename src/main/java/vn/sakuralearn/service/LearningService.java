package vn.sakuralearn.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.config.FieldError;
import vn.sakuralearn.dto.ContentDtos.*;

/**
 * Các thao tác ghi của học viên. MẪU CHUNG (BE.md §5.2):
 * <ol>
 *   <li>(NGOÀI transaction) hỏi content: {@code access-checks} hoặc {@code grade} — không allowed ⇒ ném lỗi, KHÔNG ghi gì (B5/M3);</li>
 *   <li>BEGIN → ghi tiến độ → {@code touch_streak} → {@code award_xp} (thứ tự cố định) → COMMIT.</li>
 * </ol>
 * Kiểm quyền ở cả ba thao tác ghi: thiếu một chỗ là người dùng Free farm XP bài Pro.
 */
@Service
public class LearningService {
    static final int XP_LESSON = 50, XP_QUIZ = 20, XP_CARD = 10;
    static final Set<String> CARD_STATUSES = Set.of("mastered", "review");

    public record XpResult(int xpAwarded, long totalXp) {}
    public record QuizAnswerResult(boolean correct, int correctIndex, String explanation, int xpAwarded, long totalXp) {}
    public record Daily(int cardsDone, int cardsGoal, int listeningMinutes, int listeningGoal) {}
    public record MeStats(long xp, int streakDays, List<UUID> completedLessonIds, Daily daily) {}

    private final ContentClient content;
    private final LearningWriteService write;
    private final ProgressService read;
    private final TransactionTemplate tx;

    public LearningService(ContentClient content, LearningWriteService write, ProgressService read,
                           PlatformTransactionManager txm) {
        this.content = content; this.write = write; this.read = read; this.tx = new TransactionTemplate(txm);
    }

    public QuizAnswerResult answerQuiz(UUID user, UUID questionId, Integer selectedIndex) {
        if (selectedIndex == null || selectedIndex < 0 || selectedIndex > 3) throw ApiException.validation("selectedIndex", "Phải từ 0 đến 3");
        GradeResult g = content.grade(questionId, new GradeRequest(user, selectedIndex));       // ngoài transaction; 404/403/503 ⇒ chưa ghi gì
        return tx.execute(s -> {
            write.insertQuizAttempt(user, questionId, selectedIndex, g.correct());
            write.touchStreak(user);
            int xp = g.correct() ? write.awardXp(user, "quiz", questionId, XP_QUIZ) : 0;       // đúng lần đầu (kể cả từng sai) ⇒ +20 một lần/câu
            return new QuizAnswerResult(g.correct(), g.correctIndex(), g.explanation(), xp, write.totalXp(user));
        });
    }

    public XpResult setLessonProgress(UUID user, UUID lessonId, Boolean completed) {
        if (completed == null) throw ApiException.validation("completed", "Thiếu completed");
        if (!completed) {   // bỏ hoàn thành: không cần gọi content, không đụng xp_events, không touch_streak
            return tx.execute(s -> { write.deleteLessonProgress(user, lessonId); return new XpResult(0, write.totalXp(user)); });
        }
        requireAllowed(content.check(new AccessCheckRequest(user, "lesson", lessonId)));
        return tx.execute(s -> {
            write.upsertLessonCompleted(user, lessonId);
            write.touchStreak(user);
            int xp = write.awardXp(user, "lesson", lessonId, XP_LESSON);
            return new XpResult(xp, write.totalXp(user));
        });
    }

    public XpResult setCardStatus(UUID user, UUID vocabId, String status) {
        if (status == null || !CARD_STATUSES.contains(status)) throw ApiException.validation("status", "status phải là mastered hoặc review");
        requireAllowed(content.check(new AccessCheckRequest(user, "vocab", vocabId)));
        return tx.execute(s -> {
            write.upsertCard(user, vocabId, status);
            write.touchStreak(user);                 // khóa user_stats TRƯỚC, rồi mới tới user_daily_activity — cùng thứ tự với quiz/bài
            write.bumpCardsReviewed(user);           // (đảo thứ tự ⇒ hai request song song cùng người dùng có thể deadlock ⇒ 503)
            int xp = "mastered".equals(status) ? write.awardXp(user, "card", vocabId, XP_CARD) : 0;
            return new XpResult(xp, write.totalXp(user));
        });
    }

    public MeStats stats(UUID user) {
        var s = write.stats(user);
        return new MeStats(s.xp(), s.streakDays(), read.completedLessons(user), new Daily(s.cardsDone(), s.cardsGoal(), s.listeningMinutes(), s.listeningGoal()));
    }

    public LearningWriteService.Settings updateSettings(UUID user, Integer cards, Integer listening, String level) {
        List<FieldError> errs = new java.util.ArrayList<>();
        if (cards != null && (cards < 1 || cards > 500)) errs.add(new FieldError("dailyCardsGoal", "Từ 1 đến 500"));
        if (listening != null && (listening < 1 || listening > 600)) errs.add(new FieldError("dailyListeningGoalMin", "Từ 1 đến 600"));
        if (level != null && !List.of("N5", "N4", "N3", "N2", "N1").contains(level)) errs.add(new FieldError("lastLevel", "Phải là N5…N1"));
        if (!errs.isEmpty()) throw ApiException.validation(errs);
        return tx.execute(s -> write.updateSettings(user, cards, listening, level));
    }

    private static void requireAllowed(AccessCheckResult r) {
        if (r.allowed()) return;
        if ("REQUIRES_PRO".equals(r.reason())) throw new ApiException(ErrorCode.LESSON_REQUIRES_PRO, "Bài học này thuộc gói Pro.");
        throw new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy");
    }
}
