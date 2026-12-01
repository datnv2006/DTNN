package com.fis.approval.sim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Kết quả {@code POST .../sim-sign/save} (ĐT §8.2).
 *
 * @param maGiaoDich transaction id đã lưu
 * @param trangThai  {@code APPROVED} (đủ chữ ký) hoặc {@code PENDING} (còn bước kế)
 * @param canhBao    cảnh báo của engine (vd chưa giao được bước kế), null = không có
 * @param fileKey    khoá file hiện hành của văn bản sau khi lưu — chỉ để service so với file vừa ghi, KHÔNG ra JSON
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SimSignSaved(String maGiaoDich, String trangThai, String canhBao, @JsonIgnore String fileKey) {
}
