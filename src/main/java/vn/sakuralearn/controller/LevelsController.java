package vn.sakuralearn.controller;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.service.ContentService;
import vn.sakuralearn.dto.ContentDtos.LevelMeta;

/** {@code GET /api/v1/levels}: dữ liệu dùng chung ⇒ {@code Cache-Control: public, max-age=3600} (trình duyệt/proxy tự cache). */
@RestController
@RequestMapping("/api/v1")
class LevelsController {
    private final ContentService content;

    LevelsController(ContentService content) { this.content = content; }

    @GetMapping("/levels")
    ResponseEntity<List<LevelMeta>> levels() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic()).body(content.levels());
    }
}
