package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Một ô của "Bảng chữ ký" trên bìa Sổ theo dõi bảo quản (So-bao-quan.md 28/10): THỦ KHO · TRƯỞNG ĐIỂM KHO · TRƯỞNG PHÒNG KTBQ ·
 * CHI CỤC TRƯỞNG — CHỈ ĐỌC. Luôn đủ 4 ô theo đúng thứ tự trên bản in.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationBookSignSlotDto {

    /** Khóa bước BPMN của chân ký: thuKho · truongDiemKho · truongPhongKtbq · ktChiCucTruong. */
    private String role;
    /** SIGNED (đã ký số) · REJECTED (bị Từ chối) · PENDING (chưa ký). */
    private String status;
    /** Họ tên người ký — null với sổ Đã duyệt từ trước (chưa ghi nhận từng chân). */
    private String signerName;
    private LocalDateTime signedAt;
}
