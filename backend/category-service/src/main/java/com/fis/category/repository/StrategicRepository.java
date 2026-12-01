package com.fis.category.repository;

import com.fis.category.entity.Goods;
import com.fis.category.entity.Strategic;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

@Repository
public interface StrategicRepository extends BaseRepository<Strategic, Long> {

    boolean existsByCode(String code);

    Optional<Strategic> findByCode(String code);

    @Query("SELECT g " +
            "FROM Goods g WHERE g.goodsCategoryId = :categoryCode")
    List<Goods> findNameAndCodeByCategoryCode(@Param("categoryCode") Long categoryCode);
}
