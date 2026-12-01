package com.business.common.repository;

import com.business.common.entity.SyncOrgUnit;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository cho bảng {@link SyncOrgUnit}.
 *
 * @author system
 */
@Repository
public interface SyncOrgUnitRepository extends BaseRepository<SyncOrgUnit, Long> {

    /** Tra đơn vị theo kho vật lý (WAREHOUSE_ID) — dùng để lấy Mã QHNS theo Chi cục, batch không N+1. */
    List<SyncOrgUnit> findByWarehouseIdIn(Collection<Long> warehouseIds);

    /**
     * Batch lookup theo danh sách {@code ORG_UNIT_ID} — dùng để enrich {@code SYNC_USER.ORG_UNIT_ID}
     * khi build response, tránh N+1.
     */
    List<SyncOrgUnit> findByOrgUnitIdIn(Collection<Long> orgUnitIds);

    /** Danh sách đơn vị theo trạng thái — nguồn ô chọn đơn vị (chỉ lấy {@code STATUS = 1}). */
    List<SyncOrgUnit> findByStatus(Integer status);
}
