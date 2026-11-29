package vn.sakuralearn.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import vn.sakuralearn.config.FieldError;
import vn.sakuralearn.dto.AdminDtos.*;
import vn.sakuralearn.entity.JlptLevel;

/**
 * Bộ ràng buộc ĐẦU VÀO (BE.md §4.9, khớp cột DDL) — dùng cho PUT/POST và NHẬP JSON (cùng một bộ, mọi lỗi gom lại với đường dẫn JSON).
 * Nháp được phép thiếu nội dung; ≥1 từ/ngữ pháp/quiz chỉ bắt buộc khi {@code published} ({@link #publishErrors}).
 */
public final class LessonValidator {
    static final Pattern TIER = Pattern.compile("^[a-z][a-z0-9_]{1,29}$");
    public static final int MAX_VOCAB = 200, MAX_GRAMMAR = 50, MAX_QUIZ = 50;

    private LessonValidator() {}

    public static List<FieldError> validate(LessonIn in, String prefix) {
        List<FieldError> e = new ArrayList<>();
        String p = prefix == null ? "" : prefix;
        String title = TextClean.req(in.title());
        if (title.isEmpty() || title.length() > 255) e.add(new FieldError(p + "title", "Tiêu đề 1–255 ký tự"));
        if (TextClean.req(in.description()).isEmpty()) e.add(new FieldError(p + "description", "Mô tả không được rỗng"));
        if (in.durationMinutes() == null || in.durationMinutes() < 1 || in.durationMinutes() > 600) e.add(new FieldError(p + "durationMinutes", "Thời lượng 1–600 phút"));
        try { JlptLevel.valueOf(in.level() == null ? "" : in.level()); } catch (IllegalArgumentException ex) { e.add(new FieldError(p + "level", "Cấp độ phải là N5…N1")); }
        String tier = in.accessTier() == null ? "free" : in.accessTier();
        if (!tier.equals("free") && !TIER.matcher(tier).matches()) e.add(new FieldError(p + "accessTier", "Gói phải là free hoặc một mã quyền hợp lệ"));
        if (in.status() != null && !in.status().equals("draft") && !in.status().equals("published")) e.add(new FieldError(p + "status", "Trạng thái phải là draft hoặc published"));
        if (in.skillId() == null && (in.skill() == null || (in.skill().id() == null && TextClean.req(in.skill().name()).isEmpty()))) {
            e.add(new FieldError(p + "skill", "Cần chọn kỹ năng"));
        } else if (in.skill() != null && in.skill().id() == null && in.skillId() == null && TextClean.req(in.skill().name()).length() > 80) {
            e.add(new FieldError(p + "skill.name", "Tên kỹ năng tối đa 80 ký tự"));
        }
        List<VocabIn> vocab = in.vocab() == null ? List.of() : in.vocab();
        List<GrammarIn> grammars = in.grammars() == null ? List.of() : in.grammars();
        List<QuizIn> quizzes = in.quizzes() == null ? List.of() : in.quizzes();
        if (vocab.size() > MAX_VOCAB) e.add(new FieldError(p + "vocab", "Tối đa " + MAX_VOCAB + " từ vựng"));
        if (grammars.size() > MAX_GRAMMAR) e.add(new FieldError(p + "grammars", "Tối đa " + MAX_GRAMMAR + " mẫu ngữ pháp"));
        if (quizzes.size() > MAX_QUIZ) e.add(new FieldError(p + "quizzes", "Tối đa " + MAX_QUIZ + " câu hỏi"));
        Set<UUID> seen = new HashSet<>();
        for (int i = 0; i < vocab.size() && i < MAX_VOCAB + 1; i++) {
            VocabIn v = vocab.get(i);
            String q = p + "vocab[" + i + "].";
            if (v == null) { e.add(new FieldError(p + "vocab[" + i + "]", "Dòng rỗng")); continue; }
            if (v.id() != null && !seen.add(v.id())) e.add(new FieldError(q + "id", "Trùng id dòng con"));
            len(e, q + "kanji", TextClean.req(v.kanji()), 1, 100, true);
            len(e, q + "furigana", TextClean.req(v.furigana()), 1, 150, true);
            if (TextClean.req(v.meaning()).isEmpty()) e.add(new FieldError(q + "meaning", "Nghĩa không được rỗng"));
            String romaji = TextClean.opt(v.romaji()); if (romaji != null && romaji.length() > 200) e.add(new FieldError(q + "romaji", "Tối đa 200 ký tự"));
            String hv = TextClean.opt(v.hanViet()); if (hv != null && hv.length() > 150) e.add(new FieldError(q + "hanViet", "Tối đa 150 ký tự"));
        }
        for (int i = 0; i < grammars.size() && i < MAX_GRAMMAR + 1; i++) {
            GrammarIn g = grammars.get(i);
            String q = p + "grammars[" + i + "].";
            if (g == null) { e.add(new FieldError(p + "grammars[" + i + "]", "Dòng rỗng")); continue; }
            if (g.id() != null && !seen.add(g.id())) e.add(new FieldError(q + "id", "Trùng id dòng con"));
            len(e, q + "pattern", TextClean.req(g.pattern()), 1, 200, true);
            len(e, q + "structure", TextClean.req(g.structure()), 1, 300, true);
            if (TextClean.req(g.meaning()).isEmpty()) e.add(new FieldError(q + "meaning", "Ý nghĩa không được rỗng"));
        }
        for (int i = 0; i < quizzes.size() && i < MAX_QUIZ + 1; i++) {
            QuizIn z = quizzes.get(i);
            String q = p + "quizzes[" + i + "].";
            if (z == null) { e.add(new FieldError(p + "quizzes[" + i + "]", "Dòng rỗng")); continue; }
            if (z.id() != null && !seen.add(z.id())) e.add(new FieldError(q + "id", "Trùng id dòng con"));
            if (TextClean.req(z.question()).isEmpty()) e.add(new FieldError(q + "question", "Câu hỏi không được rỗng"));
            if (z.options() == null || z.options().size() != 4) e.add(new FieldError(q + "options", "Phải có đúng 4 đáp án"));
            else for (int k = 0; k < 4; k++) if (z.options().get(k) == null || TextClean.req(z.options().get(k)).isEmpty()) e.add(new FieldError(q + "options[" + k + "]", "Đáp án không được rỗng"));
            if (z.correctIndex() == null || z.correctIndex() < 0 || z.correctIndex() > 3) e.add(new FieldError(q + "correctIndex", "Đáp án đúng 0–3"));
        }
        if ("published".equals(in.status())) e.addAll(publishErrors(vocab.size(), grammars.size(), quizzes.size(), p));
        return e;
    }

    /** {@code LessonPublishPolicy}: xuất bản cần ≥1 từ vựng, ≥1 ngữ pháp, ≥1 quiz. */
    public static List<FieldError> publishErrors(int vocab, int grammars, int quizzes, String prefix) {
        List<FieldError> e = new ArrayList<>();
        String p = prefix == null ? "" : prefix;
        if (vocab < 1) e.add(new FieldError(p + "vocab", "Cần ít nhất 1 từ vựng để xuất bản"));
        if (grammars < 1) e.add(new FieldError(p + "grammars", "Cần ít nhất 1 mẫu ngữ pháp để xuất bản"));
        if (quizzes < 1) e.add(new FieldError(p + "quizzes", "Cần ít nhất 1 câu hỏi để xuất bản"));
        return e;
    }

    private static void len(List<FieldError> e, String field, String v, int min, int max, boolean required) {
        if (required && v.length() < min) e.add(new FieldError(field, "Không được rỗng"));
        else if (v.length() > max) e.add(new FieldError(field, "Tối đa " + max + " ký tự"));
    }
}
