package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Chữ ký trên chứng từ (bảng {@code DOC_SIGNATURE}) — gắn bằng cặp đa hình
 * gắn thẳng {@code DOC_HEADER_ID} (DDL 22/09 bỏ khoá đa hình).
 *
 * <p>Mỗi chức danh ký là MỘT dòng, phân biệt bằng {@code signRole}. Trước 2026-09-17 các ô
 * này nhét vào EAV {@code DOC_FIELD} với {@code FIELD_KEY=keeper/preservTech/...} — sai chỗ,
 * vì chữ ký vốn đã có bảng riêng.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocSignatureDto {

    private Long id;

    /** Chức danh ký */
    private String signRole;

    /** Thứ tự ký trong chuỗi duyệt. */
    private Integer signOrder;

    private String signerName;

    private String position;

    private String signMode;

    /** Bên ký: INTERNAL (qua Flowable) | EXTERNAL (đối tác ký ngoài). */
    private String signSide;

    /** Kết quả: SIGNED | REJECTED */
    private String signResult;

    /** Lý do từ chối — bắt buộc khi {@code signResult=REJECTED}, để người soạn thảo tra cứu. */
    private String rejectReason;

    private LocalDateTime signedAt;
}
