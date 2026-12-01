package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.model.WarrantyState;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** "Xuất danh sách" tab Bảo hành theo bao-hanh-vt-tb.md 28/10: 5 cột, trạng thái bảo hành 2 mức. */
class EquipmentMaintenanceExcelHelperTest {

    private final EquipmentMaintenanceExcelHelper helper = new EquipmentMaintenanceExcelHelper(mock(MessageHelper.class));

    private static EquipmentMaintenanceDto record(String category, String goods, String warrantyState, String approval) {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setGoodsCategoryName(category);
        dto.setGoodsName(goods);
        dto.setWarrantyState(warrantyState);
        dto.setApprovalStatus(approval);
        // Các trường cũ (số hồ sơ, kế hoạch, lệnh) KHÔNG còn nằm trong file.
        dto.setDocNo("BH-2026-0001");
        dto.setPlanId(5L);
        dto.setOrderId(6L);
        return dto;
    }

    private List<List<String>> read(byte[] bytes) throws Exception {
        DataFormatter formatter = new DataFormatter();
        List<List<String>> table = new ArrayList<>();
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            for (Row row : sheet) {
                List<String> cells = new ArrayList<>();
                for (int i = 0; i < row.getLastCellNum(); i++) {
                    cells.add(row.getCell(i) == null ? "" : formatter.formatCellValue(row.getCell(i)));
                }
                table.add(cells);
            }
        }
        return table;
    }

    @Test
    @DisplayName("Đúng 5 cột: STT · Loại vật tư thiết bị · Tên hàng · Trạng thái bảo hành · Trạng thái")
    void exportWarranty_hasExactlyTheFiveColumnsOfTheSpec() throws Exception {
        List<List<String>> table = read(helper.exportWarranty(
                List.of(record("Vật tư cứu sinh", "Phao áo cứu sinh", WarrantyState.ACTIVE, "DuThao"))));

        assertThat(table.get(0)).containsExactly(
                "STT", "Loại vật tư thiết bị", "Tên hàng", "Trạng thái bảo hành", "Trạng thái");
        assertThat(table.get(1)).containsExactly("1", "Vật tư cứu sinh", "Phao áo cứu sinh", "Còn bảo hành", "Dự thảo");
    }

    @Test
    @DisplayName("Trạng thái bảo hành chỉ 2 mức: mọi mức trừ Quá hạn là 'Còn bảo hành'; Quá hạn là 'Hết hạn bảo hành'; chưa đủ ngày → trống")
    void exportWarranty_coverageHasTwoLevels() throws Exception {
        List<List<String>> table = read(helper.exportWarranty(List.of(
                record("A", "a", WarrantyState.NOT_STARTED, "DuThao"),
                record("B", "b", WarrantyState.ACTIVE, "ChoDuyet"),
                record("C", "c", WarrantyState.NEAR_EXPIRY, "DaDuyet"),
                record("D", "d", WarrantyState.EXPIRED, "TuChoi"),
                record("E", "e", null, "DuThao"))));

        assertThat(table.subList(1, table.size()).stream().map(row -> row.get(3)))
                .containsExactly("Còn bảo hành", "Còn bảo hành", "Còn bảo hành", "Hết hạn bảo hành", "");
        assertThat(table.subList(1, table.size()).stream().map(row -> row.get(4)))
                .containsExactly("Dự thảo", "Chờ duyệt", "Đã duyệt", "Từ chối", "Dự thảo");
    }

    @Test
    @DisplayName("Danh sách rỗng → file chỉ có dòng tiêu đề")
    void exportWarranty_emptyList_headerOnly() throws Exception {
        assertThat(read(helper.exportWarranty(List.of()))).hasSize(1);
    }
}
