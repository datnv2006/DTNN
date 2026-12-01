package com.fis.inventory.repository;

import com.fis.inventory.entity.DocumentFile;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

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

    /**
     * Tìm file theo file ID
     * 
     * @param fileId ID của file
     * @return Optional file
     */
    Optional<DocumentFile> findByFileId(Long fileId);

    /** File của một lô document — màn Quản lý chứng thư kiểm mỗi tệp đính kèm đã có file upload xong. */
    List<DocumentFile> findByDocumentIdIn(Collection<Long> documentIds);
}
