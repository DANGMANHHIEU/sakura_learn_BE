package vn.sakuralearn.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sakuralearn.dto.AdminDtos.*;

/**
 * Truy vấn Admin CMS (bảng quản trị, KPI, kỹ năng, sắp xếp) bằng SQL tường minh.
 * Dùng SQL thay JPQL vì: tìm không phân biệt dấu (f_unaccent + ILIKE, escape % _), KPI loại bài xóa mềm,
 * get-or-create kỹ năng an toàn khi đua nhau (ON CONFLICT), reorder một câu UPDATE giới hạn theo cấp, giờ lấy từ DB.
 */
@Service
@Transactional
public class AdminQueryService {
    private final JdbcClient jdbc;

    public AdminQueryService(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Lọc ở BE: cấp, trạng thái, tìm theo tiêu đề / kỹ năng / mẫu ngữ pháp (không phân biệt dấu — f_unaccent + pg_trgm). */
    public Page<AdminLessonRow> list(String level, String q, String status, int page, int size) {
        String like = q == null || q.isBlank() ? null : "%" + q.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        String where = "WHERE l.deleted_at IS NULL AND (CAST(:lv AS text) IS NULL OR l.level = CAST(:lv AS jlpt_level)) "
                + "AND (CAST(:st AS text) IS NULL OR l.status = :st) AND (CAST(:like AS text) IS NULL OR f_unaccent(l.title) ILIKE f_unaccent(:like) "
                + "OR f_unaccent(s.name) ILIKE f_unaccent(:like) OR EXISTS (SELECT 1 FROM grammar_patterns g WHERE g.lesson_id = l.id AND f_unaccent(g.pattern) ILIKE f_unaccent(:like)))";
        long total = jdbc.sql("SELECT count(*) FROM lessons l JOIN skills s ON s.id = l.skill_id " + where)
                .param("lv", level).param("st", status).param("like", like).query(Long.class).single();
        List<AdminLessonRow> rows = jdbc.sql("SELECT l.id, l.level::text AS level, l.title, l.description, s.id AS skill_id, s.name AS skill_name, l.duration_minutes, l.access_tier, l.status, l.sort_order, "
                        + "(SELECT count(*) FROM vocab_items v WHERE v.lesson_id = l.id) AS vc, (SELECT count(*) FROM grammar_patterns g WHERE g.lesson_id = l.id) AS gc, "
                        + "(SELECT count(*) FROM quiz_questions z WHERE z.lesson_id = l.id) AS qc, "
                        + "(SELECT g.pattern FROM grammar_patterns g WHERE g.lesson_id = l.id ORDER BY g.position LIMIT 1) AS first_grammar, l.version, l.updated_at "
                        + "FROM lessons l JOIN skills s ON s.id = l.skill_id " + where + " ORDER BY l.level, l.sort_order, l.id LIMIT :size OFFSET :off")
                .param("lv", level).param("st", status).param("like", like).param("size", size).param("off", (long) page * size)
                .query((rs, i) -> new AdminLessonRow(rs.getObject("id", UUID.class), rs.getString("level"), rs.getString("title"), rs.getString("description"),
                        new SkillRef(rs.getObject("skill_id", UUID.class), rs.getString("skill_name")), rs.getInt("duration_minutes"), rs.getString("access_tier"),
                        rs.getString("status"), rs.getInt("sort_order"), rs.getInt("vc"), rs.getInt("gc"), rs.getInt("qc"), rs.getString("first_grammar"),
                        rs.getInt("version"), rs.getTimestamp("updated_at").toInstant())).list();
        return new Page<>(rows, page, size, total);
    }

    public Stats stats() {
        return jdbc.sql("SELECT (SELECT count(*) FROM lessons WHERE deleted_at IS NULL), (SELECT count(*) FROM lessons WHERE deleted_at IS NULL AND status = 'published'), "
                        + "(SELECT count(*) FROM vocab_items v JOIN lessons l ON l.id = v.lesson_id WHERE l.deleted_at IS NULL), "
                        + "(SELECT count(*) FROM lessons WHERE deleted_at IS NULL AND status = 'draft')")
                .query((rs, i) -> new Stats(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4))).single();
    }

    public List<SkillRef> skills() {
        return jdbc.sql("SELECT id, name FROM skills ORDER BY name").query((rs, i) -> new SkillRef(rs.getObject(1, UUID.class), rs.getString(2))).list();
    }

    /** get-or-create không phân biệt hoa/thường (an toàn khi đua nhau). */
    public SkillRef skillByName(String name) {
        return jdbc.sql("INSERT INTO skills (name) VALUES (:n) ON CONFLICT (lower(name)) DO UPDATE SET name = skills.name RETURNING id, name")
                .param("n", name).query((rs, i) -> new SkillRef(rs.getObject(1, UUID.class), rs.getString(2))).single();
    }

    public boolean skillExists(UUID id) {
        return Boolean.TRUE.equals(jdbc.sql("SELECT EXISTS (SELECT 1 FROM skills WHERE id = :i)").param("i", id).query(Boolean.class).single());
    }

    public SkillRef skill(UUID id) {
        return jdbc.sql("SELECT id, name FROM skills WHERE id = :i").param("i", id).query((rs, i) -> new SkillRef(rs.getObject(1, UUID.class), rs.getString(2))).optional().orElse(null);
    }

    public int nextSortOrder(String level) {
        return jdbc.sql("SELECT COALESCE(MAX(sort_order), 0) + 1 FROM lessons WHERE level = CAST(:lv AS jlpt_level) AND deleted_at IS NULL").param("lv", level).query(Integer.class).single();
    }

    public List<UUID> lessonIdsOfLevel(String level) {
        return jdbc.sql("SELECT id FROM lessons WHERE level = CAST(:lv AS jlpt_level) AND deleted_at IS NULL ORDER BY sort_order, id").param("lv", level).query(UUID.class).list();
    }

    public int reorder(String level, List<UUID> ids, UUID actor) {
        return jdbc.sql("UPDATE lessons l SET sort_order = o.ord, updated_by = :a FROM unnest(CAST(:ids AS uuid[])) WITH ORDINALITY AS o(id, ord) "
                        + "WHERE l.id = o.id AND l.level = CAST(:lv AS jlpt_level) AND l.deleted_at IS NULL")
                .param("ids", "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}").param("lv", level).param("a", actor).update();
    }

    /** Dòng con thuộc BÀI KHÁC? (chặn "chiếm" ID bài khác) — trả về các id vi phạm. */
    public List<UUID> childIdsOwnedByOtherLessons(String table, List<UUID> ids, UUID lessonId) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql("SELECT id FROM " + table + " WHERE id = ANY (CAST(:ids AS uuid[])) AND lesson_id <> :l")
                .param("ids", "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}").param("l", lessonId).query(UUID.class).list();
    }

    public List<UUID> existingLessonIds(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql("SELECT id FROM lessons WHERE id = ANY (CAST(:ids AS uuid[]))")
                .param("ids", "{" + String.join(",", ids.stream().map(UUID::toString).toList()) + "}").query(UUID.class).list();
    }

    public List<UUID> allLessonIdsOrdered() {
        return jdbc.sql("SELECT id FROM lessons WHERE deleted_at IS NULL ORDER BY level, sort_order, id").query(UUID.class).list();
    }

    public Instant dbNow() { return jdbc.sql("SELECT now()").query((rs, i) -> rs.getTimestamp(1).toInstant()).single(); }

    public int bumpPatch(UUID id, String status, String tier, UUID actor) {
        return jdbc.sql("UPDATE lessons SET status = COALESCE(:s, status), access_tier = COALESCE(:t, access_tier), "
                        + "published_at = CASE WHEN COALESCE(:s, status) = 'published' THEN COALESCE(published_at, now()) ELSE published_at END, "
                        + "updated_by = :a, version = version + 1 WHERE id = :id AND deleted_at IS NULL")
                .param("s", status).param("t", tier).param("a", actor).param("id", id).update();
    }
}
