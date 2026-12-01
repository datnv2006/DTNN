package com.fis.logging.processor.entity;

import java.time.LocalDateTime;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fis.logging.model.LogEvent;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Log chi tiết một lượt gọi HTTP (headers, body, duration). Lưu MongoDB.
 *
 * <p><b>Gộp từ 2 collection cũ 2026-08-11</b>: {@code http_server_exchange_log} (request đi VÀO
 * service) và {@code http_client_exchange_log} (request service GỌI RA ngoài). Hai document cũ
 * giống nhau 21/24 field, chỉ khác {@code remoteAddr} (server) và {@code targetService}/{@code error}
 * (client), không có API nào đọc riêng từng cái, nên gộp về một chỗ phân biệt bằng {@link #origin}.
 * Cùng khuôn với thiết kế DB của module: gộp nhập/xuất vào một bảng phân biệt bằng {@code DIRECTION}.
 *
 * <p>Tên cũ dễ hiểu sai: "client" KHÔNG phải "FE gọi vào BE" mà là "service này đóng vai HTTP client,
 * tức nó gọi ra ngoài". Field {@code origin} nói thẳng điều đó.
 *
 * <p>Khác {@code access_log} (vết truy cập nhẹ) — đây là log chi tiết đầy đủ.
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "http_exchange_log")
// Khớp SORT MẶC ĐỊNH của API search (startedAt desc, requestId asc) — thiếu index này thì Mongo phải
// sort trong bộ nhớ và sẽ lỗi khi vượt 32MB.
@CompoundIndex(name = "ix_http_time_request", def = "{'startedAt': -1, 'requestId': 1}")
// Xem trọn vết 1 request: lọc requestId rồi sắp theo thời gian trong nhóm.
@CompoundIndex(name = "ix_http_request_time", def = "{'requestId': 1, 'startedAt': -1}")
// Tra theo chiều + thời gian (màn hình log thường lọc vậy).
@CompoundIndex(name = "ix_http_origin_time", def = "{'origin': 1, 'startedAt': -1}")
@CompoundIndex(name = "ix_http_app_time", def = "{'appName': 1, 'startedAt': -1}")
// KHÔNG khai @Indexed cho origin/requestId/startedAt: mỗi field đó đã là TIỀN TỐ của một compound
// index ở trên nên Mongo dùng được luôn. Index đơn trùng lặp chỉ tốn thêm RAM và làm chậm mỗi lần ghi
// — với collection log ghi liên tục thì đáng kể.
public class HttpExchangeLog {

    /**
     * Khóa chính = {@code correlationId} của Logbook, DUY NHẤT theo từng lượt gọi.
     *
     * <p>Nhờ tất định nên {@code save()} là upsert: Kafka giao lại bản tin (at-least-once) chỉ ghi đè
     * đúng document đó, không sinh bản trùng. KHÔNG dùng {@code requestId} làm khóa — một
     * {@code requestId} gồm 1 lượt inbound + N lượt outbound của cùng request nghiệp vụ.
     */
    @Id
    private String id;

    /**
     * Chiều của lượt gọi: {@code SERVER} = có người gọi VÀO service này (FE/service khác →  đây);
     * {@code CLIENT} = service này GỌI RA ngoài (đây → hệ thống khác).
     */
    private String origin;

    /** Mã request nghiệp vụ — gom 1 lượt inbound và các lượt outbound nó sinh ra. */
    private String requestId;

    private String appName;

    private String hostName;

    private String hostIp;

    private String username;

    private String tenantId;

    private LocalDateTime startedAt;

    private LocalDateTime endedAt;

    private Long durationMs;

    /**
     * IP bên gọi vào. Có giá trị ở CẢ HAI chiều nhưng nghĩa khác nhau: {@code SERVER} = IP gọi vào
     * service này; {@code CLIENT} = IP đã gọi vào request GỐC sinh ra lượt gọi ra này (lấy theo
     * context request đang chạy), KHÔNG phải IP của đích được gọi.
     */
    private String remoteAddr;

    private String method;

    private String scheme;

    private String host;

    private Integer port;

    private String path;

    private String query;

    /** Service đích được gọi — chỉ có nghĩa khi {@code origin=CLIENT}. */
    private String targetService;

    private Integer status;

    private String requestHeaders;

    private String responseHeaders;

    private String requestBody;

    private String responseBody;

    /** Lỗi khi gọi ra ngoài — chỉ có nghĩa khi {@code origin=CLIENT}. */
    private String error;

    /** Giá trị cho {@link #origin}, khớp {@link LogEvent.Origin}. */
    public static final class Origin {
        public static final String SERVER = LogEvent.Origin.SERVER.name();
        public static final String CLIENT = LogEvent.Origin.CLIENT.name();

        private Origin() {
        }
    }
}
