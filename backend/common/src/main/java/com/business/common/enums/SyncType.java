package com.business.common.enums;

import com.business.common.constants.AppConstants.SyncTable;
import lombok.Getter;

/**
 * Loại dữ liệu đồng bộ từ hệ thống thứ ba — mỗi giá trị ứng với một bảng {@code SYNC_*}.
 *
 * @author system
 */
@Getter
public enum SyncType {

    /** {@link SyncTable#SYNC_USER}. */
    USER(SyncTable.SYNC_USER, "sync.type.user"),

    /** {@link SyncTable#SYNC_POSITION}. */
    POSITION(SyncTable.SYNC_POSITION, "sync.type.position"),

    /** {@link SyncTable#SYNC_ORG_UNIT}. */
    ORG_UNIT(SyncTable.SYNC_ORG_UNIT, "sync.type.orgUnit"),

    /** {@link SyncTable#SYNC_SUPPLIER}. */
    SUPPLIER(SyncTable.SYNC_SUPPLIER, "sync.type.supplier"),

    /** {@link SyncTable#SYNC_AREA}. */
    AREA(SyncTable.SYNC_AREA, "sync.type.area"),

    /** {@link SyncTable#SYNC_CONTRACT}. */
    CONTRACT(SyncTable.SYNC_CONTRACT, "sync.type.contract"),

    /** {@link SyncTable#SYNC_CONTRACT_CRITERIA}. */
    CONTRACT_CRITERIA(SyncTable.SYNC_CONTRACT_CRITERIA, "sync.type.contractCriteria"),

    /** {@link SyncTable#SYNC_CONTRACT_GOODS}. */
    CONTRACT_GOODS(SyncTable.SYNC_CONTRACT_GOODS, "sync.type.contractGoods"),

    /** {@link SyncTable#SYNC_DECISION}. */
    DECISION(SyncTable.SYNC_DECISION, "sync.type.decision"),

    /** {@link SyncTable#SYNC_DECISION_DETAIL}. */
    DECISION_DETAIL(SyncTable.SYNC_DECISION_DETAIL, "sync.type.decisionDetail");

    private final String tableName;
    /** Message key cho nhãn tiếng Việt/En hiển thị trong thông báo lỗi & UI. */
    private final String labelKey;

    SyncType(String tableName, String labelKey) {
        this.tableName = tableName;
        this.labelKey = labelKey;
    }
}
