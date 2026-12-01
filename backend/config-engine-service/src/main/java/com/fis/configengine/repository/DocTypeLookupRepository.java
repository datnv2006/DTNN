package com.fis.configengine.repository;

import com.fis.configengine.entity.DocTypeLookup;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Đọc CHỈ ĐỌC cấu hình "Lấy dữ liệu ngoài" (DOC_TYPE_LOOKUP do category-service sở hữu CRUD). */
@Repository
public interface DocTypeLookupRepository extends BaseRepository<DocTypeLookup, Long> {

    List<DocTypeLookup> findByDocTypeId(Long docTypeId);
}
