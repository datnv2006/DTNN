package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body của các API cần lý do: Từ chối (tùy chọn) và Hủy chứng từ (bắt buộc).
 *
 * <p>Dùng chung cho cả 5 chứng từ nhập hàng — lý do được ghi vào `DOC_STATUS_LOG`
 * (`rejectReason` / `cancelReason`), không thêm cột vào bảng chứng từ.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocReasonRequest {

    private String reason;
}
