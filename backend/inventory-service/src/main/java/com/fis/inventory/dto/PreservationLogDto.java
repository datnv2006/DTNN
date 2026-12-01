package com.fis.inventory.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** DTO Nhật ký bảo quản (PRESERVATION_LOG) — một dòng trên lưới "Nhật ký bảo quản". */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationLogDto {

    private Long id;
    private Long bookId;
    private Long inventoryLotId;
    private Long siteId;
    private Long goodsId;
    /** Ngày giờ kiểm tra (dd/MM/yyyy HH:mm). */
    private LocalDateTime logDate;
    /** Loại kiểm tra: NGAY/TUAN/THANG/QUY/NAM/DOT_XUAT. */
    private String checkType;
    /** Chức danh / vị trí người thực hiện. */
    private String performerPosition;
    /** Ghi chú / nhận xét của cán bộ kiểm tra. */
    private String note;
    /** Kết quả xử lý sự cố — CHỈ ĐỌC ở đây, nhập qua API Lưu kết quả xử lý sự cố. */
    private String incidentHandling;
    /** Ô "Có sự cố" của popup Ghi chép — GHI khi Thêm/Sửa ghi chép. */
    private Boolean hasIncident;
    /** Phạm vi xử lý IN_AUTHORITY / OUT_AUTHORITY — CHỈ ĐỌC. */
    private String incidentScope;
    /** Hình thức trình TO_TRINH / CONG_VAN (chỉ khi OUT_AUTHORITY) — CHỈ ĐỌC. */
    private String incidentSubmitForm;
    /** Đối tượng có sự cố GOODS / ACCESSORY (chỉ Sổ Vật tư - thiết bị) — CHỈ ĐỌC, nhập qua API Lưu kết quả xử lý sự cố. */
    private String incidentTarget;
    /** Id phụ kiện có sự cố (khi ACCESSORY) — CHỈ ĐỌC. */
    private Long incidentAccessoryId;
    /** "Tên (Mã)" phụ kiện lưu sẵn lúc nhập — CHỈ ĐỌC. */
    private String incidentAccessoryName;
    /** Số lượng hàng hóa / phụ kiện có sự cố — CHỈ ĐỌC. */
    private Long incidentQty;
    /** Trạng thái xử lý — CHỈ ĐỌC: null (không có sự cố) · DANG_XU_LY · DA_XU_LY. */
    private String incidentStatus;
    private LocalDateTime incidentResolvedAt;
    private String incidentResolvedBy;
    /** File tài liệu đính kèm kết quả xử lý sự cố — CHỈ ĐỌC. */
    private List<PreservationIncidentFileDto> incidentFiles;
    /** Kết quả từng chỉ tiêu (bản chụp bộ chỉ tiêu lúc ghi). */
    private List<PreservationLogItemDto> items;
    /** Loại công việc: thông gió, phun thuốc, kiểm tra định kỳ… */
    private String taskType;
    /** Nội dung kiểm tra. */
    private String content;
    /** Người thực hiện. */
    private String performer;
    /** Kết quả / ghi chú & cảnh báo. */
    private String result;

    /** Dòng đã ký số chưa ({@code DOC_SIGNATURE} OWNER_TABLE='PRESERVATION_LOG') — CHỈ ĐỌC, ký qua API riêng. */
    private Boolean signed;
    /** Họ tên người ký (cột "Ký và ghi tên" của bản in) — CHỈ ĐỌC. */
    private String signerName;
    private LocalDateTime signedAt;
    /**
     * Mã PIN ký số gửi kèm khi Thêm/Sửa ghi chép — CHỈ GHI, không lưu (So-bao-quan.md 12/10: "Bắt buộc đã ký số mới
     * cho lưu"). Chỉ kiểm không rỗng, giống Phê duyệt chứng từ động.
     */
    private String pin;

    /** Trạng thái dòng nhật ký — CHỈ ĐỌC: DA_DUYET (đã ký = đã lưu) hoặc DA_HUY (đã hủy, có lý do). */
    private String status;
    /** Lý do hủy — CHỈ ĐỌC ở đây, hủy qua API riêng. */
    private String cancelReason;
    private String cancelledBy;
    private LocalDateTime cancelledAt;

    // ── Cột của bảng mà DTO chưa lộ ra — bổ sung 2026-09-17 để DTO khớp entity.
    // Chỉ THÊM, không đổi/không xoá nên FE cũ không ảnh hưởng.
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

}
