package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.model.WarrantyState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Ghi file Excel "Xuất danh sách" của tab Bảo hành vật tư thiết bị và Tra cứu thông tin bảo hành.
 *
 * <p>Tách khỏi service vì đây là chuyện ĐỊNH DẠNG FILE (cùng cách {@code QualityCriteriaExcelHelper}).
 * Tab Bảo hành: 5 cột theo {@code bao-hanh-vt-tb.md} 28/10 "Xuất danh sách" — STT · Loại vật tư thiết bị · Tên hàng ·
 * Trạng thái bảo hành (2 mức Còn bảo hành / Hết hạn bảo hành) · Trạng thái.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EquipmentMaintenanceExcelHelper {

    private static final String HEADER_GOODS_NAME = "Tên hàng";
    private static final String HEADER_STATUS = "Trạng thái";

    private final MessageHelper messageHelper;

    static final String[] WARRANTY_HEADERS = {
            "STT",
            "Loại vật tư thiết bị",
            HEADER_GOODS_NAME,
            "Trạng thái bảo hành",
            HEADER_STATUS,
    };

    private static final Map<String, String> APPROVAL_STATUS_LABELS = Map.of(
            "DuThao", "Dự thảo",
            "ChoDuyet", "Chờ duyệt",
            "DaDuyet", "Đã duyệt",
            "TuChoi", "Từ chối",
            "DaHuy", "Đã hủy");

    /**
     * @param rows hồ sơ đã được service làm giàu (tên loại, tên hàng, trạng thái BH tính lại)
     */
    public byte[] exportWarranty(List<EquipmentMaintenanceDto> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("BaoHanhVTTB");
            writeHeader(workbook, sheet);

            int rowIndex = 1;
            for (EquipmentMaintenanceDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(nullToEmpty(dto.getGoodsCategoryName()));
                row.createCell(2).setCellValue(nullToEmpty(dto.getGoodsName()));
                row.createCell(3).setCellValue(coverageLabel(dto.getWarrantyState()));
                row.createCell(4).setCellValue(labelOf(APPROVAL_STATUS_LABELS, dto.getApprovalStatus()));
                rowIndex++;
            }
            for (int i = 0; i < WARRANTY_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file hồ sơ bảo hành vật tư thiết bị: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel: " + e.getMessage(), e);
        }
    }

    /**
     * Trạng thái bảo hành 2 mức của tab Bảo hành (md 28/10): Còn bảo hành / Hết hạn bảo hành — gộp từ 4 mức, mọi mức trừ
     * Quá hạn là "Còn" (cùng cách FE {@code warrantyCoverageLabel}); chưa đủ ngày để kết luận → ô trống.
     */
    private static String coverageLabel(String warrantyState) {
        if (warrantyState == null) {
            return "";
        }
        return WarrantyState.EXPIRED.equals(warrantyState) ? "Hết hạn bảo hành" : "Còn bảo hành";
    }

    private void writeHeader(Workbook workbook, Sheet sheet) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < WARRANTY_HEADERS.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(WARRANTY_HEADERS[i]);
            cell.setCellStyle(style);
        }
    }

    // =========================================================================
    // Xử lý Excel cho tab "Bảo dưỡng vật tư thiết bị" (MAINTENANCE)
    // =========================================================================

    static final String[] MAINTENANCE_HEADERS = {
            "STT",
            "Loại vật tư thiết bị",
            HEADER_GOODS_NAME,
            "Chu kỳ BD",
            "Ngày BD gần nhất",
            "Ngày BD kế tiếp",
            HEADER_STATUS,
    };

    /**
     * Xuất Excel cho màn "Bảo dưỡng vật tư thiết bị" (7 cột theo đặc tả bao-duong-vt-tb.md).
     */
    public byte[] exportMaintenance(List<EquipmentMaintenanceDto> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("BaoDuongVTTB");
            writeMaintenanceHeader(workbook, sheet);

            int rowIndex = 1;
            for (EquipmentMaintenanceDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(nullToEmpty(dto.getGoodsCategoryName()));
                row.createCell(2).setCellValue(nullToEmpty(dto.getGoodsName()));

                String cycle = dto.getMaintenanceCycleMonths() != null && dto.getMaintenanceCycleMonths() > 0
                        ? dto.getMaintenanceCycleMonths() + " tháng/lần"
                        : "";
                row.createCell(3).setCellValue(cycle);

                LocalDate lastDate = resolveLastMaintenanceDate(dto);
                row.createCell(4).setCellValue(lastDate != null ? lastDate.format(DATE_FORMATTER) : "");

                row.createCell(5).setCellValue(
                        dto.getNextMaintenanceDate() != null ? dto.getNextMaintenanceDate().format(DATE_FORMATTER) : "");
                row.createCell(6).setCellValue(labelOf(APPROVAL_STATUS_LABELS, dto.getApprovalStatus()));
                rowIndex++;
            }
            for (int i = 0; i < MAINTENANCE_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file phiếu bảo dưỡng vật tư thiết bị: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel bảo dưỡng: " + e.getMessage(), e);
        }
    }

    private void writeMaintenanceHeader(Workbook workbook, Sheet sheet) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < MAINTENANCE_HEADERS.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(MAINTENANCE_HEADERS[i]);
            cell.setCellStyle(style);
        }
    }

    // =========================================================================
    // Xử lý Excel cho tab "Tra cứu thông tin bảo hành" (WARRANTY_LOOKUP)
    // =========================================================================

    static final String[] WARRANTY_LOOKUP_HEADERS = {
            "STT",
            "Loại hàng",
            HEADER_GOODS_NAME,
            "Số Serial",
            "Điểm kho",
            "Ngăn/lô",
            "Ngày nhập",
            "Ngày bắt đầu BH",
            "Ngày hết BH",
            "Thời hạn BH",
            "Số ngày còn lại",
            HEADER_STATUS,
            "Nhà cung cấp",
            "Hãng",
            "Đơn vị bảo hành",
            "Lần BH gần nhất",
            "Số lần BH"
    };

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Xuất Excel cho màn "Tra cứu thông tin bảo hành" (17 cột theo đặc tả 1-Tra-cuu-thong-tin-bh.md).
     */
    public byte[] exportWarrantyLookup(List<EquipmentMaintenanceDto> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("TraCuuBaoHanh");
            writeLookupHeader(workbook, sheet);

            LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
            int rowIndex = 1;
            for (EquipmentMaintenanceDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(nullToEmpty(dto.getGoodsCategoryName()));
                row.createCell(2).setCellValue(composeEquipmentName(dto));
                row.createCell(3).setCellValue(nullToEmpty(dto.getSerialNo()));
                row.createCell(4).setCellValue(nullToEmpty(dto.getSiteName()));
                row.createCell(5).setCellValue(nullToEmpty(dto.getBinName()));
                row.createCell(6).setCellValue(formatDate(dto.getImportDate()));
                row.createCell(7).setCellValue(formatDate(dto.getWarrantyStartDate()));
                row.createCell(8).setCellValue(formatDate(dto.getWarrantyEndDate()));
                row.createCell(9).setCellValue(dto.getWarrantyMonths() != null
                        ? messageHelper.getMessage("equipmentMaintenance.export.monthsUnit", dto.getWarrantyMonths())
                        : "—");
                row.createCell(10).setCellValue(computeDaysLeft(dto, today));
                row.createCell(11).setCellValue(getLookupWarrantyStateLabel(dto.getWarrantyState()));
                row.createCell(12).setCellValue(nullToEmpty(dto.getPartnerOrg()));
                row.createCell(13).setCellValue(nullToEmpty(dto.getManufacturer()));
                row.createCell(14).setCellValue(nullToEmpty(dto.getProviderOrg()));
                LocalDate lastDate = dto.getLastMaintenanceDate() != null
                        ? dto.getLastMaintenanceDate()
                        : dto.getServiceFromDate();
                row.createCell(15).setCellValue(formatDate(lastDate));
                row.createCell(16).setCellValue(dto.getServiceCount() != null ? String.valueOf(dto.getServiceCount()) : "0");
                rowIndex++;
            }
            for (int i = 0; i < WARRANTY_LOOKUP_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file tra cứu thông tin bảo hành: {}", e.getMessage(), e);
            throw new IllegalStateException(messageHelper.getMessage("equipmentMaintenance.export.error", e.getMessage()), e);
        }
    }

    private void writeLookupHeader(Workbook workbook, Sheet sheet) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < WARRANTY_LOOKUP_HEADERS.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(WARRANTY_LOOKUP_HEADERS[i]);
            cell.setCellStyle(style);
        }
    }

    private String composeEquipmentName(EquipmentMaintenanceDto dto) {
        String name = dto.getGoodsName();
        if (name == null || name.isBlank()) {
            name = dto.getGoodsCategoryName();
        }
        if (name == null || name.isBlank()) {
            name = messageHelper.getMessage("equipmentMaintenance.export.defaultEquipmentName");
        }
        String code = dto.getEquipmentCode() != null && !dto.getEquipmentCode().isBlank()
                ? " (" + dto.getEquipmentCode().trim() + ")"
                : "";
        String year = dto.getManufactureYear() != null && !dto.getManufactureYear().isBlank() ? dto.getManufactureYear().trim() : "—";
        String origin = dto.getOrigin() != null && !dto.getOrigin().isBlank() ? dto.getOrigin().trim() : "—";
        return name + code + " - Năm " + year + " - Xuất xứ " + origin;
    }

    private String computeDaysLeft(EquipmentMaintenanceDto dto, LocalDate today) {
        if (dto.getWarrantyStartDate() != null && dto.getWarrantyStartDate().isAfter(today)) {
            long days = ChronoUnit.DAYS.between(today, dto.getWarrantyStartDate());
            return messageHelper.getMessage("equipmentMaintenance.daysLeft.notStarted", days);
        }
        if (dto.getWarrantyEndDate() == null) {
            return "—";
        }
        long diff = ChronoUnit.DAYS.between(today, dto.getWarrantyEndDate());
        if (diff < 0) {
            return messageHelper.getMessage("equipmentMaintenance.daysLeft.expired", Math.abs(diff));
        }
        if (diff == 0) {
            return messageHelper.getMessage("equipmentMaintenance.export.todayExpiry");
        }
        return messageHelper.getMessage("equipmentMaintenance.daysLeft.remaining", diff);
    }

    private String formatDate(LocalDate date) {
        return date != null ? date.format(DATE_FORMATTER) : "—";
    }

    private String getLookupWarrantyStateLabel(String state) {
        if (state == null || state.isBlank()) {
            return "";
        }
        String key = switch (state) {
            case WarrantyState.NOT_STARTED -> "equipmentMaintenance.warrantyState.notStarted";
            case WarrantyState.ACTIVE -> "equipmentMaintenance.warrantyState.active";
            case WarrantyState.NEAR_EXPIRY -> "equipmentMaintenance.warrantyState.nearExpiry";
            case WarrantyState.EXPIRED -> "equipmentMaintenance.warrantyState.expired";
            default -> null;
        };
        if (key != null) {
            String msg = messageHelper.getMessage(key);
            if (msg != null && !msg.isBlank()) {
                return msg;
            }
        }
        return state;
    }

    /** Mã lạ (dữ liệu cũ) thì in nguyên mã thay vì để trống — nhìn file còn biết bản ghi có giá trị. */
    private String labelOf(Map<String, String> labels, String code) {
        return code == null ? "" : labels.getOrDefault(code, code);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private LocalDate resolveLastMaintenanceDate(EquipmentMaintenanceDto dto) {
        if (dto.getLastMaintenanceDate() != null) {
            return dto.getLastMaintenanceDate();
        }
        if (dto.getServiceToDate() != null) {
            return dto.getServiceToDate();
        }
        return dto.getServiceFromDate();
    }
}
