package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Body của {@code PUT /business-minutes/{id}/approve} — mã PIN ký số, bắt buộc ở mỗi cấp duyệt, không lưu. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PinRequest {

    private String pin;

    /** {@code REMOTE} (hoặc bỏ trống = REMOTE): ký phía máy chủ bằng PIN. SIM ký qua màn {@code sim-sign}. */
    private String signMethod;

    public PinRequest(String pin) {
        this.pin = pin;
    }
}
