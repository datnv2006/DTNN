package com.fis.inventory.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.service.DocAttrService;
import com.fis.inventory.service.DocGridAttrService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Bản RÚT GỌN của {@code config-engine-service/.../DocWorkflowSupport} — chỉ giữ phần Thẻ kho /
 * Thẻ kiểm kê cần sau khi chuyển sang inventory-service (2026-09-29): kiểm trạng thái duyệt và
 * ĐỌC thuộc tính động ({@code DOC_ATTR}/{@code DOC_GRID_ATTR}) của phiếu nhập/xuất nguồn.
 *
 * <p>Service này KHÔNG ghi chứng từ ({@code DOC_HEADER} do config-engine-service sở hữu) nên cố ý
 * không mang theo phần ghi chữ ký / liên kết chứng từ. Sửa luật {@link #requireStatus} ở đây thì
 * đối chiếu bản gốc bên config-engine-service.</p>
 */
@Component
@RequiredArgsConstructor
public class DocWorkflowSupport {

    private final MessageHelper messageHelper;
    private final DocAttrService docAttrService;
    private final DocGridAttrService docGridAttrService;

    /** Trạng thái hiệu lực: bản ghi cũ chưa set thì coi như Dự thảo. */
    public String effectiveStatus(String status) {
        return ValidationUtils.isNullOrEmpty(status) ? AppConstants.ApprovalStatus.DRAFT : status;
    }

    /**
     * Chặn hành động khi bản ghi không ở trạng thái mong đợi.
     *
     * @throws ValidationException 400 kèm message nghiệp vụ (không để vỡ thành 500)
     */
    public void requireStatus(String messagePrefix, String currentStatus, String expected) {
        String current = effectiveStatus(currentStatus);
        if (!expected.equals(current)) {
            throw new ValidationException(messageHelper.getMessage(
                    messagePrefix + ".validation.status.invalidTransition", statusLabel(current), statusLabel(expected)));
        }
    }

    /**
     * Tên trạng thái người dùng thấy trên màn hình ("Chờ duyệt"), không phải mã lưu DB ("ChoDuyet").
     * Mã lạ chưa khai nhãn thì trả nguyên mã — {@link MessageHelper} trả lại chính key khi thiếu.
     */
    public String statusLabel(String status) {
        String key = "approvalStatus." + status;
        String label = messageHelper.getMessage(key);
        return label == null || label.equals(key) ? status : label;
    }

    public Map<String, String> getAttrs(Long docHeaderId) {
        return docAttrService.getAttrs(docHeaderId);
    }

    public Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        return docAttrService.getAttrsByDocHeaderIds(docHeaderIds);
    }

    public Map<String, List<Map<String, String>>> getGridAttrs(Long docHeaderId) {
        return docGridAttrService.getGridAttrs(docHeaderId);
    }

    public Map<Long, Map<String, List<Map<String, String>>>> getGridAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        return docGridAttrService.getGridAttrsByDocHeaderIds(docHeaderIds);
    }
}
