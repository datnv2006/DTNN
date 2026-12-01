package com.fis.configengine.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Cài {@link DocAttrRepositoryCustom}; JPQL giữ nguyên bản {@code @Query} cũ. */
public class DocAttrRepositoryCustomImpl implements DocAttrRepositoryCustom {

    private static final String EXISTS_VALUE_IN_SCOPE = """
            SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
            FROM DocAttr a, DocHeader h, DocAttr s
            WHERE h.docHeaderId = a.docHeaderId
              AND s.docHeaderId = h.docHeaderId
              AND a.fieldKey = :fieldKey
              AND TRIM(a.value) = :value
              AND s.fieldKey = :scopeKey
              AND TRIM(s.value) = :scopeValue
              AND h.docTypeCode = :docTypeCode
              AND h.direction = :direction
              AND (h.approvalStatus IS NULL OR h.approvalStatus NOT IN (:excludedStatuses))
              AND (h.status IS NULL OR h.status <> 0)
              AND (:selfId IS NULL OR h.docHeaderId <> :selfId)
            """;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public boolean existsValueInScope(DocAttrValueScopeQuery query) {
        DocScopeFilter scope = query.scope();
        Boolean exists = entityManager.createQuery(EXISTS_VALUE_IN_SCOPE, Boolean.class)
                .setParameter("fieldKey", query.fieldKey())
                .setParameter("value", query.value())
                .setParameter("scopeKey", scope.scopeKey())
                .setParameter("scopeValue", scope.scopeValue())
                .setParameter("docTypeCode", scope.docTypeCode())
                .setParameter("direction", scope.direction())
                .setParameter("excludedStatuses", scope.excludedStatuses())
                .setParameter("selfId", scope.selfId())
                .getSingleResult();
        return Boolean.TRUE.equals(exists);
    }
}
