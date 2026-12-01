package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocTypeListCol;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Đọc cấu hình cột / tìm kiếm màn danh sách theo mã chứng từ. */
@Repository
public interface DocTypeListColRepository extends BaseRepository<DocTypeListCol, Long> {

    @Query("""
            SELECT c FROM DocTypeListCol c, DocType t
            WHERE t.docTypeId = c.docTypeId
              AND UPPER(t.code) = UPPER(:docTypeCode)
              AND (c.status IS NULL OR c.status <> 0)
            """)
    List<DocTypeListCol> findActiveByDocTypeCode(@Param("docTypeCode") String docTypeCode);
}
