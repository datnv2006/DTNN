-- Chuyển tên cột Dãy từ AISLE sang ROW_NO theo database-design.md.
-- Hỗ trợ schema chưa có cột, schema đã có AISLE, hoặc schema đã có ROW_NO.
DECLARE
    v_has_aisle  NUMBER;
    v_has_row_no NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_has_aisle
      FROM USER_TAB_COLUMNS
     WHERE TABLE_NAME = 'WAREHOUSE' AND COLUMN_NAME = 'AISLE';

    SELECT COUNT(*) INTO v_has_row_no
      FROM USER_TAB_COLUMNS
     WHERE TABLE_NAME = 'WAREHOUSE' AND COLUMN_NAME = 'ROW_NO';

    IF v_has_aisle = 1 AND v_has_row_no = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE WAREHOUSE RENAME COLUMN AISLE TO ROW_NO';
    ELSIF v_has_aisle = 1 AND v_has_row_no = 1 THEN
        RAISE_APPLICATION_ERROR(-20001,
            'WAREHOUSE contains both AISLE and ROW_NO; reconcile data before migration.');
    ELSIF v_has_aisle = 0 AND v_has_row_no = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE WAREHOUSE ADD ROW_NO VARCHAR2(50)';
    END IF;
END;
/

-- Enforce the length specified by database-design.md. Oracle will reject this
-- if existing ROW_NO values exceed the new size, preserving those values.
ALTER TABLE WAREHOUSE MODIFY ROW_NO VARCHAR2(50);

COMMENT ON COLUMN WAREHOUSE.ROW_NO IS 'Dãy của Ngăn (WH_LEVEL = COMPARTMENT)';
