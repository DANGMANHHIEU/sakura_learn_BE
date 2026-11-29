package vn.sakuralearn.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.sakuralearn.entity.User;
import vn.sakuralearn.entity.UserRole;
import vn.sakuralearn.dao.UserRepository;

/** CHỈ profile dev: ba tài khoản mẫu khớp MSW của FE. Bean không tồn tại ở prod. */
@Component
@Profile("dev")
class DevUserSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DevUserSeeder.class);
    private final UserRepository users;
    private final TransactionTemplate tx;

    DevUserSeeder(UserRepository users, PlatformTransactionManager txm) {
        this.users = users; this.tx = new TransactionTemplate(txm);
    }

    @Override
    public void run(ApplicationArguments args) {
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(10);
        seed(enc, "student@sakura.vn", "password123", "Học Viên Mẫu", UserRole.STUDENT);
        seed(enc, "pro@sakura.vn", "password123", "Học Viên Pro", UserRole.STUDENT);
        seed(enc, "admin@sakura.vn", "admin12345", "Quản Trị Viên", UserRole.ADMIN);
    }

    private void seed(BCryptPasswordEncoder enc, String email, String pw, String name, UserRole role) {
        tx.executeWithoutResult(s -> {
            if (!users.existsByEmail(email)) { users.save(User.create(email, enc.encode(pw), name, role)); log.info("[dev] tạo tài khoản mẫu {}", email); }
        });
    }
}
