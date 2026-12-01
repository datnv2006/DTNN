package com.fis.category.service.impl;

import com.business.common.repository.ApDomainRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.entity.DataPermissionRule;
import com.fis.category.model.mapper.DataPermissionRuleMapper;
import com.fis.category.model.request.DataPermissionRuleFilterRequest;
import com.fis.category.repository.DataPermissionAssignmentRepository;
import com.fis.category.repository.DataPermissionRuleRepository;
import com.fis.category.service.DataPermissionRuleService;
import com.fis.category.specification.DataPermissionRuleSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.compile.RuleSqlCompiler;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.datapermission.model.RuleDefinition;
import jakarta.persistence.EntityManager;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * CRUD rule phân quyền dữ liệu. Mọi thao tác ghi đều phải làm mất hiệu lực cache, nếu không thì
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DataPermissionRuleServiceImpl
        extends BaseServiceImpl<DataPermissionRule, Long, DataPermissionRuleRepository>
        implements DataPermissionRuleService {

    /** Bảng hạ tầng + danh mục dùng chung: không có ý nghĩa phân quyền theo dòng. */
    private static final Set<String> NOT_SCOPABLE = Set.of(
            "DATA_PERMISSION_RULE", "DATA_PERMISSION_ASSIGNMENT",
            "AP_DOMAIN", "DOC_TYPE", "DOSSIER_TYPE", "DOSSIER_TYPE_DOC");
    private static final String TYPE_NUMBER = "NUMBER";
    private static final String TYPE_DATE = "DATE";
    private static final String TYPE_TIMESTAMP = "TIMESTAMP";
    private static final String TYPE_VARCHAR = "VARCHAR";
    private static final Set<String> ORACLE_CHAR_TYPES = Set.of("VARCHAR2", "NVARCHAR2", "CHAR", "NCHAR");

    /** Tên cột không cần nháy kép — RuleSqlCompiler upper-case field nên cột có chữ thường/ký tự lạ sẽ ORA-00904. */
    private static final Pattern PLAIN_COLUMN = Pattern.compile("^[A-Z]\\w*$");
    /** Giá trị inUserScope: BẢNG.CỘT (đã upper-case). */
    private static final Pattern USER_SCOPE_REFERENCE = Pattern.compile("^[A-Z]\\w*\\.[A-Z]\\w*$");

    private static final String OP_IN = "in";
    private static final String OP_INTREE = "intree";
    private static final String OP_NOT_IN = "notIn";
    private static final String OP_IS_NULL = "isNull";
    private static final String OP_IS_NOT_NULL = "isNotNull";

    /**
     * Toán tử RuleSqlCompiler dịch được; toán tử khác bị bỏ khi chạy -> rule mất tác dụng âm thầm.
     * Toán tử nào được dùng trên màn do AP_DOMAIN DP_RULE_OPERATOR bật/tắt (VALUE = ký hiệu trong RULE_JSON).
     */
    private static final Set<String> SUPPORTED_OPERATORS = Set.of(
            "=", "!=", "<>", ">", ">=", "<", "<=", "contains", "beginsWith", "endsWith",
            OP_IN, OP_INTREE, OP_NOT_IN, OP_IS_NULL, OP_IS_NOT_NULL, RuleSqlCompiler.OP_PERMITTED_WAREHOUSE,
            RuleSqlCompiler.OP_PERMITTED_WAREHOUSE_TREE, RuleSqlCompiler.OP_USER_SCOPE);
    private static final Set<String> LIST_OPERATORS = Set.of(OP_IN, OP_INTREE, OP_NOT_IN);
    private static final Set<String> LIKE_OPERATORS = Set.of("contains", "beginsWith", "endsWith");
    private static final Set<String> NULL_OPERATORS = Set.of(OP_IS_NULL, OP_IS_NOT_NULL);
    /** Toán tử RuleSqlCompiler so được theo ngày (compileDate) — ngoài isNull/isNotNull. */
    private static final Set<String> DATE_OPERATORS = Set.of("=", "!=", "<>", ">", ">=", "<", "<=");
    /** Tập tối đa cho cột ngày; AP_DOMAIN DP_RULE_OPERATOR_DATE chỉ thu hẹp được, không mở rộng. */
    private static final Set<String> DATE_SUPPORTED_OPERATORS = Set.of(
            "=", "!=", "<>", ">", ">=", "<", "<=", OP_IS_NULL, OP_IS_NOT_NULL);
    /** Compiler chỉ hiểu and/or (thiếu combinator = and). */
    private static final Set<String> SUPPORTED_COMBINATORS = Set.of("and", "or");
    private static final String OPERATOR_DOMAIN = "DP_RULE_OPERATOR";
    private static final String DATE_OPERATOR_DOMAIN = "DP_RULE_OPERATOR_DATE";
    private static final String COMBINATOR_DOMAIN = "DP_RULE_COMBINATOR";
    /** uuuu + STRICT: chặn 2026-02-30 thay vì tự lùi về 28/02. */
    private static final DateTimeFormatter ISO_DATE =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final String KEY_VALUE_TYPE = "valueType";

    private static final String SCOPE_OPTIONAL = "optional";
    private static final String KEY_FIELD = "field";
    private static final String KEY_OPERATOR = "operator";
    private static final String KEY_VALUE = "value";
    private static final String KEY_RULES = "rules";
    private static final String KEY_COMBINATOR = "combinator";
    private static final String MSG_RULE_JSON_INVALID = "dataPermissionRule.validation.ruleJson.invalid";
    private static final String MSG_VALUE_REQUIRED = "dataPermissionRule.validation.ruleJson.value.required";

    private final MessageHelper messageHelper;
    private final DataPermissionRuleMapper ruleMapper;
    private final DataPermissionAssignmentRepository assignmentRepository;
    private final DataPermissionCacheHelper cacheHelper;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;
    private final ApDomainRepository apDomainRepository;

    @Override
    @Transactional(readOnly = true)
    public DataPermissionRuleDto getRuleById(Long id) {
        return ruleMapper.toDataPermissionRuleDto(findOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DataPermissionRuleDto> searchRules(
            SearchRequest<DataPermissionRuleFilterRequest> request) {
        DataPermissionRuleFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new DataPermissionRuleFilterRequest();

        Specification<DataPermissionRule> spec =
                DataPermissionRuleSpecification.hasEntityName(filter.getEntityName())
                        .and(DataPermissionRuleSpecification.hasStatus(filter.getStatus()))
                        .and(DataPermissionRuleSpecification.hasKeyword(filter.getKeyword()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.ASC, "entityName").and(Sort.by(Sort.Direction.ASC, "ruleCode")));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<DataPermissionRule> result = repo.findAll(spec, pageable);
        return PageableResponse.<DataPermissionRuleDto>builder()
                .content(ruleMapper.toDataPermissionRuleDtos(result.getContent()))
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public DataPermissionRuleDto addNewRule(DataPermissionRuleDto dto) {
        log.info("Bắt đầu tạo rule phân quyền dữ liệu: {} / {}", dto.getEntityName(), dto.getRuleCode());
        validateCommon(dto, null);

        DataPermissionRule entity = ruleMapper.toDataPermissionRuleEntity(dto);
        entity.setId(null);
        entity.setEntityName(normalize(dto.getEntityName()));
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        DataPermissionRule saved = repo.save(entity);
        invalidate(saved.getEntityName());
        log.info("Đã tạo rule phân quyền dữ liệu id={}", saved.getId());
        return ruleMapper.toDataPermissionRuleDto(saved);
    }

    @Override
    public DataPermissionRuleDto updateRule(DataPermissionRuleDto dto) {
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("dataPermissionRule.validation.id.required"));
        }
        DataPermissionRule existing = findOrThrow(dto.getId());
        validateCommon(dto, dto.getId());

        String previousEntity = existing.getEntityName();
        existing.setEntityName(normalize(dto.getEntityName()));
        existing.setRuleCode(dto.getRuleCode());
        existing.setRuleName(dto.getRuleName());
        existing.setDescription(dto.getDescription());
        existing.setRuleJson(dto.getRuleJson());
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        DataPermissionRule saved = repo.save(existing);
        invalidate(previousEntity);
        invalidate(saved.getEntityName());
        return ruleMapper.toDataPermissionRuleDto(saved);
    }

    @Override
    public void deleteRule(Long id) {
        DataPermissionRule existing = findOrThrow(id);
        long assignments = DataScopeContext.runUnscoped(() -> assignmentRepository.countByRuleId(id));
        if (assignments > 0) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.inUse", assignments));
        }
        repo.deleteById(id);
        invalidate(existing.getEntityName());
        log.info("Đã xóa rule phân quyền dữ liệu id={}", id);
    }

    @Override
    public DataPermissionRuleDto toggleStatus(Long id) {
        DataPermissionRule existing = findOrThrow(id);
        boolean enabling = existing.getStatus() == null || existing.getStatus() != 1;
        if (enabling) {
            // Rule đang tắt có thể lưu từ trước khi có kiểm cột, hoặc cột đã bị xoá -> kiểm lại trước khi bật
            existing.setRuleJson(validateRuleAgainstTable(existing.getEntityName(), existing.getRuleJson()));
        }
        existing.setStatus(enabling ? 1 : 0);
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        DataPermissionRule saved = repo.save(existing);
        invalidate(saved.getEntityName());
        log.info("Đổi trạng thái rule id={} thành {}", id, saved.getStatus());
        return ruleMapper.toDataPermissionRuleDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DataPermissionRuleDto> getActiveRulesByEntity(String entityName) {
        return ruleMapper.toDataPermissionRuleDtos(
                repo.findByEntityNameIgnoreCaseAndStatusOrderByRuleCodeAsc(normalize(entityName), 1));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getScopedEntities() {
        return DataScopeContext.runUnscoped(() -> repo.findActiveEntityNames());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getAllowedEntityTables() {
        return computeEntityTablesFromDb();
    }

    /**
     * Lấy bảng và view trực tiếp từ Oracle data dictionary, không phụ thuộc JPA entity scanning.
     */
    private List<String> computeEntityTablesFromDb() {
        String sql = """
            SELECT table_name
            FROM user_tables
            WHERE temporary = 'N'
              AND table_name NOT LIKE 'BIN$%'
            UNION
            SELECT view_name AS table_name FROM user_views
            ORDER BY table_name
            """;
        // SELECT 1 cột: Hibernate trả mỗi dòng là giá trị đơn, KHÔNG phải Object[] -> khai kiểu String
        @SuppressWarnings("unchecked")
        List<String> rows = entityManager.createNativeQuery(sql, String.class).getResultList();
        Set<String> tables = new TreeSet<>();
        for (String row : rows) {
            String name = row.toUpperCase();
            if (!NOT_SCOPABLE.contains(name)) {
                tables.add(name);
            }
        }
        return List.copyOf(tables);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EntityColumnMetadata> getEntityColumns(String entityName) {
        if (ValidationUtils.isNullOrEmpty(entityName)) {
            return List.of();
        }
        String table = normalize(entityName);
        if (!computeEntityTablesFromDb().contains(table)) {
            log.warn("Bảng {} không nằm trong danh sách được khai rule", table);
            return List.of();
        }
        List<EntityColumnMetadata> columns = new ArrayList<>();
        loadColumnTypes(table).forEach((name, type) -> columns.add(new EntityColumnMetadata(name, name, type)));
        return columns;
    }

    /**
     * Cột lọc được của bảng, đọc TRỰC TIẾP từ USER_TAB_COLUMNS (cùng nguồn với danh sách bảng) — tên cột -> kiểu.
     * Bỏ CLOB/BLOB/RAW...: so sánh trên các kiểu đó làm Oracle lỗi ngay khi chạy (ORA-00932).
     */
    private Map<String, String> loadColumnTypes(String table) {
        String sql = """
            SELECT column_name, data_type
            FROM user_tab_columns
            WHERE table_name = :tableName
            """;
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("tableName", table)
                .getResultList();
        Map<String, String> columns = new TreeMap<>();
        for (Object[] row : rows) {
            String name = String.valueOf(row[0]);
            String type = toRuleColumnType(String.valueOf(row[1]));
            if (type != null && PLAIN_COLUMN.matcher(name).matches()) {
                columns.put(name, type);
            }
        }
        return columns;
    }

    /** Kiểu Oracle -> kiểu FE dùng (NUMBER/VARCHAR/DATE/TIMESTAMP); null = không cho lọc. */
    private static String toRuleColumnType(String oracleType) {
        String type = oracleType.toUpperCase();
        if (type.startsWith(TYPE_TIMESTAMP)) {
            return TYPE_TIMESTAMP;
        }
        if (TYPE_DATE.equals(type)) {
            return TYPE_DATE;
        }
        if (TYPE_NUMBER.equals(type) || "FLOAT".equals(type) || type.startsWith("BINARY_")) {
            return TYPE_NUMBER;
        }
        return ORACLE_CHAR_TYPES.contains(type) ? TYPE_VARCHAR : null;
    }

    // ------------------------------------------------------------------ helpers

    private DataPermissionRule findOrThrow(Long id) {
        return repo.findById(id).orElseThrow(() -> new ValidationException(
                messageHelper.getMessage("dataPermissionRule.notFound", id)));
    }

    private void validateCommon(DataPermissionRuleDto dto, Long currentId) {
        // Trim trước khi kiểm: mã "  label  " lọt check rỗng và tránh được check trùng với "label"
        dto.setRuleCode(dto.getRuleCode() == null ? null : dto.getRuleCode().trim());
        dto.setRuleName(dto.getRuleName() == null ? null : dto.getRuleName().trim());
        if (ValidationUtils.isNullOrEmpty(dto.getEntityName())) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.entityName.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getRuleCode())) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.ruleCode.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getRuleName())) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.ruleName.required"));
        }
        String entityName = normalize(dto.getEntityName());
        dto.setRuleJson(validateRuleAgainstTable(entityName, dto.getRuleJson()));

        // Check trùng mã: BỎ enforce để không bị chính rule row-level che mất bản ghi trùng
        boolean duplicated = DataScopeContext.runUnscoped(() -> currentId == null
                ? repo.existsByEntityNameIgnoreCaseAndRuleCodeIgnoreCase(entityName, dto.getRuleCode())
                : repo.existsByEntityNameAndRuleCodeAndIdNot(entityName, dto.getRuleCode(), currentId));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleCode.duplicate", dto.getRuleCode(), entityName));
        }
    }

    /** Kiểm bảng còn tồn tại + RULE_JSON khớp cột thật của bảng; trả RULE_JSON đã chuẩn hoá để lưu. */
    private String validateRuleAgainstTable(String entityName, String ruleJson) {
        if (!computeEntityTablesFromDb().contains(entityName)) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.entityName.unknown", entityName));
        }
        return validateRuleJson(ruleJson, entityName, loadColumnTypes(entityName));
    }

    /**
     * Kiểm RULE_JSON đúng theo cách {@code RuleSqlCompiler} dịch. Hai kiểu hỏng phải chặn lúc lưu:
     * điều kiện compiler BỎ (rule mất tác dụng âm thầm), và điều kiện dịch ra SQL sai cột/sai kiểu
     * (ORA-00904/01722/01861 cho MỌI truy vấn chạm bảng khi rule bật).
     * Chuẩn hoá: field trim + upper-case, giá trị số trên cột chuỗi đổi thành chuỗi.
     */
    private String validateRuleJson(String ruleJson, String table, Map<String, String> columns) {
        if (ValidationUtils.isNullOrEmpty(ruleJson) || ruleJson.isBlank()) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.ruleJson.required"));
        }
        JsonNode root;
        try {
            RuleDefinition definition = objectMapper.readValue(ruleJson, RuleDefinition.class);
            if (definition == null || definition.isEmpty()) {
                throw new ValidationException(
                        messageHelper.getMessage("dataPermissionRule.validation.ruleJson.empty"));
            }
            root = objectMapper.readTree(ruleJson);
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage(MSG_RULE_JSON_INVALID, e.getMessage()));
        }

        JsonNode scope = root.get("dataPermissionScope");
        if (scope != null && !scope.isNull()) {
            if (!SCOPE_OPTIONAL.equalsIgnoreCase(scope.asText())) {
                throw new ValidationException(messageHelper.getMessage(
                        "dataPermissionRule.validation.ruleJson.scope", scope.asText()));
            }
            // "optional" = thấy tất cả, compiler không đọc tới danh sách điều kiện
            return ruleJson;
        }
        RuleVocabulary vocabulary = new RuleVocabulary(
                activeDomainValues(OPERATOR_DOMAIN, SUPPORTED_OPERATORS),
                activeDomainValues(DATE_OPERATOR_DOMAIN, DATE_SUPPORTED_OPERATORS),
                activeDomainValues(COMBINATOR_DOMAIN, SUPPORTED_COMBINATORS));
        validateGroup(root, table, columns, vocabulary);
        try {
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new ValidationException(messageHelper.getMessage(MSG_RULE_JSON_INVALID, e.getMessage()));
        }
    }

    /** Toán tử / toán tử cột ngày / combinator đang bật ở AP_DOMAIN — cùng nguồn với màn hình. */
    private record RuleVocabulary(Set<String> operators, Set<String> dateOperators, Set<String> combinators) {
    }

    /**
     * VALUE (thiếu thì CODE) của các dòng đang bật, chỉ giữ giá trị code xử lý được: AP_DOMAIN thu hẹp
     * được nhưng không mở rộng — giá trị lạ để compiler gặp sẽ bị BỎ khi chạy (rule mất tác dụng âm thầm).
     */
    private Set<String> activeDomainValues(String domainType, Set<String> supported) {
        Set<String> active = new TreeSet<>();
        DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(domainType)).forEach(d -> {
            String value = ValidationUtils.isNullOrEmpty(d.getValue()) ? d.getCode() : d.getValue().trim();
            if (supported.contains(value)) {
                active.add(value);
            } else {
                log.warn("AP_DOMAIN {} có giá trị {} mà code không xử lý được -> bỏ qua", domainType, value);
            }
        });
        return active;
    }

    private void validateGroup(JsonNode group, String table, Map<String, String> columns, RuleVocabulary vocabulary) {
        JsonNode combinator = group.get(KEY_COMBINATOR);
        if (combinator != null && !combinator.isNull()
                && !vocabulary.combinators().contains(combinator.asText().toLowerCase())) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.combinator", combinator.asText()));
        }
        JsonNode rules = group.get(KEY_RULES);
        if (rules == null || !rules.isArray() || rules.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.ruleJson.empty"));
        }
        for (JsonNode node : rules) {
            if (!node.isObject()) {
                throw new ValidationException(messageHelper.getMessage(MSG_RULE_JSON_INVALID, node.toString()));
            }
            // Cùng điều kiện với RuleNode.isGroup(): có combinator VÀ rules
            if (node.hasNonNull(KEY_COMBINATOR) && node.hasNonNull(KEY_RULES)) {
                validateGroup(node, table, columns, vocabulary);
            } else {
                validateCondition((ObjectNode) node, table, columns, vocabulary);
            }
        }
    }

    private void validateCondition(ObjectNode node, String table, Map<String, String> columns,
                                   RuleVocabulary vocabulary) {
        String column = resolveColumn(node, table, columns);
        String type = columns.get(column);

        String operator = node.hasNonNull(KEY_OPERATOR) ? node.get(KEY_OPERATOR).asText() : "";
        if (!vocabulary.operators().contains(operator)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.operator.unsupported", operator, column));
        }
        // Compiler luôn coi value là hằng số, "field" (so với cột khác) sẽ thành so với chuỗi tên cột
        if (node.hasNonNull("valueSource") && !KEY_VALUE.equals(node.get("valueSource").asText())) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.valueSource.unsupported", column));
        }
        // Bỏ cờ cũ trước: chỉ server được gắn valueType theo kiểu cột thật
        node.remove(KEY_VALUE_TYPE);
        boolean dateColumn = TYPE_DATE.equals(type) || TYPE_TIMESTAMP.equals(type);
        if (dateColumn && !vocabulary.dateOperators().contains(operator)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.dateOperator", column, operator));
        }
        if (checkPermittedWarehouse(node, operator, column, type) || NULL_OPERATORS.contains(operator)) {
            return;
        }
        if (RuleSqlCompiler.OP_USER_SCOPE.equals(operator)) {
            checkUserScope(node, type);
            return;
        }
        if (dateColumn) {
            checkDateCondition(node, column, operator);
            return;
        }

        JsonNode value = node.get(KEY_VALUE);
        if (LIST_OPERATORS.contains(operator)) {
            validateListValue(value, column, type, operator);
        } else {
            node.set(KEY_VALUE, checkScalar(value, column, type, operator));
        }
    }

    /** Field phải là cột có thật của bảng; ghi lại field dạng upper-case và trả tên cột. */
    private String resolveColumn(ObjectNode node, String table, Map<String, String> columns) {
        String field = node.hasNonNull(KEY_FIELD) ? node.get(KEY_FIELD).asText().trim() : "";
        if (field.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionRule.validation.ruleJson.field.required"));
        }
        String column = field.toUpperCase();
        if (!columns.containsKey(column)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.field.unknown", field, table));
        }
        node.put(KEY_FIELD, column);
        return column;
    }

    /**
     * Kiểm toán tử inPermittedWarehouse (không cần value, compiler tự lấy kho theo user đăng nhập).
     * @return true nếu điều kiện là inPermittedWarehouse (không cần kiểm value nữa)
     */
    private boolean checkPermittedWarehouse(ObjectNode node, String operator, String column, String type) {
        if (!RuleSqlCompiler.OP_PERMITTED_WAREHOUSE.equals(operator)
                && !RuleSqlCompiler.OP_PERMITTED_WAREHOUSE_TREE.equals(operator)) {
            return false;
        }
        // Compiler so cột với subquery WAREHOUSE_ID (số) -> cột chuỗi sẽ to_number từng dòng
        if (!TYPE_NUMBER.equals(type)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.permittedWarehouse.notNumber", column));
        }
        node.putNull(KEY_VALUE);
        return true;
    }

    /** inUserScope: value = BẢNG.CỘT, bảng có USER_ID chuỗi và cột cùng kiểu cột đang lọc; ghi lại dạng upper-case. */
    private void checkUserScope(ObjectNode node, String type) {
        String reference = node.path(KEY_VALUE).asText("").trim().toUpperCase(Locale.ROOT);
        if (!USER_SCOPE_REFERENCE.matcher(reference).matches()) {
            throw new ValidationException(messageHelper.getMessage(MSG_RULE_JSON_INVALID, reference));
        }
        int dot = reference.indexOf('.');
        String table = reference.substring(0, dot);
        Map<String, String> sourceColumns = loadColumnTypes(table);
        if (!computeEntityTablesFromDb().contains(table) || !TYPE_VARCHAR.equals(sourceColumns.get("USER_ID"))
                || !type.equals(sourceColumns.get(reference.substring(dot + 1)))) {
            throw new ValidationException(messageHelper.getMessage(MSG_RULE_JSON_INVALID, reference));
        }
        node.put(KEY_VALUE, reference);
    }

    /**
     * Cột DATE/TIMESTAMP với toán tử so sánh: value đúng yyyy-MM-dd. Gắn valueType=date để compiler sinh
     * DATE '...' — thiếu cờ thì compiler để literal chuỗi, Oracle đổi theo NLS -> ORA-01861 mọi truy vấn.
     */
    private void checkDateCondition(ObjectNode node, String column, String operator) {
        if (!DATE_OPERATORS.contains(operator)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.dateOperator", column, operator));
        }
        JsonNode value = node.get(KEY_VALUE);
        String text = value == null || value.isNull() ? "" : value.asText().trim();
        if (text.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    MSG_VALUE_REQUIRED, column, operator));
        }
        try {
            LocalDate.parse(text, ISO_DATE);
        } catch (DateTimeParseException e) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.value.notDate", column, text));
        }
        node.put(KEY_VALUE, text);
        node.put(KEY_VALUE_TYPE, RuleSqlCompiler.VALUE_TYPE_DATE);
    }

    /** in/notIn/intree: nhận JSON array hoặc CSV giống compiler; danh sách rỗng bị compiler bỏ. */
    private void validateListValue(JsonNode value, String column, String type, String operator) {
        List<String> items;
        if (value == null || value.isNull()) {
            items = List.of();
        } else if (value.isArray()) {
            items = checkArrayItems((ArrayNode) value, column, type, operator);
        } else if (value.isValueNode()) {
            items = checkCsvItems(value.asText(), column, type, operator);
        } else {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.value.invalid", column));
        }
        if (items.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    MSG_VALUE_REQUIRED, column, operator));
        }
    }

    /** Phần tử rỗng bị bỏ như compiler; phần tử còn lại được kiểm và chuẩn hoá ngay trong mảng. */
    private List<String> checkArrayItems(ArrayNode array, String column, String type, String operator) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JsonNode item = array.get(i);
            boolean blank = item.isNull() || (item.isValueNode() && item.asText().isBlank());
            if (!blank) {
                array.set(i, checkScalar(item, column, type, operator));
                items.add(item.asText());
            }
        }
        return items;
    }

    private List<String> checkCsvItems(String csv, String column, String type, String operator) {
        List<String> items = new ArrayList<>();
        for (String part : csv.split(",")) {
            if (!part.isBlank()) {
                checkScalar(new TextNode(part.trim()), column, type, operator);
                items.add(part.trim());
            }
        }
        return items;
    }

    /**
     * Kiểm 1 giá trị đơn; trả node để lưu (số trên cột chuỗi -> chuỗi, vì compiler để số trần
     * {@code DOC_NO = 2026} -> Oracle to_number cả cột -> ORA-01722 khi gặp mã không thuần số).
     */
    private JsonNode checkScalar(JsonNode value, String column, String type, String operator) {
        if (value == null || value.isNull() || (value.isTextual() && value.asText().isBlank())) {
            // Compiler sinh "= ''" = so với NULL trong Oracle -> không dòng nào khớp
            throw new ValidationException(messageHelper.getMessage(
                    MSG_VALUE_REQUIRED, column, operator));
        }
        if (!value.isValueNode()) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.value.invalid", column));
        }
        String text = value.asText().trim();
        if (text.startsWith("${")) {
            // Chưa có chỗ nào thay biến -> so nguyên chuỗi "${...}" -> ẩn hết dữ liệu
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionRule.validation.ruleJson.value.variable", column, text));
        }
        if (TYPE_NUMBER.equals(type) && !LIKE_OPERATORS.contains(operator) && !value.isNumber()) {
            if (!isNumeric(text)) {
                throw new ValidationException(messageHelper.getMessage(
                        "dataPermissionRule.validation.ruleJson.value.notNumber", column, text));
            }
            return value;
        }
        if (TYPE_VARCHAR.equals(type) && value.isNumber()) {
            return new TextNode(value.asText());
        }
        return value;
    }

    private static boolean isNumeric(String text) {
        try {
            new BigDecimal(text);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String normalize(String entityName) {
        return entityName == null ? null : entityName.trim().toUpperCase();
    }

    /**
     * Rule đổi -> tập bảng enforce có thể đổi + rule hiệu lực của mọi user phải tính lại.
     * Chạy SAU commit: resolver đọc bằng connection riêng nên trước commit nó vẫn thấy dữ liệu cũ.
     */
    private void invalidate(String entityName) {
        cacheHelper.invalidateAfterCommit(entityName, true);
    }
}
