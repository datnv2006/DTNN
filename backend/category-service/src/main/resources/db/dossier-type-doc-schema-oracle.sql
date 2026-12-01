-- =====================================================================
-- Đầu tài liệu bắt buộc của loại hồ sơ (DOSSIER_TYPE_DOC)
-- Nguồn: Document/database/database-design.md (§DOSSIER_TYPE — bảng con)
--        Document/business/docs/nhap-hang/danh-muc/loai-ho-so.md §Form dòng 4
--        "Đầu tài liệu bắt buộc (checklist)" — bắt buộc (*)
--
-- Tách 1NF: prototype lưu 1 chuỗi phân tách bằng ';'; DB tách thành từng dòng để
-- nghiệp vụ hạ nguồn kiểm tra đủ hồ sơ khi nộp.
-- Audit dùng CREATED_*/UPDATED_* (khớp bảng cha DOSSIER_TYPE).
-- Chạy SAU dossier-type-schema-oracle.sql, TRƯỚC dossier-type-doc-seed.sql.
-- =====================================================================

CREATE SEQUENCE SEQ_DOSSIER_TYPE_DOC START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE DOSSIER_TYPE_DOC (
    DOC_ITEM_ID       NUMBER,
    DOSSIER_TYPE_ID   NUMBER        NOT NULL,   -- FK -> DOSSIER_TYPE
    SEQ_NO            NUMBER(4),                -- Thứ tự trong checklist, từ 1
    DOC_NAME          VARCHAR2(500) NOT NULL,   -- Tên đầu tài liệu
    IS_REQUIRED       NUMBER(1)     DEFAULT 1,  -- 1 bắt buộc / 0 tùy chọn
    CREATED_BY        VARCHAR2(100),
    CREATED_AT        TIMESTAMP,
    UPDATED_BY        VARCHAR2(100),
    UPDATED_AT        TIMESTAMP,
    CONSTRAINT PK_DOSSIER_TYPE_DOC      PRIMARY KEY (DOC_ITEM_ID),
    CONSTRAINT FK_DOSSIER_TYPE_DOC_PAR  FOREIGN KEY (DOSSIER_TYPE_ID)
        REFERENCES DOSSIER_TYPE (DOSSIER_TYPE_ID),
    CONSTRAINT CK_DOSSIER_TYPE_DOC_REQ  CHECK (IS_REQUIRED IN (0, 1))
);

-- Service luôn lọc/sắp theo DOSSIER_TYPE_ID + SEQ_NO (findByDossierTypeIdOrderBySeqNoAsc).
CREATE INDEX IDX_DOSSIER_TYPE_DOC_PARENT ON DOSSIER_TYPE_DOC (DOSSIER_TYPE_ID, SEQ_NO);

COMMENT ON TABLE  DOSSIER_TYPE_DOC                 IS 'Đầu tài liệu bắt buộc của loại hồ sơ (checklist)';
COMMENT ON COLUMN DOSSIER_TYPE_DOC.DOSSIER_TYPE_ID IS 'Loại hồ sơ sở hữu checklist';
COMMENT ON COLUMN DOSSIER_TYPE_DOC.SEQ_NO          IS 'Thứ tự hiển thị trong checklist (từ 1)';
COMMENT ON COLUMN DOSSIER_TYPE_DOC.DOC_NAME        IS 'Tên đầu tài liệu';
COMMENT ON COLUMN DOSSIER_TYPE_DOC.IS_REQUIRED     IS '1 = bắt buộc, 0 = tùy chọn';
