package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportInstance;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Truy vấn của màn <b>Báo cáo chất lượng</b> — DÙNG CHUNG cho mọi báo cáo chất lượng (gạo nhập kho, thóc
 * nhập kho…), không riêng báo cáo nào: báo cáo cần tra được chỉ ra bằng {@code reportConfigId}.
 *
 * <p>Gồm hai nhóm: (1) tra bản báo cáo đã lập trên {@code REPORT_INSTANCE} — kiểm tra trùng và kiểm tra dữ
 * liệu cấp dưới đã duyệt đếm bằng {@code count(Specification)} với các điều kiện của
 * {@link com.fis.report.specification.ReportQualitySpecification}, vì Đợt nhập nằm trong {@code PARAM_JSON}; (2) đọc cây đơn vị trên sơ đồ tổ chức {@code SYNC_ORG_UNIT} (Cục → Chi cục →
 * Điểm kho → Kho) — đúng nguồn của ô Đơn vị trên màn và của đơn vị chọn ở màn Quản lý người dùng.</p>
 *
 * <p>Cây đơn vị đọc bằng native query trả {@code Object[]} theo thứ tự cột cố định
 * {@code [ORG_UNIT_ID, CODE, NAME, cấp, PARENT_ID, PROVINCE]} (xem {@link #UNIT_COLUMNS}); bên gọi đổi sang
 * {@link com.fis.report.dto.ReportQualityUnitDto#fromRow(Object[])}.</p>
 */
@Repository
public interface ReportQualityRepository extends BaseRepository<ReportInstance, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReportInstance r where r.reportInstanceId = :id")
    java.util.Optional<ReportInstance> findByIdForUpdate(@Param("id") Long id);

    /**
     * Mã báo cáo đã được một bản KHÁC dùng chưa — chốt chặn cuối trước khi lưu mã vừa sinh. Loại trừ chính
     * bản đang lưu, vì bản đó đã mang mã này trong cùng giao dịch.
     */
    boolean existsByReportCodeAndReportInstanceIdNot(String reportCode, Long reportInstanceId);

    /**
     * Các cột của một đơn vị, đọc từ sơ đồ tổ chức {@code SYNC_ORG_UNIT} (bí danh {@code o}), theo đúng thứ
     * tự mà {@link com.fis.report.dto.ReportQualityUnitDto#fromRow(Object[])} chờ.
     *
     * <p>Cấp đơn vị lấy ĐÚNG theo {@code ORG_LEVEL}, không suy từ tên: {@code CUC} = Cục, {@code CHI_CUC} =
     * Chi cục, {@code DIEM_KHO} = Điểm kho, {@code KHO} = Kho; đổi sang mã cấp dùng trong service (DEPT /
     * BRANCH / SITE / BUILDING). Giá trị khác (phòng, ban, tổ…) cho {@code NULL} = không phải cấp lập báo
     * cáo. Mã {@code DIEM_KHO} do mentor xác nhận 07/10/2026; dữ liệu cấp Điểm kho chưa được insert.</p>
     *
     * <p>Địa điểm (in ở dòng ngày ký) lấy từ nút kho mà đơn vị trỏ tới qua {@code WAREHOUSE_ID}; đơn vị
     * chưa nối với cây kho thì để trống.</p>
     */
    String UNIT_COLUMNS = """
            o.ORG_UNIT_ID, o.CODE, o.NAME,
            CASE o.ORG_LEVEL WHEN 'CUC' THEN 'DEPT' WHEN 'CHI_CUC' THEN 'BRANCH'
                             WHEN 'DIEM_KHO' THEN 'SITE' WHEN 'KHO' THEN 'BUILDING' END AS UNIT_LEVEL,
            o.PARENT_ID,
            (SELECT w.PROVINCE FROM WAREHOUSE w WHERE w.WAREHOUSE_ID = o.WAREHOUSE_ID) AS PROVINCE
            """;

    /** Điều kiện "là cấp lập báo cáo và đang hoạt động" của một dòng {@code SYNC_ORG_UNIT} (bí danh {@code o}). */
    String REPORTING_UNIT = " o.ORG_LEVEL IN ('CUC', 'CHI_CUC', 'DIEM_KHO', 'KHO') AND NVL(o.STATUS, 1) = 1 ";

    /** Một đơn vị cấp lập báo cáo theo id; danh sách rỗng = không tồn tại, đã ngừng, hoặc là phòng / ban. */
    @Query(value = "SELECT " + UNIT_COLUMNS + """
              FROM SYNC_ORG_UNIT o
             WHERE o.ORG_UNIT_ID = :orgUnitId
               AND""" + REPORTING_UNIT, nativeQuery = true)
    List<Object[]> findUnitById(@Param("orgUnitId") Long orgUnitId);

    /**
     * Đơn vị gốc và mọi đơn vị con của nó, chỉ các cấp lập báo cáo (bỏ phòng, ban, tổ) — phạm vi dữ liệu
     * của người dùng và danh sách của ô Đơn vị. Sắp từ gốc xuống, cùng cấp theo mã.
     */
    @Query(value = "SELECT " + UNIT_COLUMNS + """
              FROM (SELECT t.ORG_UNIT_ID, LEVEL AS TREE_DEPTH
                      FROM SYNC_ORG_UNIT t
                     START WITH t.ORG_UNIT_ID = :orgUnitId
                   CONNECT BY NOCYCLE PRIOR t.ORG_UNIT_ID = t.PARENT_ID) tree
              JOIN SYNC_ORG_UNIT o ON o.ORG_UNIT_ID = tree.ORG_UNIT_ID
             WHERE""" + REPORTING_UNIT + """
             ORDER BY tree.TREE_DEPTH, o.CODE, o.ORG_UNIT_ID
            """, nativeQuery = true)
    List<Object[]> findUnitSubtree(@Param("orgUnitId") Long orgUnitId);

    /**
     * Chính đơn vị đó rồi lần lượt các đơn vị cha lên tới gốc (gần nhất đứng trước), chỉ các cấp lập báo
     * cáo. Truyền id của một phòng / ban thì dòng đầu là đơn vị lập báo cáo gần nhất phía trên — dùng để
     * xác định đơn vị của người dùng và tìm Điểm kho cha của một Kho.
     */
    @Query(value = "SELECT " + UNIT_COLUMNS + """
              FROM (SELECT t.ORG_UNIT_ID, LEVEL AS TREE_DEPTH
                      FROM SYNC_ORG_UNIT t
                     START WITH t.ORG_UNIT_ID = :orgUnitId
                   CONNECT BY NOCYCLE PRIOR t.PARENT_ID = t.ORG_UNIT_ID) tree
              JOIN SYNC_ORG_UNIT o ON o.ORG_UNIT_ID = tree.ORG_UNIT_ID
             WHERE""" + REPORTING_UNIT + """
             ORDER BY tree.TREE_DEPTH
            """, nativeQuery = true)
    List<Object[]> findUnitAncestors(@Param("orgUnitId") Long orgUnitId);

    /** Các đơn vị con trực tiếp thuộc cấp lập báo cáo — để tìm đơn vị cấp dưới cần có báo cáo đã duyệt. */
    @Query(value = "SELECT " + UNIT_COLUMNS + """
              FROM SYNC_ORG_UNIT o
             WHERE o.PARENT_ID = :orgUnitId
               AND""" + REPORTING_UNIT + """
             ORDER BY o.CODE, o.ORG_UNIT_ID
            """, nativeQuery = true)
    List<Object[]> findUnitChildren(@Param("orgUnitId") Long orgUnitId);

    /**
     * Khóa dòng của đơn vị cho tới hết giao dịch — hai lần lập báo cáo đồng thời của cùng một đơn vị phải
     * chờ nhau, lần sau thấy bản lần trước vừa lưu. Chờ tối đa 10 giây rồi báo lỗi.
     *
     * <p>Chỉ có tác dụng khi gọi bên trong một giao dịch đang mở; danh sách rỗng = đơn vị không tồn tại.</p>
     */
    @Query(value = """
            SELECT ORG_UNIT_ID
              FROM SYNC_ORG_UNIT
             WHERE ORG_UNIT_ID = :orgUnitId
               FOR UPDATE WAIT 10
            """, nativeQuery = true)
    List<Number> lockUnit(@Param("orgUnitId") Long orgUnitId);
}
