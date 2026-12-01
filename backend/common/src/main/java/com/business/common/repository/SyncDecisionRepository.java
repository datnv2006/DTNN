package com.business.common.repository;

import com.business.common.entity.SyncDecision;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository cho bảng {@link SyncDecision} (đồng bộ quyết định).
 *
 * <p>Service này <b>CHỈ ĐỌC</b> — ghi do hệ thống nguồn phụ trách;
 * cặp {@code (DECISION_TYPE, DECISION_NO)} là khoá đối soát.</p>
 *
 * @author system
 */
@Repository
public interface SyncDecisionRepository extends BaseRepository<SyncDecision, Long> {

    /** Tra theo cặp (loại, số quyết định) — khoá đối soát khi đồng bộ lại. */
    Optional<SyncDecision> findByDecisionTypeAndDecisionNo(String decisionType, String decisionNo);

    /** Lọc theo loại quyết định (vd lấy tất cả {@code XUAT_CAP}). */
    List<SyncDecision> findByDecisionType(String decisionType);
}