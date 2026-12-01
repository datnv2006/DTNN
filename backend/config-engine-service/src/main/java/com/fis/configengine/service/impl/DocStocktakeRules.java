package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Luật nhánh kiểm kê dùng chung cho cây và Kết thúc nhập hàng (0-thiet-ke-tong-quan.md §4.3.2, chốt BA 5.1): chỉ BB kiểm
 * kê Đã duyệt được xét; có chênh lệch khi một dòng thực tế khác sổ sách; nhánh có chênh lệch chờ QĐ xử lý chênh lệch.
 */
@Component
@RequiredArgsConstructor
public class DocStocktakeRules {

    private static final String DECISION_KIND_FIELD = "DECISION_KIND";
    /**
     * AP_DOMAIN: {@code IMPORT_STOCKTAKE_DOC_TYPE} (CODE = loại chứng từ Biên bản kiểm kê, VALUE = khoá lưới kết quả),
     * {@code IMPORT_STOCKTAKE_INSPECTION_KIND} (VALUE = nhãn QĐ kiểm kê Cục / Chi cục — QĐ xử lý chênh lệch là con của
     * nó), {@code IMPORT_STOCKTAKE_RESOLUTION_KIND} (VALUE = nhãn QĐ xử lý chênh lệch: cả giá trị lưu
     * {@code DECISION_KIND} của QDNH lẫn nhãn hiển thị DECODE trong nguồn ô chọn — so nhầm nhãn thì nhánh có chênh lệch
     * không bao giờ mở khối nhập kho). Nhãn cách nhau dấu phẩy.
     */
    static final String DOC_TYPE_DOMAIN = "IMPORT_STOCKTAKE_DOC_TYPE";
    static final String INSPECTION_KIND_DOMAIN = "IMPORT_STOCKTAKE_INSPECTION_KIND";
    static final String RESOLUTION_KIND_DOMAIN = "IMPORT_STOCKTAKE_RESOLUTION_KIND";

    private final DocWorkflowSupport workflow;
    private final DocBranchScope branchScope;
    private final DocExecutionConfig exec;
    private final ApDomainCatalog catalog;

    /** Loại Báo cáo kiểm kê theo cấu hình luồng thực hiện {@code stocktake-report-doc-types} — cùng khoá với {@link DocStocktakeReportGuard}. */
    public boolean isReport(String docTypeCode) {
        return docTypeCode != null && exec.list("stocktake-report-doc-types").stream()
                .anyMatch(code -> code.equalsIgnoreCase(docTypeCode.trim()));
    }

    /** Loại chứng từ Biên bản kiểm kê (AP_DOMAIN {@code IMPORT_STOCKTAKE_DOC_TYPE}); chưa khai ⇒ rỗng. */
    public List<String> stocktakeDocTypes() {
        return catalog.entries(DOC_TYPE_DOMAIN).stream().map(ApDomainCatalog.Entry::code).toList();
    }

    /** Chứng từ là Biên bản kiểm kê. */
    public boolean isStocktake(String docTypeCode) {
        return docTypeCode != null && stocktakeDocTypes().contains(docTypeCode);
    }

    /** Khoá lưới kết quả kiểm kê (VALUE của dòng loại BB kiểm kê); chưa khai ⇒ rỗng. */
    private String resultGrid() {
        return catalog.entries(DOC_TYPE_DOMAIN).stream().map(ApDomainCatalog.Entry::value)
                .filter(v -> v != null && !v.isBlank()).map(String::trim).findFirst().orElse("");
    }

    /** BC kiểm kê đang giữ chỗ (Chờ duyệt, kể cả mã nhiều cấp, hoặc Đã duyệt) — khoá thêm BB kiểm kê của nhánh. */
    public static boolean holdsReport(String approvalStatus) {
        return approvalStatus != null && (AppConstants.ApprovalStatus.APPROVED.equals(approvalStatus)
                || approvalStatus.startsWith(AppConstants.ApprovalStatus.PENDING));
    }

    /**
     * BB kiểm kê còn tính khi kết luận chênh lệch và khi chặn lưu BC kiểm kê: mọi trạng thái trừ Từ chối, Đã hủy, Hết hiệu
     * lực (chi-cuc-bb-kk.md: chỉ biên bản Đã duyệt quyết định rẽ nhánh; bản Từ chối được lập lại bằng Nhân bản — QU:63 —
     * như luật 1 biên bản / ngăn-lô bỏ qua Từ chối / Đã hủy). L-2 E2E P7.
     */
    public static boolean countsForConclusion(String approvalStatus, DocApprovalStatusCatalog.Catalog catalog) {
        return !AppConstants.ApprovalStatus.CANCELLED.equals(approvalStatus)
                && !AppConstants.ApprovalStatus.REJECTED.equals(approvalStatus)
                && (catalog == null || !catalog.isExpired(approvalStatus));
    }

    /** Kết quả đối chiếu BB kiểm kê: có chênh lệch, và dữ liệu có đủ để kết luận "không chênh lệch" không. */
    public record Diff(boolean difference, boolean known) {
    }

    /** BB kiểm kê Đã duyệt. */
    public boolean isApprovedStocktake(String docTypeCode, String approvalStatus) {
        return isStocktake(docTypeCode) && AppConstants.ApprovalStatus.APPROVED.equals(approvalStatus);
    }

    /** Đối chiếu lưới kết quả của các BB kiểm kê {@code stocktakeIds}. */
    public Diff diffOf(Collection<Long> stocktakeIds) {
        boolean difference = false;
        boolean known = true;
        for (Long id : stocktakeIds) {
            var grids = workflow.getGridAttrs(id);
            var rows = grids == null ? null : grids.get(resultGrid());
            if (rows == null || rows.isEmpty()) {
                known = false;
            } else {
                for (var row : rows) {
                    int cmp = compareRow(row);
                    known &= cmp >= 0;
                    difference |= cmp > 0;
                }
            }
        }
        return new Diff(difference, known);
    }

    /** QĐ kiểm kê (Cục hoặc Chi cục). */
    public boolean isInspectionDecision(Map<String, String> attrs) {
        return attrs != null && catalog.values(INSPECTION_KIND_DOMAIN)
                .contains(Objects.toString(attrs.get(DECISION_KIND_FIELD), ""));
    }

    /** QĐ xử lý chênh lệch Đã duyệt của Chi cục {@code branchUnitId}; null = không xét Chi cục. */
    public boolean isResolution(DocHeader decision, Map<String, String> attrs, Long branchUnitId) {
        return AppConstants.ApprovalStatus.APPROVED.equals(decision.getApprovalStatus())
                && attrs != null && catalog.values(RESOLUTION_KIND_DOMAIN)
                .contains(Objects.toString(attrs.get(DECISION_KIND_FIELD), ""))
                && (branchUnitId == null || branchScope.branchesOf(decision).contains(branchUnitId));
    }

    /** 1 = thực tế khác sổ sách, 0 = khớp, -1 = số lượng không đọc được. */
    private static int compareRow(Map<String, String> row) {
        try {
            var actual = new BigDecimal(row.get("ACTUAL_QTY"));
            var book = new BigDecimal(row.get("BOOK_QTY"));
            return actual.compareTo(book) != 0 ? 1 : 0;
        } catch (RuntimeException invalidQuantity) {
            return -1;
        }
    }
}
