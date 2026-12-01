package com.business.common.repository;

import com.business.common.entity.SyncContractGoods;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncContractGoods} (dòng hàng hóa của hợp đồng).
 *
 * <p>Service này <b>CHỈ ĐỌC</b>. Truy vấn theo {@code CONTRACT_ID} dùng để dựng
 * cây cha-con trong {@code SyncContractResponse}.</p>
 *
 * @author system
 */
@Repository
public interface SyncContractGoodsRepository extends BaseRepository<SyncContractGoods, Long> {

    /** Tất cả dòng hàng của một hợp đồng — dùng cho {@code /sync/CONTRACT/{id}}. */
    List<SyncContractGoods> findByContractId(Long contractId);

    /**
     * Batch lookup dòng hàng cho nhiều hợp đồng — dùng cho {@code /sync/all?type=CONTRACT},
     * tránh N+1 bằng MỘT truy vấn. Kết quả sắp xếp {@code CONTRACT_ID, SEQ_NO, CONTRACT_GOODS_ID}
     * để group ở tầng service.
     */
    List<SyncContractGoods> findByContractIdInOrderByContractIdAscSeqNoAscContractGoodsIdAsc(
            Collection<Long> contractIds);
}