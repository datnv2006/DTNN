package com.business.common.repository;

import com.business.common.entity.SyncDecisionDetail;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncDecisionDetail} (dòng giao kho của quyết định).
 *
 * <p>Service này <b>CHỈ ĐỌC</b>. Truy vấn theo {@code DECISION_ID} dùng để dựng
 * cây cha-con ở {@code SyncServiceImpl} khi build response cho
 * {@code SyncDecisionResponse}.</p>
 *
 * @author system
 */
@Repository
public interface SyncDecisionDetailRepository extends BaseRepository<SyncDecisionDetail, Long> {

    /** Dòng con trực tiếp của một quyết định — dùng cho endpoint {@code /sync/DECISION/{id}}. */
    List<SyncDecisionDetail> findByDecisionId(Long decisionId);

    /**
     * Batch lookup dòng con cho nhiều quyết định — dùng cho {@code /sync/all?type=DECISION},
     * tránh N+1 bằng MỘT truy vấn duy nhất. Kết quả sắp xếp theo {@code SEQ_NO, DECISION_DETAIL_ID}
     * để FE render đúng thứ tự bên nguồn ghi.
     */
    List<SyncDecisionDetail> findByDecisionIdInOrderBySeqNoAscDecisionDetailIdAsc(Collection<Long> decisionIds);
}