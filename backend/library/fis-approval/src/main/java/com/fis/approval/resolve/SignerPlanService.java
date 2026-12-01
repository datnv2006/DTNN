package com.fis.approval.resolve;

import com.fis.approval.engine.SignerDirectory;
import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * Popup Gửi duyệt "chọn người ký" (hanx 12/10, BA trao đổi miệng — chưa có md): mỗi bước hiện người ký MẶC ĐỊNH
 * (theo vai, hoặc người tick "Người ký" ở bảng thành phần — {@code ApprovalTarget.chosenSigners}); muốn thì chọn người
 * KHÁC ký thay, giống ủy quyền (vd Thủ kho A nghỉ phép ⇒ chọn B).
 *
 * <ul>
 *   <li>Danh sách chọn = mọi cán bộ có quyền Tác động ở kho của hồ sơ hoặc kho tổ tiên tới Cục, KHÔNG lọc vai
 *       ({@link RoleScopeDao#editors}).</li>
 *   <li>Lưu = dòng MANUAL riêng hồ sơ ở {@code WF_APPROVER_ASSIGNMENT} — {@link ApproverResolver} xếp ưu tiên cao
 *       nhất, nên Gửi duyệt giao thẳng bước đó cho người được chọn. Vết = {@code UPDATED_BY/AT} (người sửa cuối).</li>
 *   <li>Bảng thành phần trên form KHÔNG bị đọc lại hay sửa — nó là nội dung biên bản (tên in, ô ký trên bản in).</li>
 *   <li>Bước Người lập ({@code CREATOR}) không cho đổi.</li>
 * </ul>
 * Chỉ dùng TRƯỚC khi Gửi duyệt — kiểm trạng thái hồ sơ là việc của service gọi.
 */
@Service
@RequiredArgsConstructor
public class SignerPlanService {

    private final WorkflowReadFacadeService workflowReadService;
    private final ApproverOverrideDao overrideDao;
    private final ApproverResolver resolver;
    private final RoleScopeDao roleScopeDao;
    private final ObjectProvider<SignerDirectory> signerDirectory;
    private final MessageHelper messageHelper;

    /**
     * Một bước ký. {@code defaultUsername} null + {@code defaultCandidates} nhiều người = vai có nhiều người giữ, phải
     * chọn; {@code error} có giá trị = bước không tìm ra ai theo cấu hình (vẫn chọn tay được).
     */
    public record StepPlan(String stepKey, String stepName, String signRole, String scopeLevel, boolean editable,
                           String defaultUsername, String defaultName, List<String> defaultCandidates,
                           String chosenUsername, String chosenName, String error) {
    }

    public record SignerPlan(List<StepPlan> steps, List<RoleScopeDao.Editor> editors) {
    }

    /**
     * @param processVariables biến start của hồ sơ (vd {@code docTypeCode}, {@code inspectionKind}) — chỉ giữ bước nằm ở
     *                         nhánh hồ sơ thật sự đi qua ({@link #appliesTo}); BPMN không rẽ nhánh thì giữ mọi bước.
     */
    public SignerPlan plan(ApprovalTarget target, Map<String, Object> processVariables) {
        Map<String, ApproverOverride> template = overrideDao.load(target.getProcessKey(), ApproverOverride.TEMPLATE_KEY);
        Map<String, ApproverOverride> merged = overrideDao.load(target.getProcessKey(), target.businessKey());
        List<StepPlan> steps = new ArrayList<>();
        for (ApprovalStepDefDto step : steps(target)) {
            if (!appliesTo(step, processVariables)) {
                continue;
            }
            StepRole role = StepRole.effective(step, target.orgIdFor(step.getStepKey()));
            ApproverOverride tpl = role.overrideFor(pick(template, step.getStepKey()));
            ApproverOverride own = merged.get(step.getStepKey());
            boolean chosen = own != null && !ApproverOverride.TEMPLATE_KEY.equals(own.businessKey())
                    && ApproverOverride.MODE_MANUAL.equals(own.assignMode());
            String defaultUser = null;
            List<String> candidates = List.of();
            String error = null;
            try {
                ApproverResolver.Assignment a = resolver.resolveOne(target, step, tpl);
                candidates = a.candidates() == null ? List.of() : a.candidates();
                defaultUser = soleUser(a.assignee(), candidates);
            } catch (ValidationException e) {
                error = e.getMessage();
            }
            String chosenUser = chosen ? own.assignee() : null;
            steps.add(new StepPlan(step.getStepKey(), label(step), role.signRole(), role.scopeLevel(),
                    !isCreatorStep(role, tpl), defaultUser, name(defaultUser), candidates,
                    chosenUser, name(chosenUser), error));
        }
        return new SignerPlan(steps, editorsOf(target));
    }

    /** Người chọn tay được: quyền Tác động ở kho của hồ sơ hoặc kho riêng của một bước (vd 2 điểm kho của BB giao nhận). */
    private List<RoleScopeDao.Editor> editorsOf(ApprovalTarget target) {
        Set<Long> orgs = new LinkedHashSet<>();
        orgs.add(target.getOrgId());
        if (target.getStepOrgIds() != null) {
            orgs.addAll(target.getStepOrgIds().values());
        }
        Map<String, RoleScopeDao.Editor> byUser = new LinkedHashMap<>();
        for (Long org : orgs) {
            roleScopeDao.editors(org).forEach(e -> byUser.putIfAbsent(e.username().toLowerCase(Locale.ROOT), e));
        }
        return new ArrayList<>(byUser.values());
    }

    /** Người mặc định không cần chọn: đích danh, hoặc ứng viên duy nhất; null = phải chọn. */
    private static String soleUser(String assignee, List<String> candidates) {
        if (assignee != null) {
            return assignee;
        }
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    /**
     * Lưu lựa chọn {@code stepKey → username}. Bước không có trong map, để trống, hoặc chọn trùng người mặc định ⇒ bỏ
     * chọn (tắt dòng MANUAL cũ nếu có). Người chọn phải nằm trong danh sách {@link RoleScopeDao#editors}.
     */
    public SignerPlan save(ApprovalTarget target, Map<String, Object> processVariables, Map<String, String> choices,
                           String actor) {
        Map<String, String> picks = choices == null ? Map.of() : choices;
        SignerPlan current = plan(target, processVariables);
        Set<String> known = current.steps().stream().map(StepPlan::stepKey).collect(Collectors.toSet());
        for (String key : picks.keySet()) {
            if (!known.contains(key)) {
                throw error("approval.signer.unknownStep", key, target.getProcessKey());
            }
        }
        Map<String, RoleScopeDao.Editor> editors = current.editors().stream()
                .collect(Collectors.toMap(e -> e.username().toLowerCase(Locale.ROOT), e -> e, (a, b) -> a));
        for (StepPlan step : current.steps()) {
            String pick = trim(picks.get(step.stepKey()));
            if (pick == null || pick.equalsIgnoreCase(step.defaultUsername())) {
                overrideDao.deactivateManual(target.getProcessKey(), target.businessKey(), step.stepKey(), actor);
                continue;
            }
            if (!step.editable()) {
                throw error("approval.signer.notEditable", step.stepName());
            }
            RoleScopeDao.Editor editor = editors.get(pick.toLowerCase(Locale.ROOT));
            if (editor == null) {
                throw error("approval.signer.notEditor", step.stepName(), pick);
            }
            overrideDao.saveManual(target.getProcessKey(), target.businessKey(), step.stepKey(), editor.username(),
                    editor.fullName(), actor);
        }
        return plan(target, processVariables);
    }

    /**
     * Bước có nằm ở nhánh của hồ sơ không. BPMN cây nhiều loại chứng từ (vd {@code NHAP_LTM_DTHAU}, 50 bước) rẽ theo
     * {@code docTypeCode} ở từng subProcess {@code docType}; nhóm lặp mã ở 2 nơi phân biệt bằng {@code appliesWhen}
     * ({@code INSPECTION_KIND=0|1}). Luật khớp giống điều kiện gateway do {@code gen-bpmn-cay-*.py} sinh:
     * {@code =0} nhận cả biến rỗng. Điều kiện không đọc được thì giữ bước (thà hiện thừa còn hơn giấu bước sẽ chạy).
     */
    static boolean appliesTo(ApprovalStepDefDto step, Map<String, Object> vars) {
        if (step.getDocType() == null) {
            return true;
        }
        Map<String, Object> v = vars == null ? Map.of() : vars;
        if (!step.getDocType().equals(String.valueOf(v.get("docTypeCode")))) {
            return false;
        }
        for (String cond : step.getAppliesWhen() == null ? List.<String>of() : step.getAppliesWhen()) {
            int eq = cond.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            Object raw = v.get(camel(cond.substring(0, eq).trim()));
            String actual = raw == null || String.valueOf(raw).isBlank() ? null : String.valueOf(raw).trim();
            String expected = cond.substring(eq + 1).trim();
            if (!(expected.equals(actual) || "0".equals(expected) && actual == null)) {
                return false;
            }
        }
        return true;
    }

    /** {@code INSPECTION_KIND} → {@code inspectionKind} (khoá trường → tên biến quy trình). */
    private static String camel(String key) {
        StringBuilder out = new StringBuilder();
        boolean upper = false;
        for (char c : key.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }

    private List<ApprovalStepDefDto> steps(ApprovalTarget target) {
        List<ApprovalStepDefDto> steps = workflowReadService.definitionSteps(target.getProcessKey(), target.businessKey());
        if (steps.isEmpty()) {
            throw error("approval.noSteps", target.getProcessKey());
        }
        return steps;
    }

    /** Dòng mẫu của bước, không có thì dòng mẫu {@code '*'} — cùng luật {@code ApproverResolver.pickOverride}. */
    private static ApproverOverride pick(Map<String, ApproverOverride> template, String stepKey) {
        ApproverOverride specific = template.get(stepKey);
        return specific != null ? specific : template.get(ApproverOverride.WILDCARD_TASK_KEY);
    }

    private static boolean isCreatorStep(StepRole role, ApproverOverride tpl) {
        return ApproverResolver.SIGN_ROLE_CREATOR.equalsIgnoreCase(role.signRole())
                || tpl != null && ApproverOverride.MODE_CREATOR.equals(tpl.assignMode());
    }

    private static String label(ApprovalStepDefDto step) {
        return step.getName() == null || step.getName().isBlank() ? step.getStepKey() : step.getName();
    }

    private String name(String username) {
        if (username == null) {
            return null;
        }
        SignerDirectory d = signerDirectory.getIfAvailable();
        String n = d == null ? null : d.displayName(username);
        return n == null || n.isBlank() ? username : n;
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }
}
