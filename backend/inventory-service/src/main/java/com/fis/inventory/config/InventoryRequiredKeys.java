package com.fis.inventory.config;

import com.business.common.service.support.DocExecutionRequiredKeys;
import com.business.common.service.support.EquipmentGoodsCategories;
import org.springframework.stereotype.Component;

import java.util.List;

/** Cấu hình inventory-service đọc từ AP_DOMAIN — thiếu ⇒ health readiness DOWN (xem {@code DocExecutionConfigHealth}). */
@Component
public class InventoryRequiredKeys implements DocExecutionRequiredKeys {

    /** Khoá DOC_EXECUTION_CONFIG: loại phiếu nhập/xuất, phiếu chất lượng gắn lệnh, biên bản nhập đầy kho, QĐ nhập của sổ bảo quản,
     *  vai ký thủ kho / biên bản ghi thủ kho / thuộc tính phương thức bảo quản của Thẻ lô hàng. */
    public static final List<String> REQUIRED_KEYS = List.of("receipt-doc-types", "export-issue-doc-types",
            "order-goods-quality-doc-types", "import-order-doc-types", "full-stock-doc-types", "preservation-decision-doc-types",
            "lot-card.keeper-sign-role", "lot-card.keeper-sources", "lot-card.storage-method-attribute");

    /** TYPE AP_DOMAIN: loại hàng thiết bị, thứ tự bộ chứng từ ở tra cứu biến động, chiều của hình thức Bộ/Ngành, loại hàng cấp chứng thư. */
    public static final List<String> AP_DOMAIN_TYPES = List.of(EquipmentGoodsCategories.TYPE, "STOCK_MOVEMENT_DOC_STAGE",
            "METHOD_DIRECTION", "CERT_GOODS_CATEGORY");

    @Override
    public List<String> keys() {
        return REQUIRED_KEYS;
    }

    @Override
    public List<String> apDomainTypes() {
        return AP_DOMAIN_TYPES;
    }
}
