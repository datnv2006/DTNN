package com.business.common.repository;

import com.business.common.entity.SyncArea;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Repository cho bảng {@link SyncArea} (đồng bộ địa bàn hành chính).
 *
 * <p>Service này <b>CHỈ ĐỌC</b> — ghi do bên nguồn phụ trách; {@code CODE} là khoá
 * đối soát.</p>
 *
 * @author system
 */
@Repository
public interface SyncAreaRepository extends BaseRepository<SyncArea, Long> {

    /** Tra theo mã địa bàn (khoá đối soát khi đồng bộ lại). */
    Optional<SyncArea> findByCode(String code);

    /** Lấy các địa bàn con trực tiếp của một địa bàn cha — dùng để dựng cây. */
    List<SyncArea> findByParentId(Long parentId);

    /**
     * Batch lookup theo danh sách {@code parentId} — dùng để lấy tên/mã cha cho nhiều
     * bản ghi cùng lúc, tránh N+1 khi build {@code SyncAreaResponse}.
     */
    List<SyncArea> findByParentIdIn(Collection<Long> parentIds);

    /** Địa bàn một cấp ({@code TINH}/{@code XA}) theo trạng thái, xếp như danh mục nguồn — dùng cho ô chọn. */
    List<SyncArea> findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc(String areaLevel, Integer status);
}
