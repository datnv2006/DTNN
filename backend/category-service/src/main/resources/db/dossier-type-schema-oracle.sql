-- =====================================================================
-- Danh mục loại hồ sơ (DOSSIER_TYPE)
-- Nguồn: Document/database/database-design.md (§DOSSIER_TYPE)
-- FK đích của DOC_TYPE.DOSSIER_TYPE_ID (màn Danh mục chứng từ chọn 1 loại hồ sơ).
-- PROCESS_CODE = mã quy trình cấu hình mềm qua AP_DOMAIN (không FK cứng).
-- Audit dùng CREATED_*/UPDATED_* (khớp convention business-service).
-- Chạy TRƯỚC dossier-type-seed.sql.
-- =====================================================================

CREATE SEQUENCE SEQ_DOSSIER_TYPE START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE DOSSIER_TYPE (
    DOSSIER_TYPE_ID   NUMBER,
    CODE              VARCHAR2(30)  NOT NULL,   -- Mã loại hồ sơ (vd LHS-NHAP-KHO)
    NAME              VARCHAR2(255) NOT NULL,   -- Tên loại hồ sơ
    PROCESS_CODE      VARCHAR2(255),            -- Quy trình áp dụng (mã AP_DOMAIN, soft ref)
    STATUS            NUMBER(1)     DEFAULT 1,  -- 1 Hiệu lực / 0 Hết hiệu lực
    CREATED_BY        VARCHAR2(100),
    CREATED_AT        TIMESTAMP,
    UPDATED_BY        VARCHAR2(100),
    UPDATED_AT        TIMESTAMP,
    CONSTRAINT PK_DOSSIER_TYPE      PRIMARY KEY (DOSSIER_TYPE_ID),
    CONSTRAINT UK_DOSSIER_TYPE_CODE UNIQUE (CODE),
    CONSTRAINT CK_DOSSIER_TYPE_STAT CHECK (STATUS IN (0, 1))
);

COMMENT ON TABLE  DOSSIER_TYPE              IS 'Danh mục loại hồ sơ — nhóm chứng từ theo quy trình';
COMMENT ON COLUMN DOSSIER_TYPE.CODE         IS 'Mã loại hồ sơ — duy nhất';
COMMENT ON COLUMN DOSSIER_TYPE.PROCESS_CODE IS 'Mã quy trình áp dụng (cấu hình mềm qua AP_DOMAIN)';
