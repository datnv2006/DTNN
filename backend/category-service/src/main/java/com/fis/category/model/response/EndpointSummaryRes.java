package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Dòng tổng cuối bảng màn Điểm kết nối: "Tổng N điểm — X nội bộ, Y bên thứ 3".
 *
 * <p>Đếm TOÀN BỘ danh mục, không theo bộ lọc hay trang đang xem — đúng như prototype. Phải đếm ở
 * backend vì danh sách phân trang: đếm trên trang hiện tại là sai ngay khi có trang thứ hai.
 *
 * @author system
 * @since 2026-09-24
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EndpointSummaryRes {

    private long total;

    /** Loại INTERNAL_LOOKUP. */
    private long internal;

    /** Mọi loại còn lại (EXTERNAL_LOOKUP, EXTERNAL_SEND, EXTERNAL_SYNC) — prototype gộp chung là "bên thứ 3". */
    private long external;
}
