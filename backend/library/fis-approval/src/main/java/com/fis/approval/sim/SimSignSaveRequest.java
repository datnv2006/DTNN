package com.fis.approval.sim;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của {@code POST .../sim-sign/save} (ĐT §8.2). Chỉ nhận mã giao dịch — KHÔNG nhận PDF từ trình duyệt (ĐT §12.3). */
public record SimSignSaveRequest(@NotBlank @Size(max = 64) String maGiaoDich) {
}
