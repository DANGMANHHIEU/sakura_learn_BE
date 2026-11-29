package vn.sakuralearn.entity;

import jakarta.persistence.Converter;
import vn.sakuralearn.config.DbEnum;
import vn.sakuralearn.config.DbEnumConverter;

public enum UserRole implements DbEnum {
    STUDENT("student"), ADMIN("admin");
    private final String db;
    UserRole(String db) { this.db = db; }
    @Override public String dbValue() { return db; }

    @Converter public static class Conv extends DbEnumConverter<UserRole> { public Conv() { super(UserRole.class); } }
}
