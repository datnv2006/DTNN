package com.fis.category.repository;

import com.fis.category.entity.DocumentLink;
import com.fis.category.model.response.RegulationTypeAttachmentRes;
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
     * Tìm tất cả links theo object type và danh sách object ID
     */
    List<DocumentLink> findByObjectTypeAndObjectIdIn(String objectType, Collection<Long> objectIds);

    /** Tìm các liên kết của một document để kiểm tra và dọn dữ liệu liên quan. */
    List<DocumentLink> findByDocumentId(Long documentId);

    /**
     * Xóa tất cả links theo object type và object ID
     */
    void deleteByObjectTypeAndObjectId(String objectType, Long objectId);

    /**
     * Batch-fetch tài liệu đính kèm cho danh sách objectId theo objectType.
     * Join với DOCUMENT để lấy noiDung (DESCRIPTION) và tenFile (DOCUMENT_NAME).
     * Dùng cho màn danh sách phân trang — tránh N+1 query.
     */
    @Query("""
            SELECT new com.fis.category.model.response.RegulationTypeAttachmentRes(
                dl.linkId,
                dl.documentId,
                dl.objectId,
                d.description,
                d.documentName,
                (SELECT MAX(f.fileSize) FROM DocumentFile f WHERE f.documentId = dl.documentId)
            )
            FROM DocumentLink dl
            JOIN Document d ON d.documentId = dl.documentId
            WHERE dl.objectType = :objectType
              AND dl.objectId IN :objectIds
            ORDER BY dl.objectId, dl.linkId
            """)
    List<RegulationTypeAttachmentRes> findAttachmentsByObjectTypeAndObjectIds(
            @Param("objectType") String objectType,
            @Param("objectIds") Collection<Long> objectIds
    );
}

