package com.business.common.repository;

import com.business.common.entity.SyncContract;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Repository cho bảng {@link SyncContract} (đồng bộ hợp đồng mua hàng DTQG).
 *
 * <p>Service này <b>CHỈ ĐỌC</b> — ghi do hệ thống Quản lý hợp đồng phụ trách;
 * {@code CONTRACT_NO} là khoá đối soát. Chứng từ nối sang {@code SYNC_CONTRACT}
 * bằng {@code (CONTRACT_NO, CONTRACT_SIGN_DATE)} (cùng tên cột {@code DOC_HEADER}).</p>
 *
 * @author system
 */
@Repository
public interface SyncContractRepository extends BaseRepository<SyncContract, Long> {

    /** Tra theo số hợp đồng (khoá đối soát khi đồng bộ lại, UNIQUE). */
    Optional<SyncContract> findByContractNo(String contractNo);

    /** Lấy các hợp đồng của một nhà cung cấp — batch theo danh sách {@code supplierId}. */
    List<SyncContract> findBySupplierIdIn(Collection<Long> supplierIds);
}