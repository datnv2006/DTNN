package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.RegulationType;
import org.springframework.stereotype.Repository;

/** Repository CHỈ ĐỌC danh mục QCVN - TCVN (REGULATION_TYPES) — tra Văn bản pháp lý theo hàng. */
@Repository
public interface RegulationTypeRepository extends BaseRepository<RegulationType, Long> {
}
