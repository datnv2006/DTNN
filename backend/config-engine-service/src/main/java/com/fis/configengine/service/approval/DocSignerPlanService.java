package com.fis.configengine.service.approval;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.integration.service.EndpointConfigService;
import jakarta.validation.ValidationException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Popup Gửi duyệt "chọn người ký" của chứng từ động (QLCL + nhập/xuất) — xem {@link SignerPlanService}. Chỉ cho chứng
 * từ Dự thảo / Từ chối (BA trao đổi miệng 12/10: chỉ chọn TRƯỚC khi Gửi duyệt). Người mặc định lấy cả người tick
 * "Người ký" ở bảng thành phần (hanx chốt (b)) — đọc {@link DocChosenSigners.Mode#LENIENT} để popup không chặn mở.
 *
 * <p>Lưu tách khỏi {@code PUT /{id}/submit}: FE lưu người ký rồi mới gọi Gửi duyệt như cũ. Gửi duyệt bị chặn thì lựa
 * chọn vẫn còn — mở lại popup thấy đúng người đã chọn.</p>
 */
@Service
@RequiredArgsConstructor
public class DocSignerPlanService {

    private static final String MSG = "businessMinutes";

    private final DocHeaderRepository docHeaderRepository;
    private final DocApprovalEngineAdapter approvalAdapter;
    private final DocWorkflowSupport workflow;
    private final SignerPlanService signerPlanService;
    private final DocExtSignService extSignService;
    private final EndpointConfigService endpointConfigService;
    private final MessageHelper messageHelper;

    /**
     * Gửi duyệt đi đường nào (hanx 12/10): {@code extSignEndpoint} có giá trị = gửi thẳng sang QLVB, FE bỏ popup Hình
     * thức + Người ký, chỉ hỏi xác nhận. Không kiểm trạng thái — chỉ để FE chọn luồng hiển thị.
     */
    @Transactional(readOnly = true)
    public Map<String, String> submitChannel(Long id) {
        DocHeader entity = docHeaderRepository.findActiveById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.notFound")));
        String code = extSignService.endpointOf(entity);
        if (code == null) {
            return Map.of("extSignEndpoint", "", "endpointName", "");
        }
        String name;
        try {
            name = endpointConfigService.resolve(code).getName();
        } catch (RuntimeException e) {
            name = code;
        }
        return Map.of("extSignEndpoint", code, "endpointName", name == null ? code : name);
    }

    /**
     * Đọc kế hoạch ký. Ngoài Dự thảo / Từ chối (popup chọn người ký) còn đọc được ở Chờ duyệt: popup "Phê duyệt — Ký số"
     * cần danh sách chân ký để ghi "Ký chân: &lt;khung&gt; (k/n)" (md BBKTSL:182). Chỉ đọc — đổi người ký vẫn chỉ trước Gửi duyệt.
     */
    @Transactional(readOnly = true)
    public SignerPlanService.SignerPlan plan(Long id) {
        DocHeader entity = load(id, AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.REJECTED,
                AppConstants.ApprovalStatus.PENDING);
        return signerPlanService.plan(target(entity), approvalAdapter.processVariables(entity));
    }

    @Transactional
    public SignerPlanService.SignerPlan save(Long id, Map<String, String> choices) {
        DocHeader entity = load(id, AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.REJECTED);
        return signerPlanService.save(target(entity), approvalAdapter.processVariables(entity), choices,
                CoreUtils.getUsername());
    }

    /**
     * Gửi duyệt ký trong hệ thống: mọi bước ký ở nhánh của chứng từ phải xác định được ĐÚNG MỘT người ký (đích danh, ứng
     * viên duy nhất, hoặc người đã chọn ở popup). Thiếu ⇒ chặn ngay lúc gửi, nêu bước — trước đây chứng từ vẫn sang Chờ duyệt
     * rồi kẹt ở bước đó: {@code TaskAssigner} không giao được task (vai không ai giữ / nhiều người giữ), không ai duyệt hay
     * từ chối được (lỗi D-4, T-107). Cùng cách giải người ký với popup ({@link SignerPlanService#plan}) và với engine.
     * Không mở transaction riêng — chạy trong transaction của Gửi duyệt.
     */
    public void requireResolvedForSubmit(DocHeader entity) {
        ApprovalTarget strict = approvalAdapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.STRICT);
        SignerPlanService.SignerPlan plan = signerPlanService.plan(strict, approvalAdapter.processVariables(entity));
        for (SignerPlanService.StepPlan step : plan.steps()) {
            if (step.chosenUsername() != null || step.defaultUsername() != null) {
                continue;
            }
            String reason = step.error() != null ? step.error()
                    : messageHelper.getMessage("businessMinutes.submit.signerAmbiguous", step.signRole(),
                    String.join(", ", step.defaultCandidates()));
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.signerUnresolved",
                    step.stepName(), reason));
        }
    }

    private DocHeader load(Long id, String... allowedStatuses) {
        DocHeader entity = docHeaderRepository.findActiveById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.notFound")));
        workflow.requireStatusIn(MSG, entity.getApprovalStatus(), allowedStatuses);
        if (ValidationUtils.isNullOrEmpty(entity.getProcessKey())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.noProcessKey",
                    entity.getDocTypeCode()));
        }
        return entity;
    }

    private ApprovalTarget target(DocHeader entity) {
        return approvalAdapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.LENIENT);
    }
}
