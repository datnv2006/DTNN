-- Bổ sung trường Dãy (ROW_NO) cho cấp Ngăn. Chạy một lần trên schema đã có bảng WAREHOUSE.
ALTER TABLE WAREHOUSE ADD ROW_NO VARCHAR2(50);

COMMENT ON COLUMN WAREHOUSE.ROW_NO IS 'Dãy của Ngăn (WH_LEVEL = COMPARTMENT)';
