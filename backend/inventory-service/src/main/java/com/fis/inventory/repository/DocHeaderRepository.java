package com.fis.inventory.repository;

import com.fis.inventory.entity.DocHeader;
import com.fis.data.repository.BaseRepository;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository Biên bản nhập/xuất hàng (BUSINESS_MINUTES).
 */
@Repository
public interface DocHeaderRepository extends BaseRepository<DocHeader, Long> {

    /** Tính cả bản đã xoá mềm: UNIQUE(DIRECTION, DOC_NO) ở DB vẫn giữ các dòng STATUS=0. */
    boolean existsByDirectionAndDocNo(String direction, String docNo);

    /** Phiếu nguồn của Thẻ kho — tra theo (chiều, số phiếu), UNIQUE(DIRECTION, DOC_NO) nên tối đa 1 kết quả. */
    Optional<DocHeader> findByDirectionAndDocNo(String direction, String docNo);

    /** Chứng từ còn hiệu lực — STATUS=0 là đã xoá mềm, coi như không tồn tại. */
    @Query("select h from DocHeader h where h.docHeaderId = :id and (h.status is null or h.status <> 0)")
    Optional<DocHeader> findActiveById(@Param("id") Long id);

    @Query("""
            select case when count(h) > 0 then true else false end
            from DocHeader h where h.docHeaderId = :id and (h.status is null or h.status <> 0)
            """)
    boolean existsActiveById(@Param("id") Long id);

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
