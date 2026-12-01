package com.fis.category.repository;

import com.fis.category.entity.GoodsAttributeAssign;
import com.fis.category.model.response.GoodsAttributeAssignResponse;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GoodsAttributeAssignRepository extends BaseRepository<GoodsAttributeAssign, Long> {

    List<GoodsAttributeAssign> findAllByGoodsId(Long goodsId);

    @Query("SELECT new com.fis.category.model.response.GoodsAttributeAssignResponse(" +
            "  gaa.assignId, " +
            "  gaa.goodsId, " +
            "  gaa.attributeId, " +
            "  ga.attributeName, " +
            "  ga.attributeCode, " +
            "  gaa.valueId, " +
            "  gav.valueLabel, " +
            "  gaa.attrValue, " +
            "  gaa.status" +
            ") " +
            "FROM GoodsAttributeAssign gaa " +
            "LEFT JOIN GoodsAttribute ga ON gaa.attributeId = ga.id " +
            // NOTE (Rollback): GoodsAttributeValue dùng khóa chính 'id' (map cột VALUE_ID), không phải 'valueId'
            "LEFT JOIN GoodsAttributeValue gav ON gaa.valueId = gav.id " +
            "WHERE gaa.goodsId = :goodsId AND gaa.status = 1")
    List<GoodsAttributeAssignResponse> findResponseByGoodsId(@Param("goodsId") Long goodsId);

    List<GoodsAttributeAssign> findByGoodsId(Long goodsId);

    List<GoodsAttributeAssign> findAllByGoodsIdAndStatus(Long goodsId, Integer status);

    List<GoodsAttributeAssign> findByGoodsIdIn(List<Long> goodsIds);

    Optional<GoodsAttributeAssign> findByGoodsIdAndAttributeId(Long goodsId, Long id);

    List<GoodsAttributeAssign> findByGoodsIdInAndStatus(List<Long> goodsIds, Integer status);
}
