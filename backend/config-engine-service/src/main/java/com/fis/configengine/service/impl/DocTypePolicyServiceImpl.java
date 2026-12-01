package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** ACTION_POLICY rules in System > Document configuration. No document-code lists. */
@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class DocTypePolicyServiceImpl implements DocTypePolicyService {
    public static final String RULE_KIND = "ACTION_POLICY";
    private final DocTypeConfigService configs;
    private final ObjectMapper mapper;
    private final MessageHelper messages;
    private final DocExecutionConfig exec;

    /** Đệm đọc theo lượt (danh sách gọi policy 2 lần mỗi dòng); null khi dựng tay trong test. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /**
     * Khoá chỉ FE dùng (liệt kê ở annotation) có trong RULE_PARAM nhưng BE không đọc ⇒ bỏ qua có chủ đích; khoá lạ khác
     * ⇒ {@link ActionPolicyKeyGuard} bỏ qua + WARN (khoá chỉ khác hoa/thường với khoá đã biết vẫn là cấu hình hỏng).
     * Thêm khoá chỉ-FE mới ở ACTION_POLICY: khai ở danh sách này (hết WARN) và whitelist {@code ACTION_POLICY_NAMES} của
     * category-service ({@code DocTypeConfigValidator}, nơi chặn khoá lạ khi LƯU cấu hình). Khoá BE: externalStaysPending, listDateFilterByDay, pinExempt, serialDownload,
     * headerKindInTemplate, derivedRefDocTypes, exportNumericCells, exportHeaderLabels, listPlainValueKeys, clearHiddenOnSave, externalDocNo (thiếu = tắt / rỗng;
     * {@code listPlainValueKeys} chung với FE — BE chỉ dùng để bỏ định dạng nghìn ở file xuất).
     */
    @JsonIgnoreProperties({"bulkDelete", "statusTabs", "qtyUnitByCategory", "abstractMaxChars", "hideFirstSectionTitle",
            "gridSourceSuggest", "emptyGridMessages", "listFieldAlias", "hideUntilTurn", "listFilterPlaceholders",
            "listSelectedDeleteText", "exportFileWithoutDate", "listStatusFromAppStatus",
            "previewButtonLabel", "closeButtonLabel", "emptyGridMessagesView", "emptyGridMessagesNoData", "deleteInEdit", "nextStep", "clearRowsOnChange", "viewLocationPath",
            "toolbarOrder", "gridTotalLabels"})
    private record Policy(Boolean editRejected, Boolean cancelPending, Boolean readOnlyRecord,
                          List<String> previewFields, List<String> listApprovalStatuses,
                          List<String> approvalMethods, String defaultApprovalMethod,
                          Boolean externalStaysPending, Boolean listDateFilterByDay, Boolean pinExempt,
                          Boolean serialDownload, Boolean headerKindInTemplate,
                          Map<String, List<String>> derivedRefDocTypes,
                          Boolean exportNumericCells, Boolean exportHeaderLabels,
                          // Object: khoá chung với FE, FE chấp nhận giá trị lẫn kiểu ⇒ BE đọc khoan dung, không làm hỏng luật ghi
                          Object listPlainValueKeys, Boolean clearHiddenOnSave, Boolean externalDocNo) { }
    private static final Set<String> APPROVAL_METHODS = Set.of("SIM", "USB", "REMOTE", "EXTERNAL");
    private final ActionPolicyKeyGuard keyGuard = new ActionPolicyKeyGuard(Policy.class);

    /** Header FE gửi kèm khi đang ở màn soạn văn bản — {@link #editingScreens}. */
    public static final String SCREEN_HEADER = "X-Doc-Screen";

    /**
     * Màn được sửa chứng từ mang cờ {@code readOnlyRecord}: QĐ nhập hàng chỉ xem ở màn Quyết định/công văn nhập hàng nhưng
     * soạn, trình ký, duyệt ở Quản lý văn bản (qd-nhap-hang.md §Màn hình danh sách). Khai ở AP_DOMAIN
     * {@code DOC_EXECUTION_CONFIG} khoá {@code doc-policy.editing-screens} (cách nhau dấu phẩy); chưa khai ⇒ không màn nào.
     */
    private List<String> editingScreens() {
        return exec.list("doc-policy.editing-screens");
    }

    @Override
    public boolean readOnlyRecord(String code) {
        return policy(code, Map.of()).readOnlyRecord && !fromEditingScreen();
    }

    /** Request đến từ màn soạn văn bản (header {@link #SCREEN_HEADER}); ngoài request HTTP (job, Kafka) thì không. */
    private boolean fromEditingScreen() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return false;
        }
        String screen = attributes.getRequest().getHeader(SCREEN_HEADER);
        return screen != null && !screen.isBlank()
                && editingScreens().stream().anyMatch(screen.trim()::equalsIgnoreCase);
    }

    @Override
    public List<String> previewFields(String code) {
        return lenient(code, Map.of()).previewFields;
    }

    @Override
    public boolean allowEditOnReject(DocHeader header) {
        return policy(header.getDocTypeCode(), DocConfiguredAccessService.context(header, Map.of())).editRejected;
    }
    @Override
    public boolean allowEditOnReject(String code) { return policy(code, Map.of()).editRejected; }
    @Override
    public boolean allowCancelWhilePending(String code) { return policy(code, Map.of()).cancelPending; }

    @Override
    public ApprovalMethodConfig approvalMethodConfig(String code, Map<String, String> context) {
        Policy policy = policy(code, context == null ? Map.of() : context);
        return new ApprovalMethodConfig(policy.approvalMethods, policy.defaultApprovalMethod);
    }

    @Override
    public ApprovalMethodConfig approvalMethodConfig(DocTypeConfigDto config, Map<String, String> context) {
        Policy policy = policy(config, context == null ? Map.of() : context);
        return new ApprovalMethodConfig(policy.approvalMethods, policy.defaultApprovalMethod);
    }

    /** Mặc định khi loại chứng từ không khai ACTION_POLICY: không sửa khi Từ chối, được Hủy khi Chờ duyệt. */
    private static final Policy DEFAULT_POLICY = new Policy(false, true, false, List.of(), List.of(), null, null,
            false, false, false, false, false, Map.of(), false, false, null, false, false);

    private Policy policy(String code, Map<String, String> context) {
        if (code == null || code.isBlank()) {
            return DEFAULT_POLICY;
        }
        if (readCache != null && context.isEmpty()) {
            // Policy là record bất biến: trong một lượt đọc (một trang danh sách) mỗi loại chứng từ chỉ đọc cấu hình một lần
            return readCache.memo("ACTION_POLICY|" + code.trim(), () -> policy(configs.fetch(code.trim()), context));
        }
        return policy(configs.fetch(code.trim()), context);
    }

    /**
     * Như {@link #policy(String, Map)} cho đường CHỈ ĐỌC (danh sách, dựng form, in): loại chứng từ không tồn tại hoặc JSON
     * policy hỏng ⇒ policy mặc định + WARN, không làm hỏng cả danh sách / form. Đường ghi (lưu, gửi duyệt, duyệt) dùng bản nghiêm.
     */
    private Policy lenient(String code, Map<String, String> context) {
        try {
            return policy(code, context);
        } catch (RuntimeException e) {
            log.warn("Bỏ qua ACTION_POLICY của loại chứng từ '{}' (dùng mặc định): {}", code, e.getMessage());
            return DEFAULT_POLICY;
        }
    }

    private Policy policy(DocTypeConfigDto config, Map<String, String> context) {
        Policy result = DEFAULT_POLICY;
        if (config == null) {
            return result;
        }
        for (var rule : config.getRules() == null ? List.<DocFieldRuleConfigDto>of() : config.getRules()) {
            if (RULE_KIND.equalsIgnoreCase(rule.getRuleKind())
                    // APPLY_WHEN hỏng ⇒ KHÔNG khớp (cùng FE): luật bị gõ sai không được nới quyền (vd pinExempt)
                    && DocFieldExpressionEvaluator.matchesStrict(rule.getApplyWhen(), context)) {
                result = merge(result, parse(config.getCode(), rule.getRuleParam()));
            }
        }
        return result;
    }

    /** Khoá lạ ⇒ bỏ qua (xem {@link ActionPolicyKeyGuard}); khoá đã biết sai kiểu / JSON hỏng ⇒ cấu hình hỏng như cũ. */
    private Policy parse(String docType, String ruleParam) {
        try {
            var tree = mapper.readTree(ruleParam);
            keyGuard.check(docType, tree);
            return mapper.readerFor(Policy.class)
                    .without(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(tree);
        } catch (Exception e) {
            throw new ValidationException(messages.getMessage("docActionPolicy.invalid"), e);
        }
    }

    /** Luật sau ghi đè luật trước theo từng cờ có khai; approvalMethods + default đi cùng nhau. */
    private Policy merge(Policy base, Policy next) {
        List<String> preview = next.previewFields == null ? base.previewFields
                : next.previewFields.stream().filter(java.util.Objects::nonNull)
                .map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        List<String> methods = base.approvalMethods;
        String defaultMethod = base.defaultApprovalMethod;
        if (next.approvalMethods != null) {
            try {
                methods = normalizeMethods(next.approvalMethods);
                defaultMethod = normalizeDefault(next.defaultApprovalMethod, methods);
            } catch (IllegalArgumentException e) {
                throw new ValidationException(messages.getMessage("docActionPolicy.invalid"), e);
            }
        }
        return new Policy(
                next.editRejected != null ? next.editRejected : base.editRejected,
                next.cancelPending != null ? next.cancelPending : base.cancelPending,
                next.readOnlyRecord != null ? next.readOnlyRecord : base.readOnlyRecord,
                preview, List.of(), methods, defaultMethod,
                pick(next.externalStaysPending, base.externalStaysPending),
                pick(next.listDateFilterByDay, base.listDateFilterByDay),
                pick(next.pinExempt, base.pinExempt),
                pick(next.serialDownload, base.serialDownload),
                pick(next.headerKindInTemplate, base.headerKindInTemplate),
                pick(next.derivedRefDocTypes, base.derivedRefDocTypes),
                pick(next.exportNumericCells, base.exportNumericCells),
                pick(next.exportHeaderLabels, base.exportHeaderLabels),
                next.listPlainValueKeys != null ? next.listPlainValueKeys : base.listPlainValueKeys,
                next.clearHiddenOnSave != null ? next.clearHiddenOnSave : base.clearHiddenOnSave,
                next.externalDocNo != null ? next.externalDocNo : base.externalDocNo);
    }

    private static <T> T pick(T next, T base) {
        return next != null ? next : base;
    }

    /** Giá trị lạ hoặc trùng ⇒ cấu hình hỏng (cùng lỗi {@code docActionPolicy.invalid} như các khoá khác). */
    private static List<String> normalizeMethods(List<String> raw) {
        List<String> out = new java.util.ArrayList<>();
        for (String item : raw) {
            String method = item == null ? "" : item.trim().toUpperCase(Locale.ROOT);
            if (!APPROVAL_METHODS.contains(method) || out.contains(method)) {
                throw new IllegalArgumentException("approvalMethods");
            }
            out.add(method);
        }
        return List.copyOf(out);
    }

    private static String normalizeDefault(String raw, List<String> methods) {
        if (raw == null) {
            return null;
        }
        String method = raw.trim().toUpperCase(Locale.ROOT);
        if (!methods.contains(method)) {
            throw new IllegalArgumentException("defaultApprovalMethod");
        }
        return method;
    }

    @Override
    public boolean externalStaysPending(DocHeader docHeader) {
        return policy(docHeader.getDocTypeCode(), DocConfiguredAccessService.context(docHeader, Map.of())).externalStaysPending;
    }

    @Override
    public boolean listDateFilterByDay(String code, Map<String, String> context) {
        return lenient(code, safe(context)).listDateFilterByDay;
    }

    @Override
    public boolean pinExempt(DocHeader docHeader) {
        return policy(docHeader.getDocTypeCode(), DocConfiguredAccessService.context(docHeader, Map.of())).pinExempt;
    }

    @Override
    public boolean clearHiddenOnSave(String code) {
        return policy(code, Map.of()).clearHiddenOnSave;
    }

    @Override
    public boolean externalDocNo(String code) {
        return policy(code, Map.of()).externalDocNo;
    }

    @Override
    public boolean serialDownload(String code, Map<String, String> context) {
        return lenient(code, safe(context)).serialDownload;
    }

    @Override
    public boolean headerKindInTemplate(String code, Map<String, String> context) {
        return lenient(code, safe(context)).headerKindInTemplate;
    }

    @Override
    public Map<String, List<String>> derivedRefDocTypes(DocTypeConfigDto config, Map<String, String> context) {
        try {
            return policy(config, safe(context)).derivedRefDocTypes;
        } catch (RuntimeException e) {
            log.warn("Bỏ qua ACTION_POLICY.derivedRefDocTypes (dùng mặc định): {}", e.getMessage());
            return DEFAULT_POLICY.derivedRefDocTypes;
        }
    }

    @Override
    public ExportPolicy exportPolicy(DocTypeConfigDto config, Map<String, String> context) {
        try {
            Policy policy = policy(config, safe(context));
            Set<String> plain = new java.util.HashSet<>();
            if (policy.listPlainValueKeys instanceof List<?> keys) {
                keys.stream().filter(java.util.Objects::nonNull).map(Object::toString).map(String::trim)
                        .filter(k -> !k.isEmpty()).forEach(k -> plain.add(k.toUpperCase(Locale.ROOT)));
            }
            return new ExportPolicy(policy.exportNumericCells, policy.exportHeaderLabels, Set.copyOf(plain));
        } catch (RuntimeException e) {
            log.warn("Bỏ qua ACTION_POLICY của file xuất (dùng mặc định = hành vi cũ): {}", e.getMessage());
            return ExportPolicy.OFF;
        }
    }

    private static Map<String, String> safe(Map<String, String> context) {
        return context == null ? Map.of() : context;
    }
}
