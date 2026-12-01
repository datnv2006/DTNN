package com.fis.configengine.repository;

import com.fis.configengine.entity.DocCrossRef;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/** Repository Liên kết chéo chứng từ (DOC_CROSS_REF). */
@Repository
public interface DocCrossRefRepository extends BaseRepository<DocCrossRef, Long> {

    /**
     * Sắp theo KHÓA CHÍNH {@code CROSS_REF_ID}, không phải {@code LINK_ID}.
     *
     * <p>Từng tên là {@code ...OrderByCrossRefIdAsc} và **sập service lúc khởi động** suốt từ
     * 2026-08-13 (commit da965c3 đổi LINK_ID -> CROSS_REF_ID, sửa entity mà quên tên method).
     * Chỉ lộ ra ngày 2026-08-21 khi import-service được deploy lại lần đầu kể từ đó:
     * Spring Data suy câu truy vấn từ TÊN METHOD nên sai tên là
     * {@code PropertyReferenceException} lúc dựng context, KHÔNG phải lỗi biên dịch.
     * Đổi cột của bảng nào thì phải grep tên cột đó trong cả tên method của repository.</p>
     */
    List<DocCrossRef> findByDocHeaderIdOrderByCrossRefIdAsc(Long docHeaderId);

    /** Chứng từ cha của một vai (vd Quyết định mà chứng từ này thực hiện theo). */
    List<DocCrossRef> findByDocHeaderIdAndLinkType(Long docHeaderId, String linkType);

    /** Liên kết của nhiều chứng từ theo nhiều vai — một lần truy vấn cho cả trang danh sách. */
    List<DocCrossRef> findByDocHeaderIdInAndLinkTypeIn(Collection<Long> docHeaderIds, Collection<String> linkTypes);

    /** Chứng từ con trỏ tới chứng từ này theo một vai. */
    List<DocCrossRef> findByLinkDocHeaderIdAndLinkType(Long linkDocHeaderId, String linkType);

    /** Mọi liên kết (mọi vai) của nhiều chứng từ — nạp theo lô cho cây / trạng thái thực hiện ({@code DocReadCache}). */
    List<DocCrossRef> findByDocHeaderIdIn(Collection<Long> docHeaderIds);

    /** Mọi liên kết (mọi vai) trỏ tới nhiều chứng từ — nạp theo lô cho cây / trạng thái thực hiện ({@code DocReadCache}). */
    List<DocCrossRef> findByLinkDocHeaderIdIn(Collection<Long> linkDocHeaderIds);

    @Transactional
    @Modifying
    void deleteByDocHeaderId(Long docHeaderId);

    /** Stamp audit khi xoá mềm chứng từ cha — không xoá dòng. */
    @Modifying(clearAutomatically = true)
    @Query("update DocCrossRef r set r.updatedBy = :updatedBy, r.updatedAt = :updatedAt where r.docHeaderId = :docHeaderId")
    int touchByDocHeaderId(@Param("docHeaderId") Long docHeaderId, @Param("updatedBy") String updatedBy,
                           @Param("updatedAt") LocalDateTime updatedAt);

    /** Xoá liên kết một vai — trường liên kết ghi lại vai của nó, không đụng liên kết vai khác. */
    @Transactional
    @Modifying
    void deleteByDocHeaderIdAndLinkType(Long docHeaderId, String linkType);
}
