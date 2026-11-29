package vn.sakuralearn.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import vn.sakuralearn.dto.AdminDtos.*;
import vn.sakuralearn.entity.GrammarPattern;
import vn.sakuralearn.entity.Lesson;
import vn.sakuralearn.entity.QuizQuestion;
import vn.sakuralearn.entity.VocabItem;

/**
 * Đối chiếu dòng con THEO {@code id} (BE.md §4.5). Learning tham chiếu ID dòng con ({@code user_card_progress}, {@code quiz_attempts},
 * {@code xp_events.source_ref}); xóa-rồi-tạo-lại làm mất tiến độ và mở đường farm XP. Quy tắc: id cũ ⇒ UPDATE, id mới (hoặc không id) ⇒ INSERT,
 * vắng mặt ⇒ DELETE (orphanRemoval); {@code position} = vị trí trong payload (0-based, liên tục). KHÔNG BAO GIỜ {@code removeAll(); addAll(new)}.
 */
public final class LessonContentSync {
    private LessonContentSync() {}

    /** Kết quả đồng bộ — dùng cho báo cáo nhập JSON và kiểm thử. */
    public record SyncStats(int added, int updated, int removed) {
        SyncStats plus(SyncStats o) { return new SyncStats(added + o.added, updated + o.updated, removed + o.removed); }
    }

    public static SyncStats sync(Lesson lesson, List<VocabIn> v, List<GrammarIn> g, List<QuizIn> q) {
        return syncList(lesson.vocab(), v == null ? List.of() : v, VocabItem::getId,
                        (in, pos) -> VocabItem.create(idOf(in.id()), lesson, pos, TextClean.req(in.kanji()), TextClean.req(in.furigana()), TextClean.req(in.meaning())),
                        (ex, in, pos) -> ex.update(TextClean.req(in.kanji()), TextClean.req(in.furigana()), TextClean.opt(in.romaji()), TextClean.opt(in.hanViet()),
                                TextClean.req(in.meaning()), TextClean.opt(in.exampleJp()), TextClean.opt(in.exampleVi()), TextClean.opt(in.tip()), TextClean.opt(in.audioUrl())),
                        VocabIn::id, VocabItem::setPosition)
                .plus(syncList(lesson.grammars(), g == null ? List.of() : g, GrammarPattern::getId,
                        (in, pos) -> GrammarPattern.create(idOf(in.id()), lesson, pos, TextClean.req(in.pattern()), TextClean.req(in.structure()), TextClean.req(in.meaning())),
                        (ex, in, pos) -> ex.update(TextClean.req(in.pattern()), TextClean.req(in.structure()), TextClean.req(in.meaning()), TextClean.opt(in.nuance()),
                                TextClean.opt(in.exampleJp()), TextClean.opt(in.exampleVi())),
                        GrammarIn::id, GrammarPattern::setPosition))
                .plus(syncList(lesson.quizzes(), q == null ? List.of() : q, QuizQuestion::getId,
                        (in, pos) -> QuizQuestion.create(idOf(in.id()), lesson, pos, TextClean.req(in.question()), cleanOptions(in.options()), in.correctIndex()),
                        (ex, in, pos) -> ex.update(TextClean.req(in.question()), TextClean.opt(in.hint()), cleanOptions(in.options()), in.correctIndex(), TextClean.opt(in.explanation())),
                        QuizIn::id, QuizQuestion::setPosition));
    }

    private interface Updater<E, I> { void apply(E existing, I in, int pos); }
    private interface Creator<E, I> { E create(I in, int pos); }
    private interface PosSetter<E> { void set(E e, int pos); }

    private static <E, I> SyncStats syncList(List<E> current, List<I> incoming, Function<E, UUID> idOfEntity, Creator<E, I> creator,
                                             Updater<E, I> updater, Function<I, UUID> idOfInput, PosSetter<E> pos) {
        Map<UUID, E> byId = new HashMap<>();
        for (E e : current) byId.put(idOfEntity.apply(e), e);
        Set<UUID> seen = new HashSet<>();
        int added = 0, updated = 0, position = 0;
        for (I in : incoming) {
            UUID id = idOfInput.apply(in);
            E ex = id == null ? null : byId.get(id);
            if (id != null && !seen.add(id)) throw new IllegalArgumentException("Trùng id dòng con: " + id);   // validator đã bắt; phòng thủ
            if (ex != null) {
                updater.apply(ex, in, position); pos.set(ex, position); updated++;
            } else {
                E created = creator.create(in, position);
                // dòng mới có thể mang quiz/vocab tùy chọn (tip, hint…) — cập nhật đầy đủ trường tùy chọn
                updater.apply(created, in, position);
                current.add(created); added++;
            }
            position++;
        }
        int before = current.size();
        current.removeIf(e -> !seen.contains(idOfEntity.apply(e)) && (byId.containsKey(idOfEntity.apply(e))));      // vắng mặt ⇒ DELETE
        // dòng mới không có id (id sinh ở server) không nằm trong `seen`, nên chỉ xóa những dòng CŨ đã nạp từ DB
        return new SyncStats(added, updated, before - current.size());
    }

    private static UUID idOf(UUID id) { return id == null ? UUID.randomUUID() : id; }

    private static List<String> cleanOptions(List<String> o) { return o.stream().map(TextClean::req).toList(); }
}
