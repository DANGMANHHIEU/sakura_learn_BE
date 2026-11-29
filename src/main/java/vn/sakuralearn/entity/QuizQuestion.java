package vn.sakuralearn.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "quiz_questions")
public class QuizQuestion implements Persistable<UUID> {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "lesson_id") private Lesson lesson;
    @Column(nullable = false) private int position;
    @Column(nullable = false) private String question;
    private String hint;
    @JdbcTypeCode(SqlTypes.ARRAY) @Column(name = "options", nullable = false, columnDefinition = "text[]")
    private List<String> options = new ArrayList<>();
    @Column(name = "correct_index", nullable = false) private short correctIndex;
    private String explanation;
    @Transient private boolean isNew = false;

    public QuizQuestion() {}

    public static QuizQuestion create(UUID id, Lesson lesson, int position, String question, List<String> options, int correctIndex) {
        QuizQuestion q = new QuizQuestion();
        q.id = id; q.lesson = lesson; q.position = position; q.question = question;
        q.options = new ArrayList<>(options); q.correctIndex = (short) correctIndex; q.isNew = true;
        return q;
    }

    @PostLoad @PostPersist void markNotNew() { this.isNew = false; }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }
    public Lesson lesson() { return lesson; }
    public Lesson getLesson() { return lesson; }
    public int position() { return position; }
    public int getPosition() { return position; }
    public String question() { return question; }
    public String getQuestion() { return question; }
    public String hint() { return hint; }
    public String getHint() { return hint; }
    public List<String> options() { return options; }
    public List<String> getOptions() { return options; }
    public short correctIndex() { return correctIndex; }
    public short getCorrectIndex() { return correctIndex; }
    public String explanation() { return explanation; }
    public String getExplanation() { return explanation; }
    public void update(String question, String hint, List<String> options, int correctIndex, String explanation) {
        this.question = question; this.hint = hint; this.options = new ArrayList<>(options); this.correctIndex = (short) correctIndex; this.explanation = explanation;
    }
    public void setPosition(int p) { this.position = p; }
}
