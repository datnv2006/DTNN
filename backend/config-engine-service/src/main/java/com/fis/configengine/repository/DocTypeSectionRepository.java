package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocTypeSection;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Đọc CHỈ ĐỌC danh mục Khối trường (DOC_TYPE_SECTION do category-service sở hữu CRUD).
 */
@Repository
public interface DocTypeSectionRepository extends BaseRepository<DocTypeSection, Long> {

    List<DocTypeSection> findByDocTypeId(Long docTypeId);
}
