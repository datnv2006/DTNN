package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** Chốt BA 5.1: mỗi Ngăn/Lô chỉ có 1 BB kiểm kê trong một QĐ kiểm kê (Đã duyệt / Chờ duyệt chặn; Dự thảo, Từ chối, Đã hủy không tính). */
@Component
@RequiredArgsConstructor
public class DocStocktakeUniqueGuard {

    private static final String DECISION_KEY = "DECISION_NO";
    private static final String WAREHOUSE_KEY = "WAREHOUSE_ID";
    private static final List<String> BLOCKING_STATUSES =
            List.of(AppConstants.ApprovalStatus.APPROVED, AppConstants.ApprovalStatus.PENDING);

    private final DocAttrRepository docAttrRepository;
    private final MessageHelper messageHelper;
    private final DocStocktakeRules stocktakeRules;

    /** Chỉ BB kiểm kê chiều nhập; {@code selfId} = chứng từ đang sửa/gửi duyệt (null khi tạo mới). */
    public void requireOnePerWarehouse(String docTypeCode, String direction, Map<String, String> attrs, Long selfId) {
        if (!stocktakeRules.isStocktake(docTypeCode)
                || !AppConstants.Direction.IMPORT.equals(direction) || attrs == null) {
            return;
        }
        String decisionNo = trimToEmpty(attrs.get(DECISION_KEY));
        String warehouseId = trimToEmpty(attrs.get(WAREHOUSE_KEY));
        if (decisionNo.isEmpty() || warehouseId.isEmpty()) {
            return;
        }
        // Kiểm toàn vẹn: phải thấy cả BB của người khác ngoài phạm vi quyền dữ liệu
        List<String> taken = DataScopeContext.runUnscoped(() -> docAttrRepository.findDocNosByTwoAttrs(
                docTypeCode, direction, BLOCKING_STATUSES, selfId, DECISION_KEY, decisionNo, WAREHOUSE_KEY, warehouseId));
        if (!taken.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.validation.stocktake.warehouseTaken", taken.get(0), decisionNo));
        }
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
