package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body của API Phê duyệt (mã PIN ký số) — Thẻ kiểm kê / Thẻ kho.
 *
 * <p>PIN chỉ validate KHÔNG RỖNG, không lưu, không verify chữ ký số thật —
 * theo quy-uoc-ql-nk.md §"Phê duyệt": popup {@code modalQlNkKySo} chỉ bắt
 * buộc nhập ở FE.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PinRequest {

    private String pin;
}
