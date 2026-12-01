package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocTemplateField;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository mirror CHỈ ĐỌC cho {@code DOC_TEMPLATE_FIELD} — ánh xạ placeholder trong mẫu DOCX
 * sang trường dữ liệu. Dùng trong Phase 2 — sinh văn bản từ mẫu MinIO.
 *
 * @author system
 * @since 2026-09-23
 */
@Repository
public interface DocTemplateFieldRepository extends BaseRepository<DocTemplateField, Long> {

    /**
     * Lấy tất cả mapping placeholder của một loại chứng từ.
     *
     * @param docTypeId ID loại chứng từ
     * @return danh sách template field config
     */
    List<DocTemplateField> findByDocTypeId(Long docTypeId);
}
