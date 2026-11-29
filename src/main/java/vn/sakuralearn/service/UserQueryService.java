package vn.sakuralearn.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sakuralearn.config.ApiException;
import vn.sakuralearn.config.ErrorCode;
import vn.sakuralearn.dto.UserDto;
import vn.sakuralearn.dao.UserRepository;

/** Dùng chung cho controller {@code /internal/v1/users/{id}} và {@code LocalIdentityClient} (cùng ngữ nghĩa — M5). */
@Service
public class UserQueryService {
    private final UserRepository users;

    public UserQueryService(UserRepository users) { this.users = users; }

    @Transactional(readOnly = true)
    public UserDto get(UUID id) {
        return users.findById(id)
                .map(u -> new UserDto(u.getId(), u.fullName(), u.email(), u.avatarUrl(), u.role().dbValue(), u.status().dbValue()))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));
    }
}
