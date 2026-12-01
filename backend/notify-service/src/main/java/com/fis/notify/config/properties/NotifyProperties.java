package com.fis.notify.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

/**
 * Khối {@code notify.*} trong {@code backend.yml}.
 *
 * <p>Đọc bằng {@code @ConfigurationProperties} chứ không rải {@code @Value}: các trường này đi
 * cùng nhau (engine gửi cần cả 4), và {@code Duration} tự parse được hậu tố {@code 5m}/{@code 30d}
 * — với {@code @Value} phải tự parse, đã sai ở service khác.
 *
 * @since 2026-09-10
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "notify")
public class NotifyProperties {

    private Sms sms = new Sms();
    private Template template = new Template();
    private Resolve resolve = new Resolve();
    private SendLog sendLog = new SendLog();
    private Mobile mobile = new Mobile();
    private Mail mail = new Mail();
    private Retry retry = new Retry();

    /** Job gửi lại ({@code NotifyRetryJob}); số lượt và khoảng cách lấy từ template, không ở đây. */
    @Getter
    @Setter
    public static class Retry {
        /** Tắt ở máy dev chạy local trỏ Mongo DEV. Chu kỳ quét: {@code notify.retry.poll-interval-ms}. */
        private boolean enabled = true;
        /** Số lượt tối đa mỗi lần quét — job chạy một luồng, lô lớn chặn các lượt quét sau. */
        private int batchSize = 50;
        /** Thời gian "giữ" một dòng đang gửi; instance chết giữa chừng thì sau mốc này dòng được nhặt lại. */
        private Duration lease = Duration.ofMinutes(10);
    }

    @Getter
    @Setter
    public static class Mail {
        /**
         * Đường gửi kênh EMAIL: {@code GRAPH} = Microsoft Graph ({@code mail-graph.*}, hộp thư
         * Microsoft 365 của đơn vị) · {@code SMTP} = {@code spring.mail.*} (vd Gmail + app password
         * để thử khi chưa có Graph). Sai giá trị hoặc thiếu bean tương ứng thì service không khởi động.
         */
        private String provider = "GRAPH";
    }

    @Getter
    @Setter
    public static class Mobile {
        private Fcm fcm = new Fcm();

        /**
         * FCM HTTP v1. Credential KHÔNG khai ở đây: mỗi app di động có khoá Firebase riêng ở
         * {@code NTF_CLIENT_APP.FCM_CREDENTIAL_ENC} (mã hoá), quản trị qua màn khai báo app.
         */
        @Getter
        @Setter
        public static class Fcm {
            private String baseUrl = "https://fcm.googleapis.com";
        }
    }

    @Getter
    @Setter
    public static class Sms {
        /**
         * Endpoint dùng khi {@code NTF_TEMPLATE.SENDER_CODE} để NULL. Phải là một
         * {@code ITG_ENDPOINT.CODE} có thật, và nên nằm trong {@code AP_DOMAIN
         * TYPE='NOTIFY_SMS_ENDPOINT'}.
         */
        private String defaultEndpoint;

        // KHÔNG có `success-field`: bản nháp đầu có, nhưng thành/bại đã do
        // ITG_ENDPOINT.RESULT_CHECK quyết định và fis-integration trả về qua
        // IntegrationResult.isSuccess(). Thêm một khoá cấu hình không ai đọc thì tệ hơn là không
        // có — người đọc tin là nó có tác dụng.
    }

    @Getter
    @Setter
    public static class Template {
        private Cache cache = new Cache();

        @Getter
        @Setter
        public static class Cache {
            private boolean enabled = true;
            private Duration ttl = Duration.ofMinutes(5);
            private String keyPrefix = "notify:tpl:";
        }
    }

    @Getter
    @Setter
    public static class Resolve {
        /**
         * Đơn vị tổ chức dùng khi {@code NotifyRequest} không nói rõ (không có
         * {@code extra.orgUnitCode}, không có {@code tenantId}).
         *
         * <p>⚠️ KHÔNG có cơ chế "template dùng chung mọi đơn vị": {@code NTF_TEMPLATE} khoá cứng
         * 4 trục, không có dòng wildcard. Nên giá trị này phải trỏ tới một đơn vị CÓ template thật,
         * không thì mọi sự kiện thiếu {@code orgUnitCode} đều rơi vào {@code NO_TEMPLATE}.
         *
         * <p>{@code DEFAULT} là dòng {@code AP_DOMAIN} {@code NOTIFY_ORG_UNIT} ghi rõ "Mặc định
         * (dùng khi đơn vị chưa cấu hình riêng)", và là đơn vị của mọi template mẫu trong
         * {@code db/ntf-seed.sql}. Đổi giá trị này thì phải có template cho đơn vị mới.
         */
        private String defaultOrgUnit = "DEFAULT";

        /**
         * Phân hệ dùng khi {@code NotifyRequest} không nói rõ.
         *
         * <p>⚠️ Không có phân hệ nào đúng nghĩa là "mặc định" — module là thứ bên phát sự kiện
         * BIẾT còn engine thì không. {@code SYSTEM} là mã có thật trong {@code AP_DOMAIN} nhưng
         * {@code ntf-seed.sql} KHÔNG có template nào cho nó, nên sự kiện thiếu
         * {@code extra.moduleCode} sẽ rơi vào {@code NO_TEMPLATE}. Cố ý: báo ồn ào ở màn tra log
         * còn hơn đoán sang một phân hệ khác rồi gửi nội dung sai người.
         */
        private String defaultModule = "SYSTEM";

        /**
         * {@code true} = khi {@code NotifyRequest.channelCodes} rỗng thì gửi trên MỌI kênh có
         * template hiệu lực cho (đơn vị × module × sự kiện).
         *
         * <p>Có chủ đích: cấu hình quyết định kênh, bên phát sự kiện không phải biết. Nhưng cũng
         * là chỗ dễ gửi thừa — tắt cờ này thì {@code channelCodes} rỗng nghĩa là không gửi gì.
         */
        private boolean fanOutWhenNoChannel = true;
    }

    @Getter
    @Setter
    public static class SendLog {
        /**
         * {@code false} = KHÔNG đặt TTL, {@code notify_send_log} tăng vô hạn.
         * <p>Để {@code true}: mỗi thông báo sinh 1 document/người nhận/kênh, nội dung đã render
         * có thể vài KB — cùng lớp vấn đề với {@code http_exchange_log} (đã lên 444k document
         * trên DEV vì không ai dọn).
         */
        private boolean retentionEnabled = true;

        /**
         * Thời gian giữ log gửi. 90 ngày = đủ dài cho một kỳ đối soát khiếu nại.
         * <p>⚠️ Đây là mặc định KỸ THUẬT. Nếu nghiệp vụ coi log gửi là chứng cứ pháp lý thì con số
         * phải do nghiệp vụ chốt — lúc đó nâng ở {@code backend.yml}, đừng sửa mặc định ở đây.
         */
        private Duration retention = Duration.ofDays(90);
    }
}
