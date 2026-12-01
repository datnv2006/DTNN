package com.fis.configengine.repository;

import com.fis.configengine.entity.DocumentLink;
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

@Repository
public interface DocumentLinkRepository extends BaseRepository<DocumentLink, Long> {

    /**
     * Tìm tất cả links theo object type và object ID
     */
    List<DocumentLink> findByObjectTypeAndObjectId(String objectType, Long objectId);

    /**
     * Xóa tất cả links theo object type và object ID
     */
    void deleteByObjectTypeAndObjectId(String objectType, Long objectId);

    /** Mọi link trỏ tới một document — để biết document thuộc chứng từ nào. */
    List<DocumentLink> findByDocumentId(Long documentId);

    void deleteByDocumentId(Long documentId);

    /** Links của một object theo vai trò, mới nhất trước — vd bản văn bản đã đóng băng lúc gửi duyệt. */
    List<DocumentLink> findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
            String objectType, Long objectId, String linkRole);

    /**
     * KHÓA DÒNG link bản trình của vòng duyệt (SELECT ... FOR UPDATE WAIT 60) để các lượt cập nhật
     * chữ ký lên văn bản của CÙNG một biên bản chạy lần lượt: hai người ký song song cùng lúc mà
     * sinh chồng nhau thì còn lại 2 bản có chữ ký, bản mới nhất có thể thiếu một chữ ký. Khóa link
     * chứ không khóa {@code DOC_HEADER} để việc sinh văn bản (vài giây) không bắt người phê duyệt
     * kế tiếp phải chờ.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "60000"))
    @Query("select l from DocumentLink l where l.linkId = :id")
    Optional<DocumentLink> findByIdForUpdate(@Param("id") Long id);
}
