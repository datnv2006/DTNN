package com.fis.category.repository;

import com.fis.category.entity.Goods;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository Danh mục hàng hóa (GOODS).
 */
@Repository
public interface GoodsRepository extends BaseRepository<Goods, Long> {

    boolean existsByGoodsCode(String goodsCode);

    boolean existsByGoodsCodeAndGoodsIdNot(String code, Long id);

    List<Goods> findAllByOrderBySortOrderAscGoodsIdAsc();

    List<Goods> findAllByParentIdOrderBySortOrderAscGoodsIdAsc(Long parentId);

    Optional<Goods> findByGoodsCode(String goodsCode);

    List<Goods> findAllByGoodsCategoryIdInOrderBySortOrderAscGoodsIdAsc(java.util.Collection<Long> goodsCategoryIds);

    @Query("SELECT g.goodsId FROM Goods g WHERE g.goodsCategoryId = :categoryId")
    List<Long> findIdsByGoodsCategoryId(@Param("categoryId") Long categoryId);

    boolean existsByGoodsCategoryId(Long goodsCategoryId);
    boolean existsByParentId(Long parentId);
    boolean existsByParentIdAndStatus(Long parentId, Integer status);

    boolean existsByGoodsClass(String goodsClass);

    @Query("SELECT g.goodsId FROM Goods g WHERE g.status = 1 AND UPPER(TRIM(g.goodsName)) = UPPER(TRIM(:name))")
    List<Long> findIdsByName(@Param("name") String name);

    @Query("SELECT DISTINCT g.goodsName FROM Goods g WHERE (g.status IS NULL OR g.status = 1) AND g.goodsName IS NOT NULL ORDER BY g.goodsName ASC")
    List<String> findDistinctActiveGoodsNames();

    @Query("SELECT DISTINCT g.goodsName FROM Goods g WHERE (g.status IS NULL OR g.status = 1) AND g.goodsCategoryId = :categoryId AND g.goodsName IS NOT NULL ORDER BY g.goodsName ASC")
    List<String> findDistinctActiveGoodsNamesByCategoryId(@Param("categoryId") Long categoryId);

    @Query("SELECT DISTINCT g.goodsName FROM Goods g WHERE (g.status IS NULL OR g.status = 1) AND g.goodsCategoryId IN :categoryIds AND g.goodsName IS NOT NULL ORDER BY g.goodsName ASC")
    List<String> findDistinctActiveGoodsNamesByCategoryIds(@Param("categoryIds") java.util.Collection<Long> categoryIds);
}
