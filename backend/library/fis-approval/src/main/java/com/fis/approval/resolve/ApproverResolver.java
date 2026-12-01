package com.fis.approval.resolve;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * "Bước này ai ký". Nguồn chính là QUY TRÌNH: {@code signRole} × {@code scopeLevel} khai ở màn Thiết kế quy trình
 * (hanx 08/10 — báo cáo và nhập/xuất cùng cấu hình ở đây). {@code signRole=CREATOR} = người lập (người Gửi duyệt).
 * {@code WF_APPROVER_ASSIGNMENT} chỉ còn để ĐÈ một bước: chỉ định đích danh (MANUAL), người lập (CREATOR) hoặc đổi
 * vai/cấp (ROLE_SCOPE).
 *
 * <p>Không bao giờ rơi ngầm sang người khác: bước không giải được thì báo lỗi chỉ đích danh bước đó.</p>
 * <p>Ngoại lệ duy nhất: người CHỌN trên hồ sơ ({@code ApprovalTarget.chosenSigners}) không giữ vai ở đơn vị/cấp
 * của bước thì bỏ qua (log WARN) và giao theo cấu hình — không giao bước cho người ngoài đơn vị.</p>
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ApproverResolver {

    /** Mã vai ký "Người lập" (AP_DOMAIN SIGN_ROLE) — bước giao cho người Gửi duyệt. */
    public static final String SIGN_ROLE_CREATOR = "CREATOR";

    private final WorkflowReadFacadeService workflowReadService;
    private final ApproverOverrideDao overrideDao;
    private final RoleScopeDao roleScopeDao;
    private final MessageHelper messageHelper;

    /**
     * Kết quả giải 1 bước: {@code assignee} có giá trị = giao đích danh; ngược lại {@code candidates} là những người
     * giữ vai ở đơn vị tìm được.
     */
    public record Assignment(String taskDefKey, String stepName, String assignee, String candidateGroup,
                             List<String> candidates) {
    }

    /** Giải MỌI bước của quy trình — Gửi duyệt dùng để chặn trước khi start (thiếu 1 bước giữa là hồ sơ kẹt). */
    public Map<String, Assignment> resolveAll(ApprovalTarget target) {
        List<ApprovalStepDefDto> steps = workflowReadService.definitionSteps(target.getProcessKey(), target.businessKey());
        if (steps.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("approval.noSteps", target.getProcessKey()));
        }
        Map<String, ApproverOverride> overrides = overrideDao.load(target.getProcessKey(), target.businessKey());
        Map<String, Assignment> resolved = new LinkedHashMap<>();
        for (ApprovalStepDefDto step : steps) {
            resolved.put(step.getStepKey(), resolveOne(target, step, pickOverride(overrides, step.getStepKey())));
        }
        return resolved;
    }

    /**
     * Giải 1 bước đang mở. Bước đọc theo version của instance đang chạy (không phải latest) — deploy lại quy trình
     * không đổi người ký hồ sơ đang đi.
     */
    public Assignment resolve(ApprovalTarget target, String taskDefKey, String taskName) {
        ApprovalStepDefDto step = workflowReadService.definitionSteps(target.getProcessKey(), target.businessKey()).stream()
                .filter(s -> taskDefKey.equals(s.getStepKey()))
                .findFirst()
                .orElseGet(() -> {
                    ApprovalStepDefDto s = new ApprovalStepDefDto();
                    s.setStepKey(taskDefKey);
                    return s;
                });
        if (taskName != null && !taskName.isBlank()) {
            step.setName(taskName);
        }
        return resolveOne(target, step,
                pickOverride(overrideDao.load(target.getProcessKey(), target.businessKey()), taskDefKey));
    }

    /** Lấy override cho {@code step} — ưu tiên dòng hồ sơ cụ thể, rồi dòng bước {@code '*'} (mẫu chung). */
    static ApproverOverride pickOverride(Map<String, ApproverOverride> byStep, String stepKey) {
        ApproverOverride specific = byStep.get(stepKey);
        return specific != null ? specific : byStep.get(ApproverOverride.WILDCARD_TASK_KEY);
    }

    Assignment resolveOne(ApprovalTarget target, ApprovalStepDefDto step, ApproverOverride rawOverride) {
        String key = step.getStepKey();
        String label = labelOf(step);
        // Vai hiệu lực theo kho của hồ sơ (dòng theo kho thắng dòng mẫu '*', thua dòng riêng hồ sơ).
        StepRole role = StepRole.effective(step, target.orgIdFor(key));
        ApproverOverride override = role.overrideFor(rawOverride);
        String signRole = role.signRole();
        String scopeLevel = role.scopeLevel();
        String mode = modeOf(override);
        boolean docSpecific = isDocSpecific(override);
        boolean roleScope = ApproverOverride.MODE_ROLE_SCOPE.equals(mode);
        boolean templateFixed = override != null && !docSpecific && !roleScope;

        // Thứ tự: dòng riêng của hồ sơ > người chọn trên hồ sơ > dòng vai theo kho (BPMN) > dòng mẫu chung '*' > vai mặc định.
        if (docSpecific && !roleScope) {
            return fixed(target, key, label, override, mode);
        }
        if (override != null && roleScope) {
            // ROLE_SCOPE (riêng hay mẫu chung) đổi vai/cấp hiệu lực TRƯỚC khi xét người chọn theo vai.
            signRole = firstNonBlank(override.signRole(), signRole);
            scopeLevel = firstNonBlank(override.scopeLevel(), scopeLevel);
        }
        if (isBlank(signRole)) {
            return fixedOrNotConfigured(target, key, label, override, mode, templateFixed);
        }
        if (SIGN_ROLE_CREATOR.equalsIgnoreCase(signRole)) {
            return creator(target, key, label);
        }
        // Giao đích danh trên hồ sơ (vd Tổ kiểm kê): không xét người giữ vai — bên gọi đã kiểm người thuộc đơn vị
        String assigned = docSpecific ? null : target.assignedSigner(signRole);
        if (assigned != null) {
            return new Assignment(key, label, assigned, null, List.of(assigned));
        }
        RoleScopeDao.Resolution found = null;
        String chosen = docSpecific ? null : target.chosenSigner(signRole);
        if (chosen != null) {
            found = roleScopeDao.resolve(target.orgIdFor(key), scopeLevel, signRole);
            String holder = holderOf(found, chosen);
            if (holder != null) {
                return new Assignment(key, label, holder, null, List.of(holder));
            }
            // Không giao bước cho người ngoài đơn vị/cấp của hồ sơ dù đã được chọn (giá trị lưới do client gửi).
            log.warn("{}: {} được chọn ký bước {} nhưng không giữ vai {} cấp {} của đơn vị {} — giao theo cấu hình",
                    target.getDisplayCode(), chosen, label, signRole, scopeLevel, target.orgIdFor(key));
        }
        if (templateFixed) {
            return fixed(target, key, label, override, mode);
        }
        return byRoleScope(target, key, label, signRole, scopeLevel, found);
    }

    /** Bước không có vai ký: chỉ chấp nhận khi dòng mẫu chung đã cố định người ký, ngược lại là bước chưa cấu hình. */
    private Assignment fixedOrNotConfigured(ApprovalTarget target, String key, String label, ApproverOverride override,
            String mode, boolean templateFixed) {
        if (templateFixed) {
            return fixed(target, key, label, override, mode);
        }
        throw error("approval.stepNotConfigured", label, key, target.getProcessKey());
    }

    /** Người giữ vai ở đơn vị/cấp của bước; {@code known} = kết quả đã tra lúc xét người chọn (null thì tra lại). */
    private Assignment byRoleScope(ApprovalTarget target, String key, String label, String signRole, String scopeLevel,
                                   RoleScopeDao.Resolution known) {
        RoleScopeDao.Resolution found = known != null ? known
                : roleScopeDao.resolve(target.orgIdFor(key), scopeLevel, signRole);
        if (found == null || isBlank(found.candidateGroup()) || found.usernames().isEmpty()) {
            throw error("approval.roleScopeEmpty", label, signRole, scopeLevel == null ? "-" : scopeLevel,
                    target.orgIdFor(key));
        }
        return new Assignment(key, label, null, found.candidateGroup(), found.usernames());
    }

    /** Dòng riêng của hồ sơ (không phải dòng mẫu chung {@code '*'}). */
    private static boolean isDocSpecific(ApproverOverride override) {
        return override != null && !ApproverOverride.TEMPLATE_KEY.equals(override.businessKey());
    }

    private static String labelOf(ApprovalStepDefDto step) {
        return isBlank(step.getName()) ? step.getStepKey() : step.getName();
    }

    /** Override không khai chế độ = MANUAL; không có override = null. */
    private static String modeOf(ApproverOverride override) {
        if (override == null) {
            return null;
        }
        return override.assignMode() == null ? ApproverOverride.MODE_MANUAL : override.assignMode();
    }

    private static String holderOf(RoleScopeDao.Resolution found, String chosen) {
        if (found == null) {
            return null;
        }
        return found.usernames().stream().filter(chosen::equalsIgnoreCase).findFirst().orElse(null);
    }

    private static String firstNonBlank(String preferred, String fallback) {
        return isBlank(preferred) ? fallback : preferred;
    }

    /** Dòng đè CREATOR / MANUAL. */
    private Assignment fixed(ApprovalTarget target, String key, String label, ApproverOverride override, String mode) {
        if (ApproverOverride.MODE_CREATOR.equals(mode)) {
            return creator(target, key, label);
        }
        if (isBlank(override.assignee())) {
            throw error("approval.manualNoAssignee", label, key);
        }
        return new Assignment(key, label, override.assignee(), null, List.of(override.assignee()));
    }

    private Assignment creator(ApprovalTarget target, String key, String label) {
        if (isBlank(target.getInitiator())) {
            throw error("approval.creatorMissing", label, key);
        }
        return new Assignment(key, label, target.getInitiator(), null, List.of(target.getInitiator()));
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
