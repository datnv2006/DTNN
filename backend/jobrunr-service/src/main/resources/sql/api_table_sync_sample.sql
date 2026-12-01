-- MẪU để chạy thử trọn luồng ApiTableSyncThread trên DEV: 1 endpoint EXTERNAL_SYNC + 1 tiến trình.
-- Chạy lại được nhiều lần (chỉ chèn khi chưa có). KHÔNG chạy ở môi trường thật.
--
-- PATH chứa "&size": tắt thay thế biến, nếu không SQL*Plus/SQL Developer sẽ hỏi giá trị cho &size.
SET DEFINE OFF;

-- Trước khi chạy thử:
--   1. Đổi BASE_URL/PATH sang API thật (hoặc một mock trả đúng dạng bên dưới). Mặc định là host giả.
--   2. Bảng đích SYNC_SUPPLIER + sequence SEQ_SYNC_SUPPLIER phải có sẵn (Document/database).
--   3. API trả dạng: {"data":{"total":2,"items":[{"code":"NCC01","name":"...","taxCode":"..."}]}}
--      Token/mật khẩu (nếu có) khai ở AUTH_TYPE + CREDENTIAL_ENC dạng ENC(...), KHÔNG để trong params.
--   4. Chạy tiến trình thủ công từ màn Quản lý tiến trình (auto_start = 0 nên không tự chạy theo lịch).

-- 1) Endpoint loại EXTERNAL_SYNC (ACTIVE=1). RESPONSE_EXTRACT phải có khoá chứa mảng bản ghi ("items")
--    và, nếu dùng paging.totalField, khoá tổng số ("total").
MERGE INTO ITG_ENDPOINT t
USING (SELECT 'SYNC_SUPPLIER_LIST' AS CODE FROM DUAL) s
ON (t.CODE = s.CODE)
WHEN NOT MATCHED THEN
    INSERT (ID, CODE, NAME, BASE_URL, PATH, HTTP_METHOD, CONTENT_TYPE, RESPONSE_EXTRACT, AUTH_TYPE,
            RETRY, SIGNING_ENABLED, IDEMPOTENCY_ENABLED, ACTIVE, ENDPOINT_TYPE, CREATED_BY, CREATED_AT)
    VALUES (SEQ_ITG_ENDPOINT.NEXTVAL, 'SYNC_SUPPLIER_LIST', 'Đồng bộ nhà thầu/NCC (mẫu)',
            'http://fake-sync-api:8080', '/sync/suppliers?page=${input.page}&size=${input.size}', 'GET',
            'application/json', '{"items":"$.data.items","total":"$.data.total"}', 'NONE',
            3, 0, 0, 1, 'EXTERNAL_SYNC', 'seed', SYSTIMESTAMP);

-- 2) Tiến trình. shed_lock = 1: chạy an toàn khi có nhiều node. auto_start = 0: chỉ chạy khi bấm tay.
--    SYNC_SUPPLIER không có bảng nào trỏ vào ID của nó -> vẫn dùng khoá nguồn (SUPPLIER_CODE) cho MERGE.
--    softDelete: nhà thầu biến mất ở nguồn thì STATUS = 0 (không xoá dòng, chứng từ cũ còn trỏ tới).
INSERT INTO thread_management (
    id, name, schedule_type, schedule_value, class_name, auto_start, params,
    status, shed_lock, lock_at_least, lock_at_most, description, created_time, created_user
)
SELECT 'sync-supplier-sample',
       'Đồng bộ nhà thầu/NCC (mẫu)',
       'DURATION',
       'PT1H',
       'com.fis.jobrunr.thread.ApiTableSyncThread',
       0,
       '{
  "schema": "DTNN_BUSINESS",
  "batchSize": 500,
  "tables": [
    {
      "table": "SYNC_SUPPLIER",
      "endpoint": "SYNC_SUPPLIER_LIST",
      "itemsField": "items",
      "paging": {"size": 100, "startPage": 1, "maxPages": 100, "totalField": "total"},
      "fieldMap": {"code": "SUPPLIER_CODE", "name": "SUPPLIER_NAME", "taxCode": "TAX_CODE",
                   "address": "ADDRESS", "phone": "PHONE"},
      "keyColumns": ["SUPPLIER_CODE"],
      "idColumn": "SUPPLIER_ID",
      "softDelete": true
    }
  ]
}',
       1,
       1,
       'PT5S',
       'PT30M',
       'Mẫu: kéo SYNC_SUPPLIER từ API qua ITG_ENDPOINT SYNC_SUPPLIER_LIST',
       SYSTIMESTAMP,
       'seed'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM thread_management WHERE id = 'sync-supplier-sample');

COMMIT;
