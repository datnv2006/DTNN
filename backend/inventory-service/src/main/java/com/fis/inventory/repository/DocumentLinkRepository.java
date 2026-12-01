package com.fis.inventory.repository;

import com.fis.inventory.entity.DocumentLink;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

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

    List<DocumentLink> findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc(
            String objectType, Long objectId, String linkRole);

    List<DocumentLink> findByDocumentIdInAndObjectType(Collection<Long> documentIds, String objectType);

    void deleteByObjectTypeAndObjectIdAndLinkRole(String objectType, Long objectId, String linkRole);

    void deleteByDocumentIdAndObjectType(Long documentId, String objectType);

    /** Xóa mọi link của một document — gọi khi xóa hẳn document để không còn link trỏ vào bản ghi đã mất. */
    void deleteByDocumentId(Long documentId);

    /** Chỉ gỡ link của đúng một bản ghi (không đụng link của bản ghi khác trỏ cùng document). */
    void deleteByDocumentIdAndObjectTypeAndObjectId(Long documentId, String objectType, Long objectId);

    /** Mọi link của một lô document — kiểm tra document có đang gắn vào bản ghi khác không (màn Quản lý chứng thư). */
    List<DocumentLink> findByDocumentIdIn(Collection<Long> documentIds);

    /**
     * Số tài liệu theo từng bản ghi — trả cặp [OBJECT_ID, COUNT]. Danh sách phân trang đếm cả trang bằng 1 query thay vì
     * N+1.
     */
    @Query("select l.objectId, count(l) from DocumentLink l where l.objectType = :objectType "
            + "and l.linkRole = :linkRole and l.objectId in :objectIds group by l.objectId")
    List<Object[]> countByObjectIds(@Param("objectType") String objectType, @Param("linkRole") String linkRole,
            @Param("objectIds") Collection<Long> objectIds);
}
