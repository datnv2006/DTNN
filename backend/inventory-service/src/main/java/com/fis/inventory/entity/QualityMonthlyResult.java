package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Kết quả kiểm tra chất lượng hàng theo THÁNG của một Ngăn/lô (bảng QUALITY_MONTHLY_RESULT, D23 — DB design 28/10).
 * Một dòng = 1 Ngăn/lô × 1 kỳ Tháng/Năm × 1 mẫu; dữ liệu vào chỉ qua "Nhập từ file", Xóa = xóa cứng (kèm
 * {@link QualityMonthlyResultValue}). KHÔNG duyệt, KHÔNG số chứng từ, KHÔNG ghi tồn kho / chất lượng lô.
 *
 * <p>Giá trị cột người dùng nhập nằm ở bảng con theo {@code COL_CODE}; Chi cục / Điểm kho / Kho suy qua cây kho từ
 * {@code WAREHOUSE_ID}; Tổng / An toàn / Không an toàn / Lượng xuất là dẫn xuất khi đọc. Người import / Ngày import =
 * {@code CREATED_BY} / {@code CREATED_AT}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "QUALITY_MONTHLY_RESULT")
@AllArgsConstructor
@NoArgsConstructor
public class QualityMonthlyResult {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_QUALITY_MONTHLY_RESULT")
    @SequenceGenerator(sequenceName = "SEQ_QUALITY_MONTHLY_RESULT", name = "SEQ_QUALITY_MONTHLY_RESULT", allocationSize = 1)
    @Column(name = "RESULT_ID")
    private Long id;

    /** Mẫu: GAO / THOC / MUOI (CHECK ở DB). */
    @Column(name = "TEMPLATE_CODE", length = 20, nullable = false)
    private String templateCode;

    /** Tên hàng chọn trên cây (GOODS) — mọi hàng con của nó (cấp quy cách) tính là "hàng của mẫu". */
    @Column(name = "GOODS_ID", nullable = false)
    private Long goodsId;

    @Column(name = "PERIOD_YEAR", nullable = false)
    private Integer periodYear;

    /** Tháng 1–12. */
    @Column(name = "PERIOD_MONTH", nullable = false)
    private Integer periodMonth;

    /** Ngăn/lô: nút Lô, hoặc Ngăn KHÔNG chia lô (service chặn ngăn đã chia lô). */
    @Column(name = "WAREHOUSE_ID", nullable = false)
    private Long warehouseId;

    /** Thứ tự nhập trong kỳ. */
    @Column(name = "SEQ_NO")
    private Integer seqNo;

    /** Thời điểm kiểm tra (Gạo, Thóc) / Thời điểm xác định (Muối). */
    @Column(name = "CHECK_DATE")
    private LocalDate checkDate;

    /** Ghi chú — tối đa 1000 ký tự (cột 3000 byte). */
    @Column(name = "NOTE", length = 3000)
    private String note;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
