package vn.sakuralearn.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.json.JsonMapper;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.config.FieldError;
import vn.sakuralearn.dto.AdminDtos.*;
import vn.sakuralearn.service.LessonContentSync.SyncStats;
import vn.sakuralearn.entity.JlptLevel;
import vn.sakuralearn.entity.Lesson;
import vn.sakuralearn.entity.PublishStatus;
import vn.sakuralearn.dao.LessonRepository;

/**
 * Admin CMS (BE.md §4.5–4.9). Quy tắc then chốt: sửa bài bằng ĐỐI CHIẾU THEO ID (không xóa-rồi-tạo-lại); khóa lạc quan {@code version};
 * xuất bản qua {@link LessonValidator#publishErrors}; mọi thao tác ghi kèm {@code audit_logs} trong CÙNG transaction; xóa luôn là xóa MỀM.
 */
@Service
public class LessonAdminService {
    public static final int MAX_IMPORT_LESSONS = 500;

    private final LessonRepository lessons;
    private final AdminQueryService read;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final JsonMapper json;

    public LessonAdminService(LessonRepository lessons, AdminQueryService read, AuditService audit,
                              PlatformTransactionManager txm, JsonMapper json) {
        this.lessons = lessons; this.read = read; this.audit = audit; this.json = json;
        this.tx = new TransactionTemplate(txm);
        this.readTx = new TransactionTemplate(txm);
        this.readTx.setReadOnly(true);
    }

    // ------------------------------------------------------------------ đọc
    public Page<AdminLessonRow> list(String level, String q, String status, int page, int size) {
        if (level != null && !level.isBlank()) level = checkLevel(level);
        else level = null;
        if (status != null && !status.isBlank() && !status.equals("draft") && !status.equals("published")) throw ApiException.validation("status", "status phải là draft hoặc published");
        return read.list(level, q, status == null || status.isBlank() ? null : status, Math.max(0, page), Math.min(100, Math.max(1, size)));
    }

    public AdminLesson get(UUID id) {
        return readTx.execute(s -> toAdmin(lessons.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học"))));
    }

    public Stats stats() { return read.stats(); }

    public List<SkillRef> skills() { return read.skills(); }

    public SkillRef createSkill(UUID actor, String ip, String name) {
        String n = TextClean.req(name);
        if (n.isEmpty() || n.length() > 80) throw ApiException.validation("name", "Tên kỹ năng 1–80 ký tự");
        return tx.execute(s -> {
            SkillRef sk = read.skillByName(n);
            audit.record(actor, ip, "skill.create", "skill", sk.id(), Map.of("name", sk.name()));
            return sk;
        });
    }

    // ------------------------------------------------------------------ tạo
    public AdminLesson create(UUID actor, String ip, LessonIn in) {
        List<FieldError> errs = new ArrayList<>(LessonValidator.validate(in, ""));
        if (!errs.isEmpty()) throw ApiException.validation(errs);
        return tx.execute(s -> {
            SkillRef skill = resolveSkill(in, "");
            UUID id = in.id() == null ? UUID.randomUUID() : in.id();
            if (!read.existingLessonIds(List.of(id)).isEmpty()) throw ApiException.validation("id", "id bài học đã tồn tại");
            requireFreeChildIds(in, null, "");
            String level = in.level();
            int sort = in.sortOrder() != null ? in.sortOrder() : read.nextSortOrder(level);   // bài mới vào CUỐI lộ trình của cấp
            Lesson l = Lesson.create(id, JlptLevel.valueOf(level), skill.id(), TextClean.req(in.title()), TextClean.req(in.description()), in.durationMinutes(),
                    tier(in), sort, actor);
            LessonContentSync.sync(l, in.vocab(), in.grammars(), in.quizzes());
            boolean publish = "published".equals(in.status());
            if (publish) l.publish(read.dbNow());
            lessons.saveAndFlush(l);
            audit.record(actor, ip, "lesson.create", "lesson", id, summary(l, null));
            if (publish) audit.record(actor, ip, "lesson.publish", "lesson", id, Map.of("status", "published"));
            return toAdmin(l);
        });
    }

    // ------------------------------------------------------------------ sửa
    public AdminLesson update(UUID actor, String ip, UUID id, LessonIn in) {
        List<FieldError> errs = new ArrayList<>(LessonValidator.validate(in, ""));
        if (in.version() == null) errs.add(new FieldError("version", "Thiếu version"));
        if (!errs.isEmpty()) throw ApiException.validation(errs);
        try {
            return tx.execute(s -> {
                Lesson l = lessons.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học"));
                if (!in.version().equals(l.version())) throw new ApiException(ErrorCode.VERSION_CONFLICT, "Bài học đã được người khác sửa");   // kiểm sớm
                requireFreeChildIds(in, id, "");
                Map<String, Object> before = summary(l, null);
                SkillRef skill = resolveSkill(in, "");
                l.updateGeneral(JlptLevel.valueOf(in.level()), skill.id(), TextClean.req(in.title()), TextClean.req(in.description()), in.durationMinutes(), tier(in));
                SyncStats st = LessonContentSync.sync(l, in.vocab(), in.grammars(), in.quizzes());
                boolean wasPublished = l.status() == PublishStatus.PUBLISHED;
                if ("published".equals(in.status())) {
                    List<FieldError> pe = LessonValidator.publishErrors(l.vocab().size(), l.grammars().size(), l.quizzes().size(), "");
                    if (!pe.isEmpty()) throw ApiException.validation(pe);
                    l.publish(read.dbNow());
                } else if (in.status() != null) {
                    l.unpublish();
                } else if (wasPublished) {
                    List<FieldError> pe = LessonValidator.publishErrors(l.vocab().size(), l.grammars().size(), l.quizzes().size(), "");   // PUT chạy policy cho bài published kể cả khi status không đổi
                    if (!pe.isEmpty()) throw ApiException.validation(pe);
                }
                l.touch(actor);                                    // luôn làm bẩn dòng lessons: version tăng, trigger chạy dù chỉ dòng con đổi
                lessons.flush();                                   // khóa lạc quan phát hiện ở đây
                Map<String, Object> after = summary(l, st);
                audit.record(actor, ip, "lesson.update", "lesson", id, Map.of("before", before, "after", after));
                if (!wasPublished && l.status() == PublishStatus.PUBLISHED) audit.record(actor, ip, "lesson.publish", "lesson", id, Map.of("status", "published"));
                return toAdmin(l);
            });
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "Bài học đã được người khác sửa");
        }
    }

    // ----------------------------------------------------------- đổi nhanh
    public AdminLesson patch(UUID actor, String ip, UUID id, StatusOrTier b) {
        if ((b.status() == null) == (b.accessTier() == null)) throw ApiException.validation("status", "Gửi đúng một trong status hoặc accessTier");
        if (b.status() != null && !b.status().equals("draft") && !b.status().equals("published")) throw ApiException.validation("status", "status phải là draft hoặc published");
        if (b.accessTier() != null && !b.accessTier().equals("free") && !LessonValidator.TIER.matcher(b.accessTier()).matches()) throw ApiException.validation("accessTier", "Gói phải là free hoặc một mã quyền hợp lệ");
        tx.executeWithoutResult(s -> {
            Lesson l = lessons.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học"));
            if ("published".equals(b.status())) {
                List<FieldError> pe = LessonValidator.publishErrors(l.vocab().size(), l.grammars().size(), l.quizzes().size(), "");
                if (!pe.isEmpty()) throw ApiException.validation(pe);
            }
            lessons.flush();
            read.bumpPatch(id, b.status(), b.accessTier(), actor);
            audit.record(actor, ip, b.status() != null ? "lesson.publish" : "lesson.tier", "lesson", id,
                    b.status() != null ? Map.of("status", b.status()) : Map.of("accessTier", b.accessTier()));
        });
        return get(id);
    }

    // ------------------------------------------------------------------ xóa
    public void delete(UUID actor, String ip, UUID id) {
        tx.executeWithoutResult(s -> {
            Lesson l = lessons.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy bài học"));
            l.softDelete(read.dbNow());                           // xóa MỀM; tiến độ/XP ở learning giữ nguyên
            l.touch(actor);
            audit.record(actor, ip, "lesson.delete", "lesson", id, summary(l, null));
        });
    }

    // ------------------------------------------------------------- sắp xếp
    public void reorder(UUID actor, String ip, ReorderIn r) {
        if (r == null || r.orderedIds() == null) throw ApiException.validation("orderedIds", "Thiếu orderedIds");
        String level = checkLevel(r.level());
        List<UUID> ids = r.orderedIds();
        if (new HashSet<>(ids).size() != ids.size()) throw ApiException.validation("orderedIds", "Có id trùng");
        tx.executeWithoutResult(s -> {
            Set<UUID> expected = new HashSet<>(read.lessonIdsOfLevel(level));
            if (!expected.equals(new HashSet<>(ids))) throw ApiException.validation("orderedIds", "Phải đủ và đúng tập bài (chưa xóa) của cấp " + level);
            read.reorder(level, ids, actor);
            audit.record(actor, ip, "lesson.reorder", "lesson", null, Map.of("level", level, "count", ids.size()));
        });
    }

    // ------------------------------------------------------------ xuất JSON
    /** Stream từng lô — không dựng cả cây trong RAM. */
    public void export(OutputStream out) throws IOException {
        List<UUID> ids = read.allLessonIdsOrdered();
        try (JsonGenerator g = json.createGenerator(out)) {
            g.writeStartObject();
            g.writeNumberProperty("schemaVersion", 1);
            g.writeStringProperty("exportedAt", Instant.now().toString());
            g.writeArrayPropertyStart("lessons");
            for (int i = 0; i < ids.size(); i += 20) {
                List<UUID> batch = ids.subList(i, Math.min(ids.size(), i + 20));
                List<AdminLesson> part = readTx.execute(s -> {
                    Map<UUID, Lesson> byId = new HashMap<>();
                    lessons.findAllById(batch).forEach(l -> byId.put(l.getId(), l));
                    List<AdminLesson> r = new ArrayList<>();
                    for (UUID id : batch) if (byId.containsKey(id)) r.add(toAdmin(byId.get(id)));
                    return r;
                });
                for (AdminLesson l : part) g.writePOJO(l);
            }
            g.writeEndArray();
            g.writeEndObject();
        }
    }

    // ------------------------------------------------------------- nhập JSON
    public ImportReport importJson(UUID actor, String ip, InputStream in, String mode, boolean dryRun) {
        if (!"merge".equals(mode) && !"replace".equals(mode)) throw ApiException.validation("mode", "mode phải là merge hoặc replace");
        ImportFile file;
        try { file = ImportParser.parse(in); }
        catch (RuntimeException e) { throw ApiException.validation("file", "Tệp JSON không hợp lệ hoặc vượt giới hạn"); }
        if (file.lessons() == null) throw ApiException.validation("lessons", "Thiếu mảng lessons");
        if (file.lessons().size() > MAX_IMPORT_LESSONS) throw ApiException.validation("lessons", "Tối đa " + MAX_IMPORT_LESSONS + " bài mỗi lần nhập");

        List<ImportError> errors = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < file.lessons().size(); i++) {
            LessonIn l = file.lessons().get(i);
            String p = "lessons[" + i + "].";
            if (l == null) { errors.add(new ImportError("lessons[" + i + "]", "Dòng rỗng")); continue; }
            for (FieldError fe : LessonValidator.validate(l, p)) errors.add(new ImportError(fe.field(), fe.message()));
            if (l.id() != null && !ids.add(l.id())) errors.add(new ImportError(p + "id", "Trùng id trong tệp"));
        }
        if (!errors.isEmpty()) return finish(dryRun, new ImportReport(0, 0, 0, errors));

        ImportReport report = readTx.execute(s -> {
            List<UUID> given = file.lessons().stream().map(LessonIn::id).filter(java.util.Objects::nonNull).toList();
            Set<UUID> existingNonDeleted = new HashSet<>();
            lessons.findAllById(given).forEach(l -> existingNonDeleted.add(l.getId()));
            Set<UUID> existingAny = new HashSet<>(read.existingLessonIds(given));
            int create = 0, update = 0;
            List<ImportError> errs = new ArrayList<>();
            for (int i = 0; i < file.lessons().size(); i++) {
                LessonIn l = file.lessons().get(i);
                String p = "lessons[" + i + "].";
                if (l.id() != null && existingNonDeleted.contains(l.id())) {
                    update++;
                    try { requireFreeChildIds(l, l.id(), p); } catch (ApiException e) { e.fieldErrors().forEach(f -> errs.add(new ImportError(f.field(), f.message()))); }
                } else if (l.id() != null && existingAny.contains(l.id())) {
                    errs.add(new ImportError(p + "id", "id thuộc bài đã bị xóa"));
                } else {
                    create++;
                    try { requireFreeChildIds(l, null, p); } catch (ApiException e) { e.fieldErrors().forEach(f -> errs.add(new ImportError(f.field(), f.message()))); }
                }
            }
            int softDelete = 0;
            if ("replace".equals(mode)) for (UUID id : read.allLessonIdsOrdered()) if (!ids.contains(id)) softDelete++;
            return new ImportReport(create, update, softDelete, errs);
        });
        if (!report.errors().isEmpty() || dryRun) return finish(dryRun, report);

        tx.executeWithoutResult(s -> {
            Set<UUID> kept = new HashSet<>();
            for (LessonIn l : file.lessons()) {
                SkillRef skill = resolveSkill(l, "");
                Lesson lesson = l.id() == null ? null : lessons.findById(l.id()).orElse(null);
                if (lesson == null) {
                    UUID id = l.id() == null ? UUID.randomUUID() : l.id();
                    int sort = l.sortOrder() != null ? l.sortOrder() : read.nextSortOrder(l.level());
                    lesson = Lesson.create(id, JlptLevel.valueOf(l.level()), skill.id(), TextClean.req(l.title()), TextClean.req(l.description()), l.durationMinutes(), tier(l), sort, actor);
                    LessonContentSync.sync(lesson, l.vocab(), l.grammars(), l.quizzes());
                } else {
                    lesson.updateGeneral(JlptLevel.valueOf(l.level()), skill.id(), TextClean.req(l.title()), TextClean.req(l.description()), l.durationMinutes(), tier(l));
                    LessonContentSync.sync(lesson, l.vocab(), l.grammars(), l.quizzes());
                    if (l.sortOrder() != null) { /* thứ tự do reorder quyết định; nhập không đổi sort_order bài đã có */ }
                }
                if ("published".equals(l.status())) lesson.publish(read.dbNow()); else if (l.status() != null) lesson.unpublish();
                lesson.touch(actor);
                lessons.save(lesson);
                kept.add(lesson.getId());
            }
            lessons.flush();
            int deleted = 0;
            if ("replace".equals(mode)) {                           // replace chỉ xóa MỀM bài vắng mặt
                for (UUID id : read.allLessonIdsOrdered()) {
                    if (kept.contains(id)) continue;
                    Lesson gone = lessons.findById(id).orElse(null);
                    if (gone != null) { gone.softDelete(read.dbNow()); gone.touch(actor); deleted++; }
                }
            }
            audit.record(actor, ip, "lesson.import", "lesson", null, Map.of("mode", mode, "created", report.toCreate(), "updated", report.toUpdate(), "softDeleted", deleted));
        });
        return report;
    }

    private ImportReport finish(boolean dryRun, ImportReport r) {
        if (dryRun || r.errors().isEmpty()) return r;
        throw new ApiException(ErrorCode.VALIDATION_FAILED, "Tệp nhập có lỗi — không áp dụng gì",
                r.errors().stream().map(e -> new FieldError(e.path(), e.message())).toList(), null);
    }

    // ------------------------------------------------------------ nội bộ
    private SkillRef resolveSkill(LessonIn in, String p) {
        UUID sid = in.skillId() != null ? in.skillId() : in.skill() != null ? in.skill().id() : null;
        if (sid != null) {
            SkillRef s = read.skill(sid);
            if (s == null) throw ApiException.validation(p + "skill", "Kỹ năng không tồn tại");
            return s;
        }
        return read.skillByName(TextClean.req(in.skill().name()));     // nhập JSON: theo TÊN (get-or-create, không phân biệt hoa/thường)
    }

    /** Id dòng con của bài KHÁC ⇒ 422 (chặn "chiếm" ID bài khác). {@code lessonId == null} (bài mới): mọi id đã tồn tại đều là của bài khác. */
    private void requireFreeChildIds(LessonIn in, UUID lessonId, String p) {
        List<FieldError> errs = new ArrayList<>();
        check("vocab_items", ids(in.vocab(), VocabIn::id), lessonId, p + "vocab", errs);
        check("grammar_patterns", ids(in.grammars(), GrammarIn::id), lessonId, p + "grammars", errs);
        check("quiz_questions", ids(in.quizzes(), QuizIn::id), lessonId, p + "quizzes", errs);
        if (!errs.isEmpty()) throw ApiException.validation(errs);
    }

    private void check(String table, List<UUID> ids, UUID lessonId, String field, List<FieldError> errs) {
        for (UUID bad : read.childIdsOwnedByOtherLessons(table, ids, lessonId == null ? new UUID(0, 0) : lessonId)) {
            errs.add(new FieldError(field, "id " + bad + " thuộc bài học khác"));
        }
    }

    private static <T> List<UUID> ids(List<T> l, java.util.function.Function<T, UUID> f) {
        return l == null ? List.of() : l.stream().filter(java.util.Objects::nonNull).map(f).filter(java.util.Objects::nonNull).toList();
    }

    private static String tier(LessonIn in) { return in.accessTier() == null ? "free" : in.accessTier(); }

    private static String checkLevel(String level) {
        try { return JlptLevel.valueOf(level == null ? "" : level.toUpperCase()).name(); }
        catch (IllegalArgumentException e) { throw ApiException.validation("level", "Cấp độ phải là N5…N1"); }
    }

    private Map<String, Object> summary(Lesson l, SyncStats st) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", l.title()); m.put("status", l.status().dbValue()); m.put("accessTier", l.accessTier()); m.put("version", l.version());
        m.put("vocab", l.vocab().size()); m.put("grammars", l.grammars().size()); m.put("quizzes", l.quizzes().size());
        if (st != null) m.put("sync", Map.of("added", st.added(), "updated", st.updated(), "removed", st.removed()));
        return m;
    }

    private AdminLesson toAdmin(Lesson l) {
        SkillRef skill = read.skill(l.skillId());
        Instant now = Instant.now();
        return new AdminLesson(l.getId(), l.level().name(), l.title(), l.description(), skill, l.durationMinutes(), l.accessTier(), l.status().dbValue(),
                l.sortOrder(), l.vocab().size(), l.grammars().size(), l.version() == null ? 0 : l.version(),
                l.createdAt() == null ? now : l.createdAt(), l.updatedAt() == null ? now : l.updatedAt(),
                l.vocab().stream().sorted(java.util.Comparator.comparingInt(v -> v.position())).map(v -> new VocabOut(v.getId(), v.position(), v.kanji(), v.furigana(), v.romaji(), v.hanViet(), v.meaning(), v.exampleJp(), v.exampleVi(), v.tip(), v.audioUrl())).toList(),
                l.grammars().stream().sorted(java.util.Comparator.comparingInt(g -> g.position())).map(g -> new GrammarOut(g.getId(), g.position(), g.pattern(), g.structure(), g.meaning(), g.nuance(), g.exampleJp(), g.exampleVi())).toList(),
                l.quizzes().stream().sorted(java.util.Comparator.comparingInt(q -> q.position())).map(q -> new QuizOut(q.getId(), q.question(), q.hint(), List.copyOf(q.options()), q.correctIndex(), q.explanation())).toList());
    }

    public record ImportFile(Integer schemaVersion, List<LessonIn> lessons) {}

}
