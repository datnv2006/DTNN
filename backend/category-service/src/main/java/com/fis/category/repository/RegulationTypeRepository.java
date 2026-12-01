package com.fis.category.repository;

import com.fis.category.entity.RegulationType;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RegulationTypeRepository extends BaseRepository<RegulationType, Long> {

    @Query("select case when count(r) > 0 then true else false end from RegulationType r "
            + "where upper(r.docCode) = upper(:docCode) and r.id <> :id")
    boolean existsByCodeAndIdNot(@Param("docCode") String docCode, @Param("id") Long id);

    @Query("select case when count(r) > 0 then true else false end from RegulationType r "
            + "where upper(trim(r.symbol)) = upper(trim(:symbol))")
    boolean existsBySymbol(@Param("symbol") String symbol);

    @Query("select case when count(r) > 0 then true else false end from RegulationType r "
            + "where upper(trim(r.symbol)) = upper(trim(:symbol)) and r.id <> :id")
    boolean existsBySymbolAndIdNot(@Param("symbol") String symbol, @Param("id") Long id);

    /**
     * Tìm record theo docCode
     *
     * @param docCode Mã văn bản
     * @return Optional<RegulationType>
     */
    Optional<RegulationType> findByDocCode(String docCode);

    /**
     * Tra khoá theo Số/Ký hiệu (cột SYMBOL) — dùng khi nhập Excel danh mục hàng DTQG:
     * người nhập gõ 'QCVN 01:2024/BCT' chứ không gõ ID.
     * <p>
     * Trả về LIST chứ không phải Optional vì SYMBOL <b>chưa chốt có unique hay không</b>
     * (database-design.md §4h·H4) — dùng Optional thì trùng ký hiệu là
     * NonUniqueResultException 500 thay vì báo lỗi nghiệp vụ cho người nhập.
     */
    @Query("select r.id from RegulationType r "
            + "where upper(trim(r.symbol)) = upper(trim(:symbol))")
    List<Long> findIdsBySymbol(@Param("symbol") String symbol);

    List<RegulationType> findAllByGoodsCategoryId(Long categoryId);
}

