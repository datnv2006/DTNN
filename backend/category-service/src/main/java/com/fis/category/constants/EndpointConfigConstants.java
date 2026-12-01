package com.fis.category.constants;

import java.util.Set;

/**
 * Hằng số màn Điểm kết nối — giữ khớp với CHECK constraint của bảng ITG_ENDPOINT.
 *
 * @author system
 * @since 2026-09-23
 */
public final class EndpointConfigConstants {

    private EndpointConfigConstants() {
    }

    /** Nạp danh sách chọn từ dịch vụ NỘI BỘ — phải đi theo phiên đăng nhập của người dùng. */
    public static final String TYPE_INTERNAL_LOOKUP = "INTERNAL_LOOKUP";
    /** Lấy dữ liệu của bên thứ 3 để điền sẵn form. */
    public static final String TYPE_EXTERNAL_LOOKUP = "EXTERNAL_LOOKUP";
    /** Gửi dữ liệu đi (QLVB, ký bên ngoài). */
    public static final String TYPE_EXTERNAL_SEND = "EXTERNAL_SEND";
    /** Kéo dữ liệu bên thứ 3 về bảng SYNC_* — chỉ jobrunr-service (ApiTableSyncThread) dùng. */
    public static final String TYPE_EXTERNAL_SYNC = "EXTERNAL_SYNC";

    /**
     * Hai loại LOOKUP — thiết kế DB (mục 6.4) ghi VALUE_FIELD/LABEL_FIELD "bắt buộc với 2 loại
     * LOOKUP": thiếu thì dropdown dựng được nhưng chọn xong không biết lưu gì, hoặc hiện mã trần.
     */
    public static final Set<String> LOOKUP_TYPES = Set.of(TYPE_INTERNAL_LOOKUP, TYPE_EXTERNAL_LOOKUP);

    /**
     * CK_ITG_ENDPOINT_1 — sai giá trị là vỡ ràng buộc DB thành lỗi 500.
     * {@code EXTERNAL_SYNC} CỐ Ý không nằm trong {@link #LOOKUP_TYPES}: không nạp dropdown nên không
     * có VALUE_FIELD/LABEL_FIELD, và không được gắn vào ô chọn điểm kết nối của form chứng từ.
     */
    public static final Set<String> ENDPOINT_TYPES =
            Set.of(TYPE_INTERNAL_LOOKUP, TYPE_EXTERNAL_LOOKUP, TYPE_EXTERNAL_SEND, TYPE_EXTERNAL_SYNC);

    /** diem-ket-noi.md §4.2 / §6 #4: chỉ 3 phương thức, chưa có nhu cầu DELETE. */
    public static final Set<String> HTTP_METHODS = Set.of("GET", "POST", "PUT");

    public static final int ACTIVE = 1;
    public static final int INACTIVE = 0;

    // ----- Giới hạn cột ITG_ENDPOINT (database/schema-oracle.sql) --------------------------------
    // Cột VARCHAR2(n) KHÔNG kèm CHAR nên Oracle tính theo BYTE (đo trên DB DEV: CHAR_USED = 'B'),
    // không phải số ký tự. Giữ khớp @Column(length) của ItgEndpoint — EndpointConfigConstantsTest canh lệch.

    public static final int MAX_CODE = 100;
    public static final int MAX_NAME = 500;
    public static final int MAX_BASE_URL = 1000;
    public static final int MAX_PATH = 2000;
    public static final int MAX_CONTENT_TYPE = 100;
    public static final int MAX_FILE_PART_NAME = 100;
    public static final int MAX_AUTH_TYPE = 20;
    public static final int MAX_AUTH_USERNAME = 200;
    public static final int MAX_API_KEY_HEADER = 100;
    public static final int MAX_CREDENTIAL = 2000;
    /**
     * Giới hạn BẢN RÕ của bí mật (PM-637). Cột giữ bản mã {@code ENC(v2:<base64>)}: Jasypt AES-256 thêm
     * salt 16 + IV 16 byte, đệm khối 16, base64 nở 4/3 ⇒ bản rõ tối đa ~1455 byte mới vừa 2000; lấy
     * 1400 cho chẵn. Bản mã vẫn được kiểm lại với {@link #MAX_CREDENTIAL} trước khi ghi.
     */
    public static final int MAX_CREDENTIAL_PLAIN = 1400;
    public static final int MAX_VALUE_FIELD = 60;
    public static final int MAX_LABEL_FIELD = 60;

    /** RETRY NUMBER(5). */
    public static final int MAX_RETRY = 99_999;
    /** CACHE_TTL_SEC NUMBER(6). */
    public static final int MAX_CACHE_TTL_SEC = 999_999;
}
