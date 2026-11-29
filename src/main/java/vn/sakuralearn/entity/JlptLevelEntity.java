package vn.sakuralearn.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "jlpt_levels")
public class JlptLevelEntity {
    @Id
    @Column(name = "level", length = 10)
    private String level;

    @Column(nullable = false, length = 30)
    private String label;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "vocab_goal", nullable = false, length = 80)
    private String vocabGoal;

    @Column(name = "grammar_goal", nullable = false, length = 80)
    private String grammarGoal;

    @Column(name = "sample_sentence_jp", nullable = false)
    private String sampleSentenceJp;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    public JlptLevelEntity() {}

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getVocabGoal() { return vocabGoal; }
    public void setVocabGoal(String vocabGoal) { this.vocabGoal = vocabGoal; }
    public String getGrammarGoal() { return grammarGoal; }
    public void setGrammarGoal(String grammarGoal) { this.grammarGoal = grammarGoal; }
    public String getSampleSentenceJp() { return sampleSentenceJp; }
    public void setSampleSentenceJp(String sampleSentenceJp) { this.sampleSentenceJp = sampleSentenceJp; }
    public short getSortOrder() { return sortOrder; }
    public void setSortOrder(short sortOrder) { this.sortOrder = sortOrder; }
}
