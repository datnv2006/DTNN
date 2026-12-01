package com.fis.category.repository;

import com.fis.category.entity.InspectionOrg;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository Tổ chức đánh giá sự phù hợp (INSPECTION_ORG).
 *
 * <p>Các truy vấn kiểm tra trùng MST phải được gọi trong {@code DataScopeContext.runUnscoped(...)}
 * (CLAUDE.md §16b) — nếu không, bản ghi trùng của người khác bị lọc mất và INSERT vỡ unique constraint.</p>
 */
@Repository
public interface InspectionOrgRepository extends BaseRepository<InspectionOrg, Long> {

    boolean existsByTaxCode(String taxCode);

    boolean existsByTaxCodeAndIdNot(String taxCode, Long id);

    Optional<InspectionOrg> findByTaxCode(String taxCode);
}
