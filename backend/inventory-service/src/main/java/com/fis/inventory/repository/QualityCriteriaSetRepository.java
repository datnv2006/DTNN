package com.fis.inventory.repository;

import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repository Bộ chỉ tiêu chất lượng (QUALITY_CRITERIA_SET). */
@Repository
public interface QualityCriteriaSetRepository extends BaseRepository<QualityCriteriaSet, Long> {

    /** Danh sách bộ chỉ tiêu đang hiệu lực (STATUS = 1) */
    List<QualityCriteriaSet> findByStatusOrderByCriteriaSetNameAsc(Integer status);

    /** Danh sách bộ chỉ tiêu đang hiệu lực theo loại hàng (id trong GOODS_CATEGORY) */
    List<QualityCriteriaSet> findByStatusAndGoodsCategoryIdOrderByCriteriaSetNameAsc(
            Integer status, Long goodsCategoryId);

    /**
     * Bộ chỉ tiêu chưa xóa của một nhóm (HANG / KHO) gắn với các mặt hàng — sheet tham chiếu "DM chỉ tiêu chất lượng" của
     * file mẫu Import báo cáo chất lượng theo tháng. Hiệu lực theo Ngày hết hiệu lực do người gọi lọc.
     */
    List<QualityCriteriaSet> findByCriteriaGroupAndStatusAndGoodsIdIn(
            String criteriaGroup, Integer status, Collection<Long> goodsIds);

    /** Bản ghi theo mã — nhập từ file ghi đè theo mã nên phải lấy được bản đang có. */
    Optional<QualityCriteriaSet> findByCriteriaCode(String criteriaCode);

    /**
     * Ứng viên ghi đè khi nhập file: các bộ của một mặt hàng cùng Điều kiện áp dụng và Ngày hiệu lực. 1 tên hàng có
     * nhiều bộ, nên service còn so thêm Tên bộ chỉ tiêu (đã chuẩn hóa) mới chọn ra đúng bộ cần ghi đè.
     */
    List<QualityCriteriaSet> findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate(
            String criteriaGroup, Long goodsId, Collection<String> applyScopes, LocalDate effectiveDate);

    /** Check trùng mã bộ chỉ tiêu khi THÊM MỚI (UK_QUALITY_CRITERIA_SET_1). */
    boolean existsByCriteriaCode(String criteriaCode);

    /** Check trùng mã khi CẬP NHẬT — bỏ qua chính bản ghi đang sửa. */
    boolean existsByCriteriaCodeAndCriteriaSetIdNot(String criteriaCode, Long criteriaSetId);

    /** Các mã đang có theo tiền tố — chỉ lấy cột mã để sinh mã kế tiếp CTK-000X của bộ chỉ tiêu kho. */
    @Query("select s.criteriaCode from QualityCriteriaSet s where s.criteriaCode like concat(:prefix, '%')")
    List<String> findCriteriaCodesStartingWith(@Param("prefix") String prefix);
}
