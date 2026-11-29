package vn.sakuralearn.dto;

import java.util.List;
import java.util.UUID;

/** DTO bất biến của hợp đồng content (M4). Trường mới chỉ được THÊM, tùy chọn (ARCHITECTURE §11.2). */
public final class ContentDtos {
    private ContentDtos() {}

    public record LevelMeta(String level, String label, String title, String vocabGoal, String grammarGoal, String sampleSentenceJp) {}

    public record Skill(UUID id, String name) {}

    /** Bài đã xuất bản của một cấp — KHÔNG gắn người dùng (BFF tự tính locked/completed). */
    public record LessonSummary(UUID id, String level, String title, String description, Skill skill, int durationMinutes,
                                String accessTier, int sortOrder, int vocabCount, int grammarCount) {}

    public record Vocab(UUID id, int position, String kanji, String furigana, String romaji, String hanViet, String meaning,
                        String exampleJp, String exampleVi, String tip, String audioUrl) {}

    public record Grammar(UUID id, int position, String pattern, String structure, String meaning, String nuance,
                          String exampleJp, String exampleVi) {}

    /** Câu hỏi phía học viên: KHÔNG có đáp án đúng (đáp án chỉ rời content qua grade). */
    public record QuizPublic(UUID id, String question, List<String> options, String hint) {}

    public record LessonDetail(UUID id, String level, String title, String description, Skill skill, int durationMinutes,
                               String accessTier, int sortOrder, int vocabCount, int grammarCount,
                               List<Vocab> vocab, List<Grammar> grammars, List<QuizPublic> quizzes) {}

    public record Flashcard(UUID id, int position, String kanji, String furigana, String romaji, String hanViet, String meaning,
                            String exampleJp, String exampleVi, String tip, String audioUrl, UUID lessonId) {}

    /** Trang flashcard có trần kích thước; {@code nextCursor} khác null nếu còn nữa; {@code degraded}: billing lỗi ⇒ chỉ có bài free. */
    public record FlashcardPage(List<Flashcard> cards, String nextCursor, boolean degraded) {}

    public record AccessCheckRequest(UUID userId, String kind, UUID id) {}

    /** {@code reason}: null | NOT_FOUND | REQUIRES_PRO. Không ném 403 — người gọi quyết định cách xử lý. */
    public record AccessCheckResult(boolean allowed, String reason, UUID lessonId) {}

    public record ExistenceCheckRequest(String kind, List<UUID> ids) {}

    public record ExistenceCheckResult(List<UUID> missing) {}

    public record GradeRequest(UUID userId, int selectedIndex) {}

    public record GradeResult(boolean correct, int correctIndex, String explanation, UUID lessonId) {}
}
