package com.fis.inventory.repository;

import com.fis.inventory.entity.QualityCriteriaItem;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository Dòng chỉ tiêu trong bộ chỉ tiêu (QUALITY_CRITERIA_ITEM). */
@Repository
public interface QualityCriteriaItemRepository extends BaseRepository<QualityCriteriaItem, Long> {

    /**
     * Các dòng chỉ tiêu của một bộ theo đúng thứ tự người dùng sắp.
     *
     * <p>Bảng KHÔNG có SORT_ORDER (DB đã bỏ). Thứ tự dựa vào ITEM_ID: service luôn ghi lưới bằng
     * delete + insert theo thứ tự FE gửi, sequence allocationSize = 1 nên id tăng dần đúng thứ tự.</p>
     */
    List<QualityCriteriaItem> findByCriteriaSetIdOrderByItemIdAsc(Long criteriaSetId);

    /**
     * Dòng chỉ tiêu của nhiều bộ một lượt, mỗi bộ theo thứ tự người dùng sắp — sheet tham chiếu "DM chỉ tiêu chất lượng"
     * của file mẫu Import báo cáo chất lượng theo tháng. Người gọi tự chia lô vì Oracle giới hạn 1000 phần tử IN.
     */
    List<QualityCriteriaItem> findByCriteriaSetIdInOrderByCriteriaSetIdAscItemIdAsc(Collection<Long> criteriaSetIds);

    /** Mã chỉ tiêu con KHÔNG được trùng trong cùng một bộ (chú thích cột ITEM_CODE). */
    boolean existsByCriteriaSetIdAndItemCode(Long criteriaSetId, String itemCode);

    /** Xóa toàn bộ dòng của một bộ — dùng khi ghi đè cả tập lúc lưu lưới chỉ tiêu. */
    void deleteByCriteriaSetId(Long criteriaSetId);
}
