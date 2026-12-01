package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.MinistryQualityCheck;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Repository kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành. */
@Repository
public interface MinistryQualityCheckRepository extends BaseRepository<MinistryQualityCheck, Long> {

    @Query("""
            select count(checkRecord)
            from MinistryQualityCheck checkRecord
            where upper(trim(checkRecord.minutesNo)) = upper(trim(:minutesNo))
              and (:excludeCheckId is null or checkRecord.checkId <> :excludeCheckId)
              and exists (
                  select 1
                  from Goods goods, GoodsCategoryMinistry categoryMinistry
                  where goods.goodsId = checkRecord.goodsId
                    and categoryMinistry.goodsCategoryId = goods.goodsCategoryId
                    and categoryMinistry.ministryCode = :ministryCode
              )
            """)
    long countByMinutesNoAndMinistryCode(
            @Param("minutesNo") String minutesNo,
            @Param("ministryCode") String ministryCode,
            @Param("excludeCheckId") Long excludeCheckId);
}
