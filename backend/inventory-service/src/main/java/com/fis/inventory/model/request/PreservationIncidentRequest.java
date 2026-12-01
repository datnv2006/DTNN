package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Body popup "Nhập kết quả xử lý sự cố" của một dòng nhật ký bảo quản (So-bao-quan.md 21/10). */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationIncidentRequest {

    /**
     * Đối tượng có sự cố — CHỈ Sổ Vật tư - thiết bị (So-bao-quan.md 28/10): GOODS (mặc định) / ACCESSORY. Không gửi (null) =
     * Sổ Lương thực / Muối: 4 trường đối tượng bên dưới bị bỏ qua và lưu null.
     */
    private String incidentTarget;
    /** Id phụ kiện — bắt buộc khi {@code incidentTarget = ACCESSORY}; bỏ qua khi GOODS. */
    private Long incidentAccessoryId;
    /** "Tên (Mã)" phụ kiện FE đã chọn — lưu sẵn để phụ kiện hết hiệu lực vẫn hiện (tối đa 260 ký tự, cắt nếu dài hơn). */
    private String incidentAccessoryName;
    /** Số lượng có sự cố — không bắt buộc; có thì phải là số nguyên &gt; 0 (BigDecimal để bắt được số thập phân). */
    private java.math.BigDecimal incidentQty;
    /** Phạm vi xử lý (bắt buộc): IN_AUTHORITY / OUT_AUTHORITY. */
    private String incidentScope;
    /** Hình thức trình cấp trên — bắt buộc khi OUT_AUTHORITY: TO_TRINH / CONG_VAN; bỏ qua khi IN_AUTHORITY. */
    private String incidentSubmitForm;
    /** Kết quả xử lý (bắt buộc, ≤ 1000 ký tự). */
    private String incidentHandling;
    /** Toàn bộ file đính kèm sau khi sửa (đã upload qua /documents/upload) — id không còn trong danh sách bị gỡ. */
    private List<Long> documentIds;
}
