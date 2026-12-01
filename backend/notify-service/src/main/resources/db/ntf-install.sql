-- =====================================================================
-- notify-service — DDL + seed  (sinh 2026-09-07)
--
-- Chay bang SQL*Plus / SQLcl / DBeaver voi user schema dtnn_business:
--     @ntf-install.sql
--
-- MOI cau DDL boc PL/SQL guard "IF NOT EXISTS": DDL Oracle AUTO-COMMIT nen vo giua duong la
-- nua voi, khong rollback duoc. Chay lai file nay nhieu lan an toan (idempotent).
--
-- Nguon (DUNG sua tay 2 file nay o day, sua o nguon roi sinh lai):
--   * DDL  : Document/database/schema-oracle.sql  (sinh tu _gen_ddl.py)
--   * Seed : notify-service/src/main/resources/db/ntf-seed.sql
-- =====================================================================

SET DEFINE OFF
SET SERVEROUTPUT ON

-- ===== 1. SEQUENCE =====
DECLARE n NUMBER; BEGIN
  SELECT COUNT(*) INTO n FROM USER_SEQUENCES WHERE SEQUENCE_NAME = 'SEQ_NTF_TEMPLATE';
  IF n = 0 THEN EXECUTE IMMEDIATE q'[CREATE SEQUENCE SEQ_NTF_TEMPLATE START WITH 1 INCREMENT BY 1 NOCACHE]'; END IF;
END;
/

-- ===== 2. TABLE =====
DECLARE n NUMBER; BEGIN
  SELECT COUNT(*) INTO n FROM USER_TABLES WHERE TABLE_NAME = 'NTF_TEMPLATE';
  IF n = 0 THEN EXECUTE IMMEDIATE q'[CREATE TABLE NTF_TEMPLATE (
    NTF_TEMPLATE_ID            NUMBER,
    ORG_UNIT_CODE              VARCHAR2(50) NOT NULL,
    MODULE_CODE                VARCHAR2(50) NOT NULL,
    CHANNEL_CODE               VARCHAR2(20) NOT NULL,
    EVENT_CODE                 VARCHAR2(100) NOT NULL,
    SENDER_CODE                VARCHAR2(100),
    TITLE_TEMPLATE             VARCHAR2(1000),
    BODY_TEMPLATE              CLOB,
    CONTENT_TYPE               VARCHAR2(10),
    RETRY_NUMBER               NUMBER(2),
    SAMPLE_VARIABLES           CLOB,
    STATUS                     NUMBER(1),
    CREATED_BY                 VARCHAR2(100),
    CREATED_AT                 DATE,
    UPDATED_BY                 VARCHAR2(100),
    UPDATED_AT                 DATE,
    CONSTRAINT PK_NTF_TEMPLATE PRIMARY KEY (NTF_TEMPLATE_ID),
    CONSTRAINT UK_NTF_TEMPLATE_1 UNIQUE (ORG_UNIT_CODE,MODULE_CODE,CHANNEL_CODE,EVENT_CODE),
    CONSTRAINT CK_NTF_TEMPLATE_1 CHECK (STATUS IN (0,1)),
    CONSTRAINT CK_NTF_TEMPLATE_2 CHECK (CONTENT_TYPE IN ('HTML','TEXT'))
)]'; END IF;
END;
/

-- ===== 3. INDEX =====

-- ===== 4. COMMENT (chay lai duoc, khong can guard) =====
COMMENT ON TABLE NTF_TEMPLATE IS 'Template noi dung thong bao theo don vi x module x kenh x su kien';
COMMENT ON COLUMN NTF_TEMPLATE.NTF_TEMPLATE_ID IS 'Khoa chinh (SEQ_NTF_TEMPLATE)';
COMMENT ON COLUMN NTF_TEMPLATE.ORG_UNIT_CODE IS 'Ma don vi TO CHUC — AP_DOMAIN TYPE=''NOTIFY_ORG_UNIT'' (FPT/VIETTEL/EVN...)';
COMMENT ON COLUMN NTF_TEMPLATE.MODULE_CODE IS 'Ma phan he — AP_DOMAIN TYPE=''NOTIFY_MODULE'' (IMPORT/EXPORT/QUALITY/REPORT...)';
COMMENT ON COLUMN NTF_TEMPLATE.CHANNEL_CODE IS 'Kenh gui — AP_DOMAIN TYPE=''NOTIFY_CHANNEL'' (EMAIL/SMS/WEB/MOBILE)';
COMMENT ON COLUMN NTF_TEMPLATE.EVENT_CODE IS 'Ma su kien nghiep vu, khop NotifyRequest.eventCode ben gui truyen vao';
COMMENT ON COLUMN NTF_TEMPLATE.SENDER_CODE IS 'Duong gui cu the. NULL = duong mac dinh cua kenh. Voi CHANNEL_CODE=''SMS'' day la ITG_ENDPOINT.CODE';
COMMENT ON COLUMN NTF_TEMPLATE.TITLE_TEMPLATE IS 'Tieu de/subject, cu phap FreeMarker ${var}';
COMMENT ON COLUMN NTF_TEMPLATE.BODY_TEMPLATE IS 'Noi dung, cu phap FreeMarker; HTML hay text tuy CONTENT_TYPE';
COMMENT ON COLUMN NTF_TEMPLATE.CONTENT_TYPE IS 'HTML | TEXT';
COMMENT ON COLUMN NTF_TEMPLATE.RETRY_NUMBER IS 'So lan thu lai toi da khi gui loi';
COMMENT ON COLUMN NTF_TEMPLATE.SAMPLE_VARIABLES IS 'JSON bien mau cho man xem truoc (POST /notify-template/preview)';
COMMENT ON COLUMN NTF_TEMPLATE.STATUS IS '1 = dang dung, 0 = ngung (soft delete theo luat danh muc)';
COMMENT ON COLUMN NTF_TEMPLATE.CREATED_BY IS 'Nguoi tao';
COMMENT ON COLUMN NTF_TEMPLATE.CREATED_AT IS 'Ngay tao';
COMMENT ON COLUMN NTF_TEMPLATE.UPDATED_BY IS 'Nguoi sua cuoi';
COMMENT ON COLUMN NTF_TEMPLATE.UPDATED_AT IS 'Ngay sua cuoi';

-- ===== 5. SEED =====
-- =====================================================================
-- Seed cấu hình thông báo — notify-service (2026-09-07)
--
-- Chạy TAY, không có Flyway/Liquibase trong repo này (xem libs.versions.toml L44-48).
-- DDL bảng NTF_TEMPLATE sinh từ Document/database/_gen_ddl.py -> schema-oracle.sql.
--
-- ⚠️ DỮ LIỆU SMS TRONG FILE NÀY LÀ GIẢ (hanx yêu cầu 2026-09-07 để chạy thử được).
--    URL sandbox không thật, credential là chuỗi giả. Khi có tài liệu API thật của
--    FPT/Viettel thì CHỈ sửa 2 dòng ITG_ENDPOINT — không sửa code Java.
--
-- MERGE thay vì INSERT: file này idempotent, chạy lại nhiều lần không nhân đôi dòng.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. Danh mục mã (AP_DOMAIN) — danh mục "mềm", không FK cứng (CLAUDE.md §15)
--    Nhờ để ở AP_DOMAIN nên thêm đơn vị mới KHÔNG cần deploy.
-- ---------------------------------------------------------------------

-- 1a. Đơn vị TỔ CHỨC (không phải nhà cung cấp kênh gửi — hanx chốt 2026-09-07)
MERGE INTO AP_DOMAIN d
USING (SELECT 'NOTIFY_ORG_UNIT' TYPE, 'FPT'     CODE, 'Công ty FPT'            NAME FROM DUAL UNION ALL
       SELECT 'NOTIFY_ORG_UNIT',      'VIETTEL',      'Tập đoàn Viettel'             FROM DUAL UNION ALL
       SELECT 'NOTIFY_ORG_UNIT',      'EVN',          'Tập đoàn Điện lực Việt Nam'   FROM DUAL UNION ALL
       SELECT 'NOTIFY_ORG_UNIT',      'DEFAULT',      'Mặc định (dùng khi đơn vị chưa cấu hình riêng)' FROM DUAL) s
ON (d.TYPE = s.TYPE AND d.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (ID, TYPE, CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
VALUES (SEQ_AP_DOMAIN.NEXTVAL, s.TYPE, s.CODE, s.NAME, 1, 'system', SYSDATE);

-- 1b. Phân hệ nghiệp vụ
MERGE INTO AP_DOMAIN d
USING (SELECT 'NOTIFY_MODULE' TYPE, 'IMPORT'  CODE, 'Nhập hàng'            NAME FROM DUAL UNION ALL
       SELECT 'NOTIFY_MODULE',      'EXPORT',       'Xuất hàng'                  FROM DUAL UNION ALL
       SELECT 'NOTIFY_MODULE',      'QUALITY',      'Quản lý chất lượng'         FROM DUAL UNION ALL
       SELECT 'NOTIFY_MODULE',      'REPORT',       'Báo cáo động'               FROM DUAL UNION ALL
       SELECT 'NOTIFY_MODULE',      'CATEGORY',     'Danh mục dùng chung'        FROM DUAL UNION ALL
       SELECT 'NOTIFY_MODULE',      'SYSTEM',       'Hệ thống'                   FROM DUAL) s
ON (d.TYPE = s.TYPE AND d.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (ID, TYPE, CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
VALUES (SEQ_AP_DOMAIN.NEXTVAL, s.TYPE, s.CODE, s.NAME, 1, 'system', SYSDATE);

-- 1c. Kênh gửi
MERGE INTO AP_DOMAIN d
USING (SELECT 'NOTIFY_CHANNEL' TYPE, 'EMAIL'  CODE, 'Thư điện tử'                NAME FROM DUAL UNION ALL
       SELECT 'NOTIFY_CHANNEL',      'SMS',         'Tin nhắn SMS'                     FROM DUAL UNION ALL
       SELECT 'NOTIFY_CHANNEL',      'WEB',         'Thông báo trong ứng dụng (SSE)'   FROM DUAL UNION ALL
       SELECT 'NOTIFY_CHANNEL',      'MOBILE',      'Đẩy tới app điện thoại (FCM)'     FROM DUAL) s
ON (d.TYPE = s.TYPE AND d.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (ID, TYPE, CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
VALUES (SEQ_AP_DOMAIN.NEXTVAL, s.TYPE, s.CODE, s.NAME, 1, 'system', SYSDATE);


-- ---------------------------------------------------------------------
-- 2. Endpoint gọi SMS (ITG_ENDPOINT của fis-integration)
--    ⚠️ DỮ LIỆU GIẢ. Xem đầu file.
--
--    REQUEST_TEMPLATE là FreeMarker: biến `input` là map do IntegrationSmsSender truyền vào
--    (phase 3) gồm phone / content / requestId.
--    RESPONSE_EXTRACT là JsonPath map response của họ về field của mình.
--    RESULT_CHECK rỗng = chỉ dựa HTTP 2xx; ở đây khai tường minh để bắt cả lỗi nghiệp vụ
--    (HTTP 200 nhưng body báo lỗi — kiểu rất phổ biến của SMS gateway VN).
--    ⚠️ RESULT_CHECK là MỘT JsonPath, thành công khi giá trị khác null/false/0 (ResultChecker).
--    KHÔNG viết biểu thức so sánh: '$.code == 0' trước 14/10/2026 là sai cú pháp -> mọi lượt
--    gửi báo RESULT_CHECK_FAILED. Trỏ vào trường chỉ có khi thành công (mã tin nhắn).
-- ---------------------------------------------------------------------
MERGE INTO ITG_ENDPOINT e
USING (SELECT 'FAKE_FPT_SMS' CODE FROM DUAL) s ON (e.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (
  ID, CODE, NAME, BASE_URL, PATH, HTTP_METHOD, CONTENT_TYPE,
  HEADER_TEMPLATE, REQUEST_TEMPLATE, RESPONSE_EXTRACT, RESULT_CHECK,
  AUTH_TYPE, API_KEY_HEADER, CREDENTIAL_ENC, RETRY, SIGNING_ENABLED, IDEMPOTENCY_ENABLED,
  ACTIVE, CREATED_BY, CREATED_AT)
VALUES (
  SEQ_ITG_ENDPOINT.NEXTVAL, 'FAKE_FPT_SMS', '[GIA] FPT SMS Brandname — sandbox',
  'https://sms-sandbox.invalid', '/api/v1/messages', 'POST', 'application/json',
  '{"X-Request-Id":"${input.requestId}"}',
  '{"brandname":"DTNN","to":"${input.phone}","message":"${input.content}"}',
  '{"providerMessageId":"$.data.messageId","providerStatus":"$.data.status"}',
  '$.data.messageId',
  'API_KEY', 'X-Api-Key', 'FAKE-FPT-KEY-0000-DO-NOT-USE', 3, 0, 1,
  1, 'system', SYSDATE);

MERGE INTO ITG_ENDPOINT e
USING (SELECT 'FAKE_VIETTEL_SMS' CODE FROM DUAL) s ON (e.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (
  ID, CODE, NAME, BASE_URL, PATH, HTTP_METHOD, CONTENT_TYPE,
  HEADER_TEMPLATE, REQUEST_TEMPLATE, RESPONSE_EXTRACT, RESULT_CHECK,
  AUTH_TYPE, AUTH_USERNAME, CREDENTIAL_ENC, RETRY, SIGNING_ENABLED, IDEMPOTENCY_ENABLED,
  ACTIVE, CREATED_BY, CREATED_AT)
VALUES (
  SEQ_ITG_ENDPOINT.NEXTVAL, 'FAKE_VIETTEL_SMS', '[GIA] Viettel SMS Brandname — sandbox',
  'https://sms-viettel-sandbox.invalid', '/bulkapi/rest/send', 'POST', 'application/json',
  '{"X-Request-Id":"${input.requestId}"}',
  '{"sender":"DTNN","phone":"${input.phone}","content":"${input.content}","type":1}',
  '{"providerMessageId":"$.result.smsId","providerStatus":"$.result.state"}',
  '$.result.smsId',
  'BASIC', 'dtnn_fake', 'FAKE-VIETTEL-PASS-DO-NOT-USE', 3, 0, 1,
  1, 'system', SYSDATE);


-- ---------------------------------------------------------------------
-- 3. Endpoint nào là gateway SMS (AP_DOMAIN)
--    ITG_ENDPOINT là bảng cấu hình API bên thứ 3 DÙNG CHUNG (có thể là tra thuế, tra CCCD...),
--    bản thân nó không có khái niệm "kênh". Để màn cấu hình template đổ dropdown "chọn gateway
--    SMS" thì cần biết endpoint nào thuộc loại SMS -> liệt kê ở đây.
--    Dùng AP_DOMAIN (đã có CRUD sẵn) thay vì sinh bảng provider riêng.
-- ---------------------------------------------------------------------
MERGE INTO AP_DOMAIN d
USING (SELECT 'NOTIFY_SMS_ENDPOINT' TYPE, 'FAKE_FPT_SMS'     CODE, '[GIA] FPT SMS Brandname'     NAME FROM DUAL UNION ALL
       SELECT 'NOTIFY_SMS_ENDPOINT',      'FAKE_VIETTEL_SMS',      '[GIA] Viettel SMS Brandname'      FROM DUAL) s
ON (d.TYPE = s.TYPE AND d.CODE = s.CODE)
WHEN NOT MATCHED THEN INSERT (ID, TYPE, CODE, NAME, VALUE, STATUS, CREATED_BY, CREATED_AT)
VALUES (SEQ_AP_DOMAIN.NEXTVAL, s.TYPE, s.CODE, s.NAME, s.CODE, 1, 'system', SYSDATE);


-- ---------------------------------------------------------------------
-- 4. Template mẫu (NTF_TEMPLATE)
--    Khoá 4 trục: đơn vị x module x kênh x sự kiện — UNIQUE UK_NTF_TEMPLATE_1.
--    SENDER_CODE: với SMS là ITG_ENDPOINT.CODE; NULL = dùng notify.sms.default-endpoint.
--    Với EMAIL/WEB/MOBILE để NULL (mỗi kênh chỉ có 1 đường gửi, cấu hình ở backend.yml).
--    Cú pháp nội dung là FreeMarker; SAMPLE_VARIABLES là JSON để màn preview render được ngay.
-- ---------------------------------------------------------------------
MERGE INTO NTF_TEMPLATE t
USING (
  SELECT 'DEFAULT' ORG, 'IMPORT' MOD_, 'EMAIL' CH, 'IMPORT_APPROVED' EVT,
         'Phiếu nhập kho ${docNo} đã được duyệt' TITLE,
         '<p>Kính gửi <b>${receiverName}</b>,</p><p>Phiếu nhập kho <b>${docNo}</b> ngày ${docDate} tại kho <b>${warehouseName}</b> đã được duyệt.</p><p>Trân trọng,<br/>Hệ thống quản lý kho DTNN</p>' BODY,
         'HTML' CT,
         '{"receiverName":"Nguyễn Văn A","docNo":"01/PNK-CCDTVP","docDate":"07/09/2026","warehouseName":"Kho Chi cục DTNN Vĩnh Phúc"}' SV,
         CAST(NULL AS VARCHAR2(100)) SENDER
  FROM DUAL UNION ALL
  SELECT 'DEFAULT', 'IMPORT', 'SMS', 'IMPORT_APPROVED',
         NULL,
         'DTNN: Phieu nhap kho ${docNo} da duoc duyet luc ${docDate}.',
         'TEXT',
         '{"docNo":"01/PNK-CCDTVP","docDate":"07/09/2026"}',
         'FAKE_FPT_SMS'
  FROM DUAL UNION ALL
  SELECT 'DEFAULT', 'IMPORT', 'WEB', 'IMPORT_APPROVED',
         'Phiếu nhập kho đã được duyệt',
         'Phiếu nhập kho ${docNo} tại ${warehouseName} đã được duyệt.',
         'TEXT',
         '{"docNo":"01/PNK-CCDTVP","warehouseName":"Kho Chi cục DTNN Vĩnh Phúc"}',
         NULL
  FROM DUAL UNION ALL
  SELECT 'DEFAULT', 'EXPORT', 'EMAIL', 'EXPORT_APPROVED',
         'Lệnh xuất kho ${docNo} đã được duyệt',
         '<p>Kính gửi <b>${receiverName}</b>,</p><p>Lệnh xuất kho <b>${docNo}</b> ngày ${docDate} đã được duyệt.</p><p>Trân trọng,<br/>Hệ thống quản lý kho DTNN</p>',
         'HTML',
         '{"receiverName":"Trần Thị B","docNo":"05/LXK-CCDTVP","docDate":"07/09/2026"}',
         NULL
  FROM DUAL UNION ALL
  SELECT 'DEFAULT', 'QUALITY', 'EMAIL', 'QUALITY_INSPECTION_FAILED',
         'CẢNH BÁO: Lô hàng ${lotCode} KHÔNG ĐẠT kiểm nghiệm',
         '<p>Lô hàng <b>${lotCode}</b> tại kho <b>${warehouseName}</b> có kết quả kiểm nghiệm <b style="color:#c00">Không đạt</b>.</p><p>Chỉ tiêu không đạt: ${failedCriteria}</p>',
         'HTML',
         '{"lotCode":"LO-2026-0142","warehouseName":"Kho Chi cục DTNN Vĩnh Phúc","failedCriteria":"Độ ẩm, Tỷ lệ tạp chất"}',
         NULL
  FROM DUAL UNION ALL
  -- Ví dụ template RIÊNG theo đơn vị: cùng sự kiện, FPT có nội dung khác DEFAULT.
  -- Đây chính là lý do khoá template theo đơn vị tổ chức.
  SELECT 'FPT', 'IMPORT', 'EMAIL', 'IMPORT_APPROVED',
         '[FPT] Phiếu nhập kho ${docNo} đã duyệt',
         '<p>Xin chào <b>${receiverName}</b>,</p><p>Phiếu <b>${docNo}</b> đã được duyệt.</p><p>FPT IS — Khối Chính phủ</p>',
         'HTML',
         '{"receiverName":"Nguyễn Văn A","docNo":"01/PNK-CCDTVP"}',
         NULL
  FROM DUAL
) s
ON (t.ORG_UNIT_CODE = s.ORG AND t.MODULE_CODE = s.MOD_ AND t.CHANNEL_CODE = s.CH AND t.EVENT_CODE = s.EVT)
WHEN NOT MATCHED THEN INSERT (
  NTF_TEMPLATE_ID, ORG_UNIT_CODE, MODULE_CODE, CHANNEL_CODE, EVENT_CODE, SENDER_CODE,
  TITLE_TEMPLATE, BODY_TEMPLATE, CONTENT_TYPE, RETRY_NUMBER, SAMPLE_VARIABLES,
  STATUS, CREATED_BY, CREATED_AT)
VALUES (
  SEQ_NTF_TEMPLATE.NEXTVAL, s.ORG, s.MOD_, s.CH, s.EVT, s.SENDER,
  s.TITLE, s.BODY, s.CT, 3, s.SV,
  1, 'system', SYSDATE);


-- ---------------------------------------------------------------------
-- 5. Bật audit cho bảng cấu hình
--    `audit.enabled=true` trong backend.yml CHƯA ĐỦ — AUDIT_CONFIG phải có dòng ENABLED='Y'.
-- ---------------------------------------------------------------------
MERGE INTO AUDIT_CONFIG a
USING (SELECT 'NtfTemplate' ENTITY_NAME, 'NTF_TEMPLATE' TABLE_NAME FROM DUAL) s
ON (a.ENTITY_NAME = s.ENTITY_NAME)
WHEN NOT MATCHED THEN INSERT (ID, ENTITY_NAME, TABLE_NAME, ENABLED, LOG_INSERT, LOG_UPDATE, LOG_DELETE, CREATED_BY, CREATED_AT)
-- Chú ý: sequence của bảng này là AUDIT_CONFIG_SEQ (hậu tố), KHÔNG theo quy ước SEQ_<TABLE>
-- của các bảng nghiệp vụ — nó là bảng hạ tầng của library fis-audit.
VALUES (AUDIT_CONFIG_SEQ.NEXTVAL, s.ENTITY_NAME, s.TABLE_NAME, 'Y', 'Y', 'Y', 'Y', 'system', SYSDATE);

COMMIT;


PROMPT ==== Kiem tra sau khi chay ====
SELECT COUNT(*) AS so_template FROM NTF_TEMPLATE;
SELECT TYPE, COUNT(*) AS so_ma FROM AP_DOMAIN WHERE TYPE LIKE 'NOTIFY%' GROUP BY TYPE ORDER BY 1;
SELECT CODE, ACTIVE FROM ITG_ENDPOINT WHERE CODE LIKE 'FAKE%';
SELECT ENTITY_NAME, ENABLED FROM AUDIT_CONFIG WHERE ENTITY_NAME = 'NtfTemplate';
