package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một lựa chọn của combobox / autocomplete phía phân hệ chất lượng: {@code value} là khóa, {@code label}
 * là chữ hiển thị.
 *
 * <p>Dùng cho các endpoint tra cứu danh mục chỉ ĐỌC (tên hàng theo loại hàng, nút kho con…). Trả
 * kiểu có tên thay vì {@code Map<String, Object>} để hợp đồng API hiện trên Swagger và FE không phải
 * đoán tên khóa.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class QualityOptionDto {
    private Long value;
    private String label;
    /** Mã tra cứu nếu danh mục có (mã kho, mã hàng); null khi không dùng tới. */
    private String code;

    /** Đơn vị tính hiển thị của hàng hóa; null với option không phải hàng hóa. */
    private String uom;

    /**
     * Chỉ có ở danh sách kho của một Bộ/Ngành: id kho cha trong cây kho đang trả về, để FE dựng ô chọn cây; nút trên cùng
     * (con trực tiếp của nút gốc Bộ/Ngành, vốn không nằm trong danh sách) là null. Các danh mục khác để null.
     */
    private Long parentId;

}
