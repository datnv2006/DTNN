package com.fis.feed.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Một bản ghi nguồn đã đọc xong, giá trị đã ép kiểu để ghi JSON. {@code head} khoá theo {@code FEED_FIELD.SOURCE_REF};
 * trường không có giá trị thì KHÔNG có khoá (builder ghi {@code null}).
 *
 * @param deleted        {@code STATUS=0} ở bảng gốc, hoặc bản ghi bị xoá cứng
 * @param approvalStatus {@code APPROVAL_STATUS} (null nếu bảng không có)
 * @param updatedAt      {@code UPDATED_AT}, rỗng thì {@code CREATED_AT}
 * @param grids          GRID_KEY → các dòng đã sắp theo ROW_NO
 */
public record SourceRecord(String key, boolean deleted, boolean hardDeleted, String approvalStatus,
                           OffsetDateTime updatedAt, Map<String, Object> head, Map<String, List<GridRow>> grids) {

    /** Bản ghi còn trong bảng nguồn. */
    public SourceRecord(String key, boolean deleted, String approvalStatus, OffsetDateTime updatedAt,
                        Map<String, Object> head, Map<String, List<GridRow>> grids) {
        this(key, deleted, false, approvalStatus, updatedAt, head, grids);
    }

    /** Bản ghi bị xoá cứng: chỉ có khoá, builder chỉ ghi envelope + {@code da_xoa=true}. */
    public static SourceRecord hardDeleted(String key) {
        return new SourceRecord(key, true, true, null, null, Map.of(), Map.of());
    }

    /** Một dòng của lưới; {@code cells} khoá theo {@code FEED_FIELD.SOURCE_REF}. */
    public record GridRow(int rowNo, Map<String, Object> cells) {
    }
}
