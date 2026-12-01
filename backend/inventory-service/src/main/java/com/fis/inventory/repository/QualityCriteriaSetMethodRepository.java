package com.fis.inventory.repository;

import com.fis.inventory.entity.QualityCriteriaSetMethod;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository Hình thức bảo quản của bộ chỉ tiêu (QUALITY_CRITERIA_SET_METHOD). */
@Repository
public interface QualityCriteriaSetMethodRepository extends BaseRepository<QualityCriteriaSetMethod, Long> {

    /** Hình thức bảo quản của một bộ, giữ thứ tự khai báo. */
    List<QualityCriteriaSetMethod> findByCriteriaSetIdOrderBySortOrderAscSetMethodIdAsc(Long criteriaSetId);

    /** Xóa toàn bộ hình thức của một bộ — dùng khi ghi đè cả tập lúc cập nhật. */
    void deleteByCriteriaSetId(Long criteriaSetId);
}
