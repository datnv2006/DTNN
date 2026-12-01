package com.fis.approval.resolve;

import com.fis.bpm.client.dto.ApprovalStepDefDto;
import java.util.List;

/**
 * Vai ký HIỆU LỰC của một bước cho một hồ sơ — MỘT nơi duy nhất quyết định "bước này ký bằng vai/cấp nào".
 * Mọi chỗ cần vai của bước (giải người ký, {@code validateAll}, kế hoạch người ký, người được chọn theo vai, nhãn hiển
 * thị) phải đi qua {@link #effective}, không tự đọc {@code step.getSignRole()}.
 *
 * <p>Luật (hanx chốt 27/10): kho xuất phát của hồ sơ — đúng {@code warehouseId} đưa vào {@link RoleScopeDao#resolve} —
 * KHỚP ĐÚNG một dòng {@code signRoleByWarehouse} của bước ⇒ dùng vai/cấp của dòng đó; còn lại dùng vai mặc định của
 * bước. KHÔNG leo kho cha/con. Thứ tự ưu tiên tổng: dòng {@code WF_APPROVER_ASSIGNMENT} riêng hồ sơ &gt; dòng theo kho
 * &gt; dòng mẫu {@code '*'} &gt; vai mặc định BPMN — hai nấc trên do {@code ApproverResolver} áp, nấc "mẫu {@code '*'}
 * thua dòng theo kho" nằm ở {@link #overrideFor}.</p>
 *
 * @param byWarehouse true = vai/cấp lấy từ dòng theo kho (không phải mặc định của bước)
 */
public record StepRole(String signRole, String scopeLevel, boolean byWarehouse) {

    public static StepRole effective(ApprovalStepDefDto step, Long warehouseId) {
        List<ApprovalStepDefDto.WarehouseSignRole> rows = step.getSignRoleByWarehouse();
        if (warehouseId != null && rows != null) {
            for (ApprovalStepDefDto.WarehouseSignRole row : rows) {
                if (row != null && warehouseId.equals(row.getWarehouseId()) && row.getSignRole() != null
                        && !row.getSignRole().isBlank()) {
                    return new StepRole(row.getSignRole().trim(), blankToNull(row.getScopeLevel()), true);
                }
            }
        }
        return new StepRole(step.getSignRole(), step.getScopeLevel(), false);
    }

    /**
     * Dòng đè áp dụng cho bước: khi vai đến từ dòng theo kho thì dòng MẪU {@code '*'} bị bỏ (dòng theo kho thắng mẫu);
     * dòng riêng của hồ sơ luôn được giữ (thắng mọi thứ).
     */
    public ApproverOverride overrideFor(ApproverOverride override) {
        boolean template = override != null && ApproverOverride.TEMPLATE_KEY.equals(override.businessKey());
        return byWarehouse && template ? null : override;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
