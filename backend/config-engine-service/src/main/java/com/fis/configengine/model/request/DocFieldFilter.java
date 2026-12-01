package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Một ô lọc nâng cao; toán tử lấy từ DOC_TYPE_LIST_COL.FILTER_OP, không nhận từ client. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFieldFilter {

    /** Khoá trường — phải là cột bật IN_ADV_FILTER của loại chứng từ đang lọc. */
    private String fieldKey;

    /** Giá trị cho EQ / LIKE. */
    private String value;

    /** Danh sách giá trị cho IN. */
    private List<String> values;

    /** Cận dưới cho BETWEEN (bỏ trống = không chặn dưới). Ngày theo yyyy-MM-dd. */
    private String from;

    /** Cận trên cho BETWEEN (bỏ trống = không chặn trên). */
    private String to;
}
