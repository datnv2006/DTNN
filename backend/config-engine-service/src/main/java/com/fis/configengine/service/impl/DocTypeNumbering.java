package com.fis.configengine.service.impl;

import com.business.common.dto.DocNumberingRequest;
import com.business.common.service.DocNumberingService;
import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.configengine.service.UserDirectory;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Số chứng từ tự sinh theo Nguyên tắc sinh số của danh mục chứng từ ({@code DOC_TYPE.NUMBERING_RULE} — danh-muc/chung-tu.md
 * §4.2) qua bộ cấp số dùng chung {@link DocNumberingService} (cùng DOC_NO_COUNTER với inventory-service). Chi cục và
 * điểm kho lấy theo kho trên form của chứng từ, ưu tiên hơn đơn vị của người lập.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeNumbering {

    private static final String OBJECT_TYPE_DOC_TYPE = "DOC_TYPE";
    private static final String DOC_NO_KEY = "DOC_NO";
    private static final String WIDGET_LABEL = "LABEL";
    /** Ô đầu form mang điểm kho / nhà kho của chứng từ — suy ra Chi cục ({ChiCuc}) và điểm kho ({DiemKho}). */
    private static final List<String> WAREHOUSE_KEYS = List.of("WAREHOUSE_ID", "STOREHOUSE_ID");
    private static final String LEVEL_BRANCH = "BRANCH";
    private static final String LEVEL_SITE = "SITE";
    private static final int MAX_DEPTH = 10;
    /** Số vừa sinh đã có chứng từ dùng (dữ liệu nhập tay cũ…) ⇒ cấp số kế tiếp. */
    private static final int MAX_ATTEMPTS = 20;

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final WarehouseRepository warehouseRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final DocNumberingService docNumberingService;
    private final UserDirectory userDirectory;

    /** Ô Số chứng từ đầu form khoá (LABEL) hoặc không có trên form ⇒ số do hệ thống sinh, không nhận từ client. */
    public boolean isAutoNumbered(String docTypeCode) {
        if (ValidationUtils.isBlank(docTypeCode)) {
            return false;
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(docType -> docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                        .filter(f -> f.getGridKey() == null && DOC_NO_KEY.equalsIgnoreCase(f.getFieldKey())
                                && AppConstants.Status.isActive(f.getStatus()))
                        .findFirst()
                        .map(f -> WIDGET_LABEL.equalsIgnoreCase(f.getWidget()))
                        .orElse(true))
                .orElse(false);
    }

    /**
     * Số mới theo NUMBERING_RULE của loại chứng từ; null khi không có loại chứng từ hoặc không cấp được số chưa dùng
     * (người gọi dùng cách sinh số cũ).
     */
    public String next(String docTypeCode, String direction, Map<String, String> attrs) {
        if (ValidationUtils.isBlank(docTypeCode)) {
            return null;
        }
        DocNumberingRequest.DocNumberingRequestBuilder request = DocNumberingRequest.builder()
                .docTypeCode(docTypeCode.trim())
                .username(userDirectory.currentUsername());
        DocWarehouses warehouses = resolveWarehouses(attrs);
        // Chi cục theo kho của chứng từ ⇒ dãy số đếm theo Chi cục đó; không suy được thì bộ cấp số lấy theo người lập
        if (warehouses.branch() != null) {
            request.counterUnitId(warehouses.branch().getId()).token("ChiCuc", warehouses.branch().getCode());
        }
        if (warehouses.site() != null) {
            request.token("DiemKho", warehouses.site().getCode());
        }
        return firstUnusedDocNo(request.build(), docTypeCode, direction);
    }

    /** Điểm kho + Chi cục suy từ kho trên form. */
    private record DocWarehouses(Warehouse site, Warehouse branch) {
    }

    /** Ô kho đầu tiên suy được Chi cục thì dừng; không ô nào suy được thì lấy theo ô kho cuối cùng có giá trị. */
    private DocWarehouses resolveWarehouses(Map<String, String> attrs) {
        DocWarehouses found = new DocWarehouses(null, null);
        for (String key : WAREHOUSE_KEYS) {
            Warehouse start = warehouseOf(attrs == null ? null : attrs.get(key));
            if (start != null) {
                found = new DocWarehouses(ancestorAt(start, LEVEL_SITE), ancestorAt(start, LEVEL_BRANCH));
                if (found.branch() != null) {
                    break;
                }
            }
        }
        return found;
    }

    private String firstUnusedDocNo(DocNumberingRequest request, String docTypeCode, String direction) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String docNo = docNumberingService.next(request);
            if (docNo == null || !taken(direction, docNo)) {
                return docNo;
            }
        }
        log.warn("Không cấp được số {} chưa dùng sau {} lần — dùng cách sinh số cũ", docTypeCode, MAX_ATTEMPTS);
        return null;
    }

    /** Trùng số kể cả bản ngoài phạm vi quyền / đã xoá mềm — cùng phạm vi kiểm trùng của BE khi lưu. */
    private boolean taken(String direction, String docNo) {
        return !DataScopeContext.runUnscoped(
                () -> docHeaderRepository.findByDirectionAndDocNoOrderByDocHeaderIdDesc(direction, docNo)).isEmpty();
    }

    /**
     * Kho vật lý cấp SITE ứng với 1 trong các ô {@link #WAREHOUSE_KEYS} trên form — dùng lại cho
     * phân giải người ký luồng INTERNAL: bước "Thủ kho phụ trách" cần WAREHOUSE_ID cấp SITE, không
     * phải ORG_UNIT_ID cấp Cục. Trả null khi form không có trường kho hoặc kho không tồn tại.
     */
    public Warehouse resolveSiteFromAttrs(Map<String, String> attrs) {
        if (attrs == null) {
            return null;
        }
        for (String key : WAREHOUSE_KEYS) {
            Warehouse start = warehouseOf(attrs.get(key));
            if (start == null) {
                continue;
            }
            Warehouse site = ancestorAt(start, LEVEL_SITE);
            if (site != null) {
                return site;
            }
        }
        return null;
    }

    private Warehouse warehouseOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            Long id = Long.valueOf(raw.trim());
            return DataScopeContext.runUnscoped(() -> warehouseRepository.findById(id)).orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Chính kho đó hoặc kho cha gần nhất ở cấp {@code level}. */
    private Warehouse ancestorAt(Warehouse start, String level) {
        Warehouse current = start;
        for (int i = 0; current != null && i < MAX_DEPTH; i++) {
            if (level.equalsIgnoreCase(current.getWhLevel())) {
                return current;
            }
            Long parentId = current.getParentId();
            current = parentId == null ? null
                    : DataScopeContext.runUnscoped(() -> warehouseRepository.findById(parentId)).orElse(null);
        }
        return null;
    }

    /** Bỏ {@code DOC_NO} khỏi attrs (số tự sinh không nhận từ client); trả bản sao, không sửa map gốc. */
    public static Map<String, String> withoutDocNo(Map<String, String> attrs) {
        if (attrs == null || !attrs.containsKey(DOC_NO_KEY)) {
            return attrs;
        }
        Map<String, String> copy = new LinkedHashMap<>(attrs);
        copy.remove(DOC_NO_KEY);
        return copy;
    }

    /** Ghi số vừa sinh vào attrs để DOC_ATTR và luật REQUIRED của ô Số chứng từ thấy đúng giá trị. */
    public static Map<String, String> withDocNo(Map<String, String> attrs, String docNo) {
        Map<String, String> copy = attrs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(attrs);
        copy.put(DOC_NO_KEY, docNo);
        return copy;
    }
}
