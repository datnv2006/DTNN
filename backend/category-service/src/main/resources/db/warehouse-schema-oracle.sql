-- =====================================================================
-- Danh mục kho (WAREHOUSE) — kho phân cấp 5 cấp trên 1 bảng tự tham chiếu
-- Cục (DEPT) -> Chi cục (BRANCH) -> Điểm kho (SITE) -> Nhà kho (BUILDING) -> Ngăn/lô (LOT)
-- Schema: dtnn_business. Nguồn: Document/database/schema-oracle.sql (§WAREHOUSE)
-- Audit dùng CREATED_*/UPDATED_* (khớp entity convention business-service).
-- =====================================================================

CREATE SEQUENCE SEQ_WAREHOUSE START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE WAREHOUSE (
    WAREHOUSE_ID               NUMBER,
    CODE                       VARCHAR2(30)  NOT NULL,
    PARENT_ID                  NUMBER,
    NAME                       VARCHAR2(255) NOT NULL,
    WH_LEVEL                   VARCHAR2(20)  NOT NULL,   -- DEPT/BRANCH/SITE/BUILDING/COMPARTMENT/LOT
    ADDRESS                    VARCHAR2(500),            -- BRANCH, SITE
    GPS_LONGITUDE              NUMBER(12,6),             -- SITE
    GPS_LATITUDE               NUMBER(12,6),             -- SITE
    USAGE_STATE                VARCHAR2(30 CHAR),        -- SITE: Đang sử dụng/Tạm ngừng/Đã đóng
    STRUCTURE_TYPE             VARCHAR2(50 CHAR),        -- BUILDING: lưu nhãn tiếng Việt
    BUILD_AREA                 NUMBER(12,2),             -- BUILDING (m²)
    DESIGN_CAPACITY            NUMBER(18,3),              -- BUILDING/COMPARTMENT/LOT: tấn thiết kế
    USABLE_CAPACITY            NUMBER(18,3),              -- BUILDING/COMPARTMENT/LOT: tấn sử dụng được
    CAPACITY                   VARCHAR2(50),             -- Legacy text field; retained during migration
    COMPLETION_YEAR            NUMBER(4),                -- BUILDING
    TECH_CONDITION             VARCHAR2(20),             -- BUILDING
    KEEPER                     VARCHAR2(100),            -- BUILDING (thủ kho)
    ROW_NO                     VARCHAR2(50),             -- COMPARTMENT (dãy)
    AREA                       NUMBER(12,2),             -- LOT (m²)
    LOT_OCCUPANCY              VARCHAR2(30 CHAR),        -- COMPARTMENT/LOT: Trống/Đang chứa hàng
    PRESERVATION_CONDITION     CLOB,                     -- LOT
    PROVINCE                   VARCHAR2(100),            -- BRANCH (tỉnh/thành trụ sở Chi cục)
    NOTE                       CLOB,
    SORT_ORDER                 NUMBER,
    STATUS                     NUMBER(1)     DEFAULT 1,
    CREATED_BY                 VARCHAR2(100),
    CREATED_AT                 TIMESTAMP,
    UPDATED_BY                 VARCHAR2(100),
    UPDATED_AT                 TIMESTAMP,
    CONSTRAINT PK_WAREHOUSE        PRIMARY KEY (WAREHOUSE_ID),
    CONSTRAINT UK_WAREHOUSE_CODE   UNIQUE (CODE),
    CONSTRAINT FK_WAREHOUSE_PARENT FOREIGN KEY (PARENT_ID) REFERENCES WAREHOUSE (WAREHOUSE_ID),
    CONSTRAINT CK_WAREHOUSE_STATUS CHECK (STATUS IN (0, 1))
);

COMMENT ON TABLE  WAREHOUSE            IS 'Danh mục kho phân cấp (Cục/Chi cục/Điểm kho/Nhà kho/Ngăn-Lô)';
COMMENT ON COLUMN WAREHOUSE.CODE       IS 'Mã kho — duy nhất toàn cây (mọi cấp)';
COMMENT ON COLUMN WAREHOUSE.PARENT_ID  IS 'Kho cấp trên; null = cấp Cục (DEPT)';
COMMENT ON COLUMN WAREHOUSE.WH_LEVEL   IS 'Cấp: DEPT/BRANCH/SITE/BUILDING/LOT';
COMMENT ON COLUMN WAREHOUSE.ROW_NO     IS 'Dãy của Ngăn (WH_LEVEL = COMPARTMENT)';
COMMENT ON COLUMN WAREHOUSE.PROVINCE   IS 'Tỉnh/Thành — TÊN tỉnh theo danh mục địa bàn SYNC_AREA (AREA_LEVEL=TINH)';
COMMENT ON COLUMN WAREHOUSE.DESIGN_CAPACITY IS 'Tích lượng kho thiết kế (tấn) — BUILDING/COMPARTMENT/LOT';
COMMENT ON COLUMN WAREHOUSE.USABLE_CAPACITY IS 'Tích lượng kho thực tế sử dụng được (tấn) — BUILDING/COMPARTMENT/LOT';
COMMENT ON COLUMN WAREHOUSE.CAPACITY IS 'Trường sức chứa dạng văn bản cũ; giữ lại để bảo toàn dữ liệu trong thời gian chuyển đổi';
