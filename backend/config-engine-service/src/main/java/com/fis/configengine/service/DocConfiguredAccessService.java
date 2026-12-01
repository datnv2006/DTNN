package com.fis.configengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.configengine.service.approval.DocAssignedSignerAccess;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/** Executes ACCESS_SCOPE field rules. Field names, read/write sources and parent relations come from configuration. */
@Service
@RequiredArgsConstructor
public class DocConfiguredAccessService {
    public static final String RULE_KIND = "ACCESS_SCOPE";
    private final DocTypeConfigService configs;
    private final DocFieldKeyRepository keys;
    private final DocFieldOptionService options;
    private final ObjectMapper mapper;
    private final MessageHelper messages;

    public record Policy(String readSource, String writeSource, List<String> contextFor, String contextSource,
                         List<String> requireAny) { }
    private record Rule(String field, String grid, String when, Policy policy) { }

    public static Map<String, String> context(DocHeaderDto header, Map<String, String> attrs) {
        return DocFieldExpressionEvaluator.buildContext(header, attrs, header.getDirection(), header.getDocHeaderId() != null);
    }

    public static Map<String, String> context(DocHeader header, Map<String, String> attrs) {
        Map<String, String> result = new HashMap<>(attrs == null ? Map.of() : attrs);
        // DIRECTION / PROCESS_KEY là khoá hệ thống (APPLY_WHEN của policy): bản trong attrs (client có thể ghi) không được dùng
        // không phân biệt hoa/thường: evaluator tra khoá không phân biệt hoa thường nên "process_key" cũng là khoá hệ thống
        result.keySet().removeIf(k -> "DIRECTION".equalsIgnoreCase(k) || "PROCESS_KEY".equalsIgnoreCase(k));
        if (header != null) {
            put(result, "DIRECTION", header.getDirection());
            put(result, "METHOD", header.getMethod());
            put(result, "DOC_NO", header.getDocNo());
            put(result, "PROCESS_KEY", header.getProcessKey()); // APPLY_WHEN của ACTION_POLICY theo quy trình duyệt
        }
        return result;
    }

    public Map<String, List<Map<String, String>>> visibleGrids(String code, Map<String, String> context,
                                                               Map<String, List<Map<String, String>>> grids) {
        if (DocAssignedSignerAccess.readGranted()) {
            return grids; // người được giao bước ký xem đủ dòng của chứng từ mình ký
        }
        return session(code).visible(context, grids);
    }

    public void validateCreate(String code, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        Session scope = session(code);
        scope.requireHeader(attrs, true);
        if (grids != null) grids.forEach((grid, rows) -> {
            for (var row : rows == null ? List.<Map<String, String>>of() : rows)
                if (!scope.allows(grid, attrs, row, true)) throw denied();
        });
    }

    public void requireRecord(String code, Map<String, String> attrs,
                              Map<String, List<Map<String, String>>> grids, boolean write) {
        if (!write && DocAssignedSignerAccess.readGranted()) {
            return; // người được giao bước ký đang mở của chính chứng từ này (DocAssignedSignerAccess)
        }
        Session scope = session(code);
        scope.requireHeader(attrs, write);
        boolean scoped = false;
        boolean allowed = false;
        if (grids != null) for (var grid : grids.entrySet()) {
            if (scope.rules.stream().noneMatch(r -> Objects.equals(r.grid, grid.getKey()))) continue;
            for (var row : grid.getValue() == null ? List.<Map<String, String>>of() : grid.getValue()) {
                scoped = true;
                allowed |= scope.allows(grid.getKey(), attrs, row, write);
            }
        }
        if (scoped && !allowed) throw denied();
    }

    public void validateHeader(String code, Map<String, String> attrs) {
        session(code).requireHeader(attrs, true);
    }

    /** A whole record cannot be deleted if any configured row is outside write scope. */
    public void validateDelete(String code, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        validateCreate(code, attrs, grids);
    }

    public Map<String, List<Map<String, String>>> mergeForUpdate(String code, Map<String, String> attrs,
            Map<String, List<Map<String, String>>> stored, Map<String, List<Map<String, String>>> submitted) {
        if (submitted == null) return null;
        Session scope = session(code);
        Map<String, List<Map<String, String>>> result = new LinkedHashMap<>();
        submitted.forEach((grid, incoming) -> {
            List<Map<String, String>> old = stored == null ? List.of() : stored.getOrDefault(grid, List.of());
            result.put(grid, mergeGrid(scope, grid, attrs, old, incoming));
        });
        return result;
    }

    private List<Map<String, String>> mergeGrid(Session scope, String grid, Map<String, String> attrs,
                                                List<Map<String, String>> old, List<Map<String, String>> incoming) {
        List<Map<String, String>> protectedRows = new ArrayList<>(old.stream()
                .filter(row -> !scope.allows(grid, attrs, row, true)).toList());
        List<Map<String, String>> editable = new ArrayList<>();
        for (var row : incoming == null ? List.<Map<String, String>>of() : incoming) {
            if (scope.allows(grid, attrs, row, true)) editable.add(row);
            else if (!scope.allows(grid, attrs, row, false) || !protectedRows.remove(row)) throw denied();
        }
        Iterator<Map<String, String>> replacements = editable.iterator();
        List<Map<String, String>> merged = new ArrayList<>();
        for (var row : old) {
            if (!scope.allows(grid, attrs, row, true)) merged.add(row);
            else if (replacements.hasNext()) merged.add(replacements.next());
        }
        replacements.forEachRemaining(merged::add);
        return merged;
    }

    private Session session(String code) {
        List<Rule> rules = new ArrayList<>();
        var config = configs.fetch(code);
        for (DocFieldRuleConfigDto rule : config.getRules() == null ? List.<DocFieldRuleConfigDto>of() : config.getRules()) {
            if (!RULE_KIND.equalsIgnoreCase(rule.getRuleKind())) continue;
            try {
                Policy policy = mapper.readValue(rule.getRuleParam(), Policy.class);
                if (blank(policy.readSource) || blank(policy.writeSource)
                        || policy.contextFor != null && !policy.contextFor.isEmpty() && blank(policy.contextSource))
                    throw new IllegalArgumentException("Missing access sources");
                rules.add(new Rule(rule.getFieldKey(), rule.getGridKey(), rule.getApplyWhen(), policy));
            } catch (Exception e) {
                throw new ValidationException(messages.getMessage("docConfiguredAccess.invalid", rule.getFieldKey()), e);
            }
        }
        Set<String> sourceKeys = new LinkedHashSet<>();
        for (Rule rule : rules) {
            sourceKeys.add(rule.policy.readSource);
            sourceKeys.add(rule.policy.writeSource);
            if (!blank(rule.policy.contextSource)) sourceKeys.add(rule.policy.contextSource);
        }
        Map<String, DocFieldKey> sources = new HashMap<>();
        if (!sourceKeys.isEmpty()) keys.findByFieldKeyIn(sourceKeys).forEach(key -> sources.put(key.getFieldKey(), key));
        return new Session(rules, sources);
    }

    private final class Session {
        final List<Rule> rules;
        final Map<String, DocFieldKey> sources;
        final Map<String, List<DocFieldOptionDto>> cached = new HashMap<>();
        final Map<String, Boolean> membership = new HashMap<>();
        Session(List<Rule> rules, Map<String, DocFieldKey> sources) { this.rules = rules; this.sources = sources; }

        void requireHeader(Map<String, String> attrs, boolean write) {
            if (!allows(null, Map.of(), attrs == null ? Map.of() : attrs, write)) throw denied();
        }

        Map<String, List<Map<String, String>>> visible(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
            if (grids == null || rules.isEmpty()) return grids;
            Map<String, List<Map<String, String>>> result = new LinkedHashMap<>();
            grids.forEach((grid, rows) -> result.put(grid, rows == null ? List.of()
                    : rows.stream().filter(row -> allows(grid, attrs, row, false)).toList()));
            return result;
        }

        boolean allows(String grid, Map<String, String> attrs, Map<String, String> row, boolean write) {
            if (row == null) return false;
            Map<String, String> values = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            if (attrs != null) values.putAll(attrs);
            values.putAll(row);
            for (Rule rule : rules) {
                if (Objects.equals(rule.grid, grid) && DocFieldExpressionEvaluator.isVisible(rule.when, values)
                        && !ruleAllows(rule, row, values, write)) return false;
            }
            return true;
        }

        private boolean ruleAllows(Rule rule, Map<String, String> row, Map<String, String> values, boolean write) {
            if (rule.policy.requireAny != null && !rule.policy.requireAny.isEmpty()
                    && rule.policy.requireAny.stream().allMatch(key -> blank(value(row, key)))) return false;
            String value = value(row, rule.field);
            if (blank(value)) return true; // Value presence is controlled by REQUIRED, not by access policy.
            // Ô nhiều giá trị lưu dạng "16,17": MỌI phần đều phải qua kiểm tra, một phần trượt là từ chối
            List<String> descendants = rule.policy.contextFor == null ? List.of() : rule.policy.contextFor.stream()
                    .flatMap(key -> parts(value(row, key)).stream()).toList();
            for (String part : parts(value)) {
                if (!partAllows(rule, part, descendants, values, write)) return false;
            }
            return true;
        }

        private boolean partAllows(Rule rule, String part, List<String> descendants, Map<String, String> values,
                                   boolean write) {
            if (descendants.isEmpty()) return contains(write ? rule.policy.writeSource : rule.policy.readSource, part, values);
            if (!contains(rule.policy.readSource, part, values)) return false;
            for (String child : descendants) {
                Map<String, String> relation = new HashMap<>(values);
                relation.put("ACCESS_VALUE", child);
                if (!contains(rule.policy.contextSource, part, relation)) return false;
            }
            return true;
        }

        boolean contains(String sourceKey, String value, Map<String, String> values) {
            DocFieldKey source = sources.get(sourceKey);
            if (source == null || Integer.valueOf(0).equals(source.getStatus())
                    || !"SQL".equalsIgnoreCase(source.getSourceKind()) || blank(source.getSourceRef()))
                throw new ValidationException(messages.getMessage("docConfiguredAccess.invalid", sourceKey));
            Map<String, String> params = new TreeMap<>();
            for (String name : DocFieldOptionService.namedParams(source.getSourceRef()))
                if (!name.equalsIgnoreCase("CURRENT_SUBJECT") && !name.equalsIgnoreCase("CURRENT_USERNAME"))
                    params.put(name, value(values, name));
            String cacheKey = sourceKey + "|" + params;
            List<DocFieldOptionDto> choices = cached.computeIfAbsent(cacheKey, key -> DataScopeContext.runUnscoped(
                    () -> options.getOptionsForLabel(null, source, sourceKey, params)));
            if (choices.stream().anyMatch(option -> value.trim().equals(option.getValue()))) return true;
            // Nguồn quyền nạp qua getOptionsForLabel(null, ...) = không có widget ⇒ trần áp dụng đúng là MAX_ROWS
            if (choices.size() < DocFieldOptionService.maxRowsFor(null)) return false;
            return membership.computeIfAbsent(cacheKey + "|" + value, key -> DataScopeContext.runUnscoped(() ->
                    options.containsSqlOption(DocTypeField.builder().fieldKey(sourceKey).sourceKind("SQL")
                            .sourceRef(source.getSourceRef()).build(), source, params, value)));
        }
    }

    private ValidationException denied() { return new DocAccessDeniedException(messages.getMessage("docConfiguredAccess.denied")); }

    /**
     * Luật ACCESS_SCOPE chặn bản ghi — loại riêng để {@link DocAssignedSignerAccess} nhận ra và cho người được giao bước ký
     * đang mở đọc lại (hàng trong phạm vi dữ liệu nhưng luật ĐỌC cấu hình chặn). Vẫn là 400 như mọi {@link ValidationException}.
     */
    public static class DocAccessDeniedException extends ValidationException {
        public DocAccessDeniedException(String message) {
            super(message);
        }
    }
    /** Tách giá trị nhiều lựa chọn "a, b" thành từng phần, bỏ phần rỗng; giá trị đơn trả về chính nó (đã trim). */
    static List<String> parts(String value) {
        if (blank(value)) return List.of();
        return java.util.Arrays.stream(value.split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String value(Map<String, String> row, String key) {
        return row == null ? null : row.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(key))
                .map(Map.Entry::getValue).filter(Objects::nonNull).findFirst().orElse(null);
    }
    private static void put(Map<String, String> attrs, String key, String value) { if (value != null) attrs.put(key, value); }
}
