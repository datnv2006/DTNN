package com.fis.feed.model;

/** Ảnh chụp bất biến của một dòng {@code FEED_FIELD} (cache không giữ entity JPA). */
public record FeedFieldDef(Long id, String gridKey, String sourceRef, String targetName, String targetSlot,
                           Integer sortOrder) {

    /** {@code SOURCE_REF} bắt đầu bằng {@code =} ⇒ giá trị hằng (chuỗi sau dấu {@code =}), không đọc DB. */
    public static final char CONSTANT_PREFIX = '=';

    public boolean isGrid() {
        return FeedKind.SLOT_GRID.equals(targetSlot);
    }

    public boolean isData() {
        return FeedKind.SLOT_DATA.equals(targetSlot);
    }

    public boolean isConstant() {
        return isConstant(sourceRef);
    }

    public static boolean isConstant(String sourceRef) {
        return sourceRef != null && !sourceRef.isEmpty() && sourceRef.charAt(0) == CONSTANT_PREFIX;
    }

    /** Giá trị hằng (bỏ dấu {@code =} đầu). Chỉ gọi khi {@link #isConstant()}. */
    public String constantValue() {
        return sourceRef.substring(1);
    }
}
