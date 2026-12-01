package com.fis.category.repository;
import com.fis.category.entity.GoodsCategoryMinistry;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * Repository bảng con Bộ/ngành quản lý của loại hàng hóa (GOODS_CATEGORY_MINISTRY).
 */
@Repository
public interface GoodsCategoryMinistryRepository extends BaseRepository<GoodsCategoryMinistry, Long> {

    List<GoodsCategoryMinistry> findByGoodsCategoryIdOrderBySortOrderAsc(Long goodsCategoryId);

    List<GoodsCategoryMinistry> findByGoodsCategoryIdIn(Collection<Long> goodsCategoryIds);

    @Transactional
    @Modifying
    @Query("DELETE FROM GoodsCategoryMinistry g WHERE g.goodsCategoryId = :goodsCategoryId")
    void deleteByGoodsCategoryId(@Param("goodsCategoryId") Long goodsCategoryId);

    @Transactional
    @Modifying
    @Query("DELETE FROM GoodsCategoryMinistry g WHERE g.goodsCategoryId IN :goodsCategoryIds")
    void deleteByGoodsCategoryIdIn(@Param("goodsCategoryIds") Collection<Long> goodsCategoryIds);

    boolean existsByMinistryCode(String ministryCode);
}
