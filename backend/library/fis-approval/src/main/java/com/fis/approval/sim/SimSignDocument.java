package com.fis.approval.sim;

/**
 * Tài liệu cần ký — ĐT §8.1 (tên trường tiếng Việt đúng đặc tả để FE dùng lại mã mẫu).
 *
 * @param pdfBase64 bản đã ký mới nhất nếu có (ký nối tiếp), không thì PDF gốc; KHÔNG ghi log
 * @param viTri     khung chữ ký đề xuất, point theo hệ toạ độ gốc của trang (ĐT §10)
 */
public record SimSignDocument(String tenFile, String pdfBase64, ViTri viTri, String sourceSystem, String sourceRef,
                              String lyDo, String moTa, boolean kyNoiTiep) {

    public record ViTri(int trang, int x1, int y1, int x2, int y2) {
    }
}
