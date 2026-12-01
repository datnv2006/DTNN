package com.fis.configengine.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.configengine.entity.DocContent;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/** Repository nội dung soạn thảo dài của chứng từ động (DOC_CONTENT). Ghi upsert-theo-key như DOC_ATTR. */
@Repository
public interface DocContentRepository extends BaseRepository<DocContent, Long> {

    List<DocContent> findByDocHeaderId(Long docHeaderId);

    /** Nội dung của nhiều chứng từ — nạp theo lô ({@code DocReadCache}). */
    List<DocContent> findByDocHeaderIdIn(java.util.Collection<Long> docHeaderIds);

    /** Chỉ vài khoá của nhiều chứng từ — {@code DocReadCache}. */
    List<DocContent> findByDocHeaderIdInAndFieldKeyIn(java.util.Collection<Long> docHeaderIds,
                                                      java.util.Collection<String> fieldKeys);

    DocContent findByDocHeaderIdAndFieldKey(Long docHeaderId, String fieldKey);

    void deleteByDocHeaderId(Long docHeaderId);

    /** Stamp audit khi xoá mềm chứng từ cha — không xoá dòng. */
    @Modifying(clearAutomatically = true)
    @Query("update DocContent c set c.updatedBy = :updatedBy, c.updatedAt = :updatedAt where c.docHeaderId = :docHeaderId")
    int touchByDocHeaderId(@Param("docHeaderId") Long docHeaderId, @Param("updatedBy") String updatedBy,
                           @Param("updatedAt") LocalDateTime updatedAt);
}
