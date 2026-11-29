package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import vn.sakuralearn.dto.UserDto;

/** Hợp đồng nội bộ của identity. Lỗi: {@code ApiException(NOT_FOUND)} nếu không có người dùng. */
@HttpExchange("/internal/v1")
public interface IdentityClient {
    String AUDIENCE = "identity";
    String SCOPE_USERS_READ = "identity:users:read";

    @GetExchange("/users/{id}")
    UserDto user(@PathVariable("id") UUID id);
}
