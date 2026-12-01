package com.fis.category.repository;

import com.fis.category.entity.DocFieldKey;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocFieldKeyRepository extends BaseRepository<DocFieldKey, Long> {

    @Query("""
        select case when count(f) > 0 then true else false end
        from DocFieldKey f
        where upper(f.fieldKey) = upper(:fieldKey)
        """)
    boolean existsByFieldKey(@Param("fieldKey") String fieldKey);

    /** Field id thực tế là {@code docFieldKeyId} nên dùng @Query thay vì derived-by-property "Id". */
    @Query("select case when count(f) > 0 then true else false end from DocFieldKey f "
            + "where upper(f.fieldKey) = upper(:fieldKey) and f.docFieldKeyId <> :id")
    boolean existsByFieldKeyAndIdNot(@Param("fieldKey") String fieldKey, @Param("id") Long id);

    @Query("""
        select f
        from DocFieldKey f
        where upper(f.fieldKey) = upper(:fieldKey)
        """)
    Optional<DocFieldKey> findByFieldKey(@Param("fieldKey") String fieldKey);
}
