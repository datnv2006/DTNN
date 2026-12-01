package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Một lựa chọn của combobox màn "Quản lý chứng thư". Dùng chung cho mọi nguồn nên chỉ điền trường nào có nghĩa:
 * Loại chứng từ (code, name), Số hợp đồng (code = số HĐ, date = ngày ký), Điểm kho (id, code, name, label),
 * Nhà cung cấp (id, code, name), Tổ chức giám định (code, name), Loại hàng (id, code, name), Tên hàng (id, code, name,
 * parentId = Loại hàng).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterOptionDto {

    private Long id;
    private String code;
    private String name;
    /** Nhãn hiển thị (vd Điểm kho "Mã - Tên"); rỗng thì FE dùng {@link #name}. */
    private String label;
    /** Khóa cha — Tên hàng trỏ về Loại hàng để cascade. */
    private Long parentId;
    /** Ngày đi kèm — Số hợp đồng trả ngày ký. */
    private LocalDate date;
}
