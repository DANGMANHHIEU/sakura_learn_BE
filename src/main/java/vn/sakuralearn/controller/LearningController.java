package vn.sakuralearn.controller;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.sakuralearn.config.AuthUser;
import vn.sakuralearn.service.LearningService;
import vn.sakuralearn.service.LearningWriteService;

/** Công khai /api/v1 của learning (userId luôn lấy từ JWT, không từ body). */
@RestController
@RequestMapping("/api/v1")
class LearningController {
    record LessonProgressRequest(Boolean completed) {}
    record CardProgressRequest(String status) {}
    record AnswerRequest(Integer selectedIndex) {}
    record SettingsRequest(Integer dailyCardsGoal, Integer dailyListeningGoalMin, String lastLevel) {}

    private final LearningService learning;

    LearningController(LearningService learning) { this.learning = learning; }

    @GetMapping("/me/stats")
    LearningService.MeStats stats(AuthUser u) { return learning.stats(u.id()); }

    @PatchMapping("/me/settings")
    LearningWriteService.Settings settings(AuthUser u, @RequestBody SettingsRequest b) {
        return learning.updateSettings(u.id(), b.dailyCardsGoal(), b.dailyListeningGoalMin(), b.lastLevel());
    }

    @PutMapping("/lessons/{id}/progress")
    LearningService.XpResult lessonProgress(AuthUser u, @PathVariable UUID id, @RequestBody LessonProgressRequest b) {
        return learning.setLessonProgress(u.id(), id, b.completed());
    }

    @PutMapping("/cards/{vocabId}/progress")
    LearningService.XpResult cardProgress(AuthUser u, @PathVariable UUID vocabId, @RequestBody CardProgressRequest b) {
        return learning.setCardStatus(u.id(), vocabId, b.status());
    }

    @PostMapping("/quiz-questions/{id}/answers")
    LearningService.QuizAnswerResult answer(AuthUser u, @PathVariable UUID id, @RequestBody AnswerRequest b) {
        return learning.answerQuiz(u.id(), id, b.selectedIndex());
    }
}
