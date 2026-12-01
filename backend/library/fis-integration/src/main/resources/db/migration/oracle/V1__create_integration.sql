-- =========================================================
-- fis-integration — schema Oracle
-- Áp thủ công/DBA (repo không dùng Flyway/Liquibase plugin; ddl-auto = none).
-- =========================================================

-- ---------------------------------------------------------
-- 1) Cấu hình endpoint bên thứ 3
-- ---------------------------------------------------------
CREATE TABLE ITG_ENDPOINT (
    ID                   NUMBER(19)      NOT NULL,
    CODE                 VARCHAR2(100)   NOT NULL,
    NAME                 VARCHAR2(500),
    BASE_URL             VARCHAR2(1000)  NOT NULL,
    PATH                 VARCHAR2(2000),
    HTTP_METHOD          VARCHAR2(10)    NOT NULL,
    CONTENT_TYPE         VARCHAR2(100),
    HEADER_TEMPLATE      CLOB,
    REQUEST_TEMPLATE     CLOB,
    RESPONSE_EXTRACT     CLOB,
    RESULT_CHECK         CLOB,
    AUTH_TYPE            VARCHAR2(20),
    AUTH_USERNAME        VARCHAR2(200),
    API_KEY_HEADER       VARCHAR2(100),
    CREDENTIAL_ENC       VARCHAR2(2000),
    RETRY                NUMBER(5),
    SIGNING_ENABLED      NUMBER(1),
    IDEMPOTENCY_ENABLED  NUMBER(1),
    ACTIVE               NUMBER(1)       DEFAULT 1,
    CREATED_BY           VARCHAR2(100),
    CREATED_AT           TIMESTAMP(6),
    UPDATED_BY          VARCHAR2(100),
    UPDATED_AT          TIMESTAMP(6),
    CONSTRAINT PK_ITG_ENDPOINT PRIMARY KEY (ID),
    CONSTRAINT UK_ITG_ENDPOINT_CODE UNIQUE (CODE)
);

CREATE SEQUENCE SEQ_ITG_ENDPOINT START WITH 1 INCREMENT BY 1 NOCACHE;

-- ---------------------------------------------------------
-- 2) Ánh xạ giá trị (enum/mã) theo endpoint + field
-- ---------------------------------------------------------
CREATE TABLE ITG_VALUE_MAPPING (
    ID              NUMBER(19)      NOT NULL,
    ENDPOINT_CODE   VARCHAR2(100)   NOT NULL,
    FIELD           VARCHAR2(200)   NOT NULL,
    SOURCE_VALUE    VARCHAR2(500),
    TARGET_VALUE    VARCHAR2(500),
    ACTIVE          NUMBER(1)       DEFAULT 1,
    CONSTRAINT PK_ITG_VALUE_MAPPING PRIMARY KEY (ID)
);

CREATE SEQUENCE SEQ_ITG_VALUE_MAPPING START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE INDEX IDX_ITG_VMAP_ENDPOINT ON ITG_VALUE_MAPPING (ENDPOINT_CODE, FIELD);
