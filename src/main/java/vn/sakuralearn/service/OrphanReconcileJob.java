package vn.sakuralearn.service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.dao.QuizAttemptRepository;
import vn.sakuralearn.dao.UserCardProgressRepository;
import vn.sakuralearn.dao.UserLessonProgressRepository;
import vn.sakuralearn.dto.ContentDtos.ExistenceCheckRequest;

/**
 * Job đối soát dòng mồ côi (BE.md §5.7).
 * Sử dụng Spring Data JPA & JPQL độc lập với cơ sở dữ liệu.
 */
@Component
public class OrphanReconcileJob {
    private static final Logger log = LoggerFactory.getLogger(OrphanReconcileJob.class);
    private static final int BATCH = 500;

    public record Result(int marked, int unmarked, int purged, int failedBatches) {}

    private final UserLessonProgressRepository lessonProgressRepo;
    private final UserCardProgressRepository cardProgressRepo;
    private final QuizAttemptRepository quizAttemptRepo;
    private final ContentClient content;
    private final TransactionTemplate tx;
    private final Duration retention;
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final io.micrometer.core.instrument.MeterRegistry metrics;

    @Autowired
    public OrphanReconcileJob(UserLessonProgressRepository lessonProgressRepo,
                              UserCardProgressRepository cardProgressRepo,
                              QuizAttemptRepository quizAttemptRepo,
                              ContentClient content,
                              PlatformTransactionManager txm,
                              @Value("${app.learning.orphan-retention:P90D}") Duration retention,
                              ObjectProvider<io.micrometer.core.instrument.MeterRegistry> registry) {
        this.lessonProgressRepo = lessonProgressRepo;
        this.cardProgressRepo = cardProgressRepo;
        this.quizAttemptRepo = quizAttemptRepo;
        this.content = content;
        this.tx = new TransactionTemplate(txm);
        this.retention = retention;
        this.metrics = registry.getIfAvailable(io.micrometer.core.instrument.simple.SimpleMeterRegistry::new);
        io.micrometer.core.instrument.Gauge.builder("learning.orphan.consecutive_failures", consecutiveFailures, AtomicInteger::get)
                .tag("module", "learning").register(metrics);
    }

    public int consecutiveFailures() { return consecutiveFailures.get(); }

    @Scheduled(cron = "${app.learning.orphan-cron:0 0 2 * * *}", zone = "Asia/Ho_Chi_Minh")
    void nightly() {
        try {
            Result r = reconcile();
            log.info("Đối soát mồ côi: đánh dấu {}, bỏ đánh dấu {}, dọn {}, lô lỗi {}", r.marked(), r.unmarked(), r.purged(), r.failedBatches());
        } catch (RuntimeException e) {
            log.error("Đối soát mồ côi thất bại", e);
        }
    }

    public Result reconcile() {
        int marked = 0, unmarked = 0, purged = 0, failed = 0;
        Instant now = Instant.now();

        // Target 1: Lesson Progress
        UUID after = new UUID(0, 0);
        while (true) {
            List<UUID> ids = lessonProgressRepo.findDistinctLessonIdsAfter(after, PageRequest.of(0, BATCH));
            if (ids.isEmpty()) break;
            after = ids.get(ids.size() - 1);
            Set<UUID> missing;
            try {
                missing = new HashSet<>(content.exists(new ExistenceCheckRequest("lesson", ids)).missing());
            } catch (ApiException e) {
                log.warn("Đối soát: content lỗi ({}), bỏ qua đêm nay", e.code());
                failed++;
                break;
            }
            List<UUID> present = new ArrayList<>(ids);
            present.removeAll(missing);
            if (!missing.isEmpty()) {
                marked += tx.execute(s -> lessonProgressRepo.markOrphaned(missing, now));
            }
            if (!present.isEmpty()) {
                unmarked += tx.execute(s -> lessonProgressRepo.unmarkOrphaned(present));
            }
        }

        // Target 2: Card Progress
        after = new UUID(0, 0);
        while (failed == 0) {
            List<UUID> ids = cardProgressRepo.findDistinctVocabIdsAfter(after, PageRequest.of(0, BATCH));
            if (ids.isEmpty()) break;
            after = ids.get(ids.size() - 1);
            Set<UUID> missing;
            try {
                missing = new HashSet<>(content.exists(new ExistenceCheckRequest("vocab", ids)).missing());
            } catch (ApiException e) {
                log.warn("Đối soát: content lỗi ({}), bỏ qua đêm nay", e.code());
                failed++;
                break;
            }
            List<UUID> present = new ArrayList<>(ids);
            present.removeAll(missing);
            if (!missing.isEmpty()) {
                marked += tx.execute(s -> cardProgressRepo.markOrphaned(missing, now));
            }
            if (!present.isEmpty()) {
                unmarked += tx.execute(s -> cardProgressRepo.unmarkOrphaned(present));
            }
        }

        // Target 3: Quiz Attempts
        after = new UUID(0, 0);
        while (failed == 0) {
            List<UUID> ids = quizAttemptRepo.findDistinctQuestionIdsAfter(after, PageRequest.of(0, BATCH));
            if (ids.isEmpty()) break;
            after = ids.get(ids.size() - 1);
            Set<UUID> missing;
            try {
                missing = new HashSet<>(content.exists(new ExistenceCheckRequest("quiz", ids)).missing());
            } catch (ApiException e) {
                log.warn("Đối soát: content lỗi ({}), bỏ qua đêm nay", e.code());
                failed++;
                break;
            }
            List<UUID> present = new ArrayList<>(ids);
            present.removeAll(missing);
            if (!missing.isEmpty()) {
                marked += tx.execute(s -> quizAttemptRepo.markOrphaned(missing, now));
            }
            if (!present.isEmpty()) {
                unmarked += tx.execute(s -> quizAttemptRepo.unmarkOrphaned(present));
            }
        }

        if (failed == 0) {
            Instant cutoff = now.minus(retention);
            purged += tx.execute(s -> lessonProgressRepo.deleteOrphanedBefore(cutoff));
            purged += tx.execute(s -> cardProgressRepo.deleteOrphanedBefore(cutoff));
            purged += tx.execute(s -> quizAttemptRepo.deleteOrphanedBefore(cutoff));
        }

        for (var e : Map.of("marked", marked, "unmarked", unmarked, "purged", purged, "failed_batches", failed).entrySet()) {
            io.micrometer.core.instrument.Counter.builder("learning.orphan." + e.getKey()).tag("module", "learning").register(metrics).increment(e.getValue());
        }
        if (failed > 0) consecutiveFailures.incrementAndGet(); else consecutiveFailures.set(0);
        return new Result(marked, unmarked, purged, failed);
    }
}
