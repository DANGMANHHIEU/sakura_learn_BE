package vn.sakuralearn.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sakuralearn.dao.UserCardProgressRepository;
import vn.sakuralearn.dao.UserLessonProgressRepository;
import vn.sakuralearn.entity.UserCardProgress;

/**
 * Service đọc tiến độ học của người dùng bằng Spring Data JPA.
 */
@Service
@Transactional(readOnly = true)
public class ProgressService {

    private final UserLessonProgressRepository userLessonProgressRepository;
    private final UserCardProgressRepository userCardProgressRepository;

    public ProgressService(UserLessonProgressRepository userLessonProgressRepository,
                           UserCardProgressRepository userCardProgressRepository) {
        this.userLessonProgressRepository = userLessonProgressRepository;
        this.userCardProgressRepository = userCardProgressRepository;
    }

    public List<UUID> completedLessons(UUID userId) {
        return userLessonProgressRepository.findCompletedLessonIds(userId);
    }

    public Map<UUID, String> cardStatuses(UUID userId) {
        Map<UUID, String> m = new LinkedHashMap<>();
        List<UserCardProgress> list = userCardProgressRepository.findAllByUserId(userId);
        for (UserCardProgress p : list) {
            m.put(p.getVocabId(), p.getStatus());
        }
        return m;
    }
}
