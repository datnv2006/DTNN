package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.QualityMonthlyResultValue;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Giá trị cột người dùng nhập của kết quả kiểm tra chất lượng theo tháng. */
@Repository
public interface QualityMonthlyResultValueRepository extends BaseRepository<QualityMonthlyResultValue, Long> {

    /** Giá trị của nhiều dòng một lượt — service tự chia lô vì Oracle giới hạn 1000 phần tử IN. */
    List<QualityMonthlyResultValue> findByResultIdIn(Collection<Long> resultIds);

    List<QualityMonthlyResultValue> findByResultId(Long resultId);

    /** Xóa cứng toàn bộ giá trị của một dòng (Xóa bản ghi, hoặc ghi lại khi Sửa). */
    void deleteByResultId(Long resultId);
}
