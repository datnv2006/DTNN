package com.fis.notify.sender;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gom mọi {@link NotifySender} theo mã kênh.
 *
 * <p>Spring nạp {@code List<NotifySender>} rồi lớp này lập map — thêm kênh không phải sửa engine
 * gửi. Hai bean cùng {@code channelCode()} là lỗi cấu hình: nổ ngay lúc khởi động chứ không âm
 * thầm chọn một cái, vì "chọn một cái" nghĩa là kênh kia im lặng không gửi.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotifySenderRegistry {

    private final List<NotifySender> senders;
    private final Map<String, NotifySender> byChannel = new LinkedHashMap<>();

    @PostConstruct
    void index() {
        for (NotifySender s : senders) {
            String code = s.channelCode();
            NotifySender existing = byChannel.put(code, s);
            if (existing != null) {
                throw new IllegalStateException("Hai bộ gửi cùng khai kênh '" + code + "': "
                        + existing.getClass().getName() + " và " + s.getClass().getName());
            }
        }
        log.info("Đã nạp {} bộ gửi thông báo: {}", byChannel.size(), byChannel.keySet());
    }

    /** {@code Optional.empty()} = mã kênh không có bộ gửi nào (cấu hình template sai mã kênh). */
    public Optional<NotifySender> find(String channelCode) {
        return channelCode == null ? Optional.empty() : Optional.ofNullable(byChannel.get(channelCode));
    }
}
