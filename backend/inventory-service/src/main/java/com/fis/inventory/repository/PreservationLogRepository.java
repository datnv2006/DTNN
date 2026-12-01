package com.fis.inventory.repository;

import com.fis.inventory.entity.PreservationLog;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository Nhật ký bảo quản (PRESERVATION_LOG). */
@Repository
public interface PreservationLogRepository extends BaseRepository<PreservationLog, Long> {

    /** Nhật ký của một sổ theo THỨ TỰ THÊM — đặc tả: "STT tự tăng theo thứ tự thêm". */
    List<PreservationLog> findByBookIdOrderByLogIdAsc(Long bookId);

    /**
     * Toàn bộ nhật ký của nhiều sổ phục vụ xuất Excel ghép phẳng (dùng native query để tránh tải entity
     * và tránh lỗi EntityKey khi có bản ghi LOG_ID null trong DB).
     */
    @Query(value = """
            SELECT l.BOOK_ID, l.LOG_DATE, l.CHECK_TYPE, l.PERFORMER, l.CONTENT, l.RESULT
            FROM PRESERVATION_LOG l
            WHERE l.BOOK_ID IN (:bookIds)
            ORDER BY l.BOOK_ID, l.LOG_DATE ASC
            """, nativeQuery = true)
    List<Object[]> findLogsByBookIds(@Param("bookIds") Collection<Long> bookIds);

    /** Số lần ghi của nhiều sổ trong 1 query — cặp [BOOK_ID, số dòng], cho cột/nút phụ thuộc "đã có ghi chép". */
    @Query("select l.bookId, count(l) from PreservationLog l where l.bookId in :bookIds group by l.bookId")
    List<Object[]> countByBookIds(@Param("bookIds") Collection<Long> bookIds);

    /** Sổ đã có ghi chép thì KHÔNG được xóa (đặc tả 30/09, mục "Xóa"). */
    long countByBookId(Long bookId);

    /**
     * Chỉ tiêu đang hiệu lực khớp (Loại hàng + Tên hàng của sổ, Loại kiểm tra) — nguồn nạp Mục 2
     * của modal "Ghi chép bảo quản".
     *
     * <p>{@code PRESERVATION_CRITERIA} thuộc category-service, KHÔNG nhân bản entity sang đây
     * (backend/CLAUDE.md §1b): chỉ đọc đúng mấy cột cần. {@code GOODS_CATEGORY_ID}/{@code GOODS_ID}
     * NULL nghĩa là áp cho MỌI loại/mặt hàng. {@code checkType} NULL = Đột xuất: lấy tất cả chỉ
     * tiêu của loại hàng. {@code checkTypes} = mọi mã cùng nghĩa (mới + cũ) của {@code checkType}.</p>
     *
     * <p>Cột: CRITERIA_ID, CRITERIA_CODE, CRITERIA_NAME, DATA_TYPE, MEASURE_UNIT, CHECK_TYPE,
     * INDICATOR_TYPE, DESCRIPTION.</p>
     */
    @Query(value = "SELECT c.CRITERIA_ID, c.CRITERIA_CODE, c.CRITERIA_NAME, c.DATA_TYPE, c.MEASURE_UNIT,"
            + " c.CHECK_TYPE, c.INDICATOR_TYPE, c.DESCRIPTION"
            + " FROM PRESERVATION_CRITERIA c"
            + " WHERE NVL(c.STATUS, 1) = 1"
            + " AND (c.GOODS_CATEGORY_ID IS NULL OR c.GOODS_CATEGORY_ID = :goodsCategoryId)"
            + " AND (c.GOODS_ID IS NULL OR c.GOODS_ID = :goodsId)"
            + " AND (:checkType IS NULL OR c.CHECK_TYPE IN (:checkTypes))"
            // Thứ tự hiển thị giữ như trước khi đổi mã (CAM_QUAN, HOA_LY, KY_THUAT theo chữ cái): xếp theo nhóm nghiệp vụ chứ
            // không theo mã thô, vì mã mới 0/1/2 = Cảm quan/Kỹ thuật/Hóa lý sẽ đảo Hóa lý ↔ Kỹ thuật.
            + " ORDER BY CASE WHEN c.INDICATOR_TYPE IN ('CAM_QUAN', '0') THEN 0"
            + " WHEN c.INDICATOR_TYPE IN ('HOA_LY', '2') THEN 1"
            + " WHEN c.INDICATOR_TYPE IN ('KY_THUAT', '1') THEN 2 ELSE 3 END,"
            + " c.INDICATOR_TYPE NULLS LAST, c.CRITERIA_ID", nativeQuery = true)
    List<Object[]> findApplicableCriteria(@Param("goodsCategoryId") Long goodsCategoryId,
            @Param("goodsId") Long goodsId, @Param("checkType") String checkType,
            @Param("checkTypes") Collection<String> checkTypes);

    /** Giá trị khai sẵn của các chỉ tiêu kiểu danh sách — cặp [CRITERIA_ID, VALUE_CODE, VALUE_LABEL]. */
    @Query(value = "SELECT v.CRITERIA_ID, v.VALUE_CODE, v.VALUE_LABEL FROM PRESERVATION_CRITERIA_VALUE v"
            + " WHERE v.CRITERIA_ID IN (:criteriaIds) AND NVL(v.STATUS, 1) = 1"
            + " ORDER BY v.CRITERIA_ID, v.SORT_ORDER NULLS LAST, v.VALUE_ID", nativeQuery = true)
    List<Object[]> findCriteriaValues(@Param("criteriaIds") Collection<Long> criteriaIds);
}
