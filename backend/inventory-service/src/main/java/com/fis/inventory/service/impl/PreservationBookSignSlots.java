package com.fis.inventory.service.impl;

import com.fis.inventory.dto.PreservationBookSignSlotDto;
import com.fis.inventory.entity.DocSignature;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Dựng "Bảng chữ ký" 4 ô của bìa Sổ theo dõi bảo quản từ {@code DOC_SIGNATURE} (So-bao-quan.md 28/10, "Bảng chữ ký"):
 * chân nào đã ký số thì ô hiện họ tên + "✓ Đã ký số"; bị Từ chối thì "✕ Từ chối"; chưa ký thì trống.
 *
 * <p><b>Sổ Đã duyệt từ trước</b> — Đã duyệt trong hệ thống nhưng KHÔNG có dòng ký nào của 4 chân (duyệt trước khi hệ thống ghi nhận
 * từng chân, ví dụ trước luồng ký 4 bước 17/10) — hiển thị đủ 4 ô đã ký, không có họ tên. Sổ duyệt BÊN NGOÀI không rơi vào luật
 * này: văn bản duyệt là file scan, bìa không có chân nào để coi là đã ký.</p>
 */
final class PreservationBookSignSlots {

    /** Khóa bước BPMN {@code so-bq-ky-4-buoc} theo thứ tự các cột trên bản in. */
    static final List<String> ROLES = List.of("thuKho", "truongDiemKho", "truongPhongKtbq", "ktChiCucTruong");

    static final String SIGNED = "SIGNED";
    static final String REJECTED = "REJECTED";
    static final String PENDING = "PENDING";

    private PreservationBookSignSlots() {
    }

    /**
     * @param approvalStatus trạng thái duyệt của sổ ({@code DaDuyet} mới có luật "duyệt từ trước")
     * @param externalApproval sổ duyệt bên ngoài
     * @param signatures các dòng ký của RIÊNG sổ này (có thể rỗng, có thể kèm dòng của vai khác)
     */
    static List<PreservationBookSignSlotDto> of(String approvalStatus, boolean externalApproval,
                                                List<DocSignature> signatures) {
        List<DocSignature> mine = signatures == null ? List.of() : signatures;
        // `List.of().contains(null)` ném NPE — dòng ký lỗi thiếu SIGN_ROLE không được làm hỏng cả màn.
        boolean anyLeg = mine.stream().anyMatch(signature -> signature.getSignRole() != null
                && ROLES.contains(signature.getSignRole())
                && (SIGNED.equals(signature.getSignResult()) || REJECTED.equals(signature.getSignResult())));
        boolean legacyApproved = "DaDuyet".equals(approvalStatus) && !externalApproval && !anyLeg;
        return ROLES.stream().map(role -> slot(role, legacyApproved, mine)).toList();
    }

    private static PreservationBookSignSlotDto slot(String role, boolean legacyApproved, List<DocSignature> signatures) {
        if (legacyApproved) {
            return PreservationBookSignSlotDto.builder().role(role).status(SIGNED).build();
        }
        Optional<DocSignature> latest = signatures.stream()
                .filter(signature -> role.equals(signature.getSignRole()))
                .filter(signature -> SIGNED.equals(signature.getSignResult()) || REJECTED.equals(signature.getSignResult()))
                .max(Comparator.comparing(PreservationBookSignSlots::when, Comparator.nullsFirst(Comparator.naturalOrder())));
        if (latest.isEmpty()) {
            return PreservationBookSignSlotDto.builder().role(role).status(PENDING).build();
        }
        DocSignature signature = latest.get();
        return PreservationBookSignSlotDto.builder()
                .role(role)
                .status(signature.getSignResult())
                .signerName(blankToNull(signature.getSignerName()))
                .signedAt(signature.getSignedAt())
                .build();
    }

    private static LocalDateTime when(DocSignature signature) {
        return signature.getSignedAt();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
