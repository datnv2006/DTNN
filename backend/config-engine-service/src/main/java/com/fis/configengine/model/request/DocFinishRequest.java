package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body của {@code POST /business-minutes/{id}/finish-execution} — Kết thúc nhập hàng. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocFinishRequest {

    /** Lý do không nhập đủ số lượng được giao — bắt buộc khi nhánh nhập thiếu chỉ tiêu. */
    private String reason;

    /**
     * Chi cục cần Kết thúc khi {@code id} là QĐ sinh nhánh (nhánh chưa có QĐ Chi cục); null = Kết thúc chính QĐ {@code id}.
     */
    private Long branchUnitId;
}
