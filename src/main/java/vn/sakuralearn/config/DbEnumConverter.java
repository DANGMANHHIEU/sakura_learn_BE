package vn.sakuralearn.config;

import jakarta.persistence.AttributeConverter;
import java.util.Arrays;

public abstract class DbEnumConverter<E extends Enum<E> & DbEnum> implements AttributeConverter<E, String> {
    private final Class<E> type;

    protected DbEnumConverter(Class<E> type) { this.type = type; }

    @Override public String convertToDatabaseColumn(E e) { return e == null ? null : e.dbValue(); }

    @Override
    public E convertToEntityAttribute(String s) {
        if (s == null) return null;
        return Arrays.stream(type.getEnumConstants()).filter(c -> c.dbValue().equals(s)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown " + type.getSimpleName() + ": " + s));
    }
}
