package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc màn "Tra cứu chứng từ".
 *
 * <p>Chỉ lọc trên các cột CÓ THẬT của bảng {@code DOCUMENT}. Bảng này không có cột loại hàng /
 * tên hàng — liên kết tới đối tượng nghiệp vụ nằm ở {@code DOCUMENT_LINK} (objectType/objectId),
 * nên muốn lọc theo hàng hóa phải đi qua đó chứ không thêm cột vào đây.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocumentFilterRequest {

    /** Ô "Tìm nhanh" — OR số chứng từ / tên chứng từ. */
    private String keyword;
    private String documentNo;
    private String documentName;
    private String documentType;
    /** Đơn vị cấp / đơn vị cung cấp. */
    private String issueBy;
    private Integer status;
    /** Khoảng ngày chứng từ (ISSUE_DATE). */
    private LocalDate fromDate;
    private LocalDate toDate;
}
