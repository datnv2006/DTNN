package com.fis.notify.repository.jpa;

import com.fis.data.repository.BaseRepository;
import com.fis.notify.entity.NtfTemplate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Đặt ở sub-package {@code repository.jpa} (không phải {@code repository}) để tách khỏi
 * {@code repository.mongo} — xem {@code config/PersistenceConfig}.
 */
@Repository
public interface NtfTemplateRepository extends BaseRepository<NtfTemplate, Long> {

    /**
     * Tra template hiệu lực theo đúng 4 khoá. Dùng bởi engine gửi (phase 3) và endpoint
     * {@code /resolve}.
     */
    Optional<NtfTemplate> findFirstByOrgUnitCodeAndModuleCodeAndChannelCodeAndEventCodeAndStatus(
            String orgUnitCode, String moduleCode, String channelCode, String eventCode, Integer status);

    /**
     * Mọi template hiệu lực của (đơn vị × module × sự kiện) — MỌI kênh.
     *
     * <p>Engine gửi dùng CHÍNH query này rồi lọc kênh trong bộ nhớ, thay vì một query cho mỗi
     * kênh: một sự kiện thường gửi 2-3 kênh, và kết quả được cache theo bộ khoá 3 trục nên một
     * lần đọc phục vụ cả cụm. Nó cũng là cách trả lời "sự kiện này đã cấu hình những kênh nào"
     * khi bên phát sự kiện không truyền {@code channelCodes}.
     */
    List<NtfTemplate> findByOrgUnitCodeAndModuleCodeAndEventCodeAndStatus(
            String orgUnitCode, String moduleCode, String eventCode, Integer status);

    /**
     * Check trùng 4 khoá khi tạo/sửa. Trả về id để phân biệt "trùng với chính nó" lúc update.
     *
     * <p>Cố ý dùng {@code @Query} thay vì derived method dài dằng dặc — 4 điều kiện + loại trừ id.</p>
     */
    @Query("""
            SELECT t.id FROM NtfTemplate t
            WHERE t.orgUnitCode = :orgUnitCode AND t.moduleCode = :moduleCode
              AND t.channelCode = :channelCode AND t.eventCode = :eventCode
              AND (:excludeId IS NULL OR t.id <> :excludeId)
            """)
    Optional<Long> findIdByBusinessKey(@Param("orgUnitCode") String orgUnitCode,
                                      @Param("moduleCode") String moduleCode,
                                      @Param("channelCode") String channelCode,
                                      @Param("eventCode") String eventCode,
                                      @Param("excludeId") Long excludeId);
}
