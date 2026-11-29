package vn.sakuralearn.service;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.sakuralearn.dao.PlanRepository;
import vn.sakuralearn.entity.Plan;

/** {@code GET /plans}: danh sách gói đang hoạt động, cache 5 phút (giá/gói ít đổi). */
@Service
public class PlanService {
    public record PlanView(UUID id, String code, String name, String description, long priceVnd, String periodLabel, Integer durationDays,
                           String badge, List<Map<String, Object>> features, boolean purchasable) {}

    private final LoadingCache<String, List<PlanView>> cache;

    public PlanService(PlanRepository planRepository, JsonMapper json) {
        this.cache = Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(5)).maximumSize(1)
                .build(k -> planRepository.findActivePlansOrderBySortOrderAsc().stream()
                        .map(p -> new PlanView(
                                p.getId(),
                                p.getCode(),
                                p.getName(),
                                p.getDescription(),
                                p.getPriceVnd(),
                                p.getPeriodLabel(),
                                p.getDurationDays(),
                                p.getBadge(),
                                parseFeatures(p.getFeatures(), json),
                                p.isPurchasable()))
                        .toList());
    }

    public List<PlanView> plans() { return cache.get("all"); }

    private static List<Map<String, Object>> parseFeatures(String jsonStr, JsonMapper json) {
        if (jsonStr == null || jsonStr.isBlank()) return Collections.emptyList();
        try {
            return json.readValue(jsonStr, new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
