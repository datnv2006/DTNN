package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportInstance;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReportInstanceRepository extends BaseRepository<ReportInstance, Long> {

    /** Cấp kho ({@code WAREHOUSE.WH_LEVEL}) của đơn vị bản báo cáo — {@code ORG_ID} là {@code WAREHOUSE_ID}. */
    @Query(nativeQuery = true, value = "SELECT WH_LEVEL FROM WAREHOUSE WHERE WAREHOUSE_ID = :warehouseId")
    String findWarehouseLevel(@Param("warehouseId") Long warehouseId);

    /** Họ tên ({@code SYNC_USER.FULL_NAME}) của một tài khoản — in ở khối NGƯỜI LẬP BIỂU; không có thì {@code null}. */
    @Query(nativeQuery = true, value = "SELECT MAX(FULL_NAME) FROM SYNC_USER WHERE UPPER(USERNAME) = UPPER(:username)")
    String findUserFullName(@Param("username") String username);

    /** 1 nếu {@code warehouseId} nằm trong cây con (kể cả chính nó) của {@code rootId} trong cây kho, ngược lại 0. */
    @Query(nativeQuery = true, value = """
            SELECT COUNT(*) FROM WAREHOUSE WHERE WAREHOUSE_ID = :warehouseId
            START WITH WAREHOUSE_ID = :rootId CONNECT BY NOCYCLE PRIOR WAREHOUSE_ID = PARENT_ID
            """)
    Long countWarehouseInSubtree(@Param("rootId") Long rootId, @Param("warehouseId") Long warehouseId);

    /** Mã ({@code WAREHOUSE.CODE}) của đơn vị bản báo cáo — cột Đơn vị của danh sách (Bảng T2). */
    @Query(nativeQuery = true, value = "SELECT CODE FROM WAREHOUSE WHERE WAREHOUSE_ID = :warehouseId")
    String findWarehouseCode(@Param("warehouseId") Long warehouseId);

    /** Đơn vị cha trực tiếp ({@code WAREHOUSE.PARENT_ID}) của đơn vị bản báo cáo — người nhận báo cáo cấp trên khi Hủy. */
    @Query(nativeQuery = true, value = "SELECT PARENT_ID FROM WAREHOUSE WHERE WAREHOUSE_ID = :warehouseId")
    Long findWarehouseParentId(@Param("warehouseId") Long warehouseId);

    /** Khóa dòng bản báo cáo trước khi đổi trạng thái — hai người cùng thao tác thì người sau thấy trạng thái mới. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReportInstance r where r.reportInstanceId = :id")
    Optional<ReportInstance> findByIdForUpdate(@Param("id") Long id);


    /**
     * Check trùng mã, <b>loại trừ chính bản đang xét</b>.
     *
     * <p>Không loại trừ thì luôn báo trùng: {@code submit()} set mã lên entity đang được quản lý rồi
     * mới kiểm, Hibernate tự flush trước câu query chạm bảng này nên bản ghi thấy chính mã của nó.</p>
     */
    boolean existsByReportCodeAndReportInstanceIdNot(String reportCode, Long reportInstanceId);

    Optional<ReportInstance> findByProcessInstanceId(String processInstanceId);

    long countByReportConfigId(Long reportConfigId);

    /** Bản cùng báo cáo + đơn vị ở các trạng thái cho trước — ứng viên trùng khi Lập ({@code ReportInstanceDuplicateGuard}). */
    List<ReportInstance> findByReportConfigIdAndOrgIdAndApprovalStatusIn(Long reportConfigId, Long orgId,
                                                                          Collection<String> approvalStatuses);

    /**
     * Số thứ tự {@code {NN}} lớn nhất đã cấp trong một phạm vi đánh số.
     *
          * <p>Truyền {@code orgId}/{@code periodType}/{@code time} = null để bỏ vế đó khỏi điều kiện — nhờ vậy một câu
     * phủ được cả 3 phạm vi {@code GLOBAL} / {@code ORG} / {@code ORG_PERIOD} mà không phải viết 3
     * derived method gần giống nhau.</p>
     */
    @Query("""
            SELECT COALESCE(MAX(r.codeSeq), 0) FROM ReportInstance r
             WHERE r.reportConfigId = :configId
               AND (:orgId IS NULL OR r.orgId = :orgId)
               AND (:periodType IS NULL OR r.periodType = :periodType)
               AND (:time IS NULL OR r.time = :time)
            """)
    int maxCodeSeq(@Param("configId") Long configId,
                   @Param("orgId") Long orgId,
                   @Param("periodType") String periodType,
                   @Param("time") LocalDate time);

    /**
     * Mã và STT các bản cùng báo cáo có {@code REPORT_CODE LIKE :pattern} (escape bằng {@code \}) — lọc thô cho phạm vi
     * đếm {@code MATCH:}; {@code ReportCodeGenerator} lọc lại đúng khuôn mã trước khi lấy STT lớn nhất.
     */
    @Query("""
            SELECT r.reportCode, r.codeSeq FROM ReportInstance r
             WHERE r.reportConfigId = :configId AND r.reportCode LIKE :pattern ESCAPE '\\'
            """)
    List<Object[]> findCodeSeqsLike(@Param("configId") Long configId, @Param("pattern") String pattern);
}
