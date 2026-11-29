package vn.sakuralearn.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import org.springframework.data.domain.Persistable;

/** Tài khoản. {@code email} là {@code citext} — ghi bằng {@code ?::citext} để so sánh không phân biệt hoa/thường. */
@Entity
@Table(name = "users")
public class User implements Persistable<UUID> {
    @Id private UUID id;

    @Column(name = "email", nullable = false, columnDefinition = "citext")
    @ColumnTransformer(write = "?::citext")
    private String email;

    @Column(name = "password_hash") private String passwordHash;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "avatar_url") private String avatarUrl;
    @Convert(converter = UserRole.Conv.class) @Column(name = "role", nullable = false) private UserRole role = UserRole.STUDENT;
    @Convert(converter = UserStatus.Conv.class) @Column(name = "status", nullable = false) private UserStatus status = UserStatus.ACTIVE;
    @Column(name = "email_verified_at") private Instant emailVerifiedAt;
    @Column(name = "last_login_at") private Instant lastLoginAt;
    @Column(name = "created_at", insertable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", insertable = false, updatable = false) private Instant updatedAt;

    @Transient private boolean isNew = false;

    protected User() {}

    public static User create(String email, String passwordHash, String fullName, UserRole role) {
        User u = new User();
        u.id = UUID.randomUUID(); u.email = email; u.passwordHash = passwordHash; u.fullName = fullName;
        u.role = role; u.isNew = true;
        return u;
    }

    @PostLoad @PostPersist void markNotNew() { this.isNew = false; }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }
    public String email() { return email; }
    public String passwordHash() { return passwordHash; }
    public String fullName() { return fullName; }
    public String avatarUrl() { return avatarUrl; }
    public UserRole role() { return role; }
    public UserStatus status() { return status; }
    public Instant lastLoginAt() { return lastLoginAt; }
    public Instant createdAt() { return createdAt; }
    public void markLogin(Instant at) { this.lastLoginAt = at; }
    public void disable() { this.status = UserStatus.DISABLED; }
    public void anonymize(String email, String fullName) {
        this.email = email; this.fullName = fullName; this.avatarUrl = null; this.passwordHash = null;
        this.status = UserStatus.DISABLED;
    }
}
