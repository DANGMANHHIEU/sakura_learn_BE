package vn.sakuralearn.service;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.sakuralearn.service.Fanout.Outcome;
import vn.sakuralearn.dto.LessonViews.*;
import vn.sakuralearn.config.AccessTier;
import vn.sakuralearn.dto.EntitlementsDto;
import vn.sakuralearn.dto.ContentDtos.*;

/**
 * Ghép dữ liệu cho 3 endpoint học viên. Giữ BFF MỎNG: chỉ có {@link #locked} và phép ghép; quy tắc nghiệp vụ (quyền xem,
 * XP…) nằm ở module sở hữu dữ liệu (M10). Suy giảm theo ARCHITECTURE §9.2.
 */
@Service
public class LessonComposer {
    private static final int MAX_FLASHCARD_PAGES = 20;

    private record Cards(List<Flashcard> list, boolean degraded) {}

    private final ContentClient content;
    private final LearningClient learning;
    private final BillingClient billing;
    private final Fanout fan;

    /** Phần CÔNG KHAI của danh sách bài, theo cấp: làm mới nền sau 10 s, giữ tối đa 5 phút (stale-if-error). Lỗi không bị cache. */
    private final LoadingCache<String, List<LessonSummary>> publishedByLevel;

    @org.springframework.beans.factory.annotation.Autowired
    public LessonComposer(ContentClient content, LearningClient learning, BillingClient billing, Fanout fan) {
        this(content, learning, billing, fan, com.github.benmanes.caffeine.cache.Ticker.systemTicker());
    }

    LessonComposer(ContentClient content, LearningClient learning, BillingClient billing, Fanout fan,
                   com.github.benmanes.caffeine.cache.Ticker ticker) {
        this.content = content; this.learning = learning; this.billing = billing; this.fan = fan;
        this.publishedByLevel = Caffeine.newBuilder().ticker(ticker).executor(Runnable::run)
                .expireAfterWrite(Duration.ofMinutes(5)).refreshAfterWrite(Duration.ofSeconds(10))
                .maximumSize(16).build(content::publishedLessons);
    }

    public List<LessonSummaryView> lessons(UUID uid, String level, Degraded degraded) {
        String lv = level == null ? "" : level.toUpperCase();
        var lessons = fan.call("content", () -> publishedByLevel.get(lv));
        var done = fan.call("learning", () -> Set.copyOf(learning.completedLessons(uid)));
        var ents = fan.call("billing", () -> billing.entitlements(uid));
        java.util.concurrent.CompletableFuture.allOf(lessons, done, ents).join();

        List<LessonSummary> list = Fanout.required(lessons.join(), "content");
        Set<UUID> completed = Fanout.optional(done.join(), "learning", Set.<UUID>of(), degraded);
        EntitlementsDto e = Fanout.optional(ents.join(), "billing", EntitlementsDto.none(uid), degraded);   // an toàn: coi như không có quyền
        return list.stream().map(l -> new LessonSummaryView(l.id(), l.level(), l.title(), l.description(), l.skill(), l.durationMinutes(),
                l.accessTier(), l.sortOrder(), l.vocabCount(), l.grammarCount(), locked(l.accessTier(), e), completed.contains(l.id()))).toList();
    }

    public LessonDetailView lesson(UUID uid, UUID lessonId, Degraded degraded) {
        var detail = fan.call("content", () -> content.lesson(lessonId, uid));      // content tự kiểm quyền: 404 / 403 / 503 đi thẳng
        var done = fan.call("learning", () -> Set.copyOf(learning.completedLessons(uid)));
        java.util.concurrent.CompletableFuture.allOf(detail, done).join();
        LessonDetail d = Fanout.required(detail.join(), "content");
        Set<UUID> completed = Fanout.optional(done.join(), "learning", Set.<UUID>of(), degraded);
        return new LessonDetailView(d.id(), d.level(), d.title(), d.description(), d.skill(), d.durationMinutes(), d.accessTier(), d.sortOrder(),
                d.vocabCount(), d.grammarCount(), d.vocab(), d.grammars(), d.quizzes(), completed.contains(d.id()));
    }

    public List<FlashcardView> flashcards(UUID uid, String level, Degraded degraded) {
        var cards = fan.call("content", () -> allCards(level, uid));
        var statuses = fan.call("learning", () -> learning.cardStatuses(uid));
        java.util.concurrent.CompletableFuture.allOf(cards, statuses).join();
        Cards c = Fanout.required(cards.join(), "content");
        if (c.degraded()) degraded.add("billing");
        Map<UUID, String> st = Fanout.optional(statuses.join(), "learning", Map.<UUID, String>of(), degraded);
        return c.list().stream().map(f -> new FlashcardView(f.id(), f.position(), f.kanji(), f.furigana(), f.romaji(), f.hanViet(), f.meaning(),
                f.exampleJp(), f.exampleVi(), f.tip(), f.audioUrl(), f.lessonId(), st.get(f.id()))).toList();
    }

    /** Theo con trỏ tới hết (có trần số trang). */
    private Cards allCards(String level, UUID uid) {
        List<Flashcard> all = new ArrayList<>();
        boolean degraded = false;
        String cursor = null;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < MAX_FLASHCARD_PAGES; i++) {
            FlashcardPage p = content.vocab(level, uid, cursor);
            all.addAll(p.cards());
            degraded |= p.degraded();
            cursor = p.nextCursor();
            if (cursor == null || !seen.add(cursor)) break;
        }
        return new Cards(all, degraded);
    }

    /** {@code locked = tier ≠ free ∧ tier ∉ entitlements} — logic DUY NHẤT của BFF. */
    static boolean locked(String tier, EntitlementsDto e) { return !AccessTier.FREE.equals(tier) && !e.has(tier); }
}
