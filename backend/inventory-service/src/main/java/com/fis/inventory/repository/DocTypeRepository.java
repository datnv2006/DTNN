package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.DocType;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Repository Danh mục loại chứng từ (DOC_TYPE) — chỉ đọc. */
@Repository
public interface DocTypeRepository extends BaseRepository<DocType, Long> {

    Optional<DocType> findFirstByDocTypeCode(String docTypeCode);
}
