package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocTypeGrid;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Đọc CHỈ ĐỌC lưới trong form của loại chứng từ (bảng DOC_TYPE_GRID do category-service sở hữu CRUD). */
@Repository
public interface DocTypeGridRepository extends BaseRepository<DocTypeGrid, Long> {

    List<DocTypeGrid> findByDocTypeId(Long docTypeId);
}
