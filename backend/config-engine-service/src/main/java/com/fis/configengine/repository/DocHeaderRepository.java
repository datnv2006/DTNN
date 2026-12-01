package com.fis.configengine.repository;

import com.fis.configengine.entity.DocHeader;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository Biên bản nhập/xuất hàng (BUSINESS_MINUTES).
 */
@Repository
public interface DocHeaderRepository extends BaseRepository<DocHeader, Long> {

    /** Tính cả bản đã xoá mềm: UNIQUE(DIRECTION, DOC_NO) ở DB vẫn giữ các dòng STATUS=0. */
    boolean existsByDirectionAndDocNo(String direction, String docNo);

    /** Như {@link #existsByDirectionAndDocNo} nhưng bỏ qua chính chứng từ đang sửa. */
    boolean existsByDirectionAndDocNoAndDocHeaderIdNot(String direction, String docNo, Long docHeaderId);

    /** Phiếu nguồn của Thẻ kho — tra theo (chiều, số phiếu), UNIQUE(DIRECTION, DOC_NO) nên tối đa 1 kết quả. */
    Optional<DocHeader> findByDirectionAndDocNo(String direction, String docNo);

    /** Chứng từ mang luồng quy trình có Số chứng từ = {@code docNo} (vd QĐ nhập hàng, Lệnh nhập kho), mới nhất trước. */
    List<DocHeader> findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(String docNo);

    /** Chứng từ mang luồng quy trình thuộc hợp đồng {@code contractNo} (cột {@code DOC_HEADER.CONTRACT_NO}), mới nhất trước. */
    List<DocHeader> findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(String contractNo);

    /**
     * Bước dự phòng khi không khớp cột: Số hợp đồng ở {@code DOC_ATTR} (khoá STORAGE=ATTR — Lệnh/Phiếu nhập kho lập qua
     * màn). Chỉ chứng từ còn hiệu lực mang luồng, ĐÚNG chiều {@code direction}, và loại KHÔNG có luật {@code QUALITY_POLICY}
     * (biên bản QLCL / bàn giao hồ sơ tự mang luồng riêng, không phải luồng nhập hàng để mượn). Mới nhất trước.
     */
    @Query("""
            select h from DocHeader h
             where h.processKey is not null and (h.status is null or h.status <> 0) and h.direction = :direction
               and exists (select 1 from DocAttr a where a.docHeaderId = h.docHeaderId
                            and a.fieldKey = 'CONTRACT_NO' and a.value = :contractNo)
               and not exists (select 1 from DocType t, DocTypeField f, DocFieldRule r
                                where t.code = h.docTypeCode and f.docTypeId = t.docTypeId
                                  and r.docTypeFieldId = f.docTypeFieldId and r.ruleKind = 'QUALITY_POLICY'
                                  and r.status = 1 and f.status = 1)
             order by h.docHeaderId desc
            """)
    List<DocHeader> findActiveCarriersByContractNoInAttr(@Param("contractNo") String contractNo,
                                                         @Param("direction") String direction);

    /**
     * Biên bản bàn giao hồ sơ (loại {@code docTypeCodes} — QUALITY_POLICY kind HANDOVER) Đã duyệt có Số chứng từ =
     * {@code docNo}, mới nhất trước.
     */
    @Query(value = """
            SELECT h.DOC_HEADER_ID FROM DOC_HEADER h
             WHERE h.DOC_TYPE_CODE IN (:docTypeCodes) AND h.DOC_NO = :docNo AND h.STATUS = 1 AND h.APPROVAL_STATUS = 'DaDuyet'
             ORDER BY h.DOC_HEADER_ID DESC
            """, nativeQuery = true)
    List<Long> findApprovedHandoverIdsByDocNo(@Param("docTypeCodes") java.util.Collection<String> docTypeCodes,
                                              @Param("docNo") String docNo);

    /** Như {@link #findByDirectionAndDocNo} nhưng trả danh sách — DB chưa có UNIQUE thì bản trùng không làm nổ truy vấn. */
    List<DocHeader> findByDirectionAndDocNoOrderByDocHeaderIdDesc(String direction, String docNo);

    /** Chứng từ loại {@code docTypeCodes} trỏ về phiếu {@code voucherNo} qua VOUCHER_NO (vd Nhập hàng vào kho của 1 PNK). */
    List<DocHeader> findByDocTypeCodeInAndVoucherNoAndStatus(java.util.Collection<String> docTypeCodes, String voucherNo,
                                                             Integer status);

    /** Chứng từ loại {@code docTypeCode} cùng mã nhánh {@code branchKey} (DOC_HEADER.BRANCH_KEY) — luật một bản / nhánh. */
    List<DocHeader> findByDocTypeCodeAndBranchKeyAndStatus(String docTypeCode, String branchKey, Integer status);

    /** Chứng từ theo chiều còn hiệu lực chưa có mã nhánh, id tăng dần sau {@code afterId} — gán mã nhánh dữ liệu cũ một lần. */
    List<DocHeader> findByDirectionAndStatusAndBranchKeyIsNullAndDocHeaderIdGreaterThanOrderByDocHeaderIdAsc(
            String direction, Integer status, Long afterId, org.springframework.data.domain.Pageable page);

    /**
     * Quyết định (thuộc {@code docTypeCodes}) mà trường {@code DECISION_NO} lưu đúng {@code decisionNo} — Quyết định xuất
     * hàng lưu số văn bản QLVB ở trường này, còn {@code DOC_NO} là số tự sinh nên tra theo DOC_NO không thấy. Mới nhất trước.
     */
    @Query(value = """
            SELECT h.* FROM DOC_HEADER h
              JOIN DOC_ATTR a ON a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.FIELD_KEY = 'DECISION_NO'
             WHERE h.DIRECTION = :direction AND h.DOC_TYPE_CODE IN (:docTypeCodes) AND a.VALUE = :decisionNo
             ORDER BY h.DOC_HEADER_ID DESC
            """, nativeQuery = true)
    List<DocHeader> findDecisionsByDecisionNo(@Param("direction") String direction,
                                             @Param("docTypeCodes") List<String> docTypeCodes,
                                             @Param("decisionNo") String decisionNo);

    /**
     * Chứng từ có Số chứng từ / Số lệnh / Số quyết định = {@code key} (không phân biệt hoa thường), id nhỏ trước — mở form
     * theo số ({@code render?key=}). Thay cho nạp cả bảng rồi lọc trong bộ nhớ.
     */
    @Query("""
            select h from DocHeader h
             where upper(h.docNo) = upper(:key) or upper(h.orderNo) = upper(:key) or upper(h.decisionNo) = upper(:key)
             order by h.docHeaderId
            """)
    List<DocHeader> findByAnyNumberIgnoreCase(@Param("key") String key, org.springframework.data.domain.Pageable pageable);

    /** Chứng từ còn hiệu lực — STATUS=0 là đã xoá mềm, coi như không tồn tại. */
    @Query("select h from DocHeader h where h.docHeaderId = :id and (h.status is null or h.status <> 0)")
    Optional<DocHeader> findActiveById(@Param("id") Long id);

    @Query("""
            select case when count(h) > 0 then true else false end
            from DocHeader h where h.docHeaderId = :id and (h.status is null or h.status <> 0)
            """)
    boolean existsActiveById(@Param("id") Long id);

    /**
     * Kho ({@code WAREHOUSE_ID}) của các chứng từ KHÁC còn hiệu lực cùng Số hợp đồng — ô của form (vd BB kiểm tra hồ sơ kỹ
     * thuật) hoặc cùng dòng lưới (vd gói thầu của QĐ nhập kho). Mới nhất trước. Nguồn kho dự phòng khi tra người ký cho
     * chứng từ không có ô kho lẫn liên kết (BB lắp dựng vận hành trước khi nhập kho: md ẩn Điểm kho, không có QĐ/Lệnh).
     *
     * <p>Không dùng {@code TO_NUMBER(... DEFAULT NULL ON CONVERSION ERROR)}: JSqlParser của Spring Data không hiểu cú pháp
     * đó nên repository lỗi ngay lúc khởi động ({@code The query you provided is not a valid SQL Query}). Thay bằng
     * {@code CASE WHEN REGEXP_LIKE(...)} — chỉ ép kiểu giá trị toàn chữ số, còn lại là NULL (cùng kết quả).</p>
     */
    @Query(value = """
            SELECT WH FROM (
              SELECT CASE WHEN REGEXP_LIKE(TRIM(a2.VALUE), '^[0-9]+$') THEN TO_NUMBER(TRIM(a2.VALUE)) END WH, h.DOC_HEADER_ID ID
                FROM DOC_ATTR a1
                JOIN DOC_ATTR a2 ON a2.DOC_HEADER_ID = a1.DOC_HEADER_ID AND a2.FIELD_KEY = 'WAREHOUSE_ID'
                JOIN DOC_HEADER h ON h.DOC_HEADER_ID = a1.DOC_HEADER_ID
               WHERE NVL(h.STATUS, 1) <> 0 AND h.DOC_HEADER_ID <> :selfId
                 AND a1.FIELD_KEY = 'CONTRACT_NO' AND a1.VALUE = :contractNo
              UNION ALL
              SELECT CASE WHEN REGEXP_LIKE(TRIM(g2.VALUE), '^[0-9]+$') THEN TO_NUMBER(TRIM(g2.VALUE)) END WH, h.DOC_HEADER_ID ID
                FROM DOC_GRID_ATTR g1
                JOIN DOC_GRID_ATTR g2 ON g2.DOC_HEADER_ID = g1.DOC_HEADER_ID AND g2.GRID_KEY = g1.GRID_KEY
                 AND g2.ROW_NO = g1.ROW_NO AND g2.FIELD_KEY = 'WAREHOUSE_ID'
                JOIN DOC_HEADER h ON h.DOC_HEADER_ID = g1.DOC_HEADER_ID
               WHERE NVL(h.STATUS, 1) <> 0 AND h.DOC_HEADER_ID <> :selfId
                 AND g1.FIELD_KEY = 'CONTRACT_NO' AND g1.VALUE = :contractNo
            ) WHERE WH IS NOT NULL ORDER BY ID DESC
            """, nativeQuery = true)
    List<Number> findWarehouseIdsOfSameContract(@Param("contractNo") String contractNo, @Param("selfId") Long selfId);

    /**
     * Lấy biên bản để đổi trạng thái (gửi duyệt / phê duyệt / từ chối / hủy) — KHÓA DÒNG
     * (SELECT ... FOR UPDATE WAIT 30).
     *
     * <p>{@code DOC_HEADER} không có cột version: thiếu khóa thì hai người ký hai bước song song
     * cùng lúc, người lưu sau ghi đè trạng thái người lưu trước (vd {@code Đã duyệt} bị lưu lại
     * thành {@code Chờ duyệt}). Chờ tối đa 30 giây vì thao tác đang giữ khóa có gọi sang bpm-service.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "30000"))
    @Query("select h from DocHeader h where h.docHeaderId = :id and (h.status is null or h.status <> 0)")
    Optional<DocHeader> findByIdForUpdate(@Param("id") Long id);
}
