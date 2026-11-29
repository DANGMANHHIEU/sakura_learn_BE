package vn.sakuralearn.entity;

import jakarta.persistence.Converter;
import vn.sakuralearn.config.DbEnum;
import vn.sakuralearn.config.DbEnumConverter;

public enum UserStatus implements DbEnum {
    ACTIVE("active"), DISABLED("disabled");
    private final String db;
    UserStatus(String db) { this.db = db; }
    @Override public String dbValue() { return db; }

    @Converter public static class Conv extends DbEnumConverter<UserStatus> { public Conv() { super(UserStatus.class); } }
}
