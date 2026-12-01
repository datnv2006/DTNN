package com.fis.configengine.repository;

import com.fis.configengine.entity.DocTypeLookupMap;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Đọc CHỈ ĐỌC ánh xạ kết quả lấy dữ liệu ngoài (DOC_TYPE_LOOKUP_MAP do category-service sở hữu CRUD). */
@Repository
public interface DocTypeLookupMapRepository extends BaseRepository<DocTypeLookupMap, Long> {

    List<DocTypeLookupMap> findByDocTypeLookupIdIn(Collection<Long> docTypeLookupIds);
}
