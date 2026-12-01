-- =====================================================================================
-- AUDIT_CONFIG - BẢNG BẬT/TẮT GHI VẾT THAY ĐỔI THEO TỪNG ENTITY
-- =====================================================================================
-- Mục đích : Điều khiển việc ghi audit log ở mức TỪNG BẢNG và TỪNG HÀNH ĐỘNG
--            (INSERT / UPDATE / DELETE), thay đổi được lúc chạy mà không phải deploy lại.
-- Nguồn    : JPA entity com.fis.audit.entity.AuditConfig (library/fis-audit) -> CHUẨN
--            cho tên bảng/cột, nullability, tên sequence (@SequenceGenerator).
-- Đích     : Oracle 12c+ (id sinh bằng SEQUENCE + Hibernate, KHÔNG trigger, KHÔNG IDENTITY).
-- Kiểu     : String (không khai length ở entity -> Hibernate mặc định 255) -> VARCHAR2(255);
--            cờ Y/N -> VARCHAR2(1); LocalDateTime -> TIMESTAMP; Long -> NUMBER.
--
-- SCHEMA   : dtnn_business. Dự án này KHÔNG dùng admin-service (sẽ tách ra ngoài sau), nên chỉ có
--            4 service nghiệp vụ — category, control-quality, export, import — cùng kết nối vào
--            schema này, mỗi service một Hikari pool riêng. Không cần grant/synonym chéo schema.
--            (Schema dtnn_admin của admin-service không liên quan tới dự án này.)
--
--            CẢ 4 service đều ĐỌC bảng này lúc khởi động (AuditToggleServiceImpl.warmUp) nên
--            bảng phải tồn tại trước khi bật audit.enabled=true, nếu không warmUp() nuốt lỗi
--            ORA-00942 và audit chết âm thầm (chỉ còn 1 dòng log ERROR).
--
-- CÁCH HOẠT ĐỘNG
--   1. AuditToggleServiceImpl nạp mọi dòng ENABLED='Y' vào Redis SET `audit:enabled`
--      lúc ApplicationReadyEvent, member có dạng "<ENTITY_NAME>:<ACTION>".
--   2. EntityAuditListener (Hibernate POST_INSERT/UPDATE/DELETE) hỏi Redis trước khi phát
--      sự kiện sang Kafka. Redis lỗi -> fallback query thẳng bảng này.
--   3. Sửa dòng qua màn S11 (AuditConfigController) sẽ tự nạp lại Redis. Sửa bằng SQL tay
--      thì PHẢI gọi POST /audit-config/refresh-cache, nếu không thay đổi không có tác dụng.
--
-- LƯU Ý QUAN TRỌNG
--   * ENTITY_NAME là TÊN CLASS JPA (Class#getSimpleName), KHÔNG phải tên bảng DB.
--     Listener so khớp bằng tên class; điền sai tên bảng vào đây thì không bao giờ khớp.
--   * Cùng một ENTITY_NAME có thể tồn tại ở nhiều service (vd `Document` có ở cả 4 service
--     nghiệp vụ) nhưng chỉ có MỘT dòng cấu hình -> bật là bật cho tất cả service cùng lúc.
--   * Entity `AuditConfig` cố tình KHÔNG có trong seed: nó nằm trong danh sách EXCLUDED của
--     listener để bảng cấu hình audit không tự ghi log về chính nó.
-- =====================================================================================

-- (TÙY CHỌN) Tái tạo sạch — bỏ comment nếu cần
-- DROP TABLE AUDIT_CONFIG CASCADE CONSTRAINTS;
-- DROP SEQUENCE AUDIT_CONFIG_SEQ;

CREATE SEQUENCE AUDIT_CONFIG_SEQ START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE;

CREATE TABLE AUDIT_CONFIG (
    ID           NUMBER            NOT NULL,
    ENTITY_NAME  VARCHAR2(255)     NOT NULL,
    TABLE_NAME   VARCHAR2(255),
    ENABLED      VARCHAR2(1)       DEFAULT 'Y' NOT NULL,
    LOG_INSERT   VARCHAR2(1)       DEFAULT 'Y' NOT NULL,
    LOG_UPDATE   VARCHAR2(1)       DEFAULT 'Y' NOT NULL,
    LOG_DELETE   VARCHAR2(1)       DEFAULT 'Y' NOT NULL,
    CREATED_BY   VARCHAR2(255),
    CREATED_AT   TIMESTAMP,
    UPDATED_BY   VARCHAR2(255),
    UPDATED_AT   TIMESTAMP,
    CONSTRAINT PK_AUDIT_CONFIG           PRIMARY KEY (ID),
    CONSTRAINT UK_AUDIT_CONFIG_ENTITY    UNIQUE (ENTITY_NAME),
    CONSTRAINT CK_AUDIT_CONFIG_ENABLED   CHECK (ENABLED    IN ('Y','N')),
    CONSTRAINT CK_AUDIT_CONFIG_INSERT    CHECK (LOG_INSERT IN ('Y','N')),
    CONSTRAINT CK_AUDIT_CONFIG_UPDATE    CHECK (LOG_UPDATE IN ('Y','N')),
    CONSTRAINT CK_AUDIT_CONFIG_DELETE    CHECK (LOG_DELETE IN ('Y','N'))
);

-- Màn S11 lọc danh sách theo công tắc tổng rồi sắp theo tên entity
CREATE INDEX IX_AUDIT_CONFIG_ENABLED ON AUDIT_CONFIG (ENABLED, ENTITY_NAME);

COMMENT ON TABLE  AUDIT_CONFIG              IS 'Cấu hình bật/tắt ghi vết thay đổi dữ liệu theo từng entity JPA và từng hành động';
COMMENT ON COLUMN AUDIT_CONFIG.ID           IS 'Khóa chính, sinh từ AUDIT_CONFIG_SEQ';
COMMENT ON COLUMN AUDIT_CONFIG.ENTITY_NAME  IS 'TÊN CLASS JPA (simpleName) - khớp với EntityAuditListener, KHÔNG phải tên bảng DB';
COMMENT ON COLUMN AUDIT_CONFIG.TABLE_NAME   IS 'Tên bảng DB tương ứng - chỉ để hiển thị cho quản trị, không dùng để so khớp';
COMMENT ON COLUMN AUDIT_CONFIG.ENABLED      IS 'Công tắc tổng của entity: Y = có ghi vết, N = tắt hoàn toàn';
COMMENT ON COLUMN AUDIT_CONFIG.LOG_INSERT   IS 'Ghi vết hành động thêm mới (Y/N) - chỉ có tác dụng khi ENABLED=Y';
COMMENT ON COLUMN AUDIT_CONFIG.LOG_UPDATE   IS 'Ghi vết hành động cập nhật (Y/N) - chỉ có tác dụng khi ENABLED=Y';
COMMENT ON COLUMN AUDIT_CONFIG.LOG_DELETE   IS 'Ghi vết hành động xóa (Y/N) - chỉ có tác dụng khi ENABLED=Y';
COMMENT ON COLUMN AUDIT_CONFIG.CREATED_BY   IS 'Người tạo bản ghi cấu hình';
COMMENT ON COLUMN AUDIT_CONFIG.CREATED_AT   IS 'Thời điểm tạo bản ghi cấu hình';
COMMENT ON COLUMN AUDIT_CONFIG.UPDATED_BY   IS 'Người sửa bản ghi cấu hình gần nhất';
COMMENT ON COLUMN AUDIT_CONFIG.UPDATED_AT   IS 'Thời điểm sửa bản ghi cấu hình gần nhất';

COMMIT;
