package com.fis.approval.resolve;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import jakarta.validation.ValidationException;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Tìm chân người lập được ký trước ({@link ApprovalTarget#isInitiatorPresign()}): bước ĐẦU TIÊN theo thứ tự luồng ký, ở
 * nhánh hồ sơ đi qua, mà {@code username} là người nhận — đích danh hoặc ứng viên duy nhất, cùng luật giải người ký với
 * {@code TaskAssigner} và popup Người ký ({@link SignerPlanService}), nên chân tìm ra đúng là chân sẽ giao cho họ khi tới
 * lượt.
 */
@Component
@RequiredArgsConstructor
public class InitiatorStepFinder {

    private final WorkflowReadFacadeService workflowReadService;
    private final ApproverOverrideDao overrideDao;
    private final ApproverResolver resolver;

    public record Step(String stepKey, String stepName) {
    }

    /**
     * @param excluded khoá bước bỏ qua (bước đang mở, bước đã xong)
     * @return null khi {@code username} không là người nhận của bước nào còn lại
     */
    public Step firstStepOf(ApprovalTarget target, String username, Set<String> excluded) {
        if (username == null || username.isBlank()) {
            return null;
        }
        Map<String, ApproverOverride> overrides = overrideDao.load(target.getProcessKey(), target.businessKey());
        for (ApprovalStepDefDto step : workflowReadService.definitionSteps(target.getProcessKey(), target.businessKey())) {
            // Bước vai Người lập: lúc tới lượt giao cho người đang thao tác (initiator), không chắc là người lập ⇒ không ký trước.
            if (excluded.contains(step.getStepKey()) || !SignerPlanService.appliesTo(step, target.getProcessVariables())
                    || ApproverResolver.SIGN_ROLE_CREATOR.equalsIgnoreCase(step.getSignRole())) {
                continue;
            }
            if (username.equalsIgnoreCase(receiver(target, step, overrides))) {
                String name = step.getName() == null || step.getName().isBlank() ? step.getStepKey() : step.getName();
                return new Step(step.getStepKey(), name);
            }
        }
        return null;
    }

    /** Người nhận bước; bước chưa giải được ai (thiếu cấu hình) hoặc vai nhiều người giữ ⇒ null. */
    private String receiver(ApprovalTarget target, ApprovalStepDefDto step, Map<String, ApproverOverride> overrides) {
        ApproverResolver.Assignment a;
        try {
            a = resolver.resolveOne(target, step, ApproverResolver.pickOverride(overrides, step.getStepKey()));
        } catch (ValidationException e) {
            return null;
        }
        if (a.assignee() != null) {
            return a.assignee();
        }
        return a.candidates() != null && a.candidates().size() == 1 ? a.candidates().get(0) : null;
    }
}
