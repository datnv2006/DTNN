package com.fis.configengine.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Lưới chi tiết của một loại chứng từ ({@code DOC_TYPE_GRID}), chỉ giữ phần backend cần để biết
 * field nào là cột lưới khi kiểm tra dữ liệu.
 */
@Data
@NoArgsConstructor
public class DocTypeGridConfigDto {

    private String gridKey;

    /** Mã các khoá trường làm cột của lưới, theo đúng thứ tự hiển thị. */
    private List<String> cols;

    /** Số dòng tối thiểu / tối đa ({@code DOC_TYPE_GRID.MIN_ROWS/MAX_ROWS}); null = không giới hạn. */
    private Integer minRows;
    private Integer maxRows;

    /** VISIBLE_WHEN của khối GRID trỏ tới lưới — lưới ẩn thì không kiểm tra số dòng. */
    private String visibleWhen;
}
