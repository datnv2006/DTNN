-- Bổ sung hai trường tích lượng số theo docs/danh-muc/danh-muc-kho.md.
-- Không xóa/copy từ CAPACITY vì cột cũ là văn bản có thể chứa đơn vị và mô tả.
ALTER TABLE WAREHOUSE ADD (
    DESIGN_CAPACITY NUMBER(18,3),
    USABLE_CAPACITY NUMBER(18,3)
);

COMMENT ON COLUMN WAREHOUSE.DESIGN_CAPACITY IS 'Tích lượng kho thiết kế (tấn) — BUILDING/COMPARTMENT/LOT';
COMMENT ON COLUMN WAREHOUSE.USABLE_CAPACITY IS 'Tích lượng kho thực tế sử dụng được (tấn) — BUILDING/COMPARTMENT/LOT';
