package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.sakuralearn.dto.UserDto;

/** Hiện thực Local: gọi thẳng service ứng dụng, trả DTO mới, ném cùng ApiException (BE.md §1.8). */
@Component
class LocalIdentityClient implements IdentityClient {
    private final UserQueryService users;
    LocalIdentityClient(UserQueryService users) { this.users = users; }
    @Override public UserDto user(UUID id) { return users.get(id); }
}
