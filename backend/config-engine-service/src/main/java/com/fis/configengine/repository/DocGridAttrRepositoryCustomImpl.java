package com.fis.configengine.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.List;

/** Cài {@link DocGridAttrRepositoryCustom}; JPQL giữ nguyên bản {@code @Query} cũ. */
public class DocGridAttrRepositoryCustomImpl implements DocGridAttrRepositoryCustom {

    private static final String VALUES_IN_SCOPE = """
            SELECT q.value
            FROM DocGridAttr q, DocGridAttr k, DocHeader h, DocAttr s
            WHERE k.docHeaderId = q.docHeaderId
              AND k.gridKey = q.gridKey
              AND k.rowNo = q.rowNo
              AND k.fieldKey = :rowKey
              AND TRIM(k.value) = :rowKeyValue
              AND h.docHeaderId = q.docHeaderId
              AND s.docHeaderId = h.docHeaderId
              AND s.fieldKey = :scopeKey
              AND TRIM(s.value) = :scopeValue
              AND q.gridKey = :gridKey
              AND q.fieldKey = :fieldKey
              AND h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND (h.approvalStatus IS NULL OR h.approvalStatus NOT IN (:excludedStatuses))
              AND (h.status IS NULL OR h.status <> 0)
              AND (:selfId IS NULL OR h.docHeaderId <> :selfId)
            """;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<String> valuesInScope(DocGridValuesScopeQuery query) {
        DocScopeFilter scope = query.scope();
        return entityManager.createQuery(VALUES_IN_SCOPE, String.class)
                .setParameter("gridKey", query.gridKey())
                .setParameter("fieldKey", query.fieldKey())
                .setParameter("rowKey", query.rowKey())
                .setParameter("rowKeyValue", query.rowKeyValue())
                .setParameter("scopeKey", scope.scopeKey())
                .setParameter("scopeValue", scope.scopeValue())
                .setParameter("docTypeCode", scope.docTypeCode())
                .setParameter("direction", scope.direction())
                .setParameter("excludedStatuses", scope.excludedStatuses())
                .setParameter("selfId", scope.selfId())
                .getResultList();
    }
}
