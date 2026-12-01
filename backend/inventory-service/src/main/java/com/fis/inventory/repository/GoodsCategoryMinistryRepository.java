package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.GoodsCategoryMinistry;
import com.fis.inventory.model.repo.MinistryNameProjection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository chỉ đọc liên kết bộ/ngành với loại hàng hóa. */
@Repository
public interface GoodsCategoryMinistryRepository extends BaseRepository<GoodsCategoryMinistry, Long> {

    @Query(value = """
            SELECT DISTINCT gcm.GOODS_CATEGORY_ID
            FROM GOODS_CATEGORY_MINISTRY gcm
            WHERE EXISTS (
                SELECT 1
                FROM AP_DOMAIN ad
                WHERE ad.TYPE = 'MINISTRY'
                  AND ad.VALUE = 'DTQG'
                  AND ad.STATUS = 1
                  AND ad.CODE = gcm.MINISTRY_CODE
            )
            ORDER BY gcm.GOODS_CATEGORY_ID
            """, nativeQuery = true)
    List<Long> findDistinctGoodsCategoryIdsForDtqgMinistries();

    @Query("""
            select distinct ministry.goodsCategoryId
            from GoodsCategoryMinistry ministry
            where ministry.ministryCode = :ministryCode
            order by ministry.goodsCategoryId
            """)
    List<Long> findDistinctGoodsCategoryIdsByMinistryCode(@Param("ministryCode") String ministryCode);

    Optional<GoodsCategoryMinistry> findFirstByGoodsCategoryIdOrderBySortOrderAscIdAsc(Long goodsCategoryId);

    @Query(value = """
            SELECT ad.CODE AS code, ad.NAME AS name
            FROM AP_DOMAIN ad
            WHERE ad.TYPE = 'MINISTRY'
              AND ad.CODE IN (:ministryCodes)
            """, nativeQuery = true)
    List<MinistryNameProjection> findMinistryNamesByCodes(@Param("ministryCodes") List<String> ministryCodes);

    @Query(value = """
            SELECT ad.CODE AS code, ad.NAME AS name
            FROM AP_DOMAIN ad
            WHERE ad.TYPE = 'MINISTRY'
              AND ad.VALUE = 'DTQG'
              AND ad.STATUS = 1
            ORDER BY ad.CODE
            """, nativeQuery = true)
    List<MinistryNameProjection> findActiveDtqgMinistries();

    @Query(value = """
            SELECT ad.CODE AS code, ad.NAME AS name
            FROM AP_DOMAIN ad
            WHERE ad.TYPE = 'INS_TYPE'
              AND ad.STATUS = 1
            ORDER BY ad.CODE
            """, nativeQuery = true)
    List<MinistryNameProjection> findActiveInspectionKinds();

    List<GoodsCategoryMinistry> findByMinistryCodeIn(List<String> ministryCodes);

    @Query(value = """
            SELECT COUNT(1)
            FROM GOODS_CATEGORY_MINISTRY gcm
            WHERE gcm.GOODS_CATEGORY_ID = :goodsCategoryId
              AND EXISTS (
                SELECT 1
                FROM AP_DOMAIN ad
                WHERE ad.TYPE = 'MINISTRY'
                  AND ad.VALUE = 'DTQG'
                  AND ad.STATUS = 1
                  AND ad.CODE = gcm.MINISTRY_CODE
              )
            """, nativeQuery = true)
    long countByGoodsCategoryIdForDtqgMinistries(
            @Param("goodsCategoryId") Long goodsCategoryId);

    boolean existsByGoodsCategoryIdAndMinistryCode(Long goodsCategoryId, String ministryCode);

    /** Mọi dòng ánh xạ của một Bộ/Ngành — nguồn combobox Danh mục hàng DTQG theo Bộ (màn Tồn kho ban đầu). */
    List<GoodsCategoryMinistry> findByMinistryCode(String ministryCode);
}
