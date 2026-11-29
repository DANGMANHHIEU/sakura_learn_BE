package vn.sakuralearn.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** DTO của Admin CMS (FE.md §5.1, §10.1). Phía admin CÓ đáp án quiz. */
public final class AdminDtos {
    private AdminDtos() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SkillRef(UUID id, String name) {}

    // ---------------------------------------------------------------- vào
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record VocabIn(UUID id, String kanji, String furigana, String romaji, String hanViet, String meaning, String exampleJp,
                          String exampleVi, String tip, String audioUrl) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GrammarIn(UUID id, String pattern, String structure, String meaning, String nuance, String exampleJp, String exampleVi) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record QuizIn(UUID id, String question, String hint, List<String> options, Integer correctIndex, String explanation) {}

    /** {@code skillId} hoặc {@code skill.id} (FE gửi cả đối tượng) hoặc {@code skill.name} (nhập JSON: theo TÊN). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LessonIn(UUID id, String level, UUID skillId, SkillRef skill, String title, String description, Integer durationMinutes,
                           String accessTier, String status, Integer sortOrder, Integer version,
                           List<VocabIn> vocab, List<GrammarIn> grammars, List<QuizIn> quizzes) {}

    public record StatusOrTier(String status, String accessTier) {}
    public record ReorderIn(String level, List<UUID> orderedIds) {}
    public record SkillIn(String name) {}

    // ---------------------------------------------------------------- ra
    public record VocabOut(UUID id, int position, String kanji, String furigana, String romaji, String hanViet, String meaning,
                           String exampleJp, String exampleVi, String tip, String audioUrl) {}
    public record GrammarOut(UUID id, int position, String pattern, String structure, String meaning, String nuance, String exampleJp, String exampleVi) {}
    public record QuizOut(UUID id, String question, String hint, List<String> options, int correctIndex, String explanation) {}

    public record AdminLesson(UUID id, String level, String title, String description, SkillRef skill, int durationMinutes, String accessTier,
                              String status, int sortOrder, int vocabCount, int grammarCount, int version, Instant createdAt, Instant updatedAt,
                              List<VocabOut> vocab, List<GrammarOut> grammars, List<QuizOut> quizzes) {}

    public record AdminLessonRow(UUID id, String level, String title, String description, SkillRef skill, int durationMinutes, String accessTier,
                                 String status, int sortOrder, int vocabCount, int grammarCount, int quizCount, String firstGrammar,
                                 int version, Instant updatedAt) {}

    public record Page<T>(List<T> content, int page, int size, long totalElements) {}

    public record Stats(long totalLessons, long published, long totalFlashcards, long drafts) {}

    public record ImportError(String path, String message) {}
    public record ImportReport(int toCreate, int toUpdate, int toSoftDelete, List<ImportError> errors) {}
}
