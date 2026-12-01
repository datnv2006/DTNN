package com.business.common.repository;

import com.business.common.entity.SyncSupplier;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository cho bảng {@link SyncSupplier} (đồng bộ nhà thầu / nhà cung cấp).
 *
 * <p>Service này <b>CHỈ ĐỌC</b> — ghi do hệ thống hợp đồng phụ trách;
 * {@code SUPPLIER_CODE} là khoá đối soát.</p>
 *
 * @author system
 */
@Repository
public interface SyncSupplierRepository extends BaseRepository<SyncSupplier, Long> {

    /** Tra theo mã nhà thầu (khoá đối soát khi đồng bộ lại). */
    Optional<SyncSupplier> findBySupplierCode(String supplierCode);

    /** Lấy theo mã số thuế — trợ giúp đối soát khi NCC thay mã nội bộ nhưng giữ MST. */
    List<SyncSupplier> findByTaxCode(String taxCode);
}