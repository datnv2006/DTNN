package com.fis.configengine.service.validation;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.*;
import com.fis.configengine.entity.*;
import com.fis.configengine.repository.*;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

/** SOURCE_MEMBER rules validate any configured field against its SQL source, before option pagination. */
@Service
@RequiredArgsConstructor
public class DocSourceMembershipValidator {
    public static final String RULE_KIND = "SOURCE_MEMBER";
    private final DocTypeRepository types;
    private final DocTypeFieldRepository fields;
    private final DocFieldKeyRepository keys;
    private final DocFieldOptionService options;
    private final MessageHelper messages;
    private final DocConfiguredAccessService access;

    public void validate(DocTypeConfigDto config, DocHeaderDto dto) {
        var rules = (config.getRules() == null ? List.<DocFieldRuleConfigDto>of() : config.getRules()).stream()
                .filter(rule -> RULE_KIND.equalsIgnoreCase(rule.getRuleKind())).toList();
        if (rules.isEmpty()) return;
        var columns = types.findByCodeIgnoreCase(config.getCode())
                .map(type -> fields.findByDocTypeId(type.getDocTypeId())).orElse(List.of()).stream()
                .filter(field -> AppConstants.Status.isActive(field.getStatus()))
                .filter(field -> rules.stream().anyMatch(rule -> Objects.equals(rule.getFieldKey(), field.getFieldKey())
                        && Objects.equals(rule.getGridKey(), field.getGridKey()))).toList();
        Map<String, DocFieldKey> dictionary = keys.findByFieldKeyIn(columns.stream().map(DocTypeField::getFieldKey)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(DocFieldKey::getFieldKey, key -> key));
        Map<String, String> header = DocConfiguredAccessService.context(dto, dto.getAttrs());
        var visible = access.visibleGrids(config.getCode(), header, dto.getGridAttrs());
        Run run = new Run(config, header, visible, new HashMap<>());
        for (var field : columns) {
            DocFieldKey key = dictionary.get(field.getFieldKey());
            if (!"SQL".equalsIgnoreCase(sourceKind(field, key))) throw new ValidationException(
                    messages.getMessage("docConfiguredAccess.invalid", field.getFieldKey()));
            var matching = rules.stream().filter(rule -> Objects.equals(rule.getFieldKey(), field.getFieldKey())
                    && Objects.equals(rule.getGridKey(), field.getGridKey())).toList();
            if (field.getGridKey() == null) {
                check(run, field, key, matching, header, header.get(field.getFieldKey()), 0);
            } else {
                checkGrid(run, field, key, matching);
            }
        }
    }

    private static String sourceKind(DocTypeField field, DocFieldKey key) {
        if (field.getSourceKind() != null && !field.getSourceKind().isBlank()) return field.getSourceKind();
        return key == null ? null : key.getSourceKind();
    }

    private void checkGrid(Run run, DocTypeField field, DocFieldKey key, List<DocFieldRuleConfigDto> matching) {
        var grid = run.config().getGrids() == null ? null : run.config().getGrids().stream()
                .filter(item -> Objects.equals(item.getGridKey(), field.getGridKey())).findFirst().orElse(null);
        if (grid == null || !DocFieldExpressionEvaluator.isVisible(grid.getVisibleWhen(), run.header())) return;
        var rows = run.visible() == null ? null : run.visible().get(field.getGridKey());
        if (rows == null) return;
        List<String> cols = grid.getCols() == null ? List.of() : grid.getCols();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> params = new LinkedHashMap<>(run.header());
            for (String name : cols) {
                if (rows.get(i).get(name) == null) params.remove(name);
                else params.put(name, rows.get(i).get(name));
            }
            check(run, field, key, matching, params, rows.get(i).get(field.getFieldKey()), i + 1);
        }
    }

    private void check(Run run, DocTypeField field, DocFieldKey key, List<DocFieldRuleConfigDto> rules,
                       Map<String, String> params, String value, int rowNo) {
        if (value == null || value.isBlank() || !DocFieldExpressionEvaluator.isVisible(field.getVisibleWhen(), params)
                || rules.stream().noneMatch(rule -> DocFieldExpressionEvaluator.isVisible(rule.getApplyWhen(), params))) return;
        Choice choice = new Choice(field.getFieldKey(), field.getGridKey(), value.trim(), params);
        if (!Boolean.TRUE.equals(run.checked().computeIfAbsent(choice, item -> options.containsSqlOption(field, key, params, value))))
            throw new ValidationException(invalidMessage(run.config(), field, rowNo));
    }

    /** Ô đầu form: câu không có phần lưới / dòng (G-05 30/10 — trước in "lưới , dòng 0"); ô lưới: nêu lưới + dòng. */
    private String invalidMessage(DocTypeConfigDto config, DocTypeField field, int rowNo) {
        String label = config.fieldLabel(field.getFieldKey());
        return field.getGridKey() == null
                ? messages.getMessage("docSourceMembership.invalidField", label)
                : messages.getMessage("docSourceMembership.invalid", label, config.gridName(field.getGridKey()), rowNo);
    }
    private record Choice(String field, String grid, String value, Map<String, String> params) { }
    /** Dữ liệu chung của một lượt kiểm SOURCE_MEMBER. */
    private record Run(DocTypeConfigDto config, Map<String, String> header,
                       Map<String, List<Map<String, String>>> visible, Map<Choice, Boolean> checked) { }
}
