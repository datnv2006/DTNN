package com.fis.category.model.request;

import lombok.Data;

/**
 * Body của {@code POST /wf-draft/deploy} — nạp bản thiết kế ĐÃ LƯU vào engine.
 *
 * <p>Không nhận XML: service tự đọc bản đã lưu trên MinIO, để thứ engine chạy luôn trùng thứ
 * {@code WF_DRAFT} đang giữ (cũng là lý do được đặt {@code PUBLISHED}).
 *
 * @author hanx4
 * @since 2026-10-02
 */
@Data
public class WfDraftDeployRequest {

    /** {@code PROCESS_KEY} của bản thiết kế cần nạp. */
    private String processKey;

    /** Khoá cũ khi designer đổi id sơ đồ — chuyển thẳng cho engine; màn danh sách để trống. */
    private String originalKey;
}
