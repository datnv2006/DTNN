package com.fis.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import lombok.Setter;

/**
 * Tham số nhập của báo cáo (tự sinh từ JRXML + cấu hình ở parameter designer). Bảng REPORT_PARAMETER.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_PARAMETER")
public class ReportParameter {

    @Id
    @Column(name = "REPORT_PARAMETER_ID")
    @SequenceGenerator(name = "SEQ_REPORT_PARAMETER", sequenceName = "SEQ_REPORT_PARAMETER", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_PARAMETER")
    private Long reportParameterId;

    @Column(name = "REPORT_CONFIG_ID")
    private Long reportConfigId;

    /** Nhãn hiển thị. */
    @Column(name = "NAME", length = 250)
    private String name;

    /** Tên biến truyền vào template (khớp parameter name trong JRXML). */
    @Column(name = "HIDDEN_NAME", length = 50)
    private String hiddenName;

    /** String/Long/Double/Date/Boolean. */
    @Column(name = "TYPE", length = 50)
    private String type;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "DEFAULT_VALUE", length = 250)
    private String defaultValue;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    /** Textbox/Textarea/Selectbox/DatePicker/... */
    @Column(name = "ELEMENT_TYPE", length = 50)
    private String elementType;

    /** Nguồn API cấp option (REPORT_API.REPORT_API_ID). */
    @Column(name = "REPORT_API_ID")
    private Long reportApiId;

    @Column(name = "REQUIRED")
    private Integer required;

    @Column(name = "FORMAT", length = 50)
    private String format;

    @Column(name = "DISABLE")
    private Integer disable;

    @Column(name = "POSITION_X")
    private Integer positionX;

    @Column(name = "POSITION_Y")
    private Integer positionY;

    @Column(name = "BINDING_VALUE", length = 100)
    private String bindingValue;

    @Column(name = "BINDING_LABEL", length = 100)
    private String bindingLabel;

    /** Tên cột chứa giá trị nút cha trong kết quả nguồn API — ô chọn cây; null = danh sách phẳng. */
    @Column(name = "BINDING_PARENT", length = 100)
    private String bindingParent;

    @Column(name = "COLUMNS_SHOW", length = 250)
    private String columnsShow;

    @Column(name = "HEADERS_SHOW", length = 500)
    private String headersShow;

    @Column(name = "SIZE_COLUMNS_SHOW", length = 250)
    private String sizeColumnsShow;

    @Column(name = "HIDDEN")
    private Integer hidden;

    @Column(name = "SHOW_LABEL")
    private Integer showLabel;

    /**
     * Thứ tự cột của tham số này ở lưới "danh sách bản báo cáo đã lập". NULL = không hiện.
     *
     * <p>26 màn báo cáo trong prototype chỉ khác nhau đúng ở cụm cột kỳ/thời gian; khai bằng dữ liệu
     * ở đây thì một màn generic phục vụ được cả 26.</p>
     */
    @Column(name = "LIST_COL_ORDER")
    private Integer listColOrder;

    /** Nhãn cột ở lưới; để trống thì lấy {@code NAME}. */
    @Column(name = "LIST_COL_LABEL", length = 100)
    private String listColLabel;

    /**
     * Tham số dùng ở form nào trên màn Xem/Xuất: {@code BOTH} = bộ lọc tìm kiếm + popup Lập báo cáo,
     * {@code SEARCH} = chỉ tìm kiếm, {@code CREATE} = chỉ Lập báo cáo. {@code null} = {@code BOTH}.
     */
    @Column(name = "PARAM_USAGE", length = 10)
    private String paramUsage;

    /** 1 = tham số Đơn vị của bản báo cáo (lưu vào {@code REPORT_INSTANCE.ORG_ID/ORG_NAME}); tối đa 1/báo cáo. */
    @Column(name = "IS_ORG_UNIT")
    private Integer isOrgUnit;

    @Column(name = "SCRIPT_ON_CHANGE", length = 4000)
    private String scriptOnChange;

    @Column(name = "CREATED_BY", length = 100, updatable = false)
    private String createdBy;

    @Column(name = "CREATED_AT", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
