package com.fis.category.repository;

import com.fis.category.entity.DocType;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * @author system
 * @since 2026-07-28
 */
@Repository
public interface DocTypeRepository extends BaseRepository<DocType, Long> {

    @Query("""
    select case when count(d) > 0 then true else false end
    from DocType d
    where upper(d.code) = upper(:code)
    """)
    boolean existsByCode(@Param("code") String code);

    /** Field id thực tế là {@code docTypeId} nên dùng @Query thay vì derived-by-property "Id". */
    @Query("select case when count(d) > 0 then true else false end from DocType d "
            + "where upper(d.code) = upper(:code) and d.docTypeId <> :id")
    boolean existsByCodeAndIdNot(@Param("code") String code, @Param("id") Long id);

    @Query("""
        select d
        from DocType d
        where upper(d.code) = upper(:code)
        """)
    Optional<DocType> findByCode(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DocType d where upper(d.code) = upper(:code)")
    Optional<DocType> findByCodeForConfigUpdate(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DocType d where d.docTypeId = :id")
    Optional<DocType> findByIdForConfigUpdate(@Param("id") Long id);

    /** Dấu thời gian sửa cuối — một truy vấn nhẹ để biết bản cache của chứng từ còn mới không. */
    @Query("select d.updatedAt from DocType d where upper(d.code) = upper(:code)")
    Optional<LocalDateTime> findUpdatedAtByCode(@Param("code") String code);

    @Query("select d.updatedAt from DocType d where d.docTypeId = :id")
    Optional<LocalDateTime> findUpdatedAtById(@Param("id") Long id);
}
