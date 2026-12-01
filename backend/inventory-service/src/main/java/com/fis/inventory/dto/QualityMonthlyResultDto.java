package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Một dòng kết quả kiểm tra chất lượng theo tháng: 1 Ngăn/lô × 1 kỳ Tháng/Năm × 1 mẫu.
 *
 * <p>Chiều GHI (popup Sửa) chỉ đọc {@code id}, {@code warehouseId}, {@code values}, {@code checkDate}, {@code note}; mọi
 * trường còn lại do backend tính khi ĐỌC: vị trí suy từ cây kho, {@code cells} là các ô sẵn sàng hiển thị theo
 * {@code tableColumns} của mẫu (kể cả giá trị tự tính: Tổng / An toàn / Không an toàn / Lượng xuất).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyResultDto {

    private Long id;
    private String templateCode;
    private String templateName;
    private Long goodsId;
    /** Tên hàng đang chọn trên cây lúc import (md: không suy từ ngăn/lô hay hợp đồng). */
    private String goodsName;
    private String goodsCategoryName;
    private Integer periodYear;
    private Integer periodMonth;
    private Integer seqNo;

    /** Ngăn/lô: nút Lô, hoặc Ngăn không chia lô. */
    private Long warehouseId;
    private String branchName;
    /** "Mã điểm kho - Tên điểm kho". */
    private String siteLabel;
    private String buildingCode;
    private String buildingName;
    private String binCode;
    /** Tên ngăn, hoặc "Tên ngăn - Tên lô". */
    private String binName;

    /** Giá trị cột người dùng nhập (COL_CODE → giá trị; số dùng dấu chấm thập phân, mã cảm quan '0'/'1'). */
    private Map<String, String> values;
    /** Thời điểm kiểm tra (Gạo, Thóc) / Thời điểm xác định (Muối). */
    private LocalDate checkDate;
    private String note;

    /**
     * Ô hiển thị theo khoá cột lá của mẫu: số là {@code BigDecimal}, chữ / ngày giờ là {@code String}, ngày là chuỗi
     * {@code yyyy-MM-dd}; ô trống không có khoá.
     */
    private Map<String, Object> cells;

    /** Người import / Ngày import = người tạo / ngày tạo. */
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
