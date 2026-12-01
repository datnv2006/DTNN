-- =============================================================================
-- Seed WF_COLUMN_SET + WF_COLUMN_SET_ITEM (Oracle)
--
-- Nguon: BY_STEP dang viet cung o FE
--   front-end/apps/business/src/components/workflow/list-columns.ts
-- Chuyen 1-1, KHONG bia them cot nao. 6 bo theo buoc + 2 bo mac dinh (QC_DEFAULT,
-- DEFAULT_COLUMNS) von nam trong ham getListColumns().
--
-- SET_CODE = gia tri khai o BPMN: <flowable:property name="columnSet" value="..."/>
-- LINK_TAB_ID lay tu bang 'Bang lien ket chinh (theo man)' trong
--   Document/business/docs/nhap-hang/_quy-uoc/quy-uoc-ql-nk.md
--   (chi 3 o co tai lieu chot; cot khac de trong, KHONG doan)
--
-- Idempotent: bo qua bo cot da ton tai theo SET_CODE. Muon ghi de thi dung
--   POST /category/api/wf-column-set/upsert (thay TOAN BO danh sach cot).
-- =============================================================================

-- ---------------------------------------------------------------------------
-- plan-import (10 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'plan-import';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua plan-import - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'plan-import', 'Ke hoach nhap hang', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'planYear', 'workflow.column.planYear', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'docNo', 'workflow.column.planDocNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'dispatchNo', 'workflow.column.dispatchNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'docDate', 'workflow.column.proposalDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'approvedDate', 'workflow.column.proposalApprovedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, '_goods', 'workflow.column.goodsCategory', 'workflow.static.foodSalt', 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'totalQty', 'workflow.column.totalProposedQty', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 8, '_uom', 'workflow.column.uom', 'workflow.static.tonne', 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 9, 'abstractText', 'workflow.column.abstract', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 10, 'approvalStatus', 'workflow.column.proposalStatus', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed plan-import');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- stock-order-import (8 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'stock-order-import';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua stock-order-import - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'stock-order-import', 'Lenh nhap kho', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'docNo', 'workflow.column.orderNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'docDate', 'workflow.column.issuedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'planCode', 'workflow.column.importPlanNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'siteName', 'workflow.column.receivingWarehouse', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'partnerOrg', 'workflow.column.supplier', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, 'totalQty', 'workflow.column.totalQty', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'unitPrice', 'workflow.column.amount', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 8, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed stock-order-import');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- minutes-warehouse-acceptance (11 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'minutes-warehouse-acceptance';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua minutes-warehouse-acceptance - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'minutes-warehouse-acceptance', 'BBNT bao quan lan dau', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'planCode', 'workflow.column.planCode', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'orderNo', 'workflow.column.stockOrderCode', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'goodsName', 'workflow.column.goodsName', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'binName', 'workflow.column.binName', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'docDate', 'workflow.column.minutesCreatedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, 'approvedDate', 'workflow.column.approvedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'warehouseKind', 'workflow.column.warehouseKind', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 8, 'keeper', 'workflow.column.keeper', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 9, 'qcTech', 'workflow.column.qcTech', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 10, 'storageForm', 'workflow.column.firstStorageForm', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 11, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed minutes-warehouse-acceptance');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- tally-weigh-import (9 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'tally-weigh-import';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua tally-weigh-import - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'tally-weigh-import', 'Bang ke can hang', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'orderNo', 'workflow.column.orderNoShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'planYear', 'workflow.column.planYearShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'deadlineDate', 'workflow.column.importDeadline', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'siteName', 'workflow.column.siteName', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'binName', 'workflow.column.binLot', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, 'docNo', 'workflow.column.tallyNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'voucherNo', 'workflow.column.receiptNo', NULL, 0, 0, 'phieu', 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 8, 'docDate', 'workflow.column.receiptDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 9, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed tally-weigh-import');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- stock-voucher-import (7 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'stock-voucher-import';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua stock-voucher-import - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'stock-voucher-import', 'Phieu nhap kho', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'orderNo', 'workflow.column.orderNoShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'planYear', 'workflow.column.planYearShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'siteName', 'workflow.column.siteName', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'binName', 'workflow.column.binLot', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'docNo', 'workflow.column.receiptNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, 'docDate', 'workflow.column.receiptDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed stock-voucher-import');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- minutes-full-storage (11 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'minutes-full-storage';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua minutes-full-storage - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'minutes-full-storage', 'Bien ban nhap day kho', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'decisionNo', 'workflow.column.assignmentDecisionNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'planYear', 'workflow.column.planYearShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'deadlineDate', 'workflow.column.importDeadline', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'siteName', 'workflow.column.siteName', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 5, 'binName', 'workflow.column.binLot', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 6, 'docNo', 'workflow.column.fillMinutesNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 7, 'docDate', 'workflow.column.fillMinutesDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 8, 'ktclNo', 'workflow.column.qcSheetNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 9, 'tallyNo', 'workflow.column.tallyNo', NULL, 0, 0, 'bang-ke', 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 10, 'voucherNo', 'workflow.column.receiptNo', NULL, 0, 0, 'phieu', 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 11, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed minutes-full-storage');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- quality-default (4 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'quality-default';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua quality-default - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'quality-default', 'Chung tu chat luong (mac dinh)', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'docNo', 'workflow.column.docNo', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'docDate', 'workflow.column.issuedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'planYear', 'workflow.column.planYearShort', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 4, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed quality-default');
    END IF;
END;
/

-- ---------------------------------------------------------------------------
-- doc-default (3 cot)
-- ---------------------------------------------------------------------------
DECLARE
    v_id NUMBER;
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt FROM WF_COLUMN_SET WHERE SET_CODE = 'doc-default';
    IF v_cnt > 0 THEN
        DBMS_OUTPUT.PUT_LINE('Bo qua doc-default - da ton tai');
    ELSE
        v_id := SEQ_WF_COLUMN_SET.NEXTVAL;
        INSERT INTO WF_COLUMN_SET (COLUMN_SET_ID, SET_CODE, NAME, STATUS, CREATED_BY, CREATED_AT)
        VALUES (v_id, 'doc-default', 'Chung tu (mac dinh)', 1, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 1, 'docNo', 'workflow.column.docCode', NULL, 0, 0, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 2, 'docDate', 'workflow.column.issuedDate', NULL, 0, 1, NULL, 'seed', SYSDATE);
        INSERT INTO WF_COLUMN_SET_ITEM (ITEM_ID, COLUMN_SET_ID, SORT_ORDER, FIELD_KEY, LABEL_KEY, STATIC_LABEL_KEY, IS_BADGE, IS_DATE, LINK_TAB_ID, CREATED_BY, CREATED_AT)
        VALUES (SEQ_WF_COLUMN_SET_ITEM.NEXTVAL, v_id, 3, 'approvalStatus', 'common.status', NULL, 1, 0, NULL, 'seed', SYSDATE);
        DBMS_OUTPUT.PUT_LINE('Da seed doc-default');
    END IF;
END;
/

COMMIT;

-- Kiem tra:
--   SELECT s.SET_CODE, COUNT(i.ITEM_ID) FROM WF_COLUMN_SET s
--     LEFT JOIN WF_COLUMN_SET_ITEM i ON i.COLUMN_SET_ID = s.COLUMN_SET_ID
--     GROUP BY s.SET_CODE ORDER BY 1;
-- Ky vong: 8 dong, tong 63 cot.