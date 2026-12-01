package com.fis.category.repository;

import com.fis.category.entity.DataPermissionRule;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * @author system
 * @since 2026-08-04
 */
@Repository
public interface DataPermissionRuleRepository extends BaseRepository<DataPermissionRule, Long> {

    boolean existsByEntityNameIgnoreCaseAndRuleCodeIgnoreCase(String entityName, String ruleCode);

    @Query("select case when count(r) > 0 then true else false end from DataPermissionRule r "
            + "where upper(r.entityName) = upper(:entityName) and upper(r.ruleCode) = upper(:ruleCode) "
            + "and r.id <> :id")
    boolean existsByEntityNameAndRuleCodeAndIdNot(@Param("entityName") String entityName,
                                                  @Param("ruleCode") String ruleCode,
                                                  @Param("id") Long id);

    List<DataPermissionRule> findByEntityNameIgnoreCaseAndStatusOrderByRuleCodeAsc(String entityName,
                                                                                  Integer status);

    /**
     * Tập bảng đang được enforce — dùng cho API {@code /scoped-entities} (gọi từ controller).
     * Đường ENFORCEMENT không dùng query này mà dùng {@link DataPermissionJdbcReader}.
     */
    @Query("select distinct upper(r.entityName) from DataPermissionRule r where r.status = 1")
    List<String> findActiveEntityNames();
}
