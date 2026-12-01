-- =====================================================================
-- WF_DRAFT — bản thiết kế quy trình BPMN (màn "Thiết kế quy trình")
-- Nội dung BPMN XML KHÔNG nằm trong bảng: lưu trên MinIO qua fis-file,
-- bảng chỉ giữ BPMN_OBJECT_KEY (= StoredObject.fullKey).
-- Schema: dtnn_business
--
-- ⚠️ NGUỒN SỰ THẬT là Document/database/_gen_ddl.py (T['WF_DRAFT']).
--    Khối CREATE dưới đây được chép KHỚP TỪNG CHỮ với Document/database/schema-oracle.sql
--    (kể cả tên constraint UK_WF_DRAFT_1 / CK_WF_DRAFT_1 do generator đặt). Sửa cấu trúc thì
--    sửa _gen_ddl.py rồi chạy lại 7 bước ở Document/database/README.md, ĐỪNG sửa riêng file này
--    — hai định nghĩa lệch nhau thì DB dựng từ 2 đường sẽ khác nhau mà không có gì báo.
--
-- KHÔNG có index nào: bảng không có cột khóa ngoại, và luật DB (chốt 2026-08-13) chỉ đánh index
-- cho cột tham chiếu. Bộ lọc DRAFT_STATUS chạy trên bảng cấu hình vài chục dòng nên không cần.
--
-- KHÔNG có cột process-definition/version: dự án không dùng BPM engine (CLAUDE.md §16).
-- Hệ quả: DRAFT_STATUS thực tế chỉ đạt DRAFT/MODIFIED — không có bước deploy để đặt PUBLISHED.
-- =====================================================================

CREATE SEQUENCE SEQ_WF_DRAFT START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE WF_DRAFT (
    WF_DRAFT_ID                NUMBER,
    PROCESS_KEY                VARCHAR2(255) NOT NULL,
    NAME                       VARCHAR2(255) NOT NULL,
    DESCRIPTION                VARCHAR2(1000),
    BPMN_OBJECT_KEY            VARCHAR2(500) NOT NULL,
    DRAFT_STATUS               VARCHAR2(30) NOT NULL,
    STATUS                     NUMBER(1),
    CREATED_BY                 VARCHAR2(100),
    CREATED_AT                 DATE,
    UPDATED_BY                 VARCHAR2(100),
    UPDATED_AT                 DATE,
    CONSTRAINT PK_WF_DRAFT PRIMARY KEY (WF_DRAFT_ID),
    CONSTRAINT UK_WF_DRAFT_1 UNIQUE (PROCESS_KEY),
    CONSTRAINT CK_WF_DRAFT_1 CHECK (STATUS IN (0,1))
);
COMMENT ON TABLE WF_DRAFT IS 'Bản thiết kế quy trình BPMN (category-service) — nội dung XML lưu trên MinIO';
COMMENT ON COLUMN WF_DRAFT.WF_DRAFT_ID     IS 'Khóa chính (SEQ_WF_DRAFT)';
COMMENT ON COLUMN WF_DRAFT.PROCESS_KEY     IS '= id thẻ bpmn:process trong XML. Khóa nghiệp vụ, unique';
COMMENT ON COLUMN WF_DRAFT.NAME            IS 'Tên quy trình';
COMMENT ON COLUMN WF_DRAFT.DESCRIPTION     IS 'Mô tả';
COMMENT ON COLUMN WF_DRAFT.BPMN_OBJECT_KEY IS 'Object key MinIO chứa BPMN 2.0 XML (workflow-drafts/<key>.bpmn20.xml)';
COMMENT ON COLUMN WF_DRAFT.DRAFT_STATUS    IS 'Trạng thái quy trình: DRAFT/MODIFIED/PUBLISHED (AP_DOMAIN TYPE=WF_DRAFT_STATUS). KHÔNG phải cột hiệu lực';
COMMENT ON COLUMN WF_DRAFT.STATUS          IS 'Hiệu lực 1/0';

-- ---------------------------------------------------------------------
-- Seed AP_DOMAIN — WF_DRAFT_STATUS
-- `_sync_db.py` CHỈ áp DDL, KHÔNG chạy seed → khối này phải chạy tay (hoặc theo đường seed
-- của service) sau khi bảng đã tồn tại.
-- Quy ước AP_DOMAIN của repo này: VALUE = CODE (UPPER_SNAKE), NAME = nhãn tiếng Việt.
-- Idempotent: chỉ insert khi (TYPE, CODE) chưa có → chạy lại an toàn.
-- PUBLISHED hiện KHÔNG bao giờ được code đặt (không có bước deploy). Seed đủ 3 để bộ lọc ở FE
-- có đủ lựa chọn và để bản nháp nhập từ hệ thống có engine không mất trạng thái.
-- ---------------------------------------------------------------------
INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, STATUS, CREATED_BY, CREATED_AT)
SELECT SEQ_AP_DOMAIN.NEXTVAL, 'WF_DRAFT_STATUS', 'DRAFT', 'Nháp', 'DRAFT', 1, 'system', SYSTIMESTAMP FROM dual
WHERE NOT EXISTS (SELECT 1 FROM AP_DOMAIN d WHERE d.TYPE = 'WF_DRAFT_STATUS' AND d.CODE = 'DRAFT');

INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, STATUS, CREATED_BY, CREATED_AT)
SELECT SEQ_AP_DOMAIN.NEXTVAL, 'WF_DRAFT_STATUS', 'MODIFIED', 'Có thay đổi', 'MODIFIED', 1, 'system', SYSTIMESTAMP FROM dual
WHERE NOT EXISTS (SELECT 1 FROM AP_DOMAIN d WHERE d.TYPE = 'WF_DRAFT_STATUS' AND d.CODE = 'MODIFIED');

INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, STATUS, CREATED_BY, CREATED_AT)
SELECT SEQ_AP_DOMAIN.NEXTVAL, 'WF_DRAFT_STATUS', 'PUBLISHED', 'Đã đồng bộ', 'PUBLISHED', 1, 'system', SYSTIMESTAMP FROM dual
WHERE NOT EXISTS (SELECT 1 FROM AP_DOMAIN d WHERE d.TYPE = 'WF_DRAFT_STATUS' AND d.CODE = 'PUBLISHED');

COMMIT;
