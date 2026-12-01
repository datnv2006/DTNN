-- =========================================================
-- 1) SERVER EXCHANGE LOG
-- =========================================================
CREATE TABLE http_server_exchange_log (
    id                 NUMBER(19)        NOT NULL,
    request_id         VARCHAR2(36),
    app_name           VARCHAR2(100),
    host_name          VARCHAR2(255),
    host_ip            VARCHAR2(64),
    username           VARCHAR2(150),
    tenant_id          VARCHAR2(64),

    started_at         TIMESTAMP(6),
    ended_at           TIMESTAMP(6),
    duration_ms        NUMBER(19),

    remote_addr        VARCHAR2(64),
    method             VARCHAR2(16),
    scheme             VARCHAR2(16),
    host               VARCHAR2(255),
    port               NUMBER(5),
    path               VARCHAR2(1024),
    query              VARCHAR2(2000),

    status             NUMBER(3),
    request_headers    CLOB,
    response_headers   CLOB,
    request_body       CLOB,
    response_body      CLOB,

    CONSTRAINT pk_http_server_exchange_log PRIMARY KEY (id)
);

CREATE SEQUENCE http_server_exchange_log_seq START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE;

CREATE OR REPLACE TRIGGER trg_http_server_exchange_log
BEFORE INSERT ON http_server_exchange_log
FOR EACH ROW
BEGIN
  IF :NEW.id IS NULL THEN
    SELECT http_server_exchange_log_seq.NEXTVAL INTO :NEW.id FROM dual;
  END IF;
END;
/

CREATE INDEX idx_srv_log_started_at    ON http_server_exchange_log (started_at);
CREATE INDEX idx_srv_log_tenant_time   ON http_server_exchange_log (tenant_id, started_at);
CREATE INDEX idx_srv_log_request_id    ON http_server_exchange_log (request_id);
CREATE INDEX idx_srv_log_status        ON http_server_exchange_log (status);
CREATE INDEX idx_srv_log_username_time ON http_server_exchange_log (username, started_at);

COMMENT ON TABLE  http_server_exchange_log IS 'Log trao đổi HTTP phía server (ghi nhận request/response tại dịch vụ).';
COMMENT ON COLUMN http_server_exchange_log.id               IS 'Khóa chính, sinh từ sequence.';
COMMENT ON COLUMN http_server_exchange_log.request_id       IS 'Mã yêu cầu (UUID) dùng để tương quan.';
COMMENT ON COLUMN http_server_exchange_log.app_name         IS 'Tên ứng dụng phát sinh log.';
COMMENT ON COLUMN http_server_exchange_log.host_name        IS 'Tên máy chủ đang chạy ứng dụng.';
COMMENT ON COLUMN http_server_exchange_log.host_ip          IS 'Địa chỉ IP máy chủ đang chạy ứng dụng.';
COMMENT ON COLUMN http_server_exchange_log.username         IS 'Tên người dùng suy ra từ Authorization (nếu có).';
COMMENT ON COLUMN http_server_exchange_log.tenant_id        IS 'Mã tenant (đa thuê).';
COMMENT ON COLUMN http_server_exchange_log.started_at       IS 'Thời điểm bắt đầu nhận request.';
COMMENT ON COLUMN http_server_exchange_log.ended_at         IS 'Thời điểm hoàn tất response.';
COMMENT ON COLUMN http_server_exchange_log.duration_ms      IS 'Độ trễ xử lý (mili giây).';
COMMENT ON COLUMN http_server_exchange_log.remote_addr      IS 'Địa chỉ IP/peer của client.';
COMMENT ON COLUMN http_server_exchange_log.method           IS 'Phương thức HTTP.';
COMMENT ON COLUMN http_server_exchange_log.scheme           IS 'Giao thức HTTP (http, https).';
COMMENT ON COLUMN http_server_exchange_log.host             IS 'Host của request.';
COMMENT ON COLUMN http_server_exchange_log.port             IS 'Cổng của request.';
COMMENT ON COLUMN http_server_exchange_log.path             IS 'Đường dẫn (path) của request.';
COMMENT ON COLUMN http_server_exchange_log.query            IS 'Chuỗi truy vấn (query string).';
COMMENT ON COLUMN http_server_exchange_log.status           IS 'Mã trạng thái HTTP của response.';
COMMENT ON COLUMN http_server_exchange_log.request_headers  IS 'Header request dạng JSON chuỗi.';
COMMENT ON COLUMN http_server_exchange_log.response_headers IS 'Header response dạng JSON chuỗi.';
COMMENT ON COLUMN http_server_exchange_log.request_body     IS 'Nội dung request (JSON/text).';
COMMENT ON COLUMN http_server_exchange_log.response_body    IS 'Nội dung response (JSON/text).';

-- =========================================================
-- 2) CLIENT EXCHANGE LOG
-- =========================================================
CREATE TABLE http_client_exchange_log (
    id                 NUMBER(19)        NOT NULL,
    request_id         VARCHAR2(36),
    app_name           VARCHAR2(100),
    host_name          VARCHAR2(255),
    host_ip            VARCHAR2(64),
    username           VARCHAR2(150),
    tenant_id          VARCHAR2(64),

    started_at         TIMESTAMP(6),
    ended_at           TIMESTAMP(6),
    duration_ms        NUMBER(19),

    method             VARCHAR2(16),
    scheme             VARCHAR2(16),
    host               VARCHAR2(255),
    port               NUMBER(5),
    path               VARCHAR2(1024),
    query              VARCHAR2(2000),

    target_service     VARCHAR2(255),

    status             NUMBER(3),
    request_headers    CLOB,
    response_headers   CLOB,
    request_body       CLOB,
    response_body      CLOB,
    error              CLOB,

    CONSTRAINT pk_http_client_exchange_log PRIMARY KEY (id)
);

CREATE SEQUENCE http_client_exchange_log_seq START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE;

CREATE OR REPLACE TRIGGER trg_http_client_exchange_log
BEFORE INSERT ON http_client_exchange_log
FOR EACH ROW
BEGIN
  IF :NEW.id IS NULL THEN
    SELECT http_client_exchange_log_seq.NEXTVAL INTO :NEW.id FROM dual;
  END IF;
END;
/

CREATE INDEX idx_cli_log_started_at    ON http_client_exchange_log (started_at);
CREATE INDEX idx_cli_log_tenant_time   ON http_client_exchange_log (tenant_id, started_at);
CREATE INDEX idx_cli_log_request_id    ON http_client_exchange_log (request_id);
CREATE INDEX idx_cli_log_status        ON http_client_exchange_log (status);
CREATE INDEX idx_cli_log_username_time ON http_client_exchange_log (username, started_at);
CREATE INDEX idx_cli_log_target_svc    ON http_client_exchange_log (target_service);

COMMENT ON TABLE  http_client_exchange_log IS 'Log trao đổi HTTP phía client (các lời gọi REST đi ra).';
COMMENT ON COLUMN http_client_exchange_log.id               IS 'Khóa chính, sinh từ sequence.';
COMMENT ON COLUMN http_client_exchange_log.request_id       IS 'Mã yêu cầu (UUID) dùng để tương quan.';
COMMENT ON COLUMN http_client_exchange_log.app_name         IS 'Tên ứng dụng phát sinh log.';
COMMENT ON COLUMN http_client_exchange_log.host_name        IS 'Tên máy chủ đang chạy ứng dụng.';
COMMENT ON COLUMN http_client_exchange_log.host_ip          IS 'Địa chỉ IP máy chủ đang chạy ứng dụng.';
COMMENT ON COLUMN http_client_exchange_log.username         IS 'Tên người dùng suy ra từ Authorization (nếu có).';
COMMENT ON COLUMN http_client_exchange_log.tenant_id        IS 'Mã tenant (đa thuê).';
COMMENT ON COLUMN http_client_exchange_log.started_at       IS 'Thời điểm bắt đầu gọi ra (client).';
COMMENT ON COLUMN http_client_exchange_log.ended_at         IS 'Thời điểm kết thúc lời gọi (client).';
COMMENT ON COLUMN http_client_exchange_log.duration_ms      IS 'Độ trễ xử lý (mili giây).';
COMMENT ON COLUMN http_client_exchange_log.method           IS 'Phương thức HTTP.';
COMMENT ON COLUMN http_client_exchange_log.scheme           IS 'Giao thức HTTP (http, https).';
COMMENT ON COLUMN http_client_exchange_log.host             IS 'Host đích.';
COMMENT ON COLUMN http_client_exchange_log.port             IS 'Cổng đích.';
COMMENT ON COLUMN http_client_exchange_log.path             IS 'Đường dẫn đích.';
COMMENT ON COLUMN http_client_exchange_log.query            IS 'Chuỗi truy vấn đích.';
COMMENT ON COLUMN http_client_exchange_log.target_service   IS 'Tên logic của dịch vụ đích.';
COMMENT ON COLUMN http_client_exchange_log.status           IS 'Mã trạng thái HTTP trả về.';
COMMENT ON COLUMN http_client_exchange_log.request_headers  IS 'Header request (client) dạng JSON chuỗi.';
COMMENT ON COLUMN http_client_exchange_log.response_headers IS 'Header response (client) dạng JSON chuỗi.';
COMMENT ON COLUMN http_client_exchange_log.request_body     IS 'Nội dung request gửi đi (JSON/text).';
COMMENT ON COLUMN http_client_exchange_log.response_body    IS 'Nội dung response nhận về (JSON/text).';
COMMENT ON COLUMN http_client_exchange_log.error            IS 'Thông tin lỗi/stack trace (nếu có).';
