package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Một dòng của danh sách Quản lý văn bản — DTO PHẲNG khớp {@code DocumentManagement} của FE
 * ({@code fe-angular/.../features/document-management/dto/document-management.dto.ts}). Chỉ để ĐỌC: lập / sửa / xem chi
 * tiết đi qua API chứng từ động ({@code /business-minutes}), xem {@code DocumentManagementMapper} cho cách ánh xạ từ
 * {@code DOC_HEADER} + {@code DOC_ATTR}.
 *
 * <p>Ngày dạng {@code yyyy-MM-dd}. Mã (loại hàng, hình thức) là mã danh mục; FE tra tên.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentManagementDto {

    /** {@code DOC_HEADER_ID} — cũng là id mở form động. */
    private Long id;
    /** {@code QDNH} | {@code QDXH} | mã chứng từ khai ở danh mục Phân loại (vd Tờ trình). */
    private String docTypeCode;
    /** Mã Phân loại ({@code AP_DOMAIN VB_PHAN_LOAI_*}.CODE: QD · CV · TTR); bản ghi chưa có = {@code QD}. */
    private String phanLoai;
    /** {@code nhap} | {@code xuat}. */
    private String nhapXuat;
    /** {@code GOODS_CATEGORY.CATEGORY_CODE}; trống ở bản ghi tạo trước khi lưu loại hàng. */
    private String loaiHang;
    /** Mã hình thức ({@code DOC_HEADER.METHOD}). */
    private String hinhThuc;
    /** Loại văn bản (Loại quyết định của {@code QDNH}); {@code QDXH} không có. */
    private String loaiQd;
    private String documentNo;
    private String capThucHien;
    private String ngayBanHanh;
    private String donViBanHanh;
    private String trichYeu;
    private String soVbCanCu;
    private String capVbCanCu;
    private String ngayVbCanCu;
    /** DuThao | ChoDuyet | DaDuyet | TuChoi | DaHuy. */
    private String trangThai;
    /**
     * Đã duyệt nhưng đã có văn bản thay thế Đã duyệt — vẫn giữ {@code DaDuyet}, chỉ đánh dấu "đã bị thay thế"
     * (quan-ly-van-ban.md:30, 212). Theo {@code DocReplacementResolver#isMarkedReplaced}.
     */
    private boolean superseded;
    /** ChuaThucHien | DangThucHien | HoanThanh. */
    private String trangThaiThucHien;
    /** Lý do từ chối / hủy. */
    private String lyDo;
    private String source;
    private String ngayDuyet;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
