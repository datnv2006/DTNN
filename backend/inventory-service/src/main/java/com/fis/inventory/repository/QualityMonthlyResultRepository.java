package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.QualityMonthlyResult;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Kết quả kiểm tra chất lượng theo tháng (màn Import báo cáo chất lượng theo tháng). */
@Repository
public interface QualityMonthlyResultRepository extends BaseRepository<QualityMonthlyResult, Long> {

    /** Mọi Ngăn/lô của một tên hàng trong một kỳ — thứ tự nhập (md: "thứ tự theo thứ tự nhập"). */
    List<QualityMonthlyResult> findByGoodsIdAndPeriodYearAndPeriodMonthOrderBySeqNoAscIdAsc(
            Long goodsId, Integer periodYear, Integer periodMonth);

    /** Mọi bản ghi của một tên hàng (mọi kỳ) — nguồn giá trị của Lọc nâng cao (Chi cục / Điểm kho / Tên hàng). */
    List<QualityMonthlyResult> findByGoodsId(Long goodsId);

    /** Kỳ mới nhất có dữ liệu của tên hàng (md: kỳ mặc định khi mở màn / khi chọn tên hàng khác). */
    Optional<QualityMonthlyResult> findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(Long goodsId);

    /** Các năm có dữ liệu của tên hàng — ô Năm gộp thêm năm hiện tại. */
    @Query("select distinct r.periodYear from QualityMonthlyResult r where r.goodsId = :goodsId")
    List<Integer> findDistinctYears(@Param("goodsId") Long goodsId);

    /**
     * Ngăn/lô đã có trong kỳ — BẤT KỂ mẫu / tên hàng (md: "trùng Ngăn/lô đã có trong cùng kỳ (bất kể mẫu)"). DB chỉ có
     * UNIQUE theo (mẫu, kỳ, ngăn/lô) nên luật rộng hơn này nằm ở service.
     */
    @Query("select r.warehouseId from QualityMonthlyResult r where r.periodYear = :year and r.periodMonth = :month")
    List<Long> findWarehouseIdsByPeriod(@Param("year") Integer year, @Param("month") Integer month);

    /** Ngăn/lô đã có trong kỳ ở bản ghi KHÁC — kiểm khi Sửa vị trí. */
    boolean existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(
            Long warehouseId, Integer periodYear, Integer periodMonth, Long id);

    /** Thứ tự nhập lớn nhất của (mẫu, kỳ) — nhập file tiếp nối thứ tự. */
    @Query("select max(r.seqNo) from QualityMonthlyResult r"
            + " where r.templateCode = :templateCode and r.periodYear = :year and r.periodMonth = :month")
    Integer findMaxSeqNo(@Param("templateCode") String templateCode, @Param("year") Integer year,
                         @Param("month") Integer month);
}
