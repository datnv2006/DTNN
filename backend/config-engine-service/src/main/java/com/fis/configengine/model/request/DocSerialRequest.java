package com.fis.configengine.model.request;

import lombok.Data;

/**
 * Ngữ cảnh một phiếu cho danh sách / kiểm tra serial: vị trí kho (điểm kho, nhà kho, ngăn hoặc lô — lấy cả các cấp con),
 * mặt hàng, số lượng theo phiếu, và chứng từ đang mở (loại ra khi tìm serial đã dùng ở phiếu khác).
 */
@Data
public class DocSerialRequest {

    /** Mã loại chứng từ ({@code DOC_TYPE.DOC_TYPE_CODE}). */
    private String code;
    /** Mã lưới chứa cột {@code SERIAL_NO}. */
    private String gridKey;
    private Long warehouseId;
    private Long goodsId;
    /** Số lượng theo phiếu — trần số serial; {@code null} = không giới hạn. */
    private Integer required;
    /** Số phiếu — chỉ để ghi vào thông báo lỗi. */
    private String voucherNo;
    private Long excludeDocHeaderId;
}
