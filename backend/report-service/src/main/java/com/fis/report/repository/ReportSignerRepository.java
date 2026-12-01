package com.fis.report.repository;

import com.business.common.entity.SyncUser;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import java.util.List;

/** Read sign roles from the reporting unit and its departments, excluding child reporting units. */
public interface ReportSignerRepository extends Repository<SyncUser, Long> {
    @Query(nativeQuery = true, value = """
            SELECT u.USERNAME FROM SYNC_USER u
            JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID
            WHERE u.STATUS = 1 AND p.STATUS = 1 AND p.SIGN_ROLE = :role
              AND u.ORG_UNIT_ID IN (
                SELECT o.ORG_UNIT_ID FROM SYNC_ORG_UNIT o
                WHERE NVL(o.STATUS, 1) = 1
                START WITH o.ORG_UNIT_ID = :orgId
                CONNECT BY NOCYCLE PRIOR o.ORG_UNIT_ID = o.PARENT_ID
                  AND (o.ORG_LEVEL IS NULL OR o.ORG_LEVEL NOT IN ('CUC','CHI_CUC','DIEM_KHO','KHO')))
            ORDER BY u.USERNAME
            """)
    List<String> findSigners(@Param("orgId") Long orgId, @Param("role") String role);
}
