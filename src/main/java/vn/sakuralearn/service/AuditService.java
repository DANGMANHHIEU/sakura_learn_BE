package vn.sakuralearn.service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import vn.sakuralearn.dao.AuditLogRepository;
import vn.sakuralearn.entity.AuditLog;

/** Nhật ký thao tác admin (BE.md §4.8): ghi trong CÙNG transaction với thao tác; {@code changes} chỉ gồm trường tóm tắt (không nội dung đầy đủ). */
@Component
public class AuditService {
    private final AuditLogRepository auditRepo;
    private final JsonMapper json;

    public AuditService(AuditLogRepository auditRepo, JsonMapper json) {
        this.auditRepo = auditRepo;
        this.json = json;
    }

    public void record(UUID actor, String ip, String action, String entityType, UUID entityId, Map<String, Object> changes) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("AuditService.record phải nằm trong transaction của thao tác");
        }
        String changesJson = null;
        if (changes != null) {
            try {
                changesJson = json.writeValueAsString(changes);
            } catch (Exception ignored) {}
        }
        AuditLog log = new AuditLog(actor, action, entityType, entityId, changesJson, validIp(ip));
        auditRepo.save(log);
    }

    private static String validIp(String ip) {
        return ip != null && ip.matches("[0-9a-fA-F:.]{3,45}") ? ip : null;
    }
}
