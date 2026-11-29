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
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "grammar_patterns")
public class GrammarPattern implements Persistable<UUID> {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "lesson_id") private Lesson lesson;
    @Column(nullable = false) private int position;
    @Column(nullable = false) private String pattern;
    @Column(nullable = false) private String structure;
    @Column(nullable = false) private String meaning;
    private String nuance;
    @Column(name = "example_jp") private String exampleJp;
    @Column(name = "example_vi") private String exampleVi;
    @Transient private boolean isNew = false;

    public GrammarPattern() {}

    public static GrammarPattern create(UUID id, Lesson lesson, int position, String pattern, String structure, String meaning) {
        GrammarPattern g = new GrammarPattern();
        g.id = id; g.lesson = lesson; g.position = position; g.pattern = pattern; g.structure = structure; g.meaning = meaning;
        g.isNew = true;
        return g;
    }

    @PostLoad @PostPersist void markNotNew() { this.isNew = false; }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }
    public Lesson lesson() { return lesson; }
    public Lesson getLesson() { return lesson; }
    public int position() { return position; }
    public int getPosition() { return position; }
    public String pattern() { return pattern; }
    public String getPattern() { return pattern; }
    public String structure() { return structure; }
    public String getStructure() { return structure; }
    public String meaning() { return meaning; }
    public String getMeaning() { return meaning; }
    public String nuance() { return nuance; }
    public String getNuance() { return nuance; }
    public String exampleJp() { return exampleJp; }
    public String getExampleJp() { return exampleJp; }
    public String exampleVi() { return exampleVi; }
    public String getExampleVi() { return exampleVi; }
    public void update(String pattern, String structure, String meaning, String nuance, String exampleJp, String exampleVi) {
        this.pattern = pattern; this.structure = structure; this.meaning = meaning; this.nuance = nuance; this.exampleJp = exampleJp; this.exampleVi = exampleVi;
    }
    public void setPosition(int p) { this.position = p; }
}
