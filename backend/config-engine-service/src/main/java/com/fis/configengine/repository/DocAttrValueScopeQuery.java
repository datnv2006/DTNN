package com.fis.configengine.repository;

/** Tham số của {@code DocAttrRepository#existsValueInScope}: trường đầu form {@code fieldKey} có giá trị {@code value} trong phạm vi. */
public record DocAttrValueScopeQuery(String fieldKey, String value, DocScopeFilter scope) {
}
