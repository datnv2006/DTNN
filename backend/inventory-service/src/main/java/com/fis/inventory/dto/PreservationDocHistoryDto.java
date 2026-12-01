package com.fis.inventory.dto;

import lombok.*;

import java.util.List;

/**
 * DTO lịch sử biên bản/phiếu của một lô hàng lưu kho (Bảng cấp 2 - Tra cứu nhật ký bảo quản).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreservationDocHistoryDto {
    private Long id;
    private Long lotId;
    private String contractNo;
    private String inspectionKind;
    private String docType;
    private String docTypeCode;
    private String docNo;
    private String docDate;
    private String creator;
    private String creatorPosition;
    private String approvalStatus;
    private String subsystem;
    private String formCode;
    private List<String> signRoles;
    private String content;
    private String result;
}
