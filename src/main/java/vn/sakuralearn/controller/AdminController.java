package vn.sakuralearn.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.AuthUser;
import vn.sakuralearn.dto.AdminDtos.*;
import vn.sakuralearn.service.LessonAdminService;

/**
 * Admin CMS — {@code ROLE_ADMIN} kiểm ở bộ lọc (/api/v1/admin/**) VÀ lại ở đây (phòng thủ nhiều lớp).
 * {@code PUT /lessons/reorder} và {@code GET /lessons/export} là đường dẫn LITERAL (Spring ưu tiên hơn {@code {id}}); {@code {id}} kiểu UUID.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
class AdminController {
    private final LessonAdminService admin;

    AdminController(LessonAdminService admin) { this.admin = admin; }

    @GetMapping("/lessons")
    Page<AdminLessonRow> list(@RequestParam(required = false) String level, @RequestParam(required = false) String q, @RequestParam(required = false) String status,
                              @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return admin.list(level, q, status, page, size);
    }

    @GetMapping("/lessons/{id}")
    AdminLesson get(@PathVariable UUID id) { return admin.get(id); }

    @PostMapping("/lessons")
    ResponseEntity<AdminLesson> create(AuthUser u, @RequestBody LessonIn in, HttpServletRequest req) {
        return ResponseEntity.status(201).body(admin.create(u.id(), req.getRemoteAddr(), in));
    }

    @PutMapping("/lessons/reorder")
    ResponseEntity<Void> reorder(AuthUser u, @RequestBody ReorderIn in, HttpServletRequest req) {
        admin.reorder(u.id(), req.getRemoteAddr(), in);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/lessons/{id}")
    AdminLesson update(AuthUser u, @PathVariable UUID id, @RequestBody LessonIn in, HttpServletRequest req) {
        return admin.update(u.id(), req.getRemoteAddr(), id, in);
    }

    @PatchMapping("/lessons/{id}")
    AdminLesson patch(AuthUser u, @PathVariable UUID id, @RequestBody StatusOrTier b, HttpServletRequest req) {
        return admin.patch(u.id(), req.getRemoteAddr(), id, b);
    }

    @DeleteMapping("/lessons/{id}")
    ResponseEntity<Void> delete(AuthUser u, @PathVariable UUID id, HttpServletRequest req) {
        admin.delete(u.id(), req.getRemoteAddr(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/lessons/export")
    ResponseEntity<StreamingResponseBody> export() {
        String name = "sakuralearn_curriculum_" + LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) + ".json";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .body(admin::export);
    }

    @PostMapping(path = "/lessons/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportReport importJson(AuthUser u, @RequestParam("file") MultipartFile file, @RequestParam(defaultValue = "merge") String mode,
                            @RequestParam(defaultValue = "false") boolean dryRun, HttpServletRequest req) throws java.io.IOException {
        if (file.isEmpty()) throw ApiException.validation("file", "Tệp rỗng");
        try (var in = file.getInputStream()) { return admin.importJson(u.id(), req.getRemoteAddr(), in, mode, dryRun); }
    }

    @GetMapping("/stats")
    Stats stats() { return admin.stats(); }

    @GetMapping("/skills")
    List<SkillRef> skills() { return admin.skills(); }

    @PostMapping("/skills")
    SkillRef createSkill(AuthUser u, @RequestBody SkillIn in, HttpServletRequest req) { return admin.createSkill(u.id(), req.getRemoteAddr(), in.name()); }
}
