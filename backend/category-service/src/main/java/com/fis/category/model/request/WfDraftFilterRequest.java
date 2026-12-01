package com.fis.category.model.request;

import lombok.Data;

/**
 * Filter cho {@code POST /wf-draft/search} — màn Danh sách quy trình.
 *
 * @author system
 * @since 2026-08-20
 */
@Data
public class WfDraftFilterRequest {

    /** Tìm nhanh — chứa trong PROCESS_KEY HOẶC NAME, không phân biệt hoa thường. Ghép AND với các ô còn lại. */
    private String keyword;

    /** Lọc theo PROCESS_KEY — chứa, không phân biệt hoa thường. */
    private String code;

    /** Lọc theo tên quy trình — chứa, không phân biệt hoa thường. */
    private String name;

    /** DRAFT / MODIFIED / PUBLISHED. Null = tất cả. */
    private String draftStatus;

    /** Hiệu lực 1/0. Null = tất cả. */
    private Integer status;
}
