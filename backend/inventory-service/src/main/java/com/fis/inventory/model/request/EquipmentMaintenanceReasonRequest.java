package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body của Từ chối / Hủy văn bản hồ sơ bảo hành, bảo dưỡng. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EquipmentMaintenanceReasonRequest {

    /** Lý do — bắt buộc, service chặn nếu để trống. */
    private String reason;
}
