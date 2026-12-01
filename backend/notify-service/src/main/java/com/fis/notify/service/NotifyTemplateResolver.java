package com.fis.notify.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.fis.cache.helper.RedisHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.repository.jpa.NtfTemplateRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tra template hiệu lực cho một sự kiện, có cache.
 *
 * <p>Engine gửi hỏi rất nhiều lần cho cùng một bộ khoá (mỗi người nhận một lần × mỗi kênh một
 * lần); mỗi lần một query Oracle là không cần thiết. Cache theo <b>3 trục</b> (đơn vị × module ×
 * sự kiện) và trả về CẢ CỤM kênh — một lần đọc phục vụ mọi kênh của sự kiện đó.
 *
 * <p><b>{@code NtfTemplateServiceImpl} gọi {@link #evict} sau mỗi lần tạo/sửa/ngừng dùng</b>, nên
 * sửa template có hiệu lực ngay. TTL {@code notify.template.cache.ttl} chỉ còn là chặn trên cho
 * những đường đổi dữ liệu KHÔNG đi qua service đó — sửa {@code NTF_TEMPLATE} bằng SQL tay, hay
 * một bản notify-service khác cùng ghi. Bỏ lời gọi {@code evict} đi là biến TTL trở lại thành độ
 * trễ của mọi lần sửa, và không có gì trên màn hình nói ra điều đó.
 *
 * <p>⚠️ <b>Entity trả về từ cache là bản ĐÃ TÁCH khỏi EntityManager</b> (dựng lại từ JSON). Chỉ
 * ĐỌC. Đưa nó vào {@code save()} thì Hibernate thấy một entity detached có id và sẽ UPDATE cả
 * dòng — ghi đè bằng dữ liệu có thể đã cũ tới {@code ttl}. Engine gửi không lưu template nên hiện
 * không sao; đừng để chỗ khác lấy về rồi sửa.
 *
 * @since 2026-09-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifyTemplateResolver {

    private static final int STATUS_ACTIVE = 1;

    private final NtfTemplateRepository repository;
    private final NotifyProperties properties;
    private final RedisHelper redis;

    /**
     * Mọi template hiệu lực của (đơn vị × module × sự kiện), mọi kênh.
     *
     * @return danh sách có thể rỗng — nghĩa là sự kiện này chưa được cấu hình cho đơn vị đó
     */
    @SuppressWarnings("unchecked")
    public List<NtfTemplate> resolveAll(String orgUnitCode, String moduleCode, String eventCode) {
        NotifyProperties.Template.Cache cfg = properties.getTemplate().getCache();
        if (!cfg.isEnabled()) {
            return query(orgUnitCode, moduleCode, eventCode);
        }

        String key = cacheKey(cfg.getKeyPrefix(), orgUnitCode, moduleCode, eventCode);
        try {
            Object cached = redis.get(key);
            if (cached instanceof List<?> list) {
                return (List<NtfTemplate>) list;
            }
        } catch (RuntimeException ex) {
            // Redis chết KHÔNG được làm engine gửi ngừng chạy — cache là để nhanh, không phải để
            // đúng. Đọc thẳng Oracle.
            log.warn("Đọc cache template lỗi ({}), đọc thẳng Oracle: {}", key, ex.getMessage());
            return query(orgUnitCode, moduleCode, eventCode);
        }

        List<NtfTemplate> fresh = query(orgUnitCode, moduleCode, eventCode);
        try {
            // Cache CẢ danh sách rỗng: sự kiện chưa cấu hình mà phát liên tục thì không có lý gì
            // để query Oracle mỗi lần chỉ để lại nhận về rỗng.
            redis.set(key, fresh, cfg.getTtl());
        } catch (RuntimeException ex) {
            log.warn("Ghi cache template lỗi ({}): {}", key, ex.getMessage());
        }
        return fresh;
    }

    /** Template của đúng một kênh. */
    public Optional<NtfTemplate> resolve(String orgUnitCode, String moduleCode, String eventCode,
                                         String channelCode) {
        return resolveAll(orgUnitCode, moduleCode, eventCode).stream()
                .filter(t -> channelCode.equalsIgnoreCase(t.getChannelCode()))
                .findFirst();
    }

    /** Xoá cache của một sự kiện — gọi sau khi sửa/xoá template để hiệu lực ngay. */
    public void evict(String orgUnitCode, String moduleCode, String eventCode) {
        NotifyProperties.Template.Cache cfg = properties.getTemplate().getCache();
        if (!cfg.isEnabled()) {
            return;
        }
        String key = cacheKey(cfg.getKeyPrefix(), orgUnitCode, moduleCode, eventCode);
        try {
            redis.del(key);
        } catch (RuntimeException ex) {
            log.warn("Xoá cache template lỗi ({}): {}", key, ex.getMessage());
        }
    }

    /**
     * Đơn vị tổ chức của một sự kiện: {@code extra.orgUnitCode} → {@code tenantId} → mặc định.
     *
     * <p>Thứ tự này có chủ đích: {@code extra} là chỗ bên phát sự kiện nói rõ ý; {@code tenantId}
     * là suy ra; mặc định là nước cuối. {@code NTF_TEMPLATE} KHÔNG có dòng wildcard nên nếu rơi
     * xuống mặc định mà đơn vị đó không có template thì kết quả là {@code NO_TEMPLATE} — đọc được
     * ở màn tra log.
     */
    public String orgUnitOf(Map<String, Object> extra, String tenantId) {
        String fromExtra = str(extra, "orgUnitCode");
        if (fromExtra != null) {
            return fromExtra;
        }
        if (tenantId != null && !tenantId.isBlank()) {
            return tenantId;
        }
        return properties.getResolve().getDefaultOrgUnit();
    }

    /** Phân hệ của một sự kiện: {@code extra.moduleCode} → mặc định. */
    public String moduleOf(Map<String, Object> extra) {
        String fromExtra = str(extra, "moduleCode");
        return fromExtra != null ? fromExtra : properties.getResolve().getDefaultModule();
    }

    /**
     * Khoá cache, <b>mã hoá từng đoạn</b> trước khi nối bằng {@code ':'}.
     *
     * <p>Nối thô thì hai bộ khoá khác nhau có thể ra cùng một chuỗi: {@code (A, B, "C:D")} và
     * {@code (A, "B:C", D)} đều thành {@code A:B:C:D}. Ba mã này đến từ {@code extra} của bên phát
     * sự kiện và KHÔNG được kiểm định dạng, nên đó là một đường làm nhiễm cache — người nhận sẽ
     * nhận nội dung của một sự kiện KHÁC, và trạng thái đó sống tới hết TTL.
     *
     * <p>Chưa có mã nào chứa {@code ':'} nên hôm nay chưa xảy ra. Xử ngay vì nó không có dấu hiệu
     * nào lúc xảy ra và không tái hiện được sau khi cache hết hạn.
     */
    private static String cacheKey(String prefix, String orgUnitCode, String moduleCode, String eventCode) {
        return prefix + enc(orgUnitCode) + ':' + enc(moduleCode) + ':' + enc(eventCode);
    }

    private static String enc(String v) {
        return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8);
    }

    private List<NtfTemplate> query(String orgUnitCode, String moduleCode, String eventCode) {
        return repository.findByOrgUnitCodeAndModuleCodeAndEventCodeAndStatus(
                orgUnitCode, moduleCode, eventCode, STATUS_ACTIVE);
    }

    private static String str(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }
}
