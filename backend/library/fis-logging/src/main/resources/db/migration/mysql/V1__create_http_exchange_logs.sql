-- =========================================================
-- 1) SERVER EXCHANGE LOG
-- =========================================================
CREATE TABLE IF NOT EXISTS `http_server_exchange_log` (
  `id`                BIGINT NOT NULL AUTO_INCREMENT,
  `request_id`        CHAR(36)      NULL COMMENT 'Mã yêu cầu (UUID) dùng để tương quan',
  `app_name`          VARCHAR(100)  NULL COMMENT 'Tên ứng dụng phát sinh log',
  `host_name`         VARCHAR(255)  NULL COMMENT 'Tên máy chủ đang chạy ứng dụng',
  `host_ip`           VARCHAR(64)   NULL COMMENT 'Địa chỉ IP máy chủ đang chạy ứng dụng',
  `username`          VARCHAR(150)  NULL COMMENT 'Tên người dùng suy ra từ Authorization (nếu có)',
  `tenant_id`         VARCHAR(64)   NULL COMMENT 'Mã tenant (đa thuê)',

  `started_at`        DATETIME(6)   NULL COMMENT 'Thời điểm bắt đầu nhận request',
  `ended_at`          DATETIME(6)   NULL COMMENT 'Thời điểm hoàn tất response',
  `duration_ms`       BIGINT        NULL COMMENT 'Độ trễ xử lý (mili giây)',

  `remote_addr`       VARCHAR(64)   NULL COMMENT 'Địa chỉ IP/peer của client',
  `method`            VARCHAR(16)   NULL COMMENT 'Phương thức HTTP',
  `scheme`            VARCHAR(16)   NULL COMMENT 'Giao thức HTTP (http, https)',
  `host`              VARCHAR(255)  NULL COMMENT 'Host của request',
  `port`              INT           NULL COMMENT 'Cổng của request',
  `path`              VARCHAR(1024) NULL COMMENT 'Đường dẫn (path) của request',
  `query`             VARCHAR(2000) NULL COMMENT 'Chuỗi truy vấn (query string)',

  `status`            INT           NULL COMMENT 'Mã trạng thái HTTP của response',
  `request_headers`   LONGTEXT      NULL COMMENT 'Header request dạng JSON chuỗi',
  `response_headers`  LONGTEXT      NULL COMMENT 'Header response dạng JSON chuỗi',
  `request_body`      LONGTEXT      NULL COMMENT 'Nội dung request (JSON/text)',
  `response_body`     LONGTEXT      NULL COMMENT 'Nội dung response (JSON/text)',

  PRIMARY KEY (`id`),
  KEY `idx_srv_log_started_at`    (`started_at`),
  KEY `idx_srv_log_tenant_time`   (`tenant_id`, `started_at`),
  KEY `idx_srv_log_request_id`    (`request_id`),
  KEY `idx_srv_log_status`        (`status`),
  KEY `idx_srv_log_username_time` (`username`, `started_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='Log trao đổi HTTP phía server (ghi nhận request/response tại dịch vụ)';

-- =========================================================
-- 2) CLIENT EXCHANGE LOG
-- =========================================================
CREATE TABLE IF NOT EXISTS `http_client_exchange_log` (
  `id`                BIGINT NOT NULL AUTO_INCREMENT,
  `request_id`        CHAR(36)      NULL COMMENT 'Mã yêu cầu (UUID) dùng để tương quan',
  `app_name`          VARCHAR(100)  NULL COMMENT 'Tên ứng dụng phát sinh log',
  `host_name`         VARCHAR(255)  NULL COMMENT 'Tên máy chủ đang chạy ứng dụng',
  `host_ip`           VARCHAR(64)   NULL COMMENT 'Địa chỉ IP máy chủ đang chạy ứng dụng',
  `username`          VARCHAR(150)  NULL COMMENT 'Tên người dùng suy ra từ Authorization (nếu có)',
  `tenant_id`         VARCHAR(64)   NULL COMMENT 'Mã tenant (đa thuê)',

  `started_at`        DATETIME(6)   NULL COMMENT 'Thời điểm bắt đầu gọi ra (client)',
  `ended_at`          DATETIME(6)   NULL COMMENT 'Thời điểm kết thúc lời gọi (client)',
  `duration_ms`       BIGINT        NULL COMMENT 'Độ trễ xử lý (mili giây)',

  `method`            VARCHAR(16)   NULL COMMENT 'Phương thức HTTP',
  `scheme`            VARCHAR(16)   NULL COMMENT 'Giao thức HTTP (http, https)',
  `host`              VARCHAR(255)  NULL COMMENT 'Host đích',
  `port`              INT           NULL COMMENT 'Cổng đích',
  `path`              VARCHAR(1024) NULL COMMENT 'Đường dẫn đích',
  `query`             VARCHAR(2000) NULL COMMENT 'Chuỗi truy vấn đích',

  `target_service`    VARCHAR(255)  NULL COMMENT 'Tên logic của dịch vụ đích',

  `status`            INT           NULL COMMENT 'Mã trạng thái HTTP trả về',
  `request_headers`   LONGTEXT      NULL COMMENT 'Header request (client) dạng JSON chuỗi',
  `response_headers`  LONGTEXT      NULL COMMENT 'Header response (client) dạng JSON chuỗi',
  `request_body`      LONGTEXT      NULL COMMENT 'Nội dung request gửi đi (JSON/text)',
  `response_body`     LONGTEXT      NULL COMMENT 'Nội dung response nhận về (JSON/text)',
  `error`             LONGTEXT      NULL COMMENT 'Thông tin lỗi/stack trace (nếu có)',

  PRIMARY KEY (`id`),
  KEY `idx_cli_log_started_at`    (`started_at`),
  KEY `idx_cli_log_tenant_time`   (`tenant_id`, `started_at`),
  KEY `idx_cli_log_request_id`    (`request_id`),
  KEY `idx_cli_log_status`        (`status`),
  KEY `idx_cli_log_username_time` (`username`, `started_at`),
  KEY `idx_cli_log_target_svc`    (`target_service`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COMMENT='Log trao đổi HTTP phía client (các lời gọi REST đi ra)';
