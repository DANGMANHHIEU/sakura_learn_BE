package vn.sakuralearn.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.service.Degraded;
import vn.sakuralearn.service.LessonComposer;
import vn.sakuralearn.dto.LessonViews.*;
import vn.sakuralearn.service.MeService;
import vn.sakuralearn.config.AuthUser;

/** Bốn endpoint ghép của FE (ARCHITECTURE §5.2). Header {@code X-Degraded: billing,learning} khi thiếu một nguồn. */
@RestController
@RequestMapping("/api/v1")
class BffController {
    static final String X_DEGRADED = "X-Degraded";

    private final MeService me;
    private final LessonComposer lessons;

    BffController(MeService me, LessonComposer lessons) { this.me = me; this.lessons = lessons; }

    @GetMapping("/me")
    ResponseEntity<MeService.Me> me(AuthUser user) {
        Degraded d = new Degraded();
        return respond(d, me.me(user.id(), d));
    }

    @GetMapping("/levels/{level}/lessons")
    ResponseEntity<List<LessonSummaryView>> lessons(AuthUser user, @PathVariable String level) {
        Degraded d = new Degraded();
        return respond(d, lessons.lessons(user.id(), level, d));
    }

    @GetMapping("/lessons/{id}")
    ResponseEntity<LessonDetailView> lesson(AuthUser user, @PathVariable UUID id) {
        Degraded d = new Degraded();
        return respond(d, lessons.lesson(user.id(), id, d));
    }

    @GetMapping("/levels/{level}/flashcards")
    ResponseEntity<List<FlashcardView>> flashcards(AuthUser user, @PathVariable String level) {
        Degraded d = new Degraded();
        return respond(d, lessons.flashcards(user.id(), level, d));
    }

    private static <T> ResponseEntity<T> respond(Degraded d, T body) {
        ResponseEntity.BodyBuilder b = ResponseEntity.ok();
        if (!d.isEmpty()) b.header(X_DEGRADED, d.headerValue());
        return b.body(body);
    }
}
