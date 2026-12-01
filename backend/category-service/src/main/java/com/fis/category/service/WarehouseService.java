package com.fis.category.service;

import com.fis.category.dto.WarehouseDto;
import com.fis.category.dto.WarehouseLookupDto;
import com.fis.category.dto.WarehouseMinistryDto;
import com.fis.category.dto.WarehouseTreeNode;
import com.fis.category.dto.WarehouseImportResult;
import com.fis.category.entity.Warehouse;
import com.fis.category.model.request.WarehouseFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author system
 * @since 2026-07-21
 */
public interface WarehouseService extends BaseService<Warehouse, Long> {

    /** Lấy toàn bộ cây kho (danh sách nút gốc, con lồng trong children). */
    List<WarehouseTreeNode> getTree();

    /**
     * Danh sách chọn kho (kho đang hoạt động) cho ô chọn của form động — điểm kết nối API_WAREHOUSE_LOOKUP.
     *
     * @param levels các cấp kho cần lấy (DEPT/BRANCH/SITE/BUILDING/COMPARTMENT/LOT); rỗng = mọi cấp
     */
    List<WarehouseLookupDto> lookup(List<String> levels);

    /** Danh sách Bộ/ngành cho combobox của Danh mục kho: Bộ Tài chính đầu, sau đó các Bộ có cờ DTQG. */
    List<WarehouseMinistryDto> getMinistries();
    WarehouseDto addNewWarehouse(WarehouseDto dto);

    WarehouseDto updateWarehouse(WarehouseDto dto);

    void deleteWarehouse(Long id);

    WarehouseDto getWarehouseById(Long id);

    PageableResponse<WarehouseDto> searchWarehouses(SearchRequest<WarehouseFilterRequest> request);

    byte[] downloadImportTemplate(String level);

    WarehouseImportResult importExcel(String level, MultipartFile file, boolean apply);

    /** Xuất nhánh của một Bộ/ngành theo từ khóa; khi không có từ khóa vẫn xuất toàn bộ nhánh, gồm cả bản ghi đã xóa mềm. */
    byte[] exportToExcel(String keyword, boolean showInactive, String ministryCode);
}
