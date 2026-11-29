package vn.sakuralearn.dto;

import java.util.UUID;

/** DTO bất biến cho BFF dựng /me (ARCHITECTURE §5.3). */
public record UserDto(UUID id, String fullName, String email, String avatarUrl, String role, String status) {}
