package com.fis.report.service.approval;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.resolve.SignerPlanService.SignerPlan;
import com.fis.approval.resolve.SignerPlanService.StepPlan;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.entity.ReportConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Xác định một người có nằm trong luồng phê duyệt của một đơn vị hay không — DÙNG CHUNG cho mọi báo cáo chất lượng.
 *
 * <p>BA (Mo_ta_chung_bao_cao.md, nút Hủy): chỉ "người dùng trong luồng phê duyệt và là người nhận báo cáo ở cấp trên"
 * mới được Hủy bản Đã duyệt. "Trong luồng phê duyệt" lấy theo cùng nguồn với popup chọn người ký và chân ký
 * ({@link SignerPlanService}): người ứng viên, người mặc định hoặc người được chọn ký thay của một bước duyệt (bỏ bước
 * Người lập) trong quy trình của cấp đơn vị đó.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportQualityFlowMemberResolver {

    private final SignerPlanService signerPlanService;

    /**
     * {@code true} nếu {@code username} ký một bước duyệt trong quy trình của {@code unit}. Thiếu thông tin hoặc không
     * tra được quy trình (bpm lỗi, chưa cấu hình) thì trả {@code false}: quyền Hủy đóng khi không chắc.
     */
    public boolean isApprover(ReportConfig config, ReportQualityUnitDto unit, String username) {
        return unit != null && isMember(config, unit.id(), unit.level(), username, true);
    }

    /**
     * Như {@link #isApprover} cho báo cáo chạy bằng engine: đơn vị là nút kho ({@code WAREHOUSE_ID} + {@code WH_LEVEL}),
     * người ký tra theo cây kho (không bật chế độ sơ đồ tổ chức của báo cáo chất lượng màn riêng).
     */
    public boolean isWarehouseApprover(ReportConfig config, Long warehouseId, String warehouseLevel, String username) {
        return isMember(config, warehouseId, warehouseLevel, username, false);
    }

    /** Tra kế hoạch ký của quy trình theo cấp đơn vị; {@code organizationScope} = tra người ký theo sơ đồ tổ chức. */
    private boolean isMember(ReportConfig config, Long orgId, String level, String username, boolean organizationScope) {
        String flowKey = config == null ? null : config.getFlowableProcessKey();
        if (flowKey == null || flowKey.isBlank() || orgId == null || level == null
                || username == null || username.isBlank()) {
            return false;
        }
        try {
            ApprovalTarget target = ApprovalTarget.builder()
                    .ownerTable(ReportApprovalService.OWNER_TABLE)
                    .processKey(ReportApprovalService.processKeyFor(flowKey, level))
                    .orgId(orgId)
                    .displayCode(config.getCode())
                    .build();
            SignerPlan plan = organizationScope
                    ? ReportOrganizationScopeContext.run(() -> signerPlanService.plan(target, Map.of()))
                    : signerPlanService.plan(target, Map.of());
            return plan.steps().stream()
                    .filter(StepPlan::editable)
                    .anyMatch(step -> signersOf(step).anyMatch(username::equals));
        } catch (RuntimeException ex) {
            log.warn("Không tra được luồng phê duyệt báo cáo {} của đơn vị {}: {}", config.getCode(), orgId,
                    ex.getMessage());
            return false;
        }
    }

    /** Mọi người có thể ký một bước: người được chọn ký thay, người mặc định và các ứng viên của vai. */
    private static Stream<String> signersOf(StepPlan step) {
        Stream<String> candidates = step.defaultCandidates() == null ? Stream.empty() : step.defaultCandidates().stream();
        return Stream.concat(Stream.of(step.chosenUsername(), step.defaultUsername()), candidates)
                .filter(Objects::nonNull)
                .map(String::trim);
    }
}
