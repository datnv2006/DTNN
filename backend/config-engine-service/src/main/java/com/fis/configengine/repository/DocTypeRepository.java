package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocType;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Đọc CHỈ ĐỌC danh mục Loại chứng từ (bảng DOC_TYPE do category-service sở hữu CRUD). */
@Repository
public interface DocTypeRepository extends BaseRepository<DocType, Long> {

    @org.springframework.data.jpa.repository.Query("""
        select d
        from DocType d
        where upper(d.code) = upper(:code)
        """)
    Optional<DocType> findByCodeIgnoreCase(@org.springframework.data.repository.query.Param("code") String code);
}
