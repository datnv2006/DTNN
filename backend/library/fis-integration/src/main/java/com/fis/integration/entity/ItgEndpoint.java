package com.fis.integration.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Cấu hình một endpoint bên thứ 3 (động — đổi bản ghi là đổi hành vi, không build lại).
 *
 * @author system
 * @since 2026-07-16
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "ITG_ENDPOINT")
@AllArgsConstructor
@NoArgsConstructor
public class ItgEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_ITG_ENDPOINT")
    @SequenceGenerator(sequenceName = "SEQ_ITG_ENDPOINT", name = "SEQ_ITG_ENDPOINT", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** Mã nghiệp vụ nội bộ, dùng để gọi (unique). */
    @Column(name = "CODE", length = 100, nullable = false, unique = true)
    private String code;

    @Column(name = "NAME", length = 500)
    private String name;

    /** Host + gốc URL của bên thứ 3, vd https://api.doi-tac.vn */
    @Column(name = "BASE_URL", length = 1000, nullable = false)
    private String baseUrl;

    /** Đường dẫn (FreeMarker template), vd /v2/tax/${input.taxCode} */
    @Column(name = "PATH", length = 2000)
    private String path;

    @Column(name = "HTTP_METHOD", length = 10, nullable = false)
    private String httpMethod;

    @Column(name = "CONTENT_TYPE", length = 100)
    private String contentType;

    /** Template JSON sinh header động, vd {"X-Api-Key":"${input.apiKey}"} */
    @Lob
    @Column(name = "HEADER_TEMPLATE")
    private String headerTemplate;

    /** Template dựng body request gửi bên thứ 3 (map field mình → field họ). */
    @Lob
    @Column(name = "REQUEST_TEMPLATE")
    private String requestTemplate;

    /** Map trích response bên thứ 3 → field mình, dạng JSON {"name":"$.data.ten"}. */
    @Lob
    @Column(name = "RESPONSE_EXTRACT")
    private String responseExtract;

    /** JsonPath kiểm tra thành công nghiệp vụ (rỗng = chỉ dựa vào HTTP 2xx). */
    @Lob
    @Column(name = "RESULT_CHECK")
    private String resultCheck;

    /** NONE | BASIC | BEARER | API_KEY */
    @Column(name = "AUTH_TYPE", length = 20)
    private String authType;

    /** Username cho BASIC. */
    @Column(name = "AUTH_USERNAME", length = 200)
    private String authUsername;

    /** Tên header cho API_KEY. */
    @Column(name = "API_KEY_HEADER", length = 100)
    private String apiKeyHeader;

    /** Secret (password/token/key) — lưu dạng ENC(...) hoặc plaintext (DEV). */
    @Column(name = "CREDENTIAL_ENC", length = 2000)
    private String credentialEnc;

    /** Số lần thử tối đa (null = theo cấu hình mặc định integration.retry.max-attempts). */
    @Column(name = "RETRY")
    private Integer retry;

    /** 1 = bật ký số outbound cho endpoint này. */
    @Column(name = "SIGNING_ENABLED")
    private Integer signingEnabled;

    /** 1 = bật chống trùng (kết hợp caller truyền idempotencyKey). */
    @Column(name = "IDEMPOTENCY_ENABLED")
    private Integer idempotencyEnabled;

    /** 1 = hoạt động, 0 = ngừng. */
    @Column(name = "ACTIVE")
    private Integer active;

    // ----- 5 cột đã có trên DB nhưng entity chưa ánh xạ (bổ sung 2026-09-23) ---------------------
    // Cột có sẵn trong ITG_ENDPOINT (đo DEV 23/09: 28 cột, khớp schema-oracle.sql), chỉ entity là
    // thiếu. Không ánh xạ thì màn "Điểm kết nối" không khai được loại điểm, cache, và cặp
    // giá trị/nhãn để dựng dropdown.

    /** Tên phần tệp khi gửi multipart (điểm EXTERNAL_SEND đẩy văn bản sang QLVB). */
    @Column(name = "FILE_PART_NAME", length = 100)
    private String filePartName;

    /**
     * Loại điểm kết nối, quyết định chỗ nào được phép trỏ vào (CK_ITG_ENDPOINT_1):
     * INTERNAL_LOOKUP nạp danh sách chọn nội bộ · EXTERNAL_LOOKUP lấy dữ liệu điền form của bên
     * thứ 3 · EXTERNAL_SEND gửi đi. Cột NOT NULL, DB mặc định EXTERNAL_SEND.
     */
    @Column(name = "ENDPOINT_TYPE", length = 20)
    private String endpointType;

    /** Số giây giữ cache kết quả; 0 = không cache. */
    @Column(name = "CACHE_TTL_SEC")
    private Integer cacheTtlSec;

    /** Tên trường lấy làm GIÁ TRỊ của dropdown khi điểm này nạp danh sách chọn. */
    @Column(name = "VALUE_FIELD", length = 60)
    private String valueField;

    /** Tên trường lấy làm NHÃN hiển thị của dropdown. */
    @Column(name = "LABEL_FIELD", length = 60)
    private String labelField;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
