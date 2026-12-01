package com.business.common.repository;

import com.business.common.entity.SyncContractSite;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncContractSite} (điểm kho của hợp đồng). Service này <b>CHỈ ĐỌC</b>.
 */
@Repository
public interface SyncContractSiteRepository extends BaseRepository<SyncContractSite, Long> {

    /** Điểm kho của một hợp đồng — dùng cho {@code /sync/CONTRACT/{id}}. */
    List<SyncContractSite> findByContractIdOrderBySeqNoAscContractSiteIdAsc(Long contractId);

    /** Batch lookup điểm kho cho nhiều hợp đồng (một truy vấn, tránh N+1). */
    List<SyncContractSite> findByContractIdInOrderByContractIdAscSeqNoAscContractSiteIdAsc(
            Collection<Long> contractIds);
}
