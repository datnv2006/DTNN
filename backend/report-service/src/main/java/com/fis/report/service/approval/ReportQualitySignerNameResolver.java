package com.fis.report.service.approval;

import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncUserRepository;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.resolve.SignerPlanService.StepPlan;
import com.fis.report.constants.ReportQualityConstants;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Họ tên người ký ở chân ký biểu mẫu báo cáo chất lượng — DÙNG CHUNG cho mọi báo cáo chất lượng.
 *
 * <p>BA (Mo_ta_chung_bao_cao.md, mục chân ký): họ tên là người theo chức danh của luồng ký đã cấu hình. File PDF bị
 * đóng băng từ lúc Gửi duyệt, nên tên phải in ngay khi lập. Lấy theo cùng nguồn với popup chọn người ký
 * ({@link SignerPlanService}): người được chọn ký thay, không có thì người giữ vai của đơn vị. Bỏ bước Người lập; bước
 * cuối là khối Thủ trưởng / Trưởng điểm kho, bước liền trước là khối Trưởng phòng KTBQ / Trưởng ban KHCN.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportQualitySignerNameResolver {

    private final SignerPlanService signerPlanService;
    private final SyncUserRepository userRepository;

    /**
     * Tham số họ tên cho hai khối ký của biểu mẫu. Chưa xác định được người ký (vai nhiều người giữ, chưa cấu hình
     * quy trình, bpm lỗi) thì để chuỗi rỗng để biểu mẫu vẫn in được.
     */
    public Map<String, Object> resolve(ReportConfig config, ReportQualityUnitDto unit, ReportInstance instance) {
        SignerNames found = SignerNames.EMPTY;
        if (unit != null) {
            Long instanceId = instance == null ? null : instance.getReportInstanceId();
            found = names(config, unit.id(), unit.level(), instanceId, true);
        }
        Map<String, Object> names = new LinkedHashMap<>();
        names.put(ReportQualityConstants.Parameter.CHECKER_NAME, found.checker());
        names.put(ReportQualityConstants.Parameter.HEAD_NAME, found.head());
        return names;
    }

    /**
     * Như {@link #resolve} cho báo cáo chạy bằng engine (CLBQG…): đơn vị là nút kho ({@code WAREHOUSE_ID} +
     * {@code WH_LEVEL}), người ký tra theo cây kho — cùng cách Gửi duyệt của engine giao bước — không bật chế độ sơ đồ
     * tổ chức của báo cáo chất lượng màn riêng.
     */
    public SignerNames resolveWarehouse(ReportConfig config, Long warehouseId, String warehouseLevel, Long instanceId) {
        return names(config, warehouseId, warehouseLevel, instanceId, false);
    }

    /** Họ tên khối ký giữa ({@code checker}) và khối ký cuối ({@code head}); chưa xác định được thì chuỗi rỗng. */
    public record SignerNames(String checker, String head) {
        static final SignerNames EMPTY = new SignerNames("", "");
    }

    /** Tra kế hoạch ký của quy trình theo cấp đơn vị; {@code organizationScope} = tra người ký theo sơ đồ tổ chức. */
    private SignerNames names(ReportConfig config, Long orgId, String level, Long instanceId, boolean organizationScope) {
        String flowKey = config.getFlowableProcessKey();
        if (flowKey == null || flowKey.isBlank() || orgId == null || level == null) {
            return SignerNames.EMPTY;
        }
        try {
            List<StepPlan> signers = signerSteps(target(config, orgId, level, instanceId), organizationScope);
            String head = signers.isEmpty() ? "" : nameOf(signers.get(signers.size() - 1));
            String checker = signers.size() > 1 ? nameOf(signers.get(signers.size() - 2)) : "";
            return new SignerNames(checker, head);
        } catch (RuntimeException ex) {
            log.warn("Không tra được người ký báo cáo {} của đơn vị {}: {}", config.getCode(), orgId, ex.getMessage());
            return SignerNames.EMPTY;
        }
    }

    /** Các bước ký sau bước Người lập, theo thứ tự của quy trình. */
    private List<StepPlan> signerSteps(ApprovalTarget target, boolean organizationScope) {
        var plan = organizationScope
                ? ReportOrganizationScopeContext.run(() -> signerPlanService.plan(target, Map.of()))
                : signerPlanService.plan(target, Map.of());
        return plan.steps().stream()
                .filter(StepPlan::editable)
                .toList();
    }

    /** Hồ sơ duyệt của bản báo cáo (chưa lưu thì không có id) theo quy trình của cấp đơn vị lập. */
    private static ApprovalTarget target(ReportConfig config, Long orgId, String level, Long instanceId) {
        return ApprovalTarget.builder()
                .ownerTable(ReportApprovalService.OWNER_TABLE)
                .ownerId(instanceId)
                .processKey(ReportApprovalService.processKeyFor(config.getFlowableProcessKey(), level))
                .orgId(orgId)
                .displayCode(config.getCode())
                .build();
    }

    /** Họ tên người ký của bước: người được chọn ký thay, không có thì người mặc định; không có ai thì rỗng. */
    private String nameOf(StepPlan step) {
        String username = step.chosenUsername() != null ? step.chosenUsername() : step.defaultUsername();
        if (username == null || username.isBlank()) {
            return "";
        }
        return userRepository.findByUsername(username.trim())
                .map(SyncUser::getFullName)
                .filter(name -> name != null && !name.isBlank())
                .orElse(username);
    }
}
