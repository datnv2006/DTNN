package com.business.common.repository;

import com.business.common.entity.SyncContractCriteria;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncContractCriteria} (chỉ tiêu chất lượng của hợp đồng).
 *
 * <p>Service này <b>CHỈ ĐỌC</b>. Truy vấn theo {@code CONTRACT_ID} /
 * {@code CONTRACT_GOODS_ID} dùng để dựng cây cha-con trong
 * {@code SyncContractResponse}.</p>
 *
 * @author system
 */
@Repository
public interface SyncContractCriteriaRepository extends BaseRepository<SyncContractCriteria, Long> {

    /** Tất cả chỉ tiêu của một hợp đồng — dùng cho {@code /sync/CONTRACT/{id}}. */
    List<SyncContractCriteria> findByContractId(Long contractId);

    /** Chỉ tiêu của một dòng hàng — null = chỉ tiêu áp CẢ hợp đồng. */
    List<SyncContractCriteria> findByContractGoodsId(Long contractGoodsId);

    /**
     * Batch lookup chỉ tiêu cho nhiều hợp đồng — dùng cho {@code /sync/all?type=CONTRACT},
     * tránh N+1 bằng MỘT truy vấn. Kết quả sắp xếp {@code CONTRACT_ID, SEQ_NO, CONTRACT_CRITERIA_ID}
     * để group ở tầng service.
     */
    List<SyncContractCriteria> findByContractIdInOrderByContractIdAscSeqNoAscContractCriteriaIdAsc(
            Collection<Long> contractIds);
}