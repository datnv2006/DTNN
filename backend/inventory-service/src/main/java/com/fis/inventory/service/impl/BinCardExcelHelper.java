package com.fis.inventory.service.impl;

import com.fis.inventory.dto.BinCardDto;
import com.fis.inventory.dto.BinCardLineDto;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Dựng file Excel "Xuất danh sách" Thẻ kho — cột = cột bảng danh sách (tài liệu the-kho.md), bỏ Thao tác. Màn vật tư
 * thêm cột Tích lượng kho sử dụng (m²) sau cột Tồn, như bảng danh sách (BA chốt vòng 9).
 */
@Component
public class BinCardExcelHelper {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String[] HEADERS = {
            "STT",
            "Tên hàng",
            "ĐVT",
            "Số hợp đồng",
            "Ngày hợp đồng",
            "Chi cục",
            "Điểm kho",
            "Nhà kho",
            "Ngăn",
            "Lô",
            "Đơn giá",
            "Ngày lập thẻ",
            "Loại phiếu",
            "Số phiếu",
            "Ngày lập phiếu",
            "Ngày nhập/xuất",
            "Số lượng nhập/xuất",
            "Tồn",
            "Trạng thái",
    };

    /** Cột chỉ có ở màn vật tư — chèn ngay sau cột Tồn. */
    private static final String USED_AREA_HEADER = "Tích lượng kho sử dụng (m²)";
    private static final int USED_AREA_AFTER = 17;

    private static final Map<String, String> APPROVAL_LABELS = Map.of(
            "DuThao", "Dự thảo",
            "ChoDuyet", "Chờ duyệt",
            "DaDuyet", "Đã duyệt",
            "TuChoi", "Từ chối",
            "DaHuy", "Đã hủy");

    private static final Map<String, String> DIRECTION_LABELS = Map.of(
            "IMPORT", "Nhập",
            "EXPORT", "Xuất");

    public byte[] export(List<BinCardDto> rows) {
        return export(rows, false);
    }

    /** @param equipment màn vật tư — thêm cột Tích lượng kho sử dụng (m²) */
    public byte[] export(List<BinCardDto> rows, boolean equipment) {
        List<String> headers = new java.util.ArrayList<>(List.of(HEADERS));
        if (equipment) {
            headers.add(USED_AREA_AFTER + 1, USED_AREA_HEADER);
        }
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("The kho");

            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (BinCardDto dto : rows) {
                Row row = sheet.createRow(rowIndex);
                row.createCell(0).setCellValue(rowIndex);
                row.createCell(1).setCellValue(nullToEmpty(dto.getGoodsName()));
                row.createCell(2).setCellValue(nullToEmpty(dto.getUomName()));
                row.createCell(3).setCellValue(nullToEmpty(dto.getContractNo()));
                row.createCell(4).setCellValue(formatDate(dto.getContractDate()));
                row.createCell(5).setCellValue(nullToEmpty(dto.getBranchName()));
                row.createCell(6).setCellValue(nullToEmpty(dto.getSiteName()));
                row.createCell(7).setCellValue(nullToEmpty(dto.getBuildingName()));
                row.createCell(8).setCellValue(nullToEmpty(dto.getCompartmentName()));
                row.createCell(9).setCellValue(nullToEmpty(dto.getLotName()));
                setLineNumber(row.createCell(10), dto, BinCardLineDto::getUnitPrice, dto.getUnitPrice());
                row.createCell(11).setCellValue(formatDate(dto.getCardDate()));
                row.createCell(12).setCellValue(DIRECTION_LABELS.getOrDefault(
                        nullToEmpty(dto.getVoucherDirection()), nullToEmpty(dto.getVoucherDirection())));
                row.createCell(13).setCellValue(nullToEmpty(dto.getVoucherNo()));
                row.createCell(14).setCellValue(formatDate(dto.getVoucherDate()));
                // Ngày nhập/xuất + giờ duyệt (prototype formatNgayGio); phiếu chưa vào sổ biến động chỉ có ngày
                row.createCell(15).setCellValue(dto.getVoucherIoDateTime() != null
                        ? dto.getVoucherIoDateTime().format(DATE_TIME_FORMAT) : formatDate(dto.getVoucherIoDate()));
                setLineNumber(row.createCell(16), dto, BinCardLineDto::getQty, dto.getQty());
                setLineNumber(row.createCell(17), dto, BinCardLineDto::getStockQty, dto.getStockQty());
                int statusColumn = USED_AREA_AFTER + 1;
                if (equipment) {
                    setNumber(row.createCell(statusColumn), dto.getUsedArea());
                    statusColumn++;
                }
                row.createCell(statusColumn).setCellValue(APPROVAL_LABELS.getOrDefault(
                        nullToEmpty(dto.getApprovalStatus()), nullToEmpty(dto.getApprovalStatus())));
                rowIndex++;
            }
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Không tạo được file Excel thẻ kho", e);
        }
    }

    /** Thẻ nhiều dòng hàng: nối giá trị từng dòng bằng "; "; một dòng thì giữ ô số. */
    private static void setLineNumber(Cell cell, BinCardDto dto, java.util.function.Function<BinCardLineDto, BigDecimal> field,
                                      BigDecimal single) {
        List<BinCardLineDto> lines = dto.getLines();
        if (lines == null || lines.size() <= 1) {
            setNumber(cell, single);
            return;
        }
        cell.setCellValue(lines.stream().map(field)
                .map(value -> value == null ? "" : value.stripTrailingZeros().toPlainString())
                .collect(java.util.stream.Collectors.joining("; ")));
    }

    private static void setNumber(Cell cell, BigDecimal value) {
        if (value != null) {
            cell.setCellValue(value.doubleValue());
        } else {
            cell.setCellValue("");
        }
    }

    private static String formatDate(LocalDate value) {
        return value == null ? "" : value.format(DATE_FORMAT);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
