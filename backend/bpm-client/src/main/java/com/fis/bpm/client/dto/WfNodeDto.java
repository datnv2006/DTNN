package com.fis.bpm.client.dto;

import lombok.Data;

import java.util.List;

/**
 * Bản sao phía client của {@code com.fis.bpm.read.model.WfNode} (bpm-service).
 * Trả bởi proxy {@code GET /bpm/read/flow-definition/{flowId}}.
 *
 * <p>Một node của cây bước nghiệp vụ, dựng từ BPMN đã deploy — thay cho cấu hình khai cứng ở FE.
 *
 * <p>⚠️ Field phải khớp TÊN với bên bpm-service. Jackson bỏ qua field lạ không báo lỗi, nên đổi
 * tên một bên là bên kia nhận {@code null} âm thầm — cây vẫn dựng được nhưng mất màn, mất docTable.
 *
 * @author system
 * @since 2026-08-21
 */
@Data
public class WfNodeDto {

    /** Id sinh khi duyệt cây, đánh từ 1. Luôn {@code < 100} (runner nhân {@code * 100 + lanThu}). */
    private int wfStepId;

    /** {@code wfStepId} của node cha; {@code null} = node gốc. */
    private Integer parentId;

    /** Id phần tử BPMN ({@code userTask.id} / {@code subProcess.id}). */
    private String stepKey;

    /** Nhãn hiển thị = {@code name} của phần tử BPMN. Một ngôn ngữ, không phải key i18n. */
    private String label;

    /** Nhãn rút gọn trên cây; null = dùng {@link #label}. */
    private String treeLabel;

    /** {@code STEP} · {@code GROUP} · {@code REPEAT} · {@code SUB} · {@code PLACEHOLDER}. */
    private String nodeType;

    /** {@code COMPONENT} (có màn) hoặc {@code NONE} (node gom nhóm). */
    private String screenType;

    /** Khoá tra màn ở registry phía FE. */
    private String screenRef;

    /** Bảng chứng từ của bước, vd {@code PLAN}. */
    private String docTable;

    /** Loại chứng từ trong bảng đó, vd {@code WAREHOUSE_ACCEPTANCE}. */
    private String docType;

    /** Tên trường số hiệu hiển thị trên cây, vd {@code soKeHoach}. */
    private String codeField;

    /** Id tab con trong shell. */
    private String subTabId;

    /** Nguồn số lần lặp của node {@code REPEAT}, vd {@code soLanNhap}. */
    private String repeatSource;

    /** Nhóm nhánh không bắt buộc QĐ đầu nhánh (vd nhánh kiểm kê). */
    private boolean branchHeadOptional;

    /** Nhóm không có chuỗi ký (subProcess không có userTask, vd Nhập hàng vào kho) — trạng thái do BE suy ra. */
    private boolean noSignChain;

    /** Điều kiện áp dụng bước; null = luôn áp dụng. */
    private String appliesWhen;

    private String treeWhen;
    private String finishWhen;

    /** Tên icon hiển thị. */
    private String icon;

    /** Mã bộ cột danh sách — tập cột thật tra ở danh mục phía category-service. */
    private String columnSet;

    /** Thứ tự trong cùng cấp, đánh từ 1. */
    private int sortOrder;

    private List<WfNodeDto> children;
}
