package com.fis.configengine.repository;

/**
 * Tham số của {@code DocGridAttrRepository#valuesInScope}: cột {@code fieldKey} của các dòng lưới {@code gridKey} có cột khoá
 * dòng {@code rowKey} = {@code rowKeyValue}, trong phạm vi.
 */
public record DocGridValuesScopeQuery(String gridKey, String fieldKey, String rowKey, String rowKeyValue,
                                      DocScopeFilter scope) {
}
