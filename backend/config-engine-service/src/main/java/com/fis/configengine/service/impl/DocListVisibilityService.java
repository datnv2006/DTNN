package com.fis.configengine.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Visibility of imported source records, separate from the document-management drafting list.
 *
 * <p>Hai luật theo cấu hình ACTION_POLICY của loại chứng từ: {@code listApprovalStatuses} (chỉ hiện các trạng thái duyệt
 * liệt kê) và {@code hideUntilTurn} (bản Chờ duyệt chỉ hiện cho người lập, người đã ký / từ chối và người đang giữ bước
 * mở — "người chưa đến lượt không thấy bản ghi"; trạng thái khác giữ nguyên).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocListVisibilityService {
    private static final String POLICIES = """
            SELECT t.DOC_TYPE_CODE, r.RULE_PARAM, r.APPLY_WHEN
              FROM DOC_FIELD_RULE r
              JOIN DOC_TYPE_FIELD f ON f.DOC_TYPE_FIELD_ID=r.DOC_TYPE_FIELD_ID
              JOIN DOC_TYPE t ON t.DOC_TYPE_ID=f.DOC_TYPE_ID
             WHERE r.RULE_KIND='ACTION_POLICY' AND r.STATUS=1 AND f.STATUS=1 AND t.STATUS=1
             ORDER BY t.DOC_TYPE_CODE, r.SORT_ORDER, r.DOC_FIELD_RULE_ID
            """;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final MessageHelper messages;

    /** Cỡ tối đa một IN (Oracle ORA-01795 từ 1001 phần tử). */
    private static final int IN_CHUNK = 900;

    private record Row(String code, String json, String condition) { }

    private record Policy(java.util.Optional<List<String>> states, boolean hideUntilTurn) { }

    /** Chỉ luật {@code listApprovalStatuses} — không áp {@code hideUntilTurn} (không biết người dùng / task mở). */
    public Specification<DocHeader> visibleRecords(String direction, String method) {
        return visibleRecords(direction, method, null, Set::of, null);
    }

    /**
     * @param docTypeCode loại đang lọc (trống = mọi loại): chỉ loại này (nếu bật {@code hideUntilTurn}) mới cần tra task mở
     * @param openTaskIds id chứng từ có bước đang mở giao cho {@code username} — chỉ gọi (1 lần) khi có loại bật
     *                    {@code hideUntilTurn}; lỗi ⇒ coi như không có (đóng: bản Chờ duyệt ẩn với người không liên quan)
     * @param username    người đang đăng nhập; trống ⇒ không thấy bản Chờ duyệt của loại bật {@code hideUntilTurn}
     */
    public Specification<DocHeader> visibleRecords(String direction, String method, String docTypeCode,
                                                   Supplier<Set<Long>> openTaskIds, String username) {
        Map<String, String> context = new LinkedHashMap<>();
        if (direction != null) context.put("DIRECTION", direction);
        if (method != null) context.put("METHOD", method);
        Map<String, List<String>> statesByType = new LinkedHashMap<>();
        Set<String> turnTypes = new LinkedHashSet<>();
        for (Row row : jdbc.query(POLICIES, (rs, n) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3)))) {
            if (!DocFieldExpressionEvaluator.isVisible(row.condition(), context)) continue;
            Policy policy = parse(row);
            // An empty configured set fails closed, including data written outside the admin API.
            policy.states().ifPresent(states -> statesByType.put(row.code(), states));
            if (policy.hideUntilTurn()) turnTypes.add(row.code());
        }
        keepOnlyType(turnTypes, docTypeCode);
        String user = normalizedUser(username);
        List<Long> openIds = openTasksFor(turnTypes, openTaskIds, user);
        return (root, query, cb) -> {
            var result = cb.conjunction();
            for (var entry : statesByType.entrySet()) {
                var allowed = entry.getValue().isEmpty() ? cb.disjunction()
                        : root.get("approvalStatus").in(entry.getValue());
                result = cb.and(result, cb.or(cb.notEqual(root.get("docTypeCode"), entry.getKey()), allowed));
            }
            for (String code : turnTypes) {
                result = cb.and(result, turnVisible(root, query, cb, code, user, openIds));
            }
            return result;
        };
    }

    private static Predicate turnVisible(Root<DocHeader> root, CriteriaQuery<?> query, CriteriaBuilder cb, String code,
                                         String user, List<Long> openIds) {
        List<Predicate> mine = new ArrayList<>();
        if (user != null) {
            mine.add(cb.equal(cb.lower(root.get("createdBy")), user));
            for (int i = 0; i < openIds.size(); i += IN_CHUNK) {
                mine.add(root.get("docHeaderId").in(openIds.subList(i, Math.min(openIds.size(), i + IN_CHUNK))));
            }
            Subquery<Long> signed = query.subquery(Long.class);
            var signature = signed.from(DocSignature.class);
            signed.select(signature.<Long>get("id")).where(
                    cb.equal(signature.get("ownerTable"), AppConstants.DocOwnerTable.DOC_HEADER),
                    cb.equal(signature.get("ownerId"), root.get("docHeaderId")),
                    cb.equal(cb.lower(signature.get("createdBy")), user));
            mine.add(cb.exists(signed));
        }
        var notPending = cb.or(cb.isNull(root.get("approvalStatus")),
                cb.notEqual(root.get("approvalStatus"), AppConstants.ApprovalStatus.PENDING));
        return cb.or(cb.notEqual(root.get("docTypeCode"), code), notPending,
                mine.isEmpty() ? cb.disjunction() : cb.or(mine.toArray(Predicate[]::new)));
    }

    private static void keepOnlyType(Set<String> turnTypes, String docTypeCode) {
        if (docTypeCode != null && !docTypeCode.isBlank()) {
            turnTypes.removeIf(code -> !code.equals(docTypeCode.trim()));
        }
    }

    private static String normalizedUser(String username) {
        return username == null || username.isBlank() ? null : username.trim().toLowerCase(Locale.ROOT);
    }

    private static List<Long> openTasksFor(Set<String> turnTypes, Supplier<Set<Long>> openTaskIds, String user) {
        return turnTypes.isEmpty() || user == null ? List.of() : openTasks(openTaskIds, user);
    }

    private static List<Long> openTasks(Supplier<Set<Long>> openTaskIds, String user) {
        try {
            Set<Long> ids = openTaskIds.get();
            return ids == null ? List.of() : List.copyOf(ids);
        } catch (RuntimeException e) {
            log.warn("hideUntilTurn: không đọc được task đang mở của {} — chỉ hiện bản Chờ duyệt do mình lập / đã ký: {}",
                    user, e.getMessage());
            return List.of();
        }
    }

    /** {@code listApprovalStatuses} (null khi không khai) + {@code hideUntilTurn} (mặc định tắt) của một policy. */
    private Policy parse(Row row) {
        try {
            JsonNode policy = mapper.readTree(row.json());
            if (policy == null) return new Policy(java.util.Optional.empty(), false);
            JsonNode turn = policy.get("hideUntilTurn");
            if (turn != null && !turn.isBoolean()) throw new IllegalArgumentException();
            return new Policy(configuredStates(policy), turn != null && turn.asBoolean());
        } catch (Exception ex) {
            throw new ValidationException(messages.getMessage("docActionPolicy.invalid"), ex);
        }
    }

    private static java.util.Optional<List<String>> configuredStates(JsonNode policy) {
        return policy.has("listApprovalStatuses") ? java.util.Optional.of(listStates(policy)) : java.util.Optional.empty();
    }

    private static List<String> listStates(JsonNode policy) {
        JsonNode configured = policy.get("listApprovalStatuses");
        if (!configured.isArray()) throw new IllegalArgumentException();
        List<String> states = new ArrayList<>();
        for (JsonNode state : configured) {
            if (!state.isTextual() || state.asText().isBlank()) throw new IllegalArgumentException();
            states.add(state.asText());
        }
        return List.copyOf(states);
    }
}
