package vn.sakuralearn.dto;

import java.util.List;
import java.util.UUID;
import vn.sakuralearn.dto.ContentDtos.*;

/** Dạng JSON trả cho FE (FE.md §5.1 / §10.3). */
public final class LessonViews {
    private LessonViews() {}

    public record LessonSummaryView(UUID id, String level, String title, String description, Skill skill, int durationMinutes,
                                    String accessTier, int sortOrder, int vocabCount, int grammarCount, boolean locked, boolean completed) {}

    public record LessonDetailView(UUID id, String level, String title, String description, Skill skill, int durationMinutes,
                                   String accessTier, int sortOrder, int vocabCount, int grammarCount,
                                   List<Vocab> vocab, List<Grammar> grammars, List<QuizPublic> quizzes, boolean completed) {}

    public record FlashcardView(UUID id, int position, String kanji, String furigana, String romaji, String hanViet, String meaning,
                                String exampleJp, String exampleVi, String tip, String audioUrl, UUID lessonId, String status) {}
}
