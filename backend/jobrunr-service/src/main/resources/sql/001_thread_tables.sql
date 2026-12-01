-- Run once in the DTNN Oracle schema before starting jobrunr-service.
-- This script does not drop existing data.

-- Create thread_app table
CREATE TABLE thread_app
(
    id           VARCHAR2(36) NOT NULL,
    code         VARCHAR2(100) DEFAULT NULL,
    name         VARCHAR2(255) DEFAULT NULL,
    status       NUMBER(3) DEFAULT 1 NOT NULL, -- Trạng thái: 0: Không hoạt động, 1: Hoạt động
    service_host VARCHAR2(500) DEFAULT NULL,
    CONSTRAINT pk_thread_app PRIMARY KEY (id)
);

COMMENT ON COLUMN thread_app.status IS 'Trạng thái: 0: Không hoạt động, 1: Hoạt động';

-- Create thread_group table
CREATE TABLE thread_group
(
    id        VARCHAR2(36) NOT NULL,
    code      VARCHAR2(100) DEFAULT NULL,
    name      VARCHAR2(255) DEFAULT NULL,
    status    NUMBER(3) DEFAULT 1 NOT NULL, -- Trạng thái: 0: Không hoạt động, 1: Hoạt động
    parent_id VARCHAR2(36) DEFAULT NULL,
    CONSTRAINT pk_thread_group PRIMARY KEY (id)
);

COMMENT ON COLUMN thread_group.status IS 'Trạng thái: 0: Không hoạt động, 1: Hoạt động';

-- Create thread_management table
CREATE TABLE thread_management
(
    id             VARCHAR2(100) NOT NULL, -- ID của tiến trình
    name           VARCHAR2(250) DEFAULT NULL, -- Tên tiến trình
    tenant_id      VARCHAR2(100) DEFAULT NULL,
    schedule_type  VARCHAR2(50) DEFAULT 'CRON', -- Loại lịch hẹn giờ: CRON, DURATION (ISO8601), DELAY (ms)
    schedule_value VARCHAR2(100) DEFAULT NULL, -- Giá trị thời gian đặt lịch
    class_name     VARCHAR2(250) DEFAULT NULL, -- Tên class Java, VD: vn.fis.jobrunr.MyService
    auto_start     NUMBER(3) DEFAULT 1, -- Tự động start tiến trình: 0: Không, 1: Có
    params         CLOB DEFAULT NULL, -- Tham số cấu hình tiến trình (JSON)
    status         NUMBER(3) DEFAULT 1 NOT NULL, -- Trạng thái: 0: Không hoạt động, 1: Hoạt động
    shed_lock      NUMBER(3) DEFAULT 0, -- Scheduler lock: Đảm bảo chỉ thực thi một lời gọi duy nhất tại một thời điểm (0: Không dùng lock, 1: Có dùng lock)
    lock_at_least  VARCHAR2(50) DEFAULT 'PT5S', -- Thời gian sched_lock tối thiểu mà node giữ trong bao lâu (cấu hình theo chuẩn ISO 8601)
    lock_at_most   VARCHAR2(50) DEFAULT 'PT15M', -- Thời gian sched_lock tối đa mà node giữ trong bao lâu (cấu hình theo chuẩn ISO 8601).
    description    VARCHAR2(500) DEFAULT NULL, -- Mô tả
    created_time   TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_user   VARCHAR2(250) DEFAULT NULL,
    updated_time   TIMESTAMP DEFAULT NULL,
    updated_user   VARCHAR2(250) DEFAULT NULL,
    group_id       VARCHAR2(36) DEFAULT NULL,
    app_id         VARCHAR2(36) DEFAULT NULL,
    CONSTRAINT pk_thread_management PRIMARY KEY (id)
);

COMMENT ON COLUMN thread_management.id IS 'ID của tiến trình';
COMMENT ON COLUMN thread_management.name IS 'Tên tiến trình';
COMMENT ON COLUMN thread_management.schedule_type IS 'Loại lịch hẹn giờ: CRON, DURATION (ISO8601), DELAY (ms)';
COMMENT ON COLUMN thread_management.schedule_value IS 'Giá trị thời gian đặt lịch';
COMMENT ON COLUMN thread_management.class_name IS 'Tên class Java, VD: vn.fis.jobrunr.MyService';
COMMENT ON COLUMN thread_management.auto_start IS 'Tự động start tiến trình: 0: Không, 1: Có';
COMMENT ON COLUMN thread_management.params IS 'Tham số cấu hình tiến trình (JSON)';
COMMENT ON COLUMN thread_management.status IS 'Trạng thái: 0: Không hoạt động, 1: Hoạt động';
COMMENT ON COLUMN thread_management.shed_lock IS 'Scheduler lock: Đảm bảo chỉ thực thi một lời gọi duy nhất tại một thời điểm (0: Không dùng lock, 1: Có dùng lock)';
COMMENT ON COLUMN thread_management.lock_at_least IS 'Thời gian sched_lock tối thiểu mà node giữ trong bao lâu (cấu hình theo chuẩn ISO 8601)';
COMMENT ON COLUMN thread_management.lock_at_most IS 'Thời gian sched_lock tối đa mà node giữ trong bao lâu (cấu hình theo chuẩn ISO 8601).';
COMMENT ON COLUMN thread_management.description IS 'Mô tả';
