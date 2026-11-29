package vn.sakuralearn.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Aggregate Lesson (BE.md §4.2). Điểm bắt buộc nhớ: id dòng con do client gán (không generator); KHÔNG @DynamicUpdate
 * (PUT luôn làm bẩn dòng lessons để version tăng và trigger xuất bản chạy); không JOIN FETCH ba collection cùng lúc.
 */
@Entity
@Table(name = "lessons")
@SQLRestriction("deleted_at IS NULL")
public class Lesson implements Persistable<UUID> {
    @Id private UUID id;
    @Version private Integer version;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM) @Column(name = "level", nullable = false) private JlptLevel level;
    @Column(name = "skill_id", nullable = false) private UUID skillId;
    @Column(nullable = false) private String title;
    @Column(nullable = false) private String description;
    @Column(name = "duration_minutes", nullable = false) private short durationMinutes;
    @Column(name = "access_tier", nullable = false) private String accessTier = "free";
    @Convert(converter = PublishStatus.Conv.class) @Column(nullable = false) private PublishStatus status = PublishStatus.DRAFT;
    @Column(name = "sort_order", nullable = false) private int sortOrder;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "created_by") private UUID createdBy;
    @Column(name = "updated_by") private UUID updatedBy;
    @Column(name = "created_at", insertable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", insertable = false) private Instant updatedAt;
    @Column(name = "deleted_at") private Instant deletedAt;

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position") @BatchSize(size = 50)
    private List<VocabItem> vocab = new ArrayList<>();

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position") @BatchSize(size = 50)
    private List<GrammarPattern> grammars = new ArrayList<>();

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position") @BatchSize(size = 50)
    private List<QuizQuestion> quizzes = new ArrayList<>();

    @Transient private boolean isNew = false;

    public Lesson() {}

    public static Lesson create(UUID id, JlptLevel level, UUID skillId, String title, String description,
                                int durationMinutes, String accessTier, int sortOrder, UUID actor) {
        Lesson l = new Lesson();
        l.id = id; l.level = level; l.skillId = skillId; l.title = title; l.description = description;
        l.durationMinutes = (short) durationMinutes; l.accessTier = accessTier; l.sortOrder = sortOrder;
        l.createdBy = actor; l.updatedBy = actor; l.isNew = true;
        return l;
    }

    @PostLoad @PostPersist void markNotNew() { this.isNew = false; }

    public void touch(UUID actor) { this.updatedBy = actor; this.updatedAt = Instant.now(); }
    public void publish(Instant now) { this.status = PublishStatus.PUBLISHED; if (publishedAt == null) publishedAt = now; }
    public void unpublish() { this.status = PublishStatus.DRAFT; }
    public void softDelete(Instant now) { this.deletedAt = now; }
    public boolean isPublished() { return this.status == PublishStatus.PUBLISHED; }

    public void updateGeneral(JlptLevel level, UUID skillId, String title, String description, int durationMinutes, String accessTier) {
        this.level = level; this.skillId = skillId; this.title = title; this.description = description;
        this.durationMinutes = (short) durationMinutes; this.accessTier = accessTier;
    }

    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public void setAccessTier(String tier) { this.accessTier = tier; }
    public UUID createdBy() { return createdBy; }
    public UUID updatedBy() { return updatedBy; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }

    public void addVocab(VocabItem v) { vocab.add(v); }
    public void addGrammar(GrammarPattern g) { grammars.add(g); }
    public void addQuiz(QuizQuestion q) { quizzes.add(q); }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }
    public Integer version() { return version; }
    public Integer getVersion() { return version; }
    public JlptLevel level() { return level; }
    public JlptLevel getLevel() { return level; }
    public UUID skillId() { return skillId; }
    public UUID getSkillId() { return skillId; }
    public String title() { return title; }
    public String getTitle() { return title; }
    public String description() { return description; }
    public String getDescription() { return description; }
    public short durationMinutes() { return durationMinutes; }
    public short getDurationMinutes() { return durationMinutes; }
    public String accessTier() { return accessTier; }
    public String getAccessTier() { return accessTier; }
    public PublishStatus status() { return status; }
    public PublishStatus getStatus() { return status; }
    public int sortOrder() { return sortOrder; }
    public int getSortOrder() { return sortOrder; }
    public Instant publishedAt() { return publishedAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant deletedAt() { return deletedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public List<VocabItem> vocab() { return vocab; }
    public List<VocabItem> getVocabItems() { return vocab; }
    public List<GrammarPattern> grammars() { return grammars; }
    public List<GrammarPattern> getGrammarPatterns() { return grammars; }
    public List<QuizQuestion> quizzes() { return quizzes; }
    public List<QuizQuestion> getQuizQuestions() { return quizzes; }
}
