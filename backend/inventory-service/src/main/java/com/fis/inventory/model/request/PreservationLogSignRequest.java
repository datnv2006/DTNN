package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body popup "Ký số" một dòng nhật ký Sổ bảo quản — chỉ Mã PIN (bắt buộc nhập, không lưu). */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PreservationLogSignRequest {

    private String pin;
}
