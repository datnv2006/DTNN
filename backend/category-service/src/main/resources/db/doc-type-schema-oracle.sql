-- =====================================================================
-- Danh mục loại chứng từ (DOC_TYPE)
-- Nguồn: Document/database/database-design.md (§DOC_TYPE)
-- DOSSIER_TYPE_ID: loại hồ sơ áp dụng — tham chiếu DOSSIER_TYPE (bắt buộc, NOT NULL).
-- SYMBOL: ký hiệu chứng từ (PNK/PXK/TNK). NUMBERING_RULE: nguyên tắc sinh số tự động.
-- PRINT_TEMPLATE: mẫu in áp dụng (file Report PDF/Excel).
-- Audit dùng CREATED_*/UPDATED_* (khớp convention business-service danh mục).
-- Prereq: đã chạy dossier-type-schema-oracle.sql (FK đích).
-- =====================================================================

CREATE SEQUENCE SEQ_DOC_TYPE START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE DOC_TYPE (
    DOC_TYPE_ID       NUMBER,
    CODE              VARCHAR2(30)  NOT NULL,   -- Mã loại chứng từ (vd CT-PHIEU-NK)
    NAME              VARCHAR2(255) NOT NULL,   -- Tên loại chứng từ
    DOSSIER_TYPE_ID   NUMBER        NOT NULL,   -- Loại hồ sơ áp dụng (FK -> DOSSIER_TYPE)
    SYMBOL            VARCHAR2(20),             -- Ký hiệu chứng từ (PNK, PXK)
    PRINT_TEMPLATE    VARCHAR2(100),            -- Mẫu in áp dụng
    NUMBERING_RULE    VARCHAR2(255),            -- Nguyên tắc sinh số tự động
    STATUS            NUMBER(1)     DEFAULT 1,  -- 1 Hiệu lực / 0 Hết hiệu lực
    CREATED_BY        VARCHAR2(100),
    CREATED_AT        TIMESTAMP,
    UPDATED_BY        VARCHAR2(100),
    UPDATED_AT        TIMESTAMP,
    CONSTRAINT PK_DOC_TYPE      PRIMARY KEY (DOC_TYPE_ID),
    CONSTRAINT UK_DOC_TYPE_CODE UNIQUE (CODE),
    CONSTRAINT FK_DOC_TYPE_DOSSIER FOREIGN KEY (DOSSIER_TYPE_ID) REFERENCES DOSSIER_TYPE (DOSSIER_TYPE_ID),
    CONSTRAINT CK_DOC_TYPE_STAT CHECK (STATUS IN (0, 1))
);

COMMENT ON TABLE  DOC_TYPE                IS 'Danh mục loại chứng từ';
COMMENT ON COLUMN DOC_TYPE.CODE           IS 'Mã loại chứng từ — duy nhất';
COMMENT ON COLUMN DOC_TYPE.DOSSIER_TYPE_ID IS 'Loại hồ sơ áp dụng (FK -> DOSSIER_TYPE)';
COMMENT ON COLUMN DOC_TYPE.SYMBOL         IS 'Ký hiệu chứng từ (PNK/PXK/TNK)';
COMMENT ON COLUMN DOC_TYPE.NUMBERING_RULE IS 'Nguyên tắc sinh số tự động';
