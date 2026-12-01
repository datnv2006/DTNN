package com.fis.category.repository;

import com.fis.category.entity.DossierTypeDoc;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-08-11
 */
@Repository
public interface DossierTypeDocRepository extends BaseRepository<DossierTypeDoc, Long> {

    List<DossierTypeDoc> findByDossierTypeIdOrderBySeqNoAsc(Long dossierTypeId);

    /** Nạp checklist cho nhiều loại hồ sơ trong 1 query — tránh N+1 khi search/export. */
    List<DossierTypeDoc> findByDossierTypeIdInOrderByDossierTypeIdAscSeqNoAsc(Collection<Long> dossierTypeIds);

    void deleteByDossierTypeId(Long dossierTypeId);
}
