package com.fis.inventory.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Cấu hình màn Thẻ lô hàng đọc từ AP_DOMAIN {@code DOC_EXECUTION_CONFIG} (không viết cứng mã chứng từ / vai ký / thuộc tính):
 * <ul>
 *   <li>{@code full-stock-doc-types} — loại BB nhập đầy kho (nguồn thẻ Lương thực · Muối, dùng chung với các màn khác);</li>
 *   <li>{@code receipt-doc-types} — loại Phiếu nhập kho (nguồn thẻ Vật tư và sổ kho đối chiếu);</li>
 *   <li>{@code lot-card.keeper-sign-role} — vai ký Thủ kho ({@code SYNC_POSITION.SIGN_ROLE});</li>
 *   <li>{@code lot-card.keeper-sources} — biên bản ghi tên thủ kho của lô, dạng {@code LOẠI:Ô} hoặc {@code LOẠI:LƯỚI.CỘT}, cách
 *       nhau dấu phẩy (vd BB nghiệm thu bảo quản, BB bàn giao kho);</li>
 *   <li>{@code lot-card.storage-method-attribute} — mã thuộc tính hàng hoá "Phương thức bảo quản".</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class LotCardSettings {

    static final String FULL_STOCK_DOC_TYPES = "full-stock-doc-types";
    static final String RECEIPT_DOC_TYPES = "receipt-doc-types";
    static final String KEEPER_SIGN_ROLE = "lot-card.keeper-sign-role";
    static final String KEEPER_SOURCES = "lot-card.keeper-sources";
    static final String STORAGE_METHOD_ATTRIBUTE = "lot-card.storage-method-attribute";

    /** Nơi ghi tên thủ kho: {@code gridKey} {@code null} = ô ở đầu biên bản. */
    public record KeeperSource(String docType, String gridKey, String fieldKey) {
    }

    private final DocExecutionConfig config;

    public List<String> fullStockDocTypes() {
        return config.list(FULL_STOCK_DOC_TYPES);
    }

    public List<String> receiptDocTypes() {
        return config.list(RECEIPT_DOC_TYPES);
    }

    public String keeperSignRole() {
        return config.text(KEEPER_SIGN_ROLE).trim();
    }

    public String storageMethodAttribute() {
        return config.text(STORAGE_METHOD_ATTRIBUTE).trim();
    }

    /** Phần tử sai dạng bị bỏ (không có {@code :} hoặc thiếu loại/ô). */
    public List<KeeperSource> keeperSources() {
        List<KeeperSource> sources = new ArrayList<>();
        for (String item : config.list(KEEPER_SOURCES)) {
            int colon = item.indexOf(':');
            if (colon <= 0 || colon == item.length() - 1) {
                continue;
            }
            String docType = item.substring(0, colon).trim();
            String field = item.substring(colon + 1).trim();
            int dot = field.indexOf('.');
            if (dot < 0) {
                sources.add(new KeeperSource(docType, null, field));
            } else if (dot > 0 && dot < field.length() - 1) {
                sources.add(new KeeperSource(docType, field.substring(0, dot), field.substring(dot + 1)));
            }
        }
        return sources;
    }
}
