package com.fis.category.repository;

import com.fis.category.entity.DataPermissionAssignment;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

/**
 * @author system
 * @since 2026-08-04
 */
@Repository
public interface DataPermissionAssignmentRepository extends BaseRepository<DataPermissionAssignment, Long> {

    /**
     * Resolve rule hiệu lực KHÔNG dùng repository này — xem {@link DataPermissionJdbcReader}
     * (đường enforcement chạy trong StatementInspector nên phải dùng connection JDBC riêng).
     */
    long countByRuleId(Long ruleId);

    boolean existsBySubjectTypeAndSubjectIdAndEntityNameAndRuleId(String subjectType, String subjectId,
                                                                  String entityName, Long ruleId);

    boolean existsBySubjectTypeAndSubjectIdAndEntityNameAndRuleIdAndIdNot(String subjectType, String subjectId,
                                                                           String entityName, Long ruleId, Long id);
}
