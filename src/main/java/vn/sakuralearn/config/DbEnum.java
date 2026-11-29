package vn.sakuralearn.config;

/** Enum Java ↔ chuỗi DB chữ thường (varchar + CHECK, không enum PostgreSQL — BE.md §1.3). */
public interface DbEnum {
    String dbValue();
}
