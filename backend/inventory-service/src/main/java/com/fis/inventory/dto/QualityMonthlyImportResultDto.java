package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả "Nhập từ file" của màn Import báo cáo chất lượng theo tháng — NHẬP TẤT CẢ HOẶC KHÔNG: có bất kỳ cột hoặc
 * dòng nào lỗi thì {@code imported} = 0, popup giữ nguyên và hiện {@code message} + {@code errors}; có lỗi từng dòng thì
 * kèm file "kết quả nhập" (file gốc + cột Ghi chú lỗi) dạng base64 để FE tự tải về.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyImportResultDto {

    /** true = đã nhập cả file. */
    private boolean success;
    /** Số dòng dữ liệu (Ngăn/lô) đọc được trong file. */
    private int total;
    /** Số Ngăn/lô đã nhập (0 khi có lỗi). */
    private int imported;
    /** Số dòng lỗi. */
    private int errorRows;
    /** Thông báo hiển thị: thành công, hoặc dòng tiêu đề của khối lỗi. */
    private String message;
    /** Lỗi từng dòng "Dòng <số dòng Excel>: <lý do>" — tối đa 50 dòng, dòng cuối nói còn bao nhiêu dòng lỗi. */
    private List<String> errors;
    /** Kỳ đã nhập (FE mở đúng kỳ vừa nhập). */
    private Integer periodMonth;
    private Integer periodYear;
    /** Tên file "kết quả nhập" — null khi không có lỗi theo dòng. */
    private String resultFileName;
    /** Nội dung file "kết quả nhập" (base64) — null khi không có lỗi theo dòng. */
    private String resultFileBase64;
}
