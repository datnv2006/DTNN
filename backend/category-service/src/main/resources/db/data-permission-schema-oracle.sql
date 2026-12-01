-- =====================================================================
-- Phân quyền dữ liệu row-level (query builder)
-- DATA_PERMISSION_RULE       — catalog rule: điều kiện WHERE lưu dạng JSON
-- DATA_PERMISSION_ASSIGNMENT — gán rule cho GLOBAL / USER (GROUP để dành mở rộng)
-- Schema: dtnn_business. Nguồn: Document/database/schema-oracle.sql (§6.4)
-- Plan: Plan/phan-quyen-du-lieu/v1.0.0.md
--
-- Enforcement ALWAYS-ON: rule có ENTITY_NAME = X và STATUS = 1 thì MỌI câu SELECT
-- chạm bảng X đều bị chèn WHERE (DataPermissionStatementInspector).
-- => Bảng rỗng = không enforce gì = hành vi như trước khi tích hợp.
-- => Rollback bằng dữ liệu: UPDATE DATA_PERMISSION_RULE SET STATUS = 0 WHERE ...
-- =====================================================================

CREATE SEQUENCE SEQ_DATA_PERMISSION_RULE START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE DATA_PERMISSION_RULE (
    ID                         NUMBER,
    ENTITY_NAME                VARCHAR2(100) NOT NULL,   -- TÊN BẢNG nghiệp vụ, vd PLAN, WAREHOUSE
    RULE_CODE                  VARCHAR2(100) NOT NULL,   -- unique trong 1 entity
    RULE_NAME                  VARCHAR2(200) NOT NULL,
    DESCRIPTION                VARCHAR2(500),
    RULE_JSON                  CLOB,                     -- {combinator, rules[{field,operator,value}]}
    STATUS                     NUMBER(1)     DEFAULT 1 NOT NULL,
    CREATED_BY                 VARCHAR2(36),
    CREATED_AT                 TIMESTAMP,
    UPDATED_BY                 VARCHAR2(36),
    UPDATED_AT                 TIMESTAMP,
    CONSTRAINT PK_DATA_PERMISSION_RULE PRIMARY KEY (ID),
    CONSTRAINT UK_DPR_ENTITY_CODE      UNIQUE (ENTITY_NAME, RULE_CODE),
    CONSTRAINT CK_DPR_STATUS           CHECK (STATUS IN (0,1)),
    CONSTRAINT CK_DPR_RULE_JSON        CHECK (RULE_JSON IS JSON)
);

COMMENT ON TABLE  DATA_PERMISSION_RULE             IS 'Danh mục rule phân quyền dữ liệu (row-level)';
COMMENT ON COLUMN DATA_PERMISSION_RULE.ENTITY_NAME IS 'Tên BẢNG nghiệp vụ áp dụng (vd PLAN, STOCK_ORDER, WAREHOUSE)';
COMMENT ON COLUMN DATA_PERMISSION_RULE.RULE_CODE   IS 'Mã rule, unique trong 1 entity';
COMMENT ON COLUMN DATA_PERMISSION_RULE.RULE_JSON   IS 'Điều kiện WHERE dạng JSON do query builder sinh; field = TÊN CỘT DB';
COMMENT ON COLUMN DATA_PERMISSION_RULE.STATUS      IS 'Trạng thái: 1=hoạt động (được enforce), 0=không';

CREATE INDEX IX_DPR_ENTITY_STATUS ON DATA_PERMISSION_RULE(ENTITY_NAME, STATUS);


CREATE SEQUENCE SEQ_DATA_PERMISSION_ASSIGNMENT START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE DATA_PERMISSION_ASSIGNMENT (
    ID                         NUMBER,
    SUBJECT_TYPE               VARCHAR2(10)  NOT NULL,   -- GLOBAL | GROUP | USER
    SUBJECT_ID                 VARCHAR2(64),             -- null=GLOBAL; UUID Keycloak=USER
    ENTITY_NAME                VARCHAR2(100) NOT NULL,
    RULE_ID                    NUMBER        NOT NULL,
    PRIORITY                   NUMBER        DEFAULT 100 NOT NULL,
    STATUS                     NUMBER(1)     DEFAULT 1 NOT NULL,
    CREATED_BY                 VARCHAR2(36),
    CREATED_AT                 TIMESTAMP,
    UPDATED_BY                 VARCHAR2(36),
    UPDATED_AT                 TIMESTAMP,
    CONSTRAINT PK_DATA_PERMISSION_ASSIGNMENT PRIMARY KEY (ID),
    CONSTRAINT UK_DPA_SUBJECT_RULE           UNIQUE (SUBJECT_TYPE, SUBJECT_ID, ENTITY_NAME, RULE_ID),
    CONSTRAINT CK_DPA_SUBJECT_TYPE           CHECK (SUBJECT_TYPE IN ('GLOBAL','GROUP','USER')),
    CONSTRAINT CK_DPA_STATUS                 CHECK (STATUS IN (0,1)),
    CONSTRAINT FK_DPA_RULE                   FOREIGN KEY (RULE_ID) REFERENCES DATA_PERMISSION_RULE(ID)
);

COMMENT ON TABLE  DATA_PERMISSION_ASSIGNMENT              IS 'Gán rule phân quyền dữ liệu cho GLOBAL/USER';
COMMENT ON COLUMN DATA_PERMISSION_ASSIGNMENT.SUBJECT_TYPE IS 'GLOBAL | GROUP | USER (v1 chỉ xử lý GLOBAL + USER)';
COMMENT ON COLUMN DATA_PERMISSION_ASSIGNMENT.SUBJECT_ID   IS 'null=GLOBAL; UUID Keycloak (sub)=USER; id nhóm=GROUP';
COMMENT ON COLUMN DATA_PERMISSION_ASSIGNMENT.PRIORITY     IS 'Thứ tự ưu tiên khi 1 subject có nhiều rule (nhỏ = trước)';

CREATE INDEX IX_DPA_RESOLVE ON DATA_PERMISSION_ASSIGNMENT(ENTITY_NAME, STATUS, SUBJECT_TYPE, SUBJECT_ID);
