package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocTypeField;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Đọc CHỈ ĐỌC trường/cột lưới của loại chứng từ (bảng DOC_TYPE_FIELD do category-service sở hữu CRUD). */
@Repository
public interface DocTypeFieldRepository extends BaseRepository<DocTypeField, Long> {

    List<DocTypeField> findByDocTypeId(Long docTypeId);
}
