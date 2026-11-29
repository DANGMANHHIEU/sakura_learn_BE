package vn.sakuralearn.entity;

import jakarta.persistence.Converter;
import vn.sakuralearn.config.DbEnum;
import vn.sakuralearn.config.DbEnumConverter;

public enum PublishStatus implements DbEnum {
    DRAFT("draft"), PUBLISHED("published");
    private final String db;
    PublishStatus(String db) { this.db = db; }
    @Override public String dbValue() { return db; }

    @Converter public static class Conv extends DbEnumConverter<PublishStatus> { public Conv() { super(PublishStatus.class); } }
}
