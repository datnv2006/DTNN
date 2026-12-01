package com.fis.configengine.service.validation;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocAttrValueScopeQuery;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocGridValuesScopeQuery;
import com.fis.configengine.repository.DocScopeFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Tra trùng giá trị với chứng từ đã lưu cho luật {@code RULE_KIND=UNIQUE}.
 *
 * <p>Phạm vi so trùng (chốt 2026-09-24): cùng {@code DOC_TYPE_CODE} + cùng {@code DIRECTION},
 * không so với chính chứng từ đang sửa, bỏ qua chứng từ Đã hủy (không còn hiệu lực). Chứng từ
 * Từ chối vẫn tính vì còn được sửa và gửi lại.</p>
 *
 * <p>Đây là kiểm tra toàn vẹn nên chạy ngoài phân quyền dữ liệu dòng: bản ghi trùng của người
 * khác vẫn phải thấy được, nếu không sẽ lọt trùng.</p>
 */
@Component
@RequiredArgsConstructor
public class DocUniqueValueChecker {

    private final DocAttrRepository docAttrRepository;
    private final DocGridAttrRepository docGridAttrRepository;

    /** Trường đầu form ({@code DOC_ATTR}). */
    public boolean existsInOtherDoc(UniqueScope scope, String fieldKey, String value) {
        return DataScopeContext.runUnscoped(() -> docAttrRepository.existsValueInOtherDoc(
                fieldKey, value, scope.docTypeCode(), scope.direction(),
                AppConstants.ApprovalStatus.CANCELLED, scope.selfDocHeaderId()));
    }

    /** Cột lưới ({@code DOC_GRID_ATTR}). */
    public boolean existsInOtherDoc(UniqueScope scope, String gridKey, String fieldKey, String value) {
        return DataScopeContext.runUnscoped(() -> docGridAttrRepository.existsValueInOtherDoc(
                gridKey, fieldKey, value, scope.docTypeCode(), scope.direction(),
                AppConstants.ApprovalStatus.CANCELLED, scope.selfDocHeaderId()));
    }

    /**
     * Cột lưới, trong phạm vi một khoá đầu form (luật {@code RULE_KIND=UNIQUE_SCOPED}). Khác {@code UNIQUE}:
     * chứng từ Từ chối cũng không tính (được lập lại) và phải cùng giá trị {@code scopeKey}.
     */
    public boolean existsInOtherDocInScope(UniqueScope scope, String gridKey, String fieldKey, String value,
                                           String scopeKey, String scopeValue) {
        return DataScopeContext.runUnscoped(() -> docGridAttrRepository.existsValueInScope(
                gridKey, fieldKey, value, scopeKey, scopeValue, scope.docTypeCode(), scope.direction(),
                List.of(AppConstants.ApprovalStatus.CANCELLED, AppConstants.ApprovalStatus.REJECTED)));
    }

    /**
     * Trường đầu form, trong phạm vi một khoá đầu form khác (luật {@code RULE_KIND=UNIQUE_SCOPED} trên trường đầu form): cùng
     * loại + chiều + giá trị phạm vi; chứng từ Đã hủy / Từ chối không tính, không so với chính chứng từ đang sửa.
     */
    public boolean existsHeaderInScope(UniqueScope scope, String fieldKey, String value, String scopeKey,
                                       String scopeValue) {
        return DataScopeContext.runUnscoped(() -> docAttrRepository.existsValueInScope(
                new DocAttrValueScopeQuery(fieldKey, value, new DocScopeFilter(scopeKey, scopeValue,
                        scope.docTypeCode(), scope.direction(),
                        List.of(AppConstants.ApprovalStatus.CANCELLED, AppConstants.ApprovalStatus.REJECTED),
                        scope.selfDocHeaderId()))));
    }

    /**
     * Tổng cột lưới {@code fieldKey} của các dòng cùng khoá dòng trên chứng từ KHÁC cùng loại + chiều + phạm vi (luật
     * {@code SUM_SCOPED}); chỉ bản Đã hủy không tính. Ô không phải số bỏ qua.
     */
    public java.math.BigDecimal sumInOtherDocsInScope(UniqueScope scope, String gridKey, String fieldKey, String rowKey,
                                                      String rowKeyValue, String scopeKey, String scopeValue) {
        List<String> values = DataScopeContext.runUnscoped(() -> docGridAttrRepository.valuesInScope(
                new DocGridValuesScopeQuery(gridKey, fieldKey, rowKey, rowKeyValue, new DocScopeFilter(scopeKey,
                        scopeValue, scope.docTypeCode(), scope.direction(),
                        List.of(AppConstants.ApprovalStatus.CANCELLED), scope.selfDocHeaderId()))));
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        for (String v : values == null ? List.<String>of() : values) {
            try {
                total = total.add(new java.math.BigDecimal(v.trim().replace(",", "")));
            } catch (RuntimeException notANumber) {
                // ô trống / không phải số: không cộng
            }
        }
        return total;
    }

    /**
     * @param selfDocHeaderId chứng từ đang sửa ({@code null} khi tạo mới)
     */
    public record UniqueScope(String docTypeCode, String direction, Long selfDocHeaderId) {
    }
}
