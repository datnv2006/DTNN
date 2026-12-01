package com.fis.category.repository;

import com.fis.category.entity.DossierType;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * @author system
 * @since 2026-07-28
 */
@Repository
public interface DossierTypeRepository extends BaseRepository<DossierType, Long> {

    boolean existsByCode(String code);

    /** Field id thực tế là {@code dossierTypeId} nên dùng @Query thay vì derived-by-property "Id". */
    @Query("select case when count(d) > 0 then true else false end from DossierType d "
            + "where upper(d.code) = upper(:code) and d.dossierTypeId <> :id")
    boolean existsByCodeAndIdNot(@Param("code") String code, @Param("id") Long id);

    Optional<DossierType> findByCode(String code);

    List<DossierType> findByStatusOrderByCodeAsc(Integer status);
}
