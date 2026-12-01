package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocFieldKey;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Đọc CHỈ ĐỌC từ điển trường toàn hệ thống (bảng DOC_FIELD_KEY do category-service sở hữu CRUD). */
@Repository
public interface DocFieldKeyRepository extends BaseRepository<DocFieldKey, Long> {

    List<DocFieldKey> findByFieldKeyIn(Collection<String> fieldKeys);
}
