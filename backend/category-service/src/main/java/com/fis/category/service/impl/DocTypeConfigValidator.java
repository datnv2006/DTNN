package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldRuleDto;
import com.fis.category.dto.DocTemplateFieldDto;
import com.fis.category.dto.DocTypeDto;
import com.fis.category.dto.DocTypeFieldDto;
import com.fis.category.dto.DocTypeFieldParamDto;
import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeGridParamDto;
import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.dto.DocTypeLookupDto;
import com.fis.category.dto.DocTypeLookupMapDto;
import com.fis.category.dto.DocTypeSectionDto;
import com.fis.core.helper.MessageHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.ValidationException;
import com.business.common.constants.DocContextKeys;
import com.business.common.repository.ApDomainRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Kiểm tra THAM CHIẾU CHÉO giữa các phần cấu hình của một chứng từ (cau-hinh-chung-tu.md §5 "Backend
 * phải kiểm thêm"). Các bảng {@code DOC_TYPE_*} không có FOREIGN KEY (thiết kế DB §8) nên đây là chốt
 * chặn duy nhất giữ cho cấu hình không trỏ vào khối/lưới/trường không tồn tại.
 *
 * <p>Chỉ kiểm phần request THỰC SỰ mang theo: danh sách {@code null} = "không gửi / giữ nguyên" nên bỏ
 * qua mọi luật cần danh sách đó, tránh báo sai khi so với dữ liệu chưa nạp.
 *
 * @author system
 * @since 2026-10-05
 */
@Component
@RequiredArgsConstructor
public class DocTypeConfigValidator {

    /** FIELD_KEY đặc biệt của dòng ánh xạ lookup mang điều kiện áp dụng (trùng config-engine {@code DocTypeLookupMap.APPLY_WHEN_KEY}). */
    private static final int LINK_TYPE_MAX_LENGTH = 30;
    private static final String LOOKUP_APPLY_WHEN_KEY = "$APPLY_WHEN";

    private static final String APPROVAL_METHODS = "approvalMethods";
    private static final String DEFAULT_APPROVAL_METHOD = "defaultApprovalMethod";
    private static final String ACCESS_SCOPE = "ACCESS_SCOPE";
    private static final String REQUIRE_ANY = "requireAny";
    private static final String CONTEXT_FOR = "contextFor";
    private static final String LIST_APPROVAL_STATUSES = "listApprovalStatuses";
    private static final String PREVIEW_FIELDS = "previewFields";
    /** Cờ đúng/sai của ACTION_POLICY (thiếu = tắt). BE đọc 5 khoá đầu và {@code exportNumericCells}, {@code exportHeaderLabels} (file xuất danh sách); phần còn lại chỉ FE dùng. */
    private static final List<String> ACTION_POLICY_FLAGS = List.of("editRejected", "cancelPending", "readOnlyRecord",
            "externalStaysPending", "listDateFilterByDay", "pinExempt", "serialDownload", "headerKindInTemplate",
            "bulkDelete", "statusTabs", "qtyUnitByCategory", "hideFirstSectionTitle", "gridSourceSuggest",
            "hideUntilTurn", "listFilterPlaceholders", "listSelectedDeleteText", "exportFileWithoutDate",
            "listStatusFromAppStatus", "deleteInEdit", "nextStep", "exportNumericCells", "exportHeaderLabels",
            "clearHiddenOnSave", "externalDocNo", "viewLocationPath");
    private static final String ABSTRACT_MAX_CHARS = "abstractMaxChars";
    private static final String DERIVED_REF_DOC_TYPES = "derivedRefDocTypes";
    private static final String EMPTY_GRID_MESSAGES = "emptyGridMessages";
    private static final String LIST_FIELD_ALIAS = "listFieldAlias";
    private static final String EMPTY_GRID_MESSAGES_VIEW = "emptyGridMessagesView";
    private static final String EMPTY_GRID_MESSAGES_NO_DATA = "emptyGridMessagesNoData";
    private static final String PREVIEW_BUTTON_LABEL = "previewButtonLabel";
    private static final String CLOSE_BUTTON_LABEL = "closeButtonLabel";
    private static final String LIST_PLAIN_VALUE_KEYS = "listPlainValueKeys";
    private static final String CLEAR_ROWS_ON_CHANGE = "clearRowsOnChange";
    private static final String GRID_TOTAL_LABELS = "gridTotalLabels";
    private static final String TOOLBAR_ORDER = "toolbarOrder";
    /** Nút ở thanh công cụ màn Xem mà {@code toolbarOrder} được sắp (khớp FE {@code TOOLBAR_BUTTONS}). */
    private static final Set<String> TOOLBAR_BUTTONS = Set.of("delete", "preview", "submit", "edit");
    /**
     * Whitelist khoá ACTION_POLICY. <b>Ràng buộc:</b> thêm khoá mới (kể cả khoá chỉ-FE) phải cập nhật CẢ nơi này lẫn
     * {@code @JsonIgnoreProperties} của {@code Policy} ở config-engine ({@code DocTypePolicyServiceImpl}) nếu BE không đọc khoá đó.
     */
    private static final Set<String> ACTION_POLICY_NAMES = Stream.concat(ACTION_POLICY_FLAGS.stream(),
            Stream.of(PREVIEW_FIELDS, LIST_APPROVAL_STATUSES, APPROVAL_METHODS, DEFAULT_APPROVAL_METHOD,
                    ABSTRACT_MAX_CHARS, DERIVED_REF_DOC_TYPES, EMPTY_GRID_MESSAGES, LIST_FIELD_ALIAS,
                    EMPTY_GRID_MESSAGES_VIEW, EMPTY_GRID_MESSAGES_NO_DATA, PREVIEW_BUTTON_LABEL, CLOSE_BUTTON_LABEL, LIST_PLAIN_VALUE_KEYS, CLEAR_ROWS_ON_CHANGE,
                    GRID_TOTAL_LABELS, TOOLBAR_ORDER)).collect(Collectors.toUnmodifiableSet());
    /** Tên nguồn dữ liệu (readSource/writeSource/contextSource). */
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z]\\w{0,59}");
    private static final Pattern PREVIEW_FIELD_KEY = Pattern.compile("[A-Z][A-Z0-9_]{0,59}");

    /** DOC_TYPE_GRID.SORT_ORDER là NUMBER(4). */
    private static final int MAX_GRID_POSITION = 9999;

    private final MessageHelper messageHelper;
    private final ObjectMapper mapper;
    private final ApDomainRepository domains;

    public void validate(DocTypeDto dto) {
        if (dto == null) {
            return;
        }

        // Omitted grids mean "keep existing"; an explicitly empty list must still be validated.
        boolean gridsProvided = dto.getGrids() != null;
        Set<String> gridKeys = gridKeys(dto.getGrids());
        if (gridsProvided) {
            validateSectionGrids(dto.getSections(), gridKeys);
            validateGridSections(dto.getGrids(), dto.getSections());
        }
        validateFieldSections(dto.getFields(), dto.getSections());
        validateFieldLinkTypes(dto.getFields());
        validatePolicyRules(dto);
        validateFieldReferences(dto);
        if (gridsProvided) {
            validateTemplateGrids(dto.getTemplateFields(), gridKeys);
        }
        validateListColsHaveDefault(dto.getListCols());
    }

    private void validatePolicyRules(DocTypeDto dto) {
        if (dto.getRules() == null) return;
        Set<String> own = dto.getFields() == null || dto.getGrids() == null ? null
                : collectFieldKeys(dto.getFields(), dto.getGrids());
        for (DocFieldRuleDto rule : dto.getRules()) {
            if (isPolicyRule(rule)) validatePolicyRule(dto, rule, own);
            else if (isJsonObjectRule(rule)) validateJsonObjectParam(rule);
            if (rule != null && ("ACTION_POLICY".equalsIgnoreCase(rule.getRuleKind())
                    || "QUALITY_POLICY".equalsIgnoreCase(rule.getRuleKind()))) {
                validateApplyWhen(rule);
            }
        }
    }

    private static final Pattern APPLY_WHEN_BARE = Pattern.compile("[A-Za-z0-9_\\s(),=!<>.]*");
    private static final Pattern APPLY_WHEN_TAIL_OPERATOR = Pattern.compile("(?is).*(\\b(AND|OR|NOT|IN|LIKE)|[=!<>(,])\\s*");
    private static final Pattern APPLY_WHEN_HEAD_OPERATOR = Pattern.compile("(?is)\\s*(?:(?:AND|OR|IN|LIKE)\\b|[=!<>),]).*");

    /**
     * Kiểm tối thiểu cú pháp {@code APPLY_WHEN} của luật ACTION_POLICY / QUALITY_POLICY (bộ phân tích đầy đủ nằm ở
     * config-engine): chuỗi nháy đơn đóng đủ, ngoặc cân bằng, không bắt đầu / kết thúc bằng toán tử, chỉ ký tự hợp lệ
     * ngoài chuỗi. Gõ sai ⇒ báo lúc lưu, vì lúc chạy biểu thức hỏng = luật KHÔNG áp dụng.
     */
    private void validateApplyWhen(DocFieldRuleDto rule) {
        String when = rule.getApplyWhen();
        if (when == null || when.isBlank()) return;
        String bare = when.replaceAll("'(?:[^']++|'')*+'", "''");
        String outside = bare.replace("''", "");
        boolean ok = outside.indexOf('\'') < 0; // còn nháy lẻ = chuỗi chưa đóng
        int depth = 0;
        for (char c : outside.toCharArray()) {
            if (c == '(') depth++;
            if (c == ')' && --depth < 0) ok = false;
        }
        // chỉ có = != <> (evaluator không có == < > <= >= và dấu ! đơn lẻ)
        String withoutOperators = outside.replace("<>", " ").replace("!=", " ").replace("=", " ");
        ok = ok && depth == 0 && APPLY_WHEN_BARE.matcher(outside).matches() && !outside.contains("==")
                && withoutOperators.indexOf('<') < 0 && withoutOperators.indexOf('>') < 0 && withoutOperators.indexOf('!') < 0
                && !APPLY_WHEN_TAIL_OPERATOR.matcher(when.stripTrailing()).matches()
                && !APPLY_WHEN_HEAD_OPERATOR.matcher(when).matches() && when.length() <= 500;
        if (!ok) throw fail("docType.config.validation.applyWhenInvalid", rule.getFieldKey(), rule.getRuleKind());
    }

    private static boolean isPolicyRule(DocFieldRuleDto rule) {
        return rule != null && (ACCESS_SCOPE.equalsIgnoreCase(rule.getRuleKind())
                || "ACTION_POLICY".equalsIgnoreCase(rule.getRuleKind()));
    }

    /** QUALITY_POLICY / SIGNER_ROLE: tham số là một đối tượng JSON; config-engine đọc nó mỗi lần dựng form / chọn người ký. */
    private static boolean isJsonObjectRule(DocFieldRuleDto rule) {
        return rule != null && ("QUALITY_POLICY".equalsIgnoreCase(rule.getRuleKind())
                || "SIGNER_ROLE".equalsIgnoreCase(rule.getRuleKind()));
    }

    /** Chỉ kiểm hình dạng (JSON đối tượng); nghĩa từng khoá do nơi dùng kiểm. Hỏng ⇒ báo lúc lưu thay vì lúc mở chứng từ. */
    private void validateJsonObjectParam(DocFieldRuleDto rule) {
        try {
            JsonNode json = mapper.readTree(rule.getRuleParam());
            if (json == null || !json.isObject()) throw new IllegalArgumentException();
        } catch (Exception ex) {
            throw fail("docType.config.validation.policyInvalid", rule.getFieldKey(), rule.getRuleKind());
        }
    }

    private void validatePolicyRule(DocTypeDto dto, DocFieldRuleDto rule, Set<String> own) {
        try {
            JsonNode json = mapper.readTree(rule.getRuleParam());
            if (json == null || !json.isObject()) throw new IllegalArgumentException();
            if (ACCESS_SCOPE.equalsIgnoreCase(rule.getRuleKind())) {
                validateAccessScope(json, own);
            } else {
                validateActionPolicy(json, dto.getFields());
            }
        } catch (NoInternalSignMethod ex) {
            throw fail("docType.config.validation.noInternalApprovalMethod");
        } catch (Exception ex) {
            throw fail("docType.config.validation.policyInvalid", rule.getFieldKey(), rule.getRuleKind());
        }
    }

    private static void validateAccessScope(JsonNode json, Set<String> own) {
        for (String name : List.of("readSource", "writeSource")) {
            if (!isIdentifier(json.path(name))) throw new IllegalArgumentException();
        }
        if (json.has(REQUIRE_ANY)) {
            JsonNode requireAny = json.get(REQUIRE_ANY);
            if (!requireAny.isArray()) throw new IllegalArgumentException();
            requireOwnKeys(requireAny, own);
        }
        if (json.has(CONTEXT_FOR)) {
            JsonNode contextFor = json.get(CONTEXT_FOR);
            if (!contextFor.isArray()) throw new IllegalArgumentException();
            if (!contextFor.isEmpty() && !isIdentifier(json.path("contextSource"))) throw new IllegalArgumentException();
            requireOwnKeys(contextFor, own);
        }
    }

    private static boolean isIdentifier(JsonNode node) {
        return node.isTextual() && IDENTIFIER.matcher(node.asText()).matches();
    }

    /** Mỗi phần tử phải là chuỗi; có danh sách khoá của chứng từ ({@code own != null}) thì phải thuộc danh sách đó. */
    private static void requireOwnKeys(JsonNode fields, Set<String> own) {
        for (JsonNode field : fields) {
            if (!field.isTextual() || own != null && !own.contains(key(field.asText())))
                throw new IllegalArgumentException();
        }
    }

    private static void validateActionPolicy(JsonNode json, List<DocTypeFieldDto> fields) {
        if (json.isEmpty()) throw new IllegalArgumentException();
        for (var iterator = json.fieldNames(); iterator.hasNext(); )
            if (!ACTION_POLICY_NAMES.contains(iterator.next())) throw new IllegalArgumentException();
        for (String flag : ACTION_POLICY_FLAGS)
            if (json.has(flag) && !json.get(flag).isBoolean()) throw new IllegalArgumentException();
        validateExtendedKeys(json);
        validateApprovalMethods(json);
        validateListApprovalStatuses(json);
        validatePreviewFields(json, fields);
    }

    /**
     * {@code previewButtonLabel}, {@code closeButtonLabel}: chuỗi không rỗng; {@code listPlainValueKeys}: mảng FIELD_KEY không rỗng; {@code emptyGridMessagesView}
     * và {@code emptyGridMessagesNoData} cùng dạng {@code emptyGridMessages}; {@code abstractMaxChars}: số nguyên dương; {@code derivedRefDocTypes}: {FIELD_KEY: [mã loại chứng từ…]} không rỗng;
     * {@code emptyGridMessages}: {GRID_KEY: câu thông báo} không rỗng; {@code listFieldAlias}: {FIELD_KEY: FIELD_KEY} không rỗng;
     * {@code clearRowsOnChange}: {FIELD_KEY: [GRID_KEY…]} không rỗng, mỗi mảng không rỗng, không trùng.
     * {@code gridTotalLabels}: {GRID_KEY: nhãn dòng tổng} cùng dạng {@code emptyGridMessages}; {@code toolbarOrder}: mảng tên nút ({@link #TOOLBAR_BUTTONS}) không rỗng, không trùng.
     */
    private static void validateExtendedKeys(JsonNode json) {
        validateAbstractMaxChars(json);
        validateDerivedRefDocTypes(json);
        validateListFieldAlias(json);
        validateEmptyGridMessages(json);
        validateButtonLabels(json);
        validateClearRowsOnChange(json);
        validateToolbarOrder(json);
        validateListPlainValueKeys(json);
    }

    private static void validateAbstractMaxChars(JsonNode json) {
        if (json.has(ABSTRACT_MAX_CHARS) && !(json.get(ABSTRACT_MAX_CHARS).isInt() && json.get(ABSTRACT_MAX_CHARS).asInt() > 0))
            throw new IllegalArgumentException();
    }

    private static void validateDerivedRefDocTypes(JsonNode json) {
        if (json.has(DERIVED_REF_DOC_TYPES)) {
            JsonNode map = json.get(DERIVED_REF_DOC_TYPES);
            if (!map.isObject() || map.isEmpty()) throw new IllegalArgumentException();
            for (var entry : map.properties()) validateDerivedRefEntry(entry.getKey(), entry.getValue());
        }
    }

    private static void validateDerivedRefEntry(String fieldKey, JsonNode codes) {
        if (!PREVIEW_FIELD_KEY.matcher(fieldKey).matches() || !codes.isArray() || codes.isEmpty())
            throw new IllegalArgumentException();
        for (JsonNode code : codes)
            if (!code.isTextual() || code.asText().isBlank()) throw new IllegalArgumentException();
    }

    private static void validateListFieldAlias(JsonNode json) {
        if (json.has(LIST_FIELD_ALIAS)) {
            JsonNode map = json.get(LIST_FIELD_ALIAS);
            if (!map.isObject() || map.isEmpty()) throw new IllegalArgumentException();
            for (var entry : map.properties())
                if (!PREVIEW_FIELD_KEY.matcher(entry.getKey()).matches() || !entry.getValue().isTextual()
                        || !PREVIEW_FIELD_KEY.matcher(entry.getValue().asText()).matches()) throw new IllegalArgumentException();
        }
    }

    private static void validateEmptyGridMessages(JsonNode json) {
        for (String name : List.of(EMPTY_GRID_MESSAGES, EMPTY_GRID_MESSAGES_VIEW, EMPTY_GRID_MESSAGES_NO_DATA, GRID_TOTAL_LABELS)) {
            if (!json.has(name)) continue;
            JsonNode map = json.get(name);
            if (!map.isObject() || map.isEmpty()) throw new IllegalArgumentException();
            for (var entry : map.properties())
                if (!PREVIEW_FIELD_KEY.matcher(entry.getKey()).matches() || !entry.getValue().isTextual()
                        || entry.getValue().asText().isBlank()) throw new IllegalArgumentException();
        }
    }

    private static void validateButtonLabels(JsonNode json) {
        for (String name : List.of(PREVIEW_BUTTON_LABEL, CLOSE_BUTTON_LABEL))
            if (json.has(name) && (!json.get(name).isTextual() || json.get(name).asText().isBlank()))
                throw new IllegalArgumentException();
    }

    private static void validateListPlainValueKeys(JsonNode json) {
        if (json.has(LIST_PLAIN_VALUE_KEYS)) {
            JsonNode keys = json.get(LIST_PLAIN_VALUE_KEYS);
            if (!keys.isArray() || keys.isEmpty()) throw new IllegalArgumentException();
            for (JsonNode key : keys)
                if (!key.isTextual() || !PREVIEW_FIELD_KEY.matcher(key.asText()).matches()) throw new IllegalArgumentException();
        }
    }

    /** {@code toolbarOrder}: mảng tên nút thuộc {@link #TOOLBAR_BUTTONS}, không rỗng, không trùng. */
    private static void validateToolbarOrder(JsonNode json) {
        if (!json.has(TOOLBAR_ORDER)) return;
        JsonNode order = json.get(TOOLBAR_ORDER);
        if (!order.isArray() || order.isEmpty()) throw new IllegalArgumentException();
        Set<String> seen = new HashSet<>();
        for (JsonNode button : order)
            if (!button.isTextual() || !TOOLBAR_BUTTONS.contains(button.asText()) || !seen.add(button.asText()))
                throw new IllegalArgumentException();
    }

    private static void validateClearRowsOnChange(JsonNode json) {
        if (!json.has(CLEAR_ROWS_ON_CHANGE)) return;
        JsonNode map = json.get(CLEAR_ROWS_ON_CHANGE);
        if (!map.isObject() || map.isEmpty()) throw new IllegalArgumentException();
        for (var entry : map.properties()) {
            JsonNode grids = entry.getValue();
            if (!PREVIEW_FIELD_KEY.matcher(entry.getKey()).matches() || !grids.isArray() || grids.isEmpty())
                throw new IllegalArgumentException();
            Set<String> seen = new HashSet<>();
            for (JsonNode grid : grids)
                if (!grid.isTextual() || !PREVIEW_FIELD_KEY.matcher(grid.asText()).matches() || !seen.add(grid.asText()))
                    throw new IllegalArgumentException();
        }
    }

    private static void validateListApprovalStatuses(JsonNode json) {
        if (!json.has(LIST_APPROVAL_STATUSES)) return;
        JsonNode states = json.get(LIST_APPROVAL_STATUSES);
        if (!states.isArray() || states.isEmpty()) throw new IllegalArgumentException();
        Set<String> seen = new HashSet<>();
        Set<String> valid = Set.of("DuThao", "ChoDuyet", "DaDuyet", "TuChoi", "DaHuy");
        for (JsonNode state : states) {
            if (!state.isTextual() || !valid.contains(state.asText()) || !seen.add(state.asText()))
                throw new IllegalArgumentException();
        }
    }

    private static void validatePreviewFields(JsonNode json, List<DocTypeFieldDto> fields) {
        if (!json.has(PREVIEW_FIELDS)) return;
        if (!json.get(PREVIEW_FIELDS).isArray()) throw new IllegalArgumentException();
        Set<String> headerKeys = fields == null ? null : new HashSet<>();
        if (headerKeys != null) fields.forEach(field -> addKey(headerKeys, field == null ? null : field.getFieldKey()));
        Set<String> seen = new HashSet<>();
        for (JsonNode field : json.get(PREVIEW_FIELDS)) {
            if (!field.isTextual() || !PREVIEW_FIELD_KEY.matcher(field.asText()).matches()
                    || !seen.add(field.asText())
                    || headerKeys != null && !headerKeys.contains(field.asText()))
                throw new IllegalArgumentException();
        }
    }

    /**
     * {@code approvalMethods}: mảng KHÔNG rỗng, không trùng, mỗi phần tử thuộc SIM/USB/REMOTE/EXTERNAL;
     * {@code defaultApprovalMethod}: chuỗi thuộc chính danh sách đó và chỉ hợp lệ khi có {@code approvalMethods}.
     */
    private static void validateApprovalMethods(JsonNode json) {
        Set<String> allowed = Set.of("SIM", "USB", "REMOTE", "EXTERNAL");
        if (!json.has(APPROVAL_METHODS)) {
            if (json.has(DEFAULT_APPROVAL_METHOD)) throw new IllegalArgumentException();
            return;
        }
        JsonNode methods = json.get(APPROVAL_METHODS);
        if (!methods.isArray() || methods.isEmpty()) throw new IllegalArgumentException();
        Set<String> seen = new HashSet<>();
        for (JsonNode method : methods) {
            if (!method.isTextual() || !allowed.contains(method.asText()) || !seen.add(method.asText()))
                throw new IllegalArgumentException();
        }
        // Phải còn ít nhất 1 hình thức ký NỘI BỘ dùng được (SIM/REMOTE; USB chưa có bản cài đặt) hoặc đúng ["EXTERNAL"] —
        // nếu không, loại chứng từ không có đường ký trong hệ thống (kẹt Chờ duyệt ở loại "ngoài + ký tiếp trong").
        if (!seen.contains("SIM") && !seen.contains("REMOTE") && !(seen.size() == 1 && seen.contains("EXTERNAL")))
            throw new NoInternalSignMethod();
        if (json.has(DEFAULT_APPROVAL_METHOD)
                && (!json.get(DEFAULT_APPROVAL_METHOD).isTextual() || !seen.contains(json.get(DEFAULT_APPROVAL_METHOD).asText())))
            throw new IllegalArgumentException();
    }

    /** Cấu hình approvalMethods không còn hình thức ký nội bộ khả dụng — thông báo riêng, không phải "cấu hình sai chung". */
    private static final class NoInternalSignMethod extends IllegalArgumentException { }

    /** Khối kiểu GRID phải trỏ vào một lưới có thật của chính chứng từ. */
    private void validateSectionGrids(List<DocTypeSectionDto> sections, Set<String> gridKeys) {
        if (sections == null) {
            return;
        }
        for (DocTypeSectionDto section : sections) {
            if (section == null || !"GRID".equalsIgnoreCase(section.getKind())) {
                continue;
            }
            String gridKey = key(section.getGridKey());
            if (gridKey == null || !gridKeys.contains(gridKey)) {
                throw fail("docType.config.validation.sectionGridNotFound", section.getSectionCode(), section.getGridKey());
            }
        }
    }

    /**
     * Lưới gắn khối ({@code DOC_TYPE_GRID.SECTION_CODE}, 29/10) phải trỏ vào khối có thật; {@code GROUP_BY_FIELD} phải là
     * một cột của chính lưới đó. Không gửi danh sách khối = giữ khối cũ, bỏ qua kiểm khối.
     */
    private void validateGridSections(List<DocTypeGridDto> grids, List<DocTypeSectionDto> sections) {
        Set<String> sectionCodes = sections == null ? null : sectionCodes(sections);
        for (DocTypeGridDto grid : grids) {
            if (grid == null) {
                continue;
            }
            String section = key(grid.getSectionCode());
            if (section != null && sectionCodes != null && !sectionCodes.contains(section)) {
                throw fail("docType.config.validation.gridSectionNotFound", grid.getGridKey(), grid.getSectionCode());
            }
            if (grid.getSortOrder() != null && (grid.getSortOrder() < 0 || grid.getSortOrder() > MAX_GRID_POSITION)) {
                throw fail("docType.config.validation.gridPositionOutOfRange", grid.getGridKey(), grid.getSortOrder());
            }
            String groupBy = key(grid.getGroupByField());
            if (groupBy != null && (grid.getCols() == null
                    || grid.getCols().stream().map(DocTypeConfigValidator::key).noneMatch(groupBy::equals))) {
                throw fail("docType.config.validation.gridGroupByNotColumn", grid.getGridKey(), grid.getGroupByField());
            }
        }
    }

    /**
     * {@code SECTION_CODE} của trường phải là một khối có thật. Để trống = đổ thẳng vào form. Từ 29/10 khối trộn trường +
     * lưới nên khối đang chứa lưới vẫn nhận trường.
     */
    private void validateFieldSections(List<DocTypeFieldDto> fields, List<DocTypeSectionDto> sections) {
        if (fields == null || sections == null) {
            return;
        }
        Set<String> codes = sectionCodes(sections);
        for (DocTypeFieldDto field : fields) {
            String code = field == null ? null : key(field.getSectionCode());
            if (code != null && !codes.contains(code)) {
                throw fail("docType.config.validation.fieldSectionNotFound", field.getFieldKey(), field.getSectionCode());
            }
        }
    }

    /**
     * {@code linkType} của ô vùng đầu: rỗng, {@code NONE}, hoặc CODE đang hiệu lực của AP_DOMAIN {@code LINK_TYPE} dài tối đa
     * {@value #LINK_TYPE_MAX_LENGTH} ký tự (bằng độ dài {@code DOC_CROSS_REF.LINK_TYPE}, engine bỏ vai dài hơn nên không cho lưu).
     * {@code dto.fields} chỉ là các ô vùng đầu (cột lưới chỉ khai khoá trong {@code grids[].cols}) nên không xét "trùng khoá cột lưới".
     */
    private void validateFieldLinkTypes(List<DocTypeFieldDto> fields) {
        if (fields == null) {
            return;
        }
        Set<String> roles = null;
        for (DocTypeFieldDto field : fields) {
            String linkType = field == null || field.getLinkType() == null ? null : field.getLinkType().trim();
            if (linkType == null || linkType.isEmpty() || "NONE".equals(linkType)) {
                continue;
            }
            if (roles == null) {
                roles = activeLinkTypeCodes();
            }
            if (linkType.length() > LINK_TYPE_MAX_LENGTH || !roles.contains(linkType)) {
                throw fail("docType.config.validation.linkTypeInvalid", field.getFieldKey(), linkType);
            }
        }
    }

    private Set<String> activeLinkTypeCodes() {
        Set<String> codes = new HashSet<>();
        for (var d : domains.findByTypeActive("LINK_TYPE")) {
            codes.add(d.getCode());
        }
        return codes;
    }

    private static Set<String> sectionCodes(List<DocTypeSectionDto> sections) {
        Set<String> codes = new HashSet<>();
        sections.stream().filter(Objects::nonNull).forEach(s -> addKey(codes, s.getSectionCode()));
        return codes;
    }

    /**
     * {@code DEPENDS_ON}, {@code FROM_FIELD_KEY} (trường + lưới), {@code COMPARE_FIELD},
     * {@code TRIGGER_FIELD}, {@code DOC_TYPE_LOOKUP_MAP.FIELD_KEY} phải là khoá chứng từ CÓ — nếu không,
     * dữ liệu ghi/đọc vào hư không mà không báo gì. Riêng {@code DEPENDS_ON} và {@code FROM_FIELD_KEY} (nơi ĐỌC giá trị
     * làm tham số nguồn) được trỏ thêm khoá ngữ cảnh runtime cấp ({@link DocContextKeys}); các tham chiếu còn lại
     * GHI/so vào ô của form nên vẫn phải là khoá chứng từ có.
     */
    private void validateFieldReferences(DocTypeDto dto) {
        List<DocTypeFieldDto> fields = dto.getFields();
        List<DocTypeGridDto> grids = dto.getGrids();
        if (fields == null || grids == null) {
            return;
        }

        Set<String> own = collectFieldKeys(fields, grids);
        validateFieldParams(fields, own);
        validateGridParams(grids, own);
        validateRuleReferences(dto.getRules(), own);
        validateLookupReferences(dto.getLookups(), own);
    }

    private Set<String> collectFieldKeys(List<DocTypeFieldDto> fields, List<DocTypeGridDto> grids) {
        Set<String> own = new HashSet<>();
        for (DocTypeFieldDto field : fields) {
            addKey(own, field == null ? null : field.getFieldKey());
        }
        for (DocTypeGridDto grid : grids) {
            if (grid != null && grid.getCols() != null) {
                grid.getCols().forEach(col -> addKey(own, col));
            }
        }

        return own;
    }

    private void validateFieldParams(List<DocTypeFieldDto> fields, Set<String> own) {
        for (DocTypeFieldDto field : fields) {
            if (field == null) {
                continue;
            }
            validateDependsOn(own, field.getFieldKey(), field.getDependsOn());
            if (field.getParams() != null) {
                for (DocTypeFieldParamDto param : field.getParams()) {
                    requireParamSource(own, field.getFieldKey(), param == null ? null : param.getFromFieldKey());
                }
            }
        }
    }

    private void validateGridParams(List<DocTypeGridDto> grids, Set<String> own) {
        for (DocTypeGridDto grid : grids) {
            if (grid == null || grid.getParams() == null) {
                continue;
            }
            for (DocTypeGridParamDto param : grid.getParams()) {
                requireParamSource(own, grid.getGridKey(), param == null ? null : param.getFromFieldKey());
            }
        }
    }

    private void validateRuleReferences(List<DocFieldRuleDto> rules, Set<String> own) {
        if (rules == null) {
            return;
        }
        for (DocFieldRuleDto rule : rules) {
            if (rule != null && "COMPARE".equalsIgnoreCase(rule.getRuleKind())) {
                requireOwn(own, "COMPARE_FIELD", rule.getFieldKey(), rule.getCompareField());
            }
        }
    }

    private void validateLookupReferences(List<DocTypeLookupDto> lookups, Set<String> own) {
        if (lookups == null) {
            return;
        }
        for (DocTypeLookupDto lookup : lookups) {
            if (lookup == null) {
                continue;
            }
            requireOwn(own, "TRIGGER_FIELD", lookup.getEndpointCode(), lookup.getTriggerField());
            validateLookupMap(lookup, own);
        }
    }

    private void validateLookupMap(DocTypeLookupDto lookup, Set<String> own) {
        if (lookup.getMap() == null) {
            return;
        }
        for (DocTypeLookupMapDto map : lookup.getMap()) {
            // Dòng FIELD_KEY đặc biệt mang điều kiện áp dụng của lookup (config-engine DocTypeLookupMap.APPLY_WHEN_KEY)
            // — không phải ô trên form nên không kiểm tồn tại
            if (map != null && LOOKUP_APPLY_WHEN_KEY.equals(map.getFieldKey())) {
                continue;
            }
            requireOwn(own, "MAP.FIELD_KEY", lookup.getTriggerField(), map == null ? null : map.getFieldKey());
        }
    }

    /**
     * Dòng ánh xạ mẫu in có vùng lặp phải trỏ vào lưới có thật. Một mẫu được lặp nhiều lưới:
     * {@code DocxTemplateFiller} nhân dòng từng bảng theo lưới có placeholder trong dòng mẫu của bảng đó.
     */
    private void validateTemplateGrids(List<DocTemplateFieldDto> templateFields, Set<String> gridKeys) {
        if (templateFields == null) {
            return;
        }
        for (DocTemplateFieldDto row : templateFields) {
            String gridKey = row == null ? null : key(row.getGridKey());
            if (gridKey != null && !gridKeys.contains(gridKey)) {
                throw fail("docType.config.validation.templateGridNotFound", row.getPlaceholder(), row.getGridKey());
            }
        }
    }

    /** Có cột danh sách thì phải còn ít nhất một cột hiện mặc định, không thì lưới danh sách trắng. */
    private void validateListColsHaveDefault(List<DocTypeListColDto> listCols) {
        if (listCols == null) {
            return;
        }
        List<DocTypeListColDto> real = listCols.stream()
                .filter(c -> c != null && key(c.getFieldKey()) != null)
                .toList();
        if (real.isEmpty()) {
            return; // chưa khai cột nào → lưới dùng cột tối thiểu (§4.9)
        }
        // IS_DEFAULT trống được hiểu là 1 (xem DocTypeListColSync).
        boolean anyDefault = real.stream().anyMatch(c -> c.getIsDefault() == null || c.getIsDefault() != 0);
        if (!anyDefault) {
            throw fail("docType.config.validation.listColNoDefault");
        }
    }

    // ---- helpers ------------------------------------------------------------------------------

    private void validateDependsOn(Set<String> own, String owner, String dependsOn) {
        if (dependsOn == null) {
            return;
        }
        for (String parent : dependsOn.split(",")) {
            String ref = key(parent);
            if (ref != null && !isDependencyReference(own, ref)) {
                throw fail("docType.config.validation.fieldRefNotFound", "DEPENDS_ON", owner, parent.trim());
            }
        }
    }

    /** Dùng chung khi kiểm request và giữ dependency của cột lưới đã lưu. */
    static boolean isDependencyReference(Set<String> own, String reference) {
        String ref = key(reference);
        if (ref != null && ref.endsWith("?")) ref = ref.substring(0, ref.length() - 1);
        return ref != null && (own.contains(ref) || DocContextKeys.contains(ref));
    }

    /** {@code FROM_FIELD_KEY}: ô của chứng từ hoặc khoá ngữ cảnh runtime cấp — cùng tập {@code DEPENDS_ON} nhận. */
    private void requireParamSource(Set<String> own, String owner, String reference) {
        String ref = key(reference);
        if (ref != null && !own.contains(ref) && !DocContextKeys.contains(ref)) {
            throw fail("docType.config.validation.fieldRefNotFound", "FROM_FIELD_KEY", owner, reference);
        }
    }

    private void requireOwn(Set<String> own, String what, String owner, String reference) {
        String ref = key(reference);
        if (ref != null && !own.contains(ref)) {
            throw fail("docType.config.validation.fieldRefNotFound", what, owner, reference);
        }
    }

    private static Set<String> gridKeys(List<DocTypeGridDto> grids) {
        if (grids == null) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        grids.stream().filter(Objects::nonNull).forEach(g -> addKey(keys, g.getGridKey()));
        return keys;
    }

    private static void addKey(Set<String> target, String value) {
        String k = key(value);
        if (k != null) {
            target.add(k);
        }
    }

    private static String key(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    private ValidationException fail(String messageKey, Object... args) {
        String message = args.length == 0
                ? messageHelper.getMessage(messageKey)
                : messageHelper.getMessage(messageKey, args);
        return new ValidationException(message);
    }
}
