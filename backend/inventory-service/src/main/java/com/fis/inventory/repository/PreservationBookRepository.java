package com.fis.inventory.repository;

import com.fis.inventory.entity.PreservationBook;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repository Sổ theo dõi bảo quản (PRESERVATION_BOOK). */
@Repository
public interface PreservationBookRepository extends BaseRepository<PreservationBook, Long> {

    /**
     * Khoá dòng sổ cho Gửi duyệt / Phê duyệt / Từ chối / chọn người ký: bấm 2 lần đồng thời không được cùng qua kiểm tra
     * trạng thái rồi start 2 instance Flowable cùng business key (giống {@code loadForUpdateOrThrow} của config-engine).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from PreservationBook b where b.bookId = :id")
    Optional<PreservationBook> findByIdForUpdate(@Param("id") Long id);

    /** Check trùng số sổ khi THÊM MỚI (UK_PRESERVATION_BOOK_1). */
    boolean existsByBookNo(String bookNo);

    /** Check trùng khi CẬP NHẬT — bỏ qua chính bản ghi đang sửa. */
    boolean existsByBookNoAndBookIdNot(String bookNo, Long bookId);

    /** Đếm số sổ đã cấp theo tiền tố — điểm bắt đầu của dãy số dự phòng {@code STD-<số>-<năm>}. */
    long countByBookNoStartingWith(String prefix);

    /**
     * Có sổ KHÁC còn HIỆU LỰC trên cùng vị trí kho + cùng mặt hàng hay không — So-bao-quan.md (Validate khi Lưu, Mở lại
     * sổ): "Mỗi lô/ngăn/kho + mặt hàng chỉ có 1 sổ hiệu lực (chưa đóng, chưa hủy)". Hiệu lực = chưa Đã đóng và không phải
     * Đã hủy / Từ chối (bìa Từ chối chỉ còn Xem, không sửa / xóa được — tính là hiệu lực thì vị trí đó kẹt vĩnh viễn).
     * {@code bookId} = sổ đang lưu (null khi tạo mới).
     */
    @Query("select count(b) > 0 from PreservationBook b where (:bookId is null or b.bookId <> :bookId)"
            + " and b.warehouseId = :warehouseId"
            + " and ((:goodsId is null and b.goodsId is null) or b.goodsId = :goodsId)"
            + " and (b.approvalStatus is null or b.approvalStatus not in ('TuChoi', 'DaHuy'))"
            + " and (b.logStatus is null or b.logStatus not in ('da-dong', '0'))")
    boolean existsActiveOther(@Param("bookId") Long bookId, @Param("warehouseId") Long warehouseId,
            @Param("goodsId") Long goodsId);

    /**
     * Tồn kho của một nút kho (Lô/Ngăn) kèm tên hàng — nguồn TỰ ĐIỀN cho trang bìa sổ.
     *
     * <p>{@code STOCK_INVENTORY} thuộc khối kho, KHÔNG nhân bản entity sang phân hệ chất lượng
     * (backend/CLAUDE.md §1b): chỉ đọc đúng mấy cột cần bằng native query, cùng cách
     * {@code EquipmentMaintenanceRepository.findDocNos}.</p>
     *
     * <p>Trả cặp [STOCK_INVENTORY_ID, GOODS_ID, TOTAL_QTY, GOODS_NAME, UOM, GOODS_CATEGORY_ID,
     * CATEGORY_NAME], xếp giảm theo số lượng: một ngăn có thể chứa nhiều mặt hàng, sổ lấy lô lớn nhất.</p>
     */
    @Query(value = "SELECT si.STOCK_INVENTORY_ID, si.GOODS_ID, si.TOTAL_QTY, g.GOODS_NAME, g.UOM, "
            + "g.GOODS_CATEGORY_ID, gc.CATEGORY_NAME "
            + "FROM STOCK_INVENTORY si "
            + "LEFT JOIN GOODS g ON g.GOODS_ID = si.GOODS_ID "
            + "LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID "
            + "WHERE si.WAREHOUSE_ID = :warehouseId "
            + "ORDER BY si.TOTAL_QTY DESC NULLS LAST", nativeQuery = true)
    List<Object[]> findStockInfoByWarehouse(@Param("warehouseId") Long warehouseId);

    /** Ngày duyệt phiếu nhập ĐẦU và CUỐI của một lô tồn kho — trả cặp [từ ngày, đến ngày]. */
    @Query(value = "SELECT MIN(TRUNC(APPROVED_AT)), MAX(TRUNC(APPROVED_AT)) FROM STOCK_MOVEMENT "
            + "WHERE MOVEMENT_TYPE = 'IMPORT' AND MOVEMENT_STATUS = 'APPROVED' AND STOCK_INVENTORY_ID = :stockInventoryId",
            nativeQuery = true)
    List<Object[]> findImportPeriod(@Param("stockInventoryId") Long stockInventoryId);

    /** Các hạng chất lượng của lô — ô "Quy cách phẩm chất" trên trang bìa. */
    @Query(value = "SELECT DISTINCT QUALITY_GRADE FROM STOCK_INVENTORY_DETAIL "
            + "WHERE STOCK_INVENTORY_ID = :stockInventoryId AND QUALITY_GRADE IS NOT NULL",
            nativeQuery = true)
    List<String> findQualityGrades(@Param("stockInventoryId") Long stockInventoryId);

    /**
     * Dòng hàng của các hợp đồng — Năm sản xuất / Xuất xứ / Mùa vụ cho trang bìa sổ (anh Hà 05/10: lấy từ
     * {@code SYNC_CONTRACT_GOODS}). Mùa vụ lưu mã AP_DOMAIN (thiết kế ghi {@code CROP_SEASON}, seed QLCL dùng
     * {@code CROP_SEASON}) nên đổi ra tên, không khai thì giữ mã.
     *
     * <p>Trả [CONTRACT_NO, GOODS_ID, MANUFACTURE_YEAR, ORIGIN, CROP_SEASON (tên)].</p>
     */
    @Query(value = "SELECT c.CONTRACT_NO, g.GOODS_ID, g.MANUFACTURE_YEAR, g.ORIGIN,"
            + " NVL((SELECT MAX(d.NAME) FROM AP_DOMAIN d WHERE d.TYPE IN ('CROP_SEASON', 'CROPSEASON')"
            + " AND d.CODE = g.CROP_SEASON), g.CROP_SEASON)"
            + " FROM SYNC_CONTRACT c JOIN SYNC_CONTRACT_GOODS g ON g.CONTRACT_ID = c.CONTRACT_ID"
            + " WHERE c.CONTRACT_NO IN (:contractNos)"
            + " ORDER BY c.CONTRACT_ID, g.SEQ_NO", nativeQuery = true)
    List<Object[]> findContractGoods(@Param("contractNos") Collection<String> contractNos);

    /**
     * Dòng hàng của MỌI hợp đồng còn hiệu lực — ô "Số hợp đồng" trang bìa sổ (BA 14/10, câu 16: nguồn của sổ là Số hợp
     * đồng, thay Số quyết định nhập). Tên hàng ưu tiên tên trong dòng hợp đồng ({@code SYNC_CONTRACT_GOODS.GOODS_NAME},
     * dạng "Gạo hạt dài - tỷ lệ tấm 5% - …" để tách Tỷ lệ tấm), thiếu thì tên danh mục {@code GOODS}; loại hàng cũng
     * lấy theo dòng hợp đồng, thiếu thì theo danh mục. Mùa vụ lưu mã AP_DOMAIN nên đổi ra tên như {@link #findContractGoods}.
     *
     * <p>Trả [CONTRACT_NO, CONTRACT_SIGN_DATE, CONTRACT_NAME, GOODS_CATEGORY_ID, GOODS_ID, GOODS_NAME,
     * MANUFACTURE_YEAR, ORIGIN, CROP_SEASON (tên), GOODS.UOM (mã UNIT), CATEGORY_NAME], hợp đồng ký gần
     * nhất trước. Đơn vị tính lấy từ Danh mục mặt hàng ({@code GOODS.UOM}) — cột {@code SYNC_CONTRACT_GOODS.UOM} mới
     * thêm 14/10 chưa có trong file schema của repo nên không đọc.</p>
     */
    @Query(value = "SELECT c.CONTRACT_NO, c.CONTRACT_SIGN_DATE, c.CONTRACT_NAME,"
            + " NVL(g.GOODS_CATEGORY_ID, gd.GOODS_CATEGORY_ID), g.GOODS_ID, NVL(g.GOODS_NAME, gd.GOODS_NAME),"
            + " g.MANUFACTURE_YEAR, g.ORIGIN,"
            + " NVL((SELECT MAX(d.NAME) FROM AP_DOMAIN d WHERE d.TYPE IN ('CROP_SEASON', 'CROPSEASON')"
            + " AND d.CODE = g.CROP_SEASON), g.CROP_SEASON),"
            + " gd.UOM, gc.CATEGORY_NAME"
            + " FROM SYNC_CONTRACT c JOIN SYNC_CONTRACT_GOODS g ON g.CONTRACT_ID = c.CONTRACT_ID"
            + " LEFT JOIN GOODS gd ON gd.GOODS_ID = g.GOODS_ID"
            + " LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = NVL(g.GOODS_CATEGORY_ID, gd.GOODS_CATEGORY_ID)"
            + " WHERE c.STATUS = 1 AND c.CONTRACT_NO IS NOT NULL"
            + " ORDER BY c.CONTRACT_SIGN_DATE DESC NULLS LAST, c.CONTRACT_NO, g.SEQ_NO", nativeQuery = true)
    List<Object[]> findContractGoodsOptions();

    /**
     * Danh mục đơn vị tính dùng chung ({@code AP_DOMAIN TYPE='UNIT'}) — trả cặp [CODE, NAME]. {@code GOODS.UOM} lưu mã
     * UNIT nên service tự đổi mã sang tên và giữ nguyên mã khi không khớp (cùng cách
     * {@code StockInventoryLookupRepository}).
     */
    @Query(value = "SELECT CODE, NAME FROM AP_DOMAIN WHERE TYPE = 'UNIT' AND STATUS = 1", nativeQuery = true)
    List<Object[]> findUomNames();

    /**
     * Dòng hàng của các quyết định NHẬP — ô "Số quyết định nhập" trang bìa sổ (So-bao-quan.md 06/10, 12/10). QĐ lập
     * trên hệ thống: hàng ở các lưới có cột {@code GOODS_ID} của DOC_HEADER (QĐ nhập #337 dùng lưới ALLOCATION, đo
     * DEV 12/10); QĐ đồng bộ: {@code SYNC_DECISION_DETAIL}. Cùng nguồn với ô Tên hàng BBBGK/BBNTBQ.
     *
     * <p>Trả [DECISION_NO, DECISION_DATE, SUMMARY, GOODS_CATEGORY_ID, GOODS_ID, GOODS_NAME].</p>
     *
     * @param decisionDocTypes loại chứng từ Quyết định nhập (DOC_EXECUTION_CONFIG preservation-decision-doc-types); KHÔNG rỗng
     *                         (IN rỗng không hợp lệ ở Oracle) — người gọi bind mã giữ chỗ khi cấu hình rỗng
     */
    @Query(value = "SELECT DISTINCT h.DOC_NO, h.DOC_DATE, h.ABSTRACT, gd.GOODS_CATEGORY_ID, gd.GOODS_ID, gd.GOODS_NAME"
            + " FROM DOC_HEADER h JOIN DOC_GRID_ATTR a ON a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.FIELD_KEY = 'GOODS_ID'"
            // So chuỗi, không TO_NUMBER(... DEFAULT NULL ON CONVERSION ERROR): JSqlParser của Spring Data không
            // hiểu cú pháp đó, repository lỗi ngay lúc khởi động (12/10).
            + " JOIN GOODS gd ON TO_CHAR(gd.GOODS_ID) = TRIM(a.VALUE)"
            + " WHERE h.DOC_TYPE_CODE IN (:decisionDocTypes) AND h.STATUS = 1"
            + " AND NVL(h.APPROVAL_STATUS, ' ') <> 'DaHuy' AND h.DOC_NO IS NOT NULL"
            + " UNION"
            + " SELECT d.DECISION_NO, d.ISSUE_DATE, d.SUMMARY, gd.GOODS_CATEGORY_ID, gd.GOODS_ID, gd.GOODS_NAME"
            + " FROM SYNC_DECISION d JOIN SYNC_DECISION_DETAIL dd ON dd.DECISION_ID = d.DECISION_ID"
            + " JOIN GOODS gd ON gd.GOODS_ID = dd.GOODS_ID"
            + " WHERE d.STATUS = 1 AND d.DECISION_TYPE = 'NHAP_DAU_THAU'"
            + " ORDER BY 2 DESC NULLS LAST, 1, 6", nativeQuery = true)
    List<Object[]> findDecisionGoods(@Param("decisionDocTypes") Collection<String> decisionDocTypes);

    /**
     * Đếm số biên bản/phiếu (DOC_HEADER) liên quan đến từng sổ theo dõi bảo quản (PRESERVATION_BOOK).
     *
     * <p>Đặc tả tra-cuu-nhat-ky-bao-quan.md:142:
     * Cột "Tổng số BB/phiếu" gồm các biên bản/phiếu động từ DOC_HEADER + các lần ghi nhật ký trong PRESERVATION_LOG.
     * Liên kết qua:
     * 1) Số hợp đồng (CONTRACT_NO), hoặc
     * 2) Nút kho (WAREHOUSE_ID trong DOC_ATTR), hoặc
     * 3) Dòng tồn kho (STOCK_INVENTORY_ID qua STOCK_MOVEMENT).
     * Chỉ đếm các chứng từ nhập (DIRECTION = 'IMPORT') còn hiệu lực (STATUS is null or STATUS <> 0).</p>
     *
     * @param bookIds danh sách ID sổ cần đếm
     * @return danh sách cặp [BOOK_ID, COUNT(DISTINCT DOC_HEADER_ID)]
     */
    @Query(value = """
            SELECT b.BOOK_ID, COUNT(DISTINCT h.DOC_HEADER_ID)
            FROM PRESERVATION_BOOK b
            JOIN DOC_HEADER h ON (
                (b.CONTRACT_NO IS NOT NULL AND (
                    h.CONTRACT_NO = b.CONTRACT_NO
                    OR EXISTS (
                        SELECT 1 FROM DOC_ATTR a
                        WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                          AND a.FIELD_KEY = 'CONTRACT_NO'
                          AND a.VALUE = b.CONTRACT_NO
                    )
                ))
                OR EXISTS (
                    SELECT 1 FROM DOC_ATTR a
                    WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                      AND a.FIELD_KEY = 'WAREHOUSE_ID'
                      AND a.VALUE = TO_CHAR(b.WAREHOUSE_ID)
                )
                OR (
                    b.STOCK_INVENTORY_ID IS NOT NULL
                    AND EXISTS (
                        SELECT 1 FROM STOCK_MOVEMENT sm
                        WHERE sm.STOCK_INVENTORY_ID = b.STOCK_INVENTORY_ID
                          AND (sm.VOUCHER_ID = h.DOC_HEADER_ID OR sm.ORDER_ID = h.DOC_HEADER_ID OR sm.DECISION_ID = h.DOC_HEADER_ID)
                    )
                )
            )
            WHERE b.BOOK_ID IN (:bookIds)
              AND h.DIRECTION = 'IMPORT'
              AND (h.STATUS IS NULL OR h.STATUS <> 0)
              AND h.APPROVAL_STATUS = 'DaDuyet'
            GROUP BY b.BOOK_ID
            """, nativeQuery = true)
    List<Object[]> countDocHeadersByBookIds(@Param("bookIds") List<Long> bookIds);

    /**
     * Lấy danh sách biên bản/phiếu (DOC_HEADER) của các sổ theo dõi bảo quản phục vụ xuất Excel ghép phẳng.
     */
    @Query(value = """
            SELECT b.BOOK_ID, h.DOC_HEADER_ID, h.DOC_TYPE_CODE, h.DOC_NO,
                   h.APPROVED_DATE, h.CREATED_AT, h.CREATED_BY, h.APPROVAL_STATUS,
                   h.ABSTRACT, h.NOTE, h.CONCLUSION,
                   t.NAME AS DOC_TYPE_NAME,
                   NVL((SELECT MAX(d.NAME) FROM AP_DOMAIN d WHERE (d.TYPE LIKE 'INSPECTION_KIND_%' OR d.TYPE = 'INSPECTION_KIND') AND (d.CODE = h.INSPECTION_KIND OR d.VALUE = h.INSPECTION_KIND)), h.INSPECTION_KIND) AS INSPECTION_KIND_NAME,
                   NVL(h.CONTRACT_NO, (SELECT MAX(a.VALUE) FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.FIELD_KEY = 'CONTRACT_NO')) AS CONTRACT_NO
            FROM PRESERVATION_BOOK b
            JOIN DOC_HEADER h ON (
                (b.CONTRACT_NO IS NOT NULL AND (
                    h.CONTRACT_NO = b.CONTRACT_NO
                    OR EXISTS (
                        SELECT 1 FROM DOC_ATTR a
                        WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                          AND a.FIELD_KEY = 'CONTRACT_NO'
                          AND a.VALUE = b.CONTRACT_NO
                    )
                ))
                OR EXISTS (
                    SELECT 1 FROM DOC_ATTR a
                    WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                      AND a.FIELD_KEY = 'WAREHOUSE_ID'
                      AND a.VALUE = TO_CHAR(b.WAREHOUSE_ID)
                )
                OR (
                    b.STOCK_INVENTORY_ID IS NOT NULL
                    AND EXISTS (
                        SELECT 1 FROM STOCK_MOVEMENT sm
                        WHERE sm.STOCK_INVENTORY_ID = b.STOCK_INVENTORY_ID
                          AND (sm.VOUCHER_ID = h.DOC_HEADER_ID OR sm.ORDER_ID = h.DOC_HEADER_ID OR sm.DECISION_ID = h.DOC_HEADER_ID)
                    )
                )
            )
            LEFT JOIN DOC_TYPE t ON t.DOC_TYPE_CODE = h.DOC_TYPE_CODE
            WHERE b.BOOK_ID IN (:bookIds)
              AND h.DIRECTION = 'IMPORT'
              AND (h.STATUS IS NULL OR h.STATUS <> 0)
              AND h.APPROVAL_STATUS = 'DaDuyet'
            ORDER BY b.BOOK_ID, h.CREATED_AT DESC
            """, nativeQuery = true)
    List<Object[]> findDocHeadersByBookIds(@Param("bookIds") Collection<Long> bookIds);

    /**
     * Lấy danh sách BOOK_ID của các sổ thỏa mãn điều kiện chứng từ:
     * Loại kiểm tra (INSPECTION_KIND) và/hoặc Loại biên bản/phiếu (DOC_TYPE_CODE).
     * Phục vụ quy tắc lọc 2 bảng (tra-cuu-nhat-ky-bao-quan.md:147-155).
     */
    @Query(value = """
            SELECT DISTINCT b.BOOK_ID
            FROM PRESERVATION_BOOK b
            JOIN DOC_HEADER h ON (
                (b.CONTRACT_NO IS NOT NULL AND (
                    h.CONTRACT_NO = b.CONTRACT_NO
                    OR EXISTS (
                        SELECT 1 FROM DOC_ATTR a
                        WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                          AND a.FIELD_KEY = 'CONTRACT_NO'
                          AND a.VALUE = b.CONTRACT_NO
                    )
                ))
                OR EXISTS (
                    SELECT 1 FROM DOC_ATTR a
                    WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                      AND a.FIELD_KEY = 'WAREHOUSE_ID'
                      AND a.VALUE = TO_CHAR(b.WAREHOUSE_ID)
                )
                OR (
                    b.STOCK_INVENTORY_ID IS NOT NULL
                    AND EXISTS (
                        SELECT 1 FROM STOCK_MOVEMENT sm
                        WHERE sm.STOCK_INVENTORY_ID = b.STOCK_INVENTORY_ID
                          AND (sm.VOUCHER_ID = h.DOC_HEADER_ID OR sm.ORDER_ID = h.DOC_HEADER_ID OR sm.DECISION_ID = h.DOC_HEADER_ID)
                    )
                )
            )
            WHERE h.DIRECTION = 'IMPORT'
              AND (h.STATUS IS NULL OR h.STATUS <> 0)
              AND h.APPROVAL_STATUS = 'DaDuyet'
              AND (:docTypeCode IS NULL OR UPPER(h.DOC_TYPE_CODE) = UPPER(:docTypeCode))
              AND (:inspectionKind IS NULL OR (
                    UPPER(h.INSPECTION_KIND) = UPPER(:inspectionKind)
                    OR EXISTS (
                        SELECT 1 FROM AP_DOMAIN d
                        WHERE (d.TYPE LIKE 'INSPECTION_KIND_%' OR d.TYPE = 'INSPECTION_KIND')
                          AND (d.CODE = h.INSPECTION_KIND OR d.VALUE = h.INSPECTION_KIND)
                          AND (UPPER(d.NAME) = UPPER(:inspectionKind) OR UPPER(d.CODE) = UPPER(:inspectionKind) OR UPPER(d.VALUE) = UPPER(:inspectionKind))
                    )
              ))
            UNION
            SELECT DISTINCT l.BOOK_ID
            FROM PRESERVATION_LOG l
            WHERE :docTypeCode IS NULL
              AND :inspectionKind IS NOT NULL
              AND (
                    (UPPER(:inspectionKind) IN ('2', 'DINH_KY', 'ĐỊNH KỲ', 'PERIODIC') AND l.CHECK_TYPE IN ('NGAY', 'TUAN', 'THANG', 'QUY', 'NAM', '0', '1', '2', '3', '4', 'DINH_KY'))
                    OR (UPPER(:inspectionKind) IN ('3', 'DOT_XUAT', 'ĐỘT XUẤT', 'ADHOC') AND l.CHECK_TYPE IN ('DOT_XUAT', '5'))
              )
            """, nativeQuery = true)
    List<Long> findBookIdsMatchingDocs(@Param("docTypeCode") String docTypeCode, @Param("inspectionKind") String inspectionKind);

    /**
     * Họ tên của các tài khoản đồng bộ — cặp [USERNAME viết hoa, FULL_NAME]. Sổ lập trước 16/10 lưu ô thủ kho bằng TÊN
     * ĐĂNG NHẬP (vd {@code thukho09}) nên màn Xem / bản in M05-HD hiện mã tài khoản thay vì họ tên (tester 21/10).
     * {@code usernames} đã viết hoa.
     */
    @Query(value = "SELECT UPPER(USERNAME), MAX(FULL_NAME) FROM SYNC_USER"
            + " WHERE UPPER(USERNAME) IN (:usernames) AND FULL_NAME IS NOT NULL GROUP BY UPPER(USERNAME)",
            nativeQuery = true)
    List<Object[]> findFullNamesByUsernames(@Param("usernames") Collection<String> usernames);
}
