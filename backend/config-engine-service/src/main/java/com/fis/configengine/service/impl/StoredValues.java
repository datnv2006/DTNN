package com.fis.configengine.service.impl;

import java.util.Objects;

/** So giá trị mới với giá trị đã lưu theo cách Oracle lưu: chuỗi rỗng ghi xuống thành NULL. */
final class StoredValues {

    private StoredValues() {
    }

    /** {@code true} khi ghi {@code incoming} xuống không làm đổi giá trị đang lưu {@code saved}. */
    static boolean same(Object incoming, Object saved) {
        return Objects.equals(normalize(incoming), normalize(saved));
    }

    private static Object normalize(Object value) {
        return value instanceof String s && s.isEmpty() ? null : value;
    }
}
