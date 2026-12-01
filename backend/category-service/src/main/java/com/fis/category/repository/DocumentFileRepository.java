package com.fis.category.repository;

import com.fis.category.entity.DocumentFile;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

/**
 * Repository cho DocumentFile entity
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Repository
public interface DocumentFileRepository extends BaseRepository<DocumentFile, Long> {

    /**
     * Tìm tất cả file theo document ID
     * 
     * @param documentId ID của document
     * @return Danh sách file
     */
    List<DocumentFile> findByDocumentId(Long documentId);

    List<DocumentFile> findByDocumentIdInOrderByUploadedAtAsc(Collection<Long> documentIds);

    /**
     * Tìm file theo file ID
     * 
     * @param fileId ID của file
     * @return Optional file
     */
    Optional<DocumentFile> findByFileId(Long fileId);
}
