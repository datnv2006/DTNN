package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocFieldRule;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Đọc CHỈ ĐỌC luật kiểm tra trường (bảng DOC_FIELD_RULE do category-service sở hữu CRUD). */
@Repository
public interface DocFieldRuleRepository extends BaseRepository<DocFieldRule, Long> {

    List<DocFieldRule> findByDocTypeFieldIdIn(Collection<Long> docTypeFieldIds);
}
