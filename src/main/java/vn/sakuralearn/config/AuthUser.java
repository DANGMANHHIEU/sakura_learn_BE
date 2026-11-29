package vn.sakuralearn.config;

import java.util.UUID;

/** Người dùng đã xác thực, lấy từ JWT (sub, role). Không chứa gói/Pro/XP (ARCHITECTURE §8.1). */
public record AuthUser(UUID id, String role) {
    public boolean isAdmin() { return "admin".equals(role); }
}
