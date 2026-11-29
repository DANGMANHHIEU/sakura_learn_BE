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
@Table(name = "vocab_items")
public class VocabItem implements Persistable<UUID> {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "lesson_id") private Lesson lesson;
    @Column(nullable = false) private int position;
    @Column(nullable = false) private String kanji;
    @Column(nullable = false) private String furigana;
    private String romaji;
    @Column(name = "han_viet") private String hanViet;
    @Column(nullable = false) private String meaning;
    @Column(name = "example_jp") private String exampleJp;
    @Column(name = "example_vi") private String exampleVi;
    private String tip;
    @Column(name = "audio_url") private String audioUrl;
    @Transient private boolean isNew = false;

    public VocabItem() {}

    public static VocabItem create(UUID id, Lesson lesson, int position, String kanji, String furigana, String meaning) {
        VocabItem v = new VocabItem();
        v.id = id; v.lesson = lesson; v.position = position; v.kanji = kanji; v.furigana = furigana; v.meaning = meaning;
        v.isNew = true;
        return v;
    }

    @PostLoad @PostPersist void markNotNew() { this.isNew = false; }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }
    public Lesson lesson() { return lesson; }
    public Lesson getLesson() { return lesson; }
    public int position() { return position; }
    public int getPosition() { return position; }
    public String kanji() { return kanji; }
    public String getKanji() { return kanji; }
    public String furigana() { return furigana; }
    public String getFurigana() { return furigana; }
    public String romaji() { return romaji; }
    public String getRomaji() { return romaji; }
    public String hanViet() { return hanViet; }
    public String getHanViet() { return hanViet; }
    public String meaning() { return meaning; }
    public String getMeaning() { return meaning; }
    public String exampleJp() { return exampleJp; }
    public String getExampleJp() { return exampleJp; }
    public String exampleVi() { return exampleVi; }
    public String getExampleVi() { return exampleVi; }
    public String tip() { return tip; }
    public String getTip() { return tip; }
    public String audioUrl() { return audioUrl; }
    public String getAudioUrl() { return audioUrl; }
    public void update(String kanji, String furigana, String romaji, String hanViet, String meaning, String exampleJp, String exampleVi, String tip, String audioUrl) {
        this.kanji = kanji; this.furigana = furigana; this.romaji = romaji; this.hanViet = hanViet; this.meaning = meaning;
        this.exampleJp = exampleJp; this.exampleVi = exampleVi; this.tip = tip; this.audioUrl = audioUrl;
    }
    public void setPosition(int p) { this.position = p; }
}
