package com.fis.notify;

import com.business.common.config.BcaCommonScanConfig;
import com.fis.core.config.ComponentScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Notify service — cấu hình template thông báo và GỬI THẬT 4 kênh: email · SMS · notify web · notify app.
 *
 * <p><b>Vai trò trong hệ:</b> đây là <b>consumer còn thiếu</b> của RabbitMQ queue
 * {@code outbound-notify-event}. Producer đã tồn tại từ trước ở mọi service
 * ({@code POST /notification/send} → {@code common.NotificationServiceImpl}) nhưng chưa ai đọc
 * queue, nên toàn bộ thông báo phát ra rồi nằm lại đó. Xem
 * {@code plans/260907-1545-notify-log-service/}.</p>
 *
 * <p><b>Chỗ lưu dữ liệu (chốt 2026-09-07):</b> cấu hình template ở <b>Oracle</b>
 * ({@code NTF_TEMPLATE} — <b>một</b> bảng duy nhất); log gửi, device token, hộp thư ở <b>Mongo</b>.</p>
 *
 * <p>Không {@code @Import(BpmClientScanConfig.class)}: service này không gọi bpm-service.</p>
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class})
public class NotifyServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotifyServiceApplication.class, args);
    }
}
