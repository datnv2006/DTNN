package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Kết quả TỪNG chỉ tiêu của một lần ghi sổ (bảng PRESERVATION_LOG_ITEM) — con của {@link PreservationLog}.
 *
 * <p>Tên, nhóm, đơn vị đo và yêu cầu của chỉ tiêu được CHỤP LẠI lúc ghi: danh mục chỉ tiêu đổi về
 * sau thì lần ghi cũ xem lại vẫn đúng như lúc ký (đặc tả {@code So-bao-quan.md}, mục "Nạp chỉ tiêu
 * tự động").</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "PRESERVATION_LOG_ITEM")
@AllArgsConstructor
@NoArgsConstructor
public class PreservationLogItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_PRESERVATION_LOG_ITEM")
    @SequenceGenerator(sequenceName = "SEQ_PRESERVATION_LOG_ITEM", name = "SEQ_PRESERVATION_LOG_ITEM",
            allocationSize = 1)
    @Column(name = "LOG_ITEM_ID")
    private Long logItemId;

    /** FK -> PRESERVATION_LOG.LOG_ID (raw id, không @ManyToOne — luật dự án §6). */
    @Column(name = "LOG_ID", nullable = false)
    private Long logId;

    /** Chỉ tiêu trong danh mục; NULL với 3 chỉ tiêu cố định nhóm "Điều kiện bảo quản". */
    @Column(name = "CRITERIA_ID")
    private Long criteriaId;

    /** Thứ tự hiển thị trong nhóm. */
    @Column(name = "SEQ_NO")
    private Integer seqNo;

    @Column(name = "INDICATOR_TYPE", length = 30)
    private String indicatorType;

    @Column(name = "CRITERIA_NAME", length = 100)
    private String criteriaName;

    @Column(name = "MEASURE_UNIT", length = 50)
    private String measureUnit;

    /** Yêu cầu / ngưỡng lúc ghi (= Mô tả của chỉ tiêu). */
    @Column(name = "REQUIREMENT", length = 255)
    private String requirement;

    /** Kết quả đo thực tế (nhập tay) — ưu tiên hơn số liệu IoT khi tự tính Đạt. */
    @Column(name = "MEASURED_VALUE", length = 255)
    private String measuredValue;

    @Column(name = "IOT_VALUE", length = 255)
    private String iotValue;

    @Column(name = "IOT_AT")
    private LocalDateTime iotAt;

    /** Đạt 1 / Không đạt 0. */
    @Column(name = "IS_PASS")
    private Integer isPass;

    @Column(name = "FAIL_REASON", length = 1000)
    private String failReason;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
