package vn.sakuralearn.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sakuralearn.dto.ContentDtos.*;

/**
 * Phía ĐỌC của content bằng SQL tường minh. Quiz học viên đọc từ view {@code quiz_questions_public}: đáp án không bao giờ
 * được nạp vào đối tượng trả cho học viên. Danh sách bài dùng view {@code v_lesson_summary} (một câu, không N+1);
 * mọi truy vấn lọc {@code deleted_at IS NULL} bằng JOIN nên bài xóa mềm được coi là "không tồn tại" (404 / missing).
 */
@Service
@Transactional(readOnly = true)
public class ContentQueryService {
    public record LessonRef(UUID id, String accessTier) {}
    public record LessonRow(UUID id, String level, String title, String description, UUID skillId, String skillName,
                            int durationMinutes, String accessTier, int sortOrder, int vocabCount, int grammarCount) {}
    public record VocabRow(UUID lessonId, int lessonSortOrder, Vocab vocab) {}
    public record QuizRow(UUID id, UUID lessonId, String question, String hint, List<String> options, int correctIndex, String explanation) {}

    private final JdbcClient jdbc;

    public ContentQueryService(JdbcClient jdbc) { this.jdbc = jdbc; }

    public List<LevelMeta> levels() {
        return jdbc.sql("SELECT level::text, label, title, vocab_goal, grammar_goal, sample_sentence_jp FROM jlpt_levels ORDER BY sort_order")
                .query((rs, i) -> new LevelMeta(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6))).list();
    }

    public List<LessonRow> publishedByLevel(String level) {
        return jdbc.sql("SELECT id, level::text AS level, title, description, skill_id, skill_name, duration_minutes, access_tier, sort_order, "
                        + "vocab_count, grammar_count FROM v_lesson_summary WHERE level = CAST(:l AS jlpt_level) AND status = 'published' "
                        + "ORDER BY sort_order, id")
                .param("l", level).query(LESSON_ROW).list();
    }

    public Optional<LessonRow> findPublishedRow(UUID id) {
        return jdbc.sql("SELECT id, level::text AS level, title, description, skill_id, skill_name, duration_minutes, access_tier, sort_order, "
                        + "vocab_count, grammar_count FROM v_lesson_summary WHERE id = :id AND status = 'published'")
                .param("id", id).query(LESSON_ROW).optional();
    }

    public Optional<LessonRef> findPublishedLesson(UUID id) {
        return jdbc.sql("SELECT id, access_tier FROM lessons WHERE id = :id AND status = 'published' AND deleted_at IS NULL")
                .param("id", id).query((rs, i) -> new LessonRef(rs.getObject(1, UUID.class), rs.getString(2))).optional();
    }

    public Optional<LessonRef> lessonOfVocab(UUID vocabId) {
        return jdbc.sql("SELECT l.id, l.access_tier FROM vocab_items v JOIN lessons l ON l.id = v.lesson_id "
                        + "WHERE v.id = :id AND l.status = 'published' AND l.deleted_at IS NULL")
                .param("id", vocabId).query((rs, i) -> new LessonRef(rs.getObject(1, UUID.class), rs.getString(2))).optional();
    }

    public Optional<LessonRef> lessonOfQuiz(UUID quizId) {
        return jdbc.sql("SELECT l.id, l.access_tier FROM quiz_questions q JOIN lessons l ON l.id = q.lesson_id "
                        + "WHERE q.id = :id AND l.status = 'published' AND l.deleted_at IS NULL")
                .param("id", quizId).query((rs, i) -> new LessonRef(rs.getObject(1, UUID.class), rs.getString(2))).optional();
    }

    public List<Vocab> vocab(UUID lessonId) {
        return jdbc.sql("SELECT id, position, kanji, furigana, romaji, han_viet, meaning, example_jp, example_vi, tip, audio_url "
                        + "FROM vocab_items WHERE lesson_id = :l ORDER BY position")
                .param("l", lessonId).query((rs, i) -> vocabOf(rs)).list();
    }

    public List<Grammar> grammars(UUID lessonId) {
        return jdbc.sql("SELECT id, position, pattern, structure, meaning, nuance, example_jp, example_vi FROM grammar_patterns "
                        + "WHERE lesson_id = :l ORDER BY position")
                .param("l", lessonId)
                .query((rs, i) -> new Grammar(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getString(7), rs.getString(8))).list();
    }

    /** Từ view công khai — không có correct_index/explanation. */
    public List<QuizPublic> quizzesPublic(UUID lessonId) {
        return jdbc.sql("SELECT id, question, hint, options FROM quiz_questions_public WHERE lesson_id = :l ORDER BY position")
                .param("l", lessonId)
                .query((rs, i) -> new QuizPublic(rs.getObject(1, UUID.class), rs.getString(2),
                        List.of((String[]) rs.getArray(4).getArray()), rs.getString(3))).list();
    }

    /** Từ vựng các bài published của cấp thuộc {@code allowedCodes}; keyset theo (sort_order, lesson id, position). */
    public List<VocabRow> vocabOfLevel(String level, List<String> tiers, int afterSort, UUID afterLesson, int afterPos, int limit) {
        String tierArray = "{" + String.join(",", tiers.stream().map(t -> "\"" + t.replace("\"", "") + "\"").toList()) + "}";
        return jdbc.sql("SELECT l.id AS lesson_id, l.sort_order, v.id, v.position, v.kanji, v.furigana, v.romaji, v.han_viet, v.meaning, "
                        + "v.example_jp, v.example_vi, v.tip, v.audio_url FROM lessons l JOIN vocab_items v ON v.lesson_id = l.id "
                        + "WHERE l.level = CAST(:lv AS jlpt_level) AND l.status = 'published' AND l.deleted_at IS NULL "
                        + "AND l.access_tier = ANY (CAST(:tiers AS text[])) "
                        + "AND (l.sort_order, l.id, v.position) > (:so, CAST(:lid AS uuid), :pos) "
                        + "ORDER BY l.sort_order, l.id, v.position LIMIT :lim")
                .param("lv", level).param("tiers", tierArray).param("so", afterSort).param("lid", afterLesson.toString())
                .param("pos", afterPos).param("lim", limit)
                .query((rs, i) -> new VocabRow(rs.getObject("lesson_id", UUID.class), rs.getInt("sort_order"),
                        new Vocab(rs.getObject("id", UUID.class), rs.getInt("position"), rs.getString("kanji"), rs.getString("furigana"),
                                rs.getString("romaji"), rs.getString("han_viet"), rs.getString("meaning"), rs.getString("example_jp"),
                                rs.getString("example_vi"), rs.getString("tip"), rs.getString("audio_url")))).list();
    }

    /** Có bài published không-free trong cấp? (quyết định có cần hỏi billing hay không). */
    public boolean hasNonFreePublished(String level) {
        return Boolean.TRUE.equals(jdbc.sql("SELECT EXISTS (SELECT 1 FROM lessons WHERE level = CAST(:lv AS jlpt_level) AND status = 'published' "
                + "AND deleted_at IS NULL AND access_tier <> 'free')").param("lv", level).query(Boolean.class).single());
    }

    public Optional<QuizRow> quiz(UUID quizId) {
        return jdbc.sql("SELECT id, lesson_id, question, hint, options, correct_index, explanation FROM quiz_questions WHERE id = :id")
                .param("id", quizId)
                .query((rs, i) -> new QuizRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4),
                        List.of((String[]) rs.getArray(5).getArray()), rs.getInt(6), rs.getString(7))).optional();
    }

    public List<UUID> existingLessons(List<UUID> ids) {
        return jdbc.sql("SELECT id FROM lessons WHERE id = ANY (CAST(:ids AS uuid[])) AND deleted_at IS NULL")
                .param("ids", arr(ids)).query(UUID.class).list();
    }

    public List<UUID> existingVocab(List<UUID> ids) {
        return jdbc.sql("SELECT v.id FROM vocab_items v JOIN lessons l ON l.id = v.lesson_id WHERE v.id = ANY (CAST(:ids AS uuid[])) AND l.deleted_at IS NULL")
                .param("ids", arr(ids)).query(UUID.class).list();
    }

    public List<UUID> existingQuiz(List<UUID> ids) {
        return jdbc.sql("SELECT q.id FROM quiz_questions q JOIN lessons l ON l.id = q.lesson_id WHERE q.id = ANY (CAST(:ids AS uuid[])) AND l.deleted_at IS NULL")
                .param("ids", arr(ids)).query(UUID.class).list();
    }

    private static String arr(List<UUID> ids) { return "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}"; }

    private static Vocab vocabOf(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Vocab(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10), rs.getString(11));
    }

    private static final org.springframework.jdbc.core.RowMapper<LessonRow> LESSON_ROW = (rs, i) -> new LessonRow(
            rs.getObject("id", UUID.class), rs.getString("level"), rs.getString("title"), rs.getString("description"),
            rs.getObject("skill_id", UUID.class), rs.getString("skill_name"), rs.getInt("duration_minutes"), rs.getString("access_tier"),
            rs.getInt("sort_order"), rs.getInt("vocab_count"), rs.getInt("grammar_count"));
}
