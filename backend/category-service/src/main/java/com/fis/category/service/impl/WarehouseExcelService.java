package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.entity.SyncArea;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.WarehouseDto;
import com.fis.category.dto.WarehouseImportResult;
import com.fis.category.entity.Warehouse;
import com.fis.category.model.mapper.WarehouseMapper;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Phụ trách toàn bộ nghiệp vụ Excel của danh mục kho: tạo file mẫu, đọc file
 * import
 * và xuất dữ liệu hiện tại ra file Excel.
 *
 * <p>
 * Import hỗ trợ hai chế độ:
 * </p>
 * <ul>
 * <li>{@code apply=false}: chỉ đọc và kiểm tra (preview), tuyệt đối không gọi
 * save.</li>
 * <li>{@code apply=true}: các dòng hợp lệ được thêm mới hoặc cập nhật trong
 * database.</li>
 * </ul>
 *
 * <p>
 * File có thể sử dụng tiêu đề tiếng Việt do hệ thống sinh ra hoặc tên cột kỹ
 * thuật
 * như {@code CODE}, {@code NAME}, {@code WH_LEVEL}. Hàm
 * {@link #canonicalHeader(String)}
 * quy đổi cả hai dạng về một tên chuẩn trước khi đọc.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class WarehouseExcelService {
    private static final ZoneId WAREHOUSE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int ACTIVE_STATUS = 1;
    private static final int EMPTY_TEMPLATE_ROWS = 500;
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    /** Tiêu đề cột tỉnh của file xuất: ghi tên tỉnh như trên màn hình (spec 004 FR-054). */
    private static final String PROVINCE_HEADER = "Tỉnh/Thành";
    /** Tiêu đề cột tỉnh của file mẫu nhập: ghi mã tỉnh 2 chữ số theo danh mục SYNC_AREA (spec 004 FR-060). */
    private static final String PROVINCE_CODE_HEADER = "Tỉnh/Thành (mã)";
    /** [TL4] — 4 cột tích lượng theo thứ tự trường BA (spec 004 Bảng T2). */
    private static final List<String> CAPACITY_HEADERS = List.of(
            "Tích lượng kho thiết kế theo khối lượng (tấn)", "Tích lượng kho thiết kế theo diện tích (m²)",
            "Tích lượng kho thực tế sử dụng được theo khối lượng (tấn)",
            "Tích lượng kho thực tế sử dụng được theo diện tích (m²)");
    private static final String WH_LEVEL_HEADER = "WH_LEVEL";
    private static final String PARENT_CODE_FIELD = "PARENT_CODE";
    private static final String ADDRESS_FIELD = "ADDRESS";
    private static final String PROVINCE_FIELD = "PROVINCE";
    private static final String GPS_LONGITUDE_FIELD = "GPS_LONGITUDE";
    private static final String GPS_LATITUDE_FIELD = "GPS_LATITUDE";
    private static final String USAGE_STATE_FIELD = "USAGE_STATE";
    private static final String STRUCTURE_TYPE_FIELD = "STRUCTURE_TYPE";
    private static final String BUILD_AREA_FIELD = "BUILD_AREA";
    private static final String DESIGN_CAPACITY_FIELD = "DESIGN_CAPACITY";
    private static final String USABLE_CAPACITY_FIELD = "USABLE_CAPACITY";
    private static final String DESIGN_CAPACITY_AREA_FIELD = "DESIGN_CAPACITY_AREA";
    private static final String USABLE_CAPACITY_AREA_FIELD = "USABLE_CAPACITY_AREA";
    private static final String CAPACITY_FIELD = "CAPACITY";
    private static final String COMPLETION_YEAR_FIELD = "COMPLETION_YEAR";
    private static final String TECH_CONDITION_FIELD = "TECH_CONDITION";
    private static final String KEEPER_FIELD = "KEEPER";
    private static final String ROW_NO_FIELD = "ROW_NO";
    private static final String OCCUPANCY_FIELD = "OCCUPANCY";
    private static final String PRESERVATION_CONDITION_FIELD = "PRESERVATION_CONDITION";
    private static final String SORT_ORDER_FIELD = "SORT_ORDER";
    private static final String STATUS_FIELD = "STATUS";
    private static final String BRANCH_LEVEL = "BRANCH";
    private static final String BUILDING_LEVEL = "BUILDING";
    private static final String COMPARTMENT_LEVEL = "COMPARTMENT";
    private static final String DEPT_LEVEL = "DEPT";
    private static final String MINISTRY_HEADER = "Bộ/ngành quản lý";
    private static final String MINISTRY_FIELD = "MINISTRY_CODE";
    private static final String LEVEL_TITLE = "Cấp";
    private static final String ADDRESS_HEADER = "Địa chỉ";
    private static final String OCCUPANCY_HEADER = "Trạng thái ngăn/lô";

    /** Cột chung đầu file mẫu (Bảng T2 spec 004). */
    private static final List<String> TEMPLATE_LEADING_HEADERS = List.of(LEVEL_TITLE, "Mã", "Mã cấp trên", "Tên");
    /** Cột chung cuối file mẫu (Bảng T2 spec 004). */
    private static final List<String> TEMPLATE_TRAILING_HEADERS = List.of("Thứ tự", "Ghi chú");
    /** Cột riêng từng cấp, nằm giữa cột chung đầu và cuối (Bảng T2 spec 004). */
    private static final Map<String, List<String>> LEVEL_HEADERS = Map.of(
            DEPT_LEVEL, List.of(MINISTRY_HEADER, PROVINCE_CODE_HEADER),
            BRANCH_LEVEL, List.of(PROVINCE_CODE_HEADER, ADDRESS_HEADER),
            "SITE", List.of(PROVINCE_CODE_HEADER, ADDRESS_HEADER),
            BUILDING_LEVEL, concat(List.of(PROVINCE_CODE_HEADER, "GPS Kinh độ", "GPS Vĩ độ", "Loại kiến trúc",
                    "Diện tích XD (m2)"), CAPACITY_HEADERS, List.of("Năm hoàn thành", "Tình trạng kỹ thuật")),
            COMPARTMENT_LEVEL, concat(List.of("Dãy", "Diện tích ngăn/lô (m2)"), CAPACITY_HEADERS,
                    List.of(OCCUPANCY_HEADER, "Điều kiện bảo quản")),
            "LOT", concat(List.of(), CAPACITY_HEADERS, List.of(OCCUPANCY_HEADER)));

    private static final List<String> EXPORT_HEADERS = concat(List.of(
            LEVEL_TITLE, MINISTRY_HEADER, "Mã", "Mã cấp trên", "Tên cấp trên", "Tên", "Trạng thái hoạt động", "Thứ tự", PROVINCE_HEADER,
            "Địa chỉ", "GPS Kinh độ", "GPS Vĩ độ", "Loại kiến trúc", "Diện tích XD (m2)"),
            CAPACITY_HEADERS, List.of("Năm hoàn thành",
            "Tình trạng kỹ thuật", "Dãy", "Diện tích ngăn/lô (m2)", "Điều kiện bảo quản",
            "Trạng thái ngăn/lô", "Ghi chú"));
    private static final int[] EXPORT_COLUMN_WIDTHS = {
            13, 25, 17, 17, 35, 35, 19, 9, 17, 29, 13, 13, 19, 15, 27, 27, 35, 35, 13, 17, 13, 17, 29, 17, 25
    };

    private final WarehouseRepository repository;
    private final ApDomainRepository apDomainRepository;
    private final WarehouseMapper mapper;
    private final WarehouseValidator validator;
    private final PlatformTransactionManager transactionManager;
    private final MessageHelper messageHelper;
    private final WarehouseMinistryResolver ministryResolver;
    private final SyncAreaLookup areaLookup;

    /**
     * Tạo file mẫu import cho đúng một cấp kho.
     *
     * <p>
     * Nếu cấp đã có dữ liệu, file được điền sẵn các bản ghi hiện tại để người dùng
     * có thể sửa rồi import lại. Nếu chưa có dữ liệu, file vẫn có header và một
     * dòng
     * ghi sẵn tên cấp.
     * </p>
     *
     * @param level mã cấp cần tạo mẫu: DEPT/BRANCH/SITE/BUILDING/COMPARTMENT/LOT
     * @return nội dung file .xlsx dưới dạng byte[] để controller trả về trình duyệt
     */
    @Transactional(readOnly = true)
    public byte[] downloadImportTemplate(String level) {
        // Chuẩn hóa và từ chối ngay nếu level không thuộc cây kho hợp lệ.
        String selectedLevel = validator.validateLevel(level);
        // Mỗi cấp có bộ cột riêng; ví dụ BUILDING cần diện tích và kết cấu.
        List<String> headers = fieldHeaders(selectedLevel);
        List<Warehouse> all = repository.findAllByStatusOrderBySortOrderAscIdAsc(1);

        Map<Long, Warehouse> warehouseById = new LinkedHashMap<>();
        all.forEach(w -> warehouseById.put(w.getId(), w));
        List<Warehouse> levelData = all.stream()
                .filter(w -> Integer.valueOf(1).equals(w.getStatus()))
                .filter(w -> selectedLevel.equals(w.getWhLevel()))
                .toList();
        List<SyncArea> provinces = headers.contains(PROVINCE_CODE_HEADER) ? areaLookup.activeProvinces() : List.of();
        CellLabels labels = cellLabels(provinces);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet(levelLabel(selectedLevel));
            int levelColumn = headers.indexOf(LEVEL_TITLE);

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                sheet.setColumnWidth(i, Math.max(14, headers.get(i).length() + 2) * 256);
            }

            int firstEmptyRow;
            if (levelData.isEmpty()) {
                Row sampleRow = sheet.createRow(1);
                for (int column = 0; column < headers.size(); column++) {
                    sampleRow.createCell(column);
                }
                sampleRow.getCell(levelColumn).setCellValue(levelLabel(selectedLevel));
                firstEmptyRow = 2;
            } else {
                int rowIndex = 1;
                for (Warehouse warehouse : levelData) {
                    Row row = sheet.createRow(rowIndex++);
                    for (int column = 0; column < headers.size(); column++) {
                        String columnHeader = headers.get(column);
                        Object value = templateValue(columnHeader, warehouse, warehouseById, labels);
                        set(row, column, value);
                    }
                }
                firstEmptyRow = rowIndex;
            }

            for (int rowIndex = firstEmptyRow; rowIndex < firstEmptyRow + EMPTY_TEMPLATE_ROWS; rowIndex++) {
                Row row = sheet.createRow(rowIndex);
                for (int column = 0; column < headers.size(); column++) {
                    row.createCell(column);
                }
            }

            markProvinceCodeColumnAsText(sheet, headers.indexOf(PROVINCE_CODE_HEADER));
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(messageHelper.getMessage("warehouse.template.create.error"), e);
        }
    }

    /**
     * Đọc và kiểm tra file import, sau đó tùy chọn lưu dữ liệu.
     *
     * <p>
     * Mỗi dòng được xử lý độc lập. Dòng lỗi được ghi vào
     * {@link WarehouseImportResult#getErrors()} và vòng lặp tiếp tục với dòng sau.
     * </p>
     *
     * @param level cấp kho mà người dùng đã chọn trên giao diện
     * @param file  file Excel định dạng .xlsx
     * @param apply false để preview; true để thực sự ghi các dòng hợp lệ vào DB
     * @return thống kê tổng dòng, số thêm mới, cập nhật, bỏ qua và chi tiết lỗi
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public WarehouseImportResult importExcel(String level, MultipartFile file, boolean apply) {
        String selectedLevel = validator.validateLevel(level);
        validateImportFile(file);
        WarehouseImportResult result = WarehouseImportResult.builder().applied(apply).build();
        TransactionTemplate rowTransaction = createRowTransaction();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            processImportWorkbook(workbook, selectedLevel, apply, rowTransaction, result);
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.read.error"));
        }
        return result;
    }

    /** Kiểm tra file đầu vào không rỗng và có phần mở rộng .xlsx. */
    private void validateImportFile(MultipartFile file) {
        String filename = file == null ? null : file.getOriginalFilename();
        if (file == null || file.isEmpty() || filename == null
                || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.file.invalid"));
        }
    }

    /** Điều phối đọc sheet, xử lý từng dòng và tạo file kết quả nhập kho. */
    private void processImportWorkbook(Workbook workbook, String selectedLevel, boolean apply,
            TransactionTemplate rowTransaction, WarehouseImportResult result) throws IOException {
        Sheet sheet = workbook.getSheetAt(0);
        DataFormatter formatter = new DataFormatter();
        ImportSheetContext context = prepareImportSheet(sheet, formatter, selectedLevel);
        ImportStyles styles = createImportStyles(workbook);
        prepareImportLogHeaders(sheet, context, styles);
        processImportRows(sheet, formatter, context, styles, apply, rowTransaction, result);
        sizeImportLogColumns(sheet, context);
        writeImportWorkbook(workbook, context.selectedLevel(), result);
    }

    /** Đọc header, kiểm tra cột bắt buộc và xác định vị trí các cột ghi kết quả. */
    private ImportSheetContext prepareImportSheet(Sheet sheet, DataFormatter formatter, String selectedLevel) {
        Row headerRow = sheet.getRow(0);
        ImportHeaderInfo headerInfo = readHeader(formatter, headerRow);
        Map<String, Integer> columns = headerInfo.columns();
        requireColumns(columns, "CODE", "NAME", WH_LEVEL_HEADER);
        if (!DEPT_LEVEL.equals(selectedLevel)) {
            requireColumns(columns, PARENT_CODE_FIELD);
        }

        int baseCol = headerInfo.maxBusinessColIndex() + 1;
        int resultCol = headerInfo.existingResultCol() == null ? baseCol : headerInfo.existingResultCol();
        int detailCol;
        if (headerInfo.existingDetailCol() != null) {
            detailCol = headerInfo.existingDetailCol();
        } else if (resultCol == baseCol) {
            detailCol = baseCol + 1;
        } else {
            detailCol = baseCol;
        }
        if (resultCol == detailCol) {
            detailCol = resultCol + 1;
        }

        removeExtraHeaderColumns(headerRow, headerInfo.extraLogCols());
        List<SyncArea> provinces = columns.containsKey(PROVINCE_FIELD) ? areaLookup.activeProvinces() : List.of();
        return new ImportSheetContext(headerRow, columns, headerInfo.extraLogCols(), resultCol, detailCol,
                selectedLevel, provinces);
    }

    /** Xóa các cột log cũ khỏi hàng tiêu đề trước khi ghi kết quả mới. */
    private void removeExtraHeaderColumns(Row headerRow, List<Integer> extraLogColumns) {
        for (int extraColumn : extraLogColumns) {
            Cell cell = headerRow.getCell(extraColumn);
            if (cell != null) {
                headerRow.removeCell(cell);
            }
        }
    }

    /** Tạo kiểu hiển thị cho header, dòng nhập thành công và dòng lỗi. */
    private ImportStyles createImportStyles(Workbook workbook) {
        CellStyle header = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        header.setFont(headerFont);
        header.setAlignment(HorizontalAlignment.CENTER);
        header.setVerticalAlignment(VerticalAlignment.CENTER);
        setThinBorders(header);
        header.setLocked(false);

        CellStyle success = workbook.createCellStyle();
        Font successFont = workbook.createFont();
        successFont.setColor(IndexedColors.GREEN.getIndex());
        successFont.setBold(true);
        success.setFont(successFont);
        success.setVerticalAlignment(VerticalAlignment.CENTER);
        setThinBorders(success);
        success.setLocked(false);

        CellStyle error = workbook.createCellStyle();
        Font errorFont = workbook.createFont();
        errorFont.setColor(IndexedColors.RED.getIndex());
        errorFont.setBold(true);
        error.setFont(errorFont);
        error.setWrapText(true);
        error.setVerticalAlignment(VerticalAlignment.CENTER);
        setThinBorders(error);
        error.setLocked(false);
        return new ImportStyles(header, success, error);
    }

    /** Áp dụng viền mảnh cho bốn cạnh của ô Excel. */
    private void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    /** Tạo tiêu đề cột kết quả và chi tiết lỗi trên sheet nhập. */
    private void prepareImportLogHeaders(Sheet sheet, ImportSheetContext context, ImportStyles styles) {
        Cell resultHeader = cellOrCreate(context.headerRow(), context.resultCol());
        resultHeader.setCellValue(importResultHeaderTitle());
        resultHeader.setCellStyle(styles.header());

        Cell detailHeader = cellOrCreate(context.headerRow(), context.detailCol());
        detailHeader.setCellValue(messageHelper.getMessage("warehouse.import.log.detailHeader"));
        detailHeader.setCellStyle(styles.header());
        sheet.setDefaultColumnStyle(context.resultCol(), styles.success());
        sheet.setDefaultColumnStyle(context.detailCol(), styles.success());
    }

    /** Chọn nhãn cột kết quả theo ngôn ngữ cấu hình, dùng nhãn mặc định nếu cần. */
    private String importResultHeaderTitle() {
        String title = messageHelper.getMessage("warehouse.import.log.statusHeader");
        if ("Status".equalsIgnoreCase(title)) {
            return "Result";
        }
        if ("Trạng thái".equalsIgnoreCase(title)) {
            return "Kết quả";
        }
        return title.isBlank() ? "Result" : title;
    }

    /** Duyệt các hàng dữ liệu và chuyển từng hàng có mã kho sang xử lý nhập. */
    private void processImportRows(Sheet sheet, DataFormatter formatter, ImportSheetContext context,
            ImportStyles styles, boolean apply, TransactionTemplate rowTransaction, WarehouseImportResult result) {
        ImportRun run = new ImportRun(formatter, context, styles, apply, rowTransaction, new HashSet<>(), result);
        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            processImportRowIfPresent(rowIndex, sheet.getRow(rowIndex), run);
        }
    }

    /** Bỏ qua hàng rỗng hoặc không có mã kho, rồi xử lý hàng hợp lệ. */
    private void processImportRowIfPresent(int rowIndex, Row row, ImportRun run) {
        if (row == null) {
            return;
        }
        String rawCode = cell(run.formatter(), row, run.context().columns(), "CODE");
        if (rawCode.isBlank()) {
            return;
        }
        processImportRowAt(rowIndex, row, rawCode, run);
    }

    /** Nhập một hàng và ghi trạng thái thành công hoặc lỗi vào các cột log. */
    private void processImportRowAt(int rowIndex, Row row, String rawCode, ImportRun run) {
        ImportSheetContext context = run.context();
        WarehouseImportResult result = run.result();
        removeExtraRowColumns(row, context.extraLogCols());
        result.setTotalRows(result.getTotalRows() + 1);
        Cell resultCell = cellOrCreate(row, context.resultCol());
        Cell detailCell = cellOrCreate(row, context.detailCol());

        try {
            importWorkbookRow(row, rawCode, run);
            recordImportSuccess(resultCell, detailCell, run.styles().success(), result);
        } catch (Exception exception) {
            recordImportFailure(rowIndex, exception, resultCell, detailCell, run.styles().error(), result);
        }
    }

    /** Xóa các ô log cũ trên một hàng để tránh giữ kết quả từ lần nhập trước. */
    private void removeExtraRowColumns(Row row, List<Integer> extraLogColumns) {
        for (int extraColumn : extraLogColumns) {
            Cell cell = row.getCell(extraColumn);
            if (cell != null) {
                row.removeCell(cell);
            }
        }
    }

    /** Chuyển dữ liệu Excel thành DTO, kiểm tra trùng mã trong file rồi xử lý thêm mới. */
    private void importWorkbookRow(Row row, String rawCode, ImportRun run) {
        String normalizedCode = normalizeWhitespace(rawCode.trim()).toUpperCase(Locale.ROOT);
        if (!run.seenCodes().add(normalizedCode)) {
            throw new ValidationException(messageHelper.getMessage(
                    "warehouse.import.code.duplicateInFile", rawCode.trim()));
        }

        ImportSheetContext context = run.context();
        WarehouseDto dto = readImportRow(run.formatter(), row, context);
        String parentCode = cell(run.formatter(), row, context.columns(), PARENT_CODE_FIELD);
        if (run.apply()) {
            run.rowTransaction().executeWithoutResult(status -> processImportRow(dto, parentCode, true));
            return;
        }
        processImportRow(dto, parentCode, false);
    }

    /** Ghi kết quả thành công vào sheet và tăng số dòng được thêm. */
    private void recordImportSuccess(Cell resultCell, Cell detailCell,
            CellStyle successStyle, WarehouseImportResult result) {
        result.setAdded(result.getAdded() + 1);
        resultCell.setCellValue(messageHelper.getMessage("warehouse.import.log.statusSuccess"));
        resultCell.setCellStyle(successStyle);
        detailCell.setCellValue("");
        detailCell.setCellStyle(successStyle);
    }

    /** Ghi lỗi của một hàng vào sheet và tăng số lượng dòng bị lỗi. */
    private void recordImportFailure(int rowIndex, Exception exception, Cell resultCell, Cell detailCell,
            CellStyle errorStyle, WarehouseImportResult result) {
        result.setSkipped(result.getSkipped() + 1);
        String errorMessage = importErrorMessage(exception);
        result.getErrors().add(messageHelper.getMessage(
                "warehouse.import.row.error", rowIndex + 1, errorMessage));
        log.warn("Bỏ qua dòng {} khi import kho: {}", rowIndex + 1, exception.getMessage(), exception);
        resultCell.setCellValue(messageHelper.getMessage("warehouse.import.log.statusFailed"));
        resultCell.setCellStyle(errorStyle);
        detailCell.setCellValue(errorMessage);
        detailCell.setCellStyle(errorStyle);
    }

    /** Điều chỉnh độ rộng cột kết quả và chi tiết lỗi để nội dung dễ đọc. */
    private void sizeImportLogColumns(Sheet sheet, ImportSheetContext context) {
        sheet.autoSizeColumn(context.resultCol());
        sheet.autoSizeColumn(context.detailCol());
        if (sheet.getColumnWidth(context.resultCol()) < 15 * 256) {
            sheet.setColumnWidth(context.resultCol(), 18 * 256);
        }
        if (sheet.getColumnWidth(context.detailCol()) < 70 * 256) {
            sheet.setColumnWidth(context.detailCol(), 75 * 256);
        }
    }

    /** Đóng gói workbook kết quả thành Base64 và đặt tên file tải về. */
    private void writeImportWorkbook(Workbook workbook, String selectedLevel, WarehouseImportResult result)
            throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        String base64Content = Base64.getEncoder().encodeToString(output.toByteArray());
        String timestamp = LocalDateTime.now(WAREHOUSE_ZONE)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        result.setFileContent(base64Content);
        result.setFileName("log_import_kho_" + selectedLevel + "_" + timestamp + ".xlsx");
    }

    /** Lấy ô tại cột chỉ định hoặc tạo ô mới nếu chưa tồn tại. */
    private Cell cellOrCreate(Row row, int column) {
        Cell cell = row.getCell(column);
        return cell == null ? row.createCell(column) : cell;
    }

    /**
     * Tạo transaction độc lập (REQUIRES_NEW) cho từng dòng apply để lỗi của một dòng không hủy các
     * dòng khác. Lỗi flush/commit của một dòng được ném ngay khỏi {@link TransactionTemplate#execute}
     * để vòng lặp ghi nhận và xử lý dòng sau.
     */
    private TransactionTemplate createRowTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    /**
     * Chuẩn hóa, kiểm tra nghiệp vụ và tùy chọn lưu một kho đã đọc từ file. Nhập file chỉ thêm mới:
     * mã đã có trong CSDL là lỗi dòng, bản ghi cũ giữ nguyên (spec 004 FR-046, E-17).
     */
    private void processImportRow(WarehouseDto dto, String parentCode, boolean apply) {
        // Chuẩn hóa các CODE cũ thành nhãn tiếng Việt trước khi validate và lưu.
        validator.normalize(dto);
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repository.existsByCode(dto.getCode())))) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.code.exists", dto.getCode()));
        }
        resolveParent(dto, parentCode);
        if (dto.getStatus() == null) {
            dto.setStatus(1);
        }
        validator.validateCommon(dto);
        validator.validateFieldsByLevel(dto);
        if (apply) {
            saveImported(dto);
        }
    }

    /** Chuyển ngoại lệ khi nhập thành thông báo phù hợp để hiển thị cho người dùng. */
    private String importErrorMessage(Exception exception) {
        if (isDatabaseConstraintError(exception)) {
            String databaseMessage = deepestMessage(exception);
            if (databaseMessage.contains("ORA-12899")) {
                return messageHelper.getMessage("warehouse.import.data.tooLong");
            }
            if (databaseMessage.contains("ORA-00001")) {
                return messageHelper.getMessage("warehouse.import.data.duplicate");
            }
            return messageHelper.getMessage("warehouse.import.data.constraint");
        }
        if (exception instanceof ValidationException
                && exception.getMessage() != null
                && !exception.getMessage().isBlank()) {
            return exception.getMessage();
        }
        return messageHelper.getMessage("warehouse.import.data.invalid");
    }

    /** Xác định chuỗi nguyên nhân có chứa lỗi ràng buộc cơ sở dữ liệu hay không. */
    private boolean isDatabaseConstraintError(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof DataIntegrityViolationException || current instanceof SQLException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /** Lấy thông báo từ nguyên nhân sâu nhất của ngoại lệ. */
    private String deepestMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? "" : current.getMessage();
    }

    /**
     * Xuất danh mục kho đã lọc vào một sheet theo đúng mẫu Excel được cung cấp. Chỉ xuất nhánh của
     * Bộ/ngành đang chọn, không xuất nút Bộ (spec 004 FR-050 – FR-052).
     */
    @Transactional(readOnly = true)
    public byte[] exportToExcel(String keyword, boolean showInactive, String ministryCode) {
        List<Warehouse> ministryWarehouses = warehousesOfMinistry(
                repository.findAllByOrderBySortOrderAscIdAsc(), ministryCode);
        List<Warehouse> data = orderAsTree(filterForExport(ministryWarehouses, keyword, showInactive));
        Map<Long, Warehouse> warehouseById = new LinkedHashMap<>();
        data.forEach(w -> warehouseById.put(w.getId(), w));

        // File xuất ghi tên tỉnh như đang lưu, không tra bảng mã tỉnh (spec 004 FR-054)
        CellLabels labels = cellLabels(List.of());
        Map<String, String> structureLabels = labels.structure();
        Map<String, String> techConditionLabels = labels.techCondition();
        Map<String, String> occupancyLabels = labels.occupancy();
        String ministryLabel = ministryLabel(labels, ministryCode);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Danh mục kho");
            Row header = sheet.createRow(0);
            for (int column = 0; column < EXPORT_HEADERS.size(); column++) {
                header.createCell(column).setCellValue(EXPORT_HEADERS.get(column));
            }

            int rowIndex = 1;
            for (Warehouse warehouse : data) {
                Row row = sheet.createRow(rowIndex++);
                Warehouse parent = warehouseById.get(warehouse.getParentId());
                Object[] values = {
                        levelLabel(warehouse.getWhLevel()),
                        ministryLabel,
                        warehouse.getCode(),
                        parent == null ? null : parent.getCode(),
                        parent == null ? null : parent.getName(),
                        warehouse.getName(),
                        exportStatusLabel(warehouse.getStatus()),
                        warehouse.getSortOrder(),
                        warehouse.getProvince(),
                        warehouse.getAddress(),
                        warehouse.getGpsLongitude(),
                        warehouse.getGpsLatitude(),
                        domainLabel(structureLabels, warehouse.getStructureType(),
                                validator.structureTypeLabel(warehouse.getStructureType())),
                        warehouse.getBuildArea(),
                        warehouse.getDesignCapacity(),
                        warehouse.getDesignCapacityArea(),
                        warehouse.getUsableCapacity(),
                        warehouse.getUsableCapacityArea(),
                        warehouse.getCompletionYear(),
                        domainLabel(techConditionLabels, warehouse.getTechCondition(), warehouse.getTechCondition()),
                        warehouse.getRowNo(),
                        warehouse.getArea(),
                        warehouse.getPreservationCondition(),
                        domainLabel(occupancyLabels, warehouse.getLotOccupancy(),
                                validator.lotOccupancyLabel(warehouse.getLotOccupancy())),
                        warehouse.getNote()
                };
                for (int column = 0; column < values.length; column++) {
                    set(row, column, values[column]);
                }
            }
            for (int column = 0; column < EXPORT_COLUMN_WIDTHS.length; column++) {
                sheet.setColumnWidth(column, EXPORT_COLUMN_WIDTHS[column] * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(messageHelper.getMessage("warehouse.export.error"), e);
        }
    }

    /** Giữ các kho thuộc Bộ/ngành đã chọn (theo gốc cây), bỏ chính nút Bộ. */
    private List<Warehouse> warehousesOfMinistry(List<Warehouse> warehouses, String ministryCode) {
        Map<Long, Warehouse> warehouseById = new LinkedHashMap<>();
        warehouses.forEach(warehouse -> warehouseById.put(warehouse.getId(), warehouse));
        return warehouses.stream()
                .filter(warehouse -> !WarehouseMinistryResolver.isMinistryNode(warehouse))
                .filter(warehouse -> ministryResolver.ministryOf(warehouse, warehouseById).equals(ministryCode))
                .toList();
    }

    /** Nạp một lần các bảng nhãn dùng khi ghi ô Excel (danh mục dùng chung và nhãn Bộ/ngành). */
    private CellLabels cellLabels(List<SyncArea> provinces) {
        return new CellLabels(domainLabels("WAREHOUSE_STRUCTURE_TYPE"), domainLabels("WAREHOUSE_TECH_CONDITION"),
                domainLabels("WAREHOUSE_OCCUPANCY"), ministryResolver.displayLabels(), provinces);
    }

    /**
     * Cột "Tỉnh/Thành (mã)" của file mẫu: định dạng Text để Excel giữ số 0 đầu ({@code 01}) khi người dùng gõ,
     * và bỏ qua cảnh báo "Number Stored as Text" của Excel cho cột này. Cấp không có cột tỉnh thì bỏ qua.
     */
    private void markProvinceCodeColumnAsText(XSSFSheet sheet, int column) {
        if (column < 0) {
            return;
        }
        CellStyle textStyle = sheet.getWorkbook().createCellStyle();
        textStyle.setDataFormat(sheet.getWorkbook().createDataFormat().getFormat("@"));
        int lastRow = sheet.getLastRowNum();
        for (int rowIndex = 1; rowIndex <= lastRow; rowIndex++) {
            cellOrCreate(sheet.getRow(rowIndex), column).setCellStyle(textStyle);
        }
        sheet.addIgnoredErrors(new CellRangeAddress(1, lastRow, column, column), IgnoredErrorType.NUMBER_STORED_AS_TEXT);
    }

    /** Lọc giống cây giao diện, giữ lại node cha để bảo toàn đường dẫn của kết quả. */
    private List<Warehouse> filterForExport(List<Warehouse> warehouses, String keyword, boolean showInactive) {
        String normalizedKeyword = normalizeSearchValue(keyword);
        if (normalizedKeyword.isEmpty()) {
            return warehouses;
        }

        Map<Long, Warehouse> warehouseById = new LinkedHashMap<>();
        warehouses.forEach(warehouse -> warehouseById.put(warehouse.getId(), warehouse));

        Set<Long> includedIds = new HashSet<>();
        for (Warehouse warehouse : warehouses) {
            if (!isVisibleForExport(warehouse, warehouseById, showInactive)
                    || !matchesSearch(warehouse, normalizedKeyword)) {
                continue;
            }

            Warehouse current = warehouse;
            Set<Long> visitedIds = new HashSet<>();
            while (current != null && visitedIds.add(current.getId())) {
                includedIds.add(current.getId());
                current = warehouseById.get(current.getParentId());
            }
        }

        return warehouses.stream()
                .filter(warehouse -> includedIds.contains(warehouse.getId()))
                .toList();
    }

    private boolean isVisibleForExport(
            Warehouse warehouse, Map<Long, Warehouse> warehouseById, boolean showInactive) {
        if (showInactive) {
            return true;
        }

        Warehouse current = warehouse;
        Set<Long> visitedIds = new HashSet<>();
        while (current != null && visitedIds.add(current.getId())) {
            if (!Objects.equals(current.getStatus(), ACTIVE_STATUS)) {
                return false;
            }
            current = warehouseById.get(current.getParentId());
        }
        return current == null;
    }

    private boolean matchesSearch(Warehouse warehouse, String normalizedKeyword) {
        return normalizeSearchValue(warehouse.getCode()).contains(normalizedKeyword)
                || normalizeSearchValue(warehouse.getName()).contains(normalizedKeyword);
    }

    private String normalizeSearchValue(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    /** Chuyển trạng thái hoạt động của kho thành nhãn dùng trong file Excel. */
    private String exportStatusLabel(Integer status) {
        if (status == null) return "";
        return status == 1 ? "Đang hoạt động" : "Hết hiệu lực";
    }

    /** Lấy ánh xạ mã và nhãn active từ cùng nguồn AP_DOMAIN mà giao diện sử dụng. */
    private Map<String, String> domainLabels(String type) {
        List<ApDomain> domains = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(type));
        Map<String, String> labels = new HashMap<>();
        for (ApDomain domain : domains) {
            String label = firstNotBlank(domain.getName(), domain.getValue(), domain.getCode());
            putDomainLabel(labels, domain.getCode(), label);
            putDomainLabel(labels, domain.getName(), label);
            putDomainLabel(labels, domain.getValue(), label);
        }
        return labels;
    }

    /** Thêm mã và nhãn vào bảng tra cứu sau khi chuẩn hóa, bỏ qua giá trị rỗng. */
    private void putDomainLabel(Map<String, String> labels, String value, String label) {
        if (value != null && !value.isBlank()) {
            labels.putIfAbsent(value.trim().toUpperCase(Locale.ROOT), label);
        }
    }

    /** Tra nhãn danh mục theo mã, trả về giá trị dự phòng khi không tìm thấy. */
    private String domainLabel(Map<String, String> labels, String value, String fallback) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return labels.getOrDefault(value.trim().toUpperCase(Locale.ROOT), fallback);
    }

    /** Trả về giá trị đầu tiên khác null và không rỗng sau khi cắt khoảng trắng. */
    private String firstNotBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    /**
     * Đọc một dòng Excel và dựng {@link WarehouseDto}.
     *
     * <p>
     * Hàm chỉ đọc giá trị của bản thân kho. PARENT_CODE được xử lý riêng bởi
     * {@link #resolveParent(WarehouseDto, String, Warehouse)} vì DTO cần parentId.
     * </p>
     */
    private WarehouseDto readImportRow(DataFormatter f, Row row, ImportSheetContext context) {
        Map<String, Integer> columns = context.columns();
        String selectedLevel = context.selectedLevel();
        String rowLevel = levelCode(cell(f, row, columns, WH_LEVEL_HEADER));
        if (!selectedLevel.equals(rowLevel)) {
            throw new ValidationException(messageHelper.getMessage(
                    "warehouse.import.level.mismatch", levelLabel(selectedLevel)));
        }
        return WarehouseDto.builder()
                .code(cell(f, row, columns, "CODE")).name(cell(f, row, columns, "NAME")).whLevel(rowLevel)
                .ministryCode(text(f, row, columns, MINISTRY_FIELD))
                .province(resolveProvince(text(f, row, columns, PROVINCE_FIELD), context.provinces())).address(text(f, row, columns, ADDRESS_FIELD))
                .gpsLongitude(decimal(cell(f, row, columns, GPS_LONGITUDE_FIELD)))
                .gpsLatitude(decimal(cell(f, row, columns, GPS_LATITUDE_FIELD)))
                .usageState(text(f, row, columns, USAGE_STATE_FIELD))
                .structureType(text(f, row, columns, STRUCTURE_TYPE_FIELD))
                .buildArea(decimal(cell(f, row, columns, BUILD_AREA_FIELD)))
                .designCapacity(decimal(cell(f, row, columns, DESIGN_CAPACITY_FIELD)))
                .usableCapacity(decimal(cell(f, row, columns, USABLE_CAPACITY_FIELD)))
                .designCapacityArea(decimal(cell(f, row, columns, DESIGN_CAPACITY_AREA_FIELD)))
                .usableCapacityArea(decimal(cell(f, row, columns, USABLE_CAPACITY_AREA_FIELD)))
                .capacity(text(f, row, columns, CAPACITY_FIELD))
                .completionYear(integer(cell(f, row, columns, COMPLETION_YEAR_FIELD)))
                .techCondition(text(f, row, columns, TECH_CONDITION_FIELD))
                .keeper(text(f, row, columns, KEEPER_FIELD))
                .rowNo(text(f, row, columns, ROW_NO_FIELD))
                .area(decimal(cell(f, row, columns, "AREA")))
                .lotOccupancy(text(f, row, columns, OCCUPANCY_FIELD))
                .preservationCondition(text(f, row, columns, PRESERVATION_CONDITION_FIELD))
                .note(text(f, row, columns, "NOTE")).sortOrder(integer(cell(f, row, columns, SORT_ORDER_FIELD)))
                .status(integer(cell(f, row, columns, STATUS_FIELD))).build();
    }

    /**
     * Phân giải cha của dòng nhập thành ID kho cha.
     *
     * <ul>
     * <li>Cục: cha là nút của Bộ ở cột "Bộ/ngành quản lý" (trống = Bộ Tài chính, không cha).</li>
     * <li>Cấp khác: mã cấp trên là bắt buộc và phải đúng cấp cha.</li>
     * </ul>
     */
    private void resolveParent(WarehouseDto dto, String parentCode) {
        if (DEPT_LEVEL.equals(dto.getWhLevel())) {
            dto.setParentId(ministryResolver.parentIdFor(ministryResolver.matchImportValue(dto.getMinistryCode())));
            return;
        }
        String normalizedParentCode = parentCode == null ? ""
                : normalizeWhitespace(parentCode.trim()).toUpperCase(Locale.ROOT);
        Warehouse parent = validator.validateParentByCode(normalizedParentCode, dto.getWhLevel());
        dto.setParentId(parent == null ? null : parent.getId());
    }

    /** Ghi một DTO import hợp lệ xuống database dưới dạng bản ghi mới, điền thông tin người tạo. */
    private void saveImported(WarehouseDto dto) {
        Warehouse entity = mapper.toWarehouseEntity(dto);
        entity.setId(null);
        entity.setCreatedAt(LocalDateTime.now(WAREHOUSE_ZONE));
        entity.setCreatedBy(CoreUtils.getUsername());
        repository.save(entity);
    }

    /** Các bảng nhãn nạp sẵn để ghi ô Excel: danh mục dùng chung và nhãn "MÃ — Tên" của Bộ/ngành. */
    private record CellLabels(
            Map<String, String> structure,
            Map<String, String> techCondition,
            Map<String, String> occupancy,
            Map<String, String> ministry,
            List<SyncArea> provinces) {
    }

    private record ImportHeaderInfo(
            Map<String, Integer> columns,
            Integer existingResultCol,
            Integer existingDetailCol,
            List<Integer> extraLogCols,
            int maxBusinessColIndex) {
    }

    private static final class ImportHeaderAccumulator {
        private final Map<String, Integer> columns = new LinkedHashMap<>();
        private final List<Integer> extraLogCols = new ArrayList<>();
        private Integer existingResultCol;
        private Integer existingDetailCol;
        private int maxBusinessColIndex = -1;

        /** Lưu cột kết quả đầu tiên và ghi nhận các cột kết quả trùng là cột thừa. */
        private void addResultColumn(int column) {
            if (existingResultCol == null) {
                existingResultCol = column;
            } else {
                extraLogCols.add(column);
            }
        }

        /** Lưu cột chi tiết đầu tiên và ghi nhận các cột chi tiết trùng là cột thừa. */
        private void addDetailColumn(int column) {
            if (existingDetailCol == null) {
                existingDetailCol = column;
            } else {
                extraLogCols.add(column);
            }
        }

        /** Ghi vị trí cột nghiệp vụ và cập nhật chỉ số cột nghiệp vụ cuối cùng. */
        private void addBusinessColumn(String name, int column) {
            columns.put(name, column);
            maxBusinessColIndex = Math.max(maxBusinessColIndex, column);
        }

        /** Tạo thông tin header bất biến từ dữ liệu đã tích lũy. */
        private ImportHeaderInfo toHeaderInfo() {
            return new ImportHeaderInfo(columns, existingResultCol, existingDetailCol,
                    extraLogCols, maxBusinessColIndex);
        }
    }

    private record ImportSheetContext(
            Row headerRow,
            Map<String, Integer> columns,
            List<Integer> extraLogCols,
            int resultCol,
            int detailCol,
            String selectedLevel,
            List<SyncArea> provinces) {
    }

    private record ImportStyles(CellStyle header, CellStyle success, CellStyle error) {
    }

    /** Gom trạng thái dùng chung khi duyệt các hàng của một lượt import. */
    private record ImportRun(
            DataFormatter formatter,
            ImportSheetContext context,
            ImportStyles styles,
            boolean apply,
            TransactionTemplate rowTransaction,
            Set<String> seenCodes,
            WarehouseImportResult result) {
    }

    /** Nhận diện các cách ghi tiêu đề cột kết quả import đã được hỗ trợ. */
    private boolean isLogResultHeader(String headerText) {
        if (headerText == null)
            return false;
        String v = normalizeWhitespace(headerText.trim().toUpperCase(Locale.ROOT));
        return v.equals("RESULT")
                || v.equals("RESULTS")
                || v.equals("KẾT QUẢ")
                || v.equals("KẾT QUẢ IMPORT")
                || v.equals("RESULT IMPORT")
                || v.equals("IMPORT RESULT")
                || v.equals("TRẠNG THÁI IMPORT")
                || v.equals("TRẠNG THÁI")
                || v.equals("WAREHOUSE.IMPORT.LOG.STATUSHEADER");
    }

    /** Nhận diện các cách ghi tiêu đề cột mô tả lỗi import đã được hỗ trợ. */
    private boolean isLogErrorDetailHeader(String headerText) {
        if (headerText == null)
            return false;
        String v = normalizeWhitespace(headerText.trim().toUpperCase(Locale.ROOT));
        return v.equals("CHI TIẾT LỖI")
                || v.equals("ERROR DETAIL")
                || v.equals("ERROR DETAILS")
                || v.equals("LỖI")
                || v.equals("MÔ TẢ LỖI")
                || v.equals("ERROR")
                || v.equals("DETAILS")
                || v.equals("WAREHOUSE.IMPORT.LOG.DETAILHEADER");
    }

    /** Phân tích hàng tiêu đề và trả về vị trí cột nghiệp vụ cùng các cột log. */
    private ImportHeaderInfo readHeader(DataFormatter f, Row header) {
        if (header == null) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.header.required"));
        }

        ImportHeaderAccumulator headers = new ImportHeaderAccumulator();
        for (int i = 0; i < header.getLastCellNum(); i++) {
            processHeaderCell(f, header, i, headers);
        }
        return headers.toHeaderInfo();
    }

    /** Phân loại một ô tiêu đề thành cột nghiệp vụ, kết quả hoặc chi tiết lỗi. */
    private void processHeaderCell(DataFormatter formatter, Row header, int column,
            ImportHeaderAccumulator headers) {
        String rawHeader = cell(formatter, header, column);
        if (rawHeader.isBlank()) {
            return;
        }
        if (isLogResultHeader(rawHeader)) {
            headers.addResultColumn(column);
            return;
        }
        if (isLogErrorDetailHeader(rawHeader)) {
            headers.addDetailColumn(column);
            return;
        }

        String canonicalName = canonicalHeader(rawHeader);
        if (!canonicalName.isBlank()) {
            headers.addBusinessColumn(canonicalName, column);
        }
    }

    /** Kiểm tra file có đầy đủ các cột tối thiểu trước khi đọc dữ liệu. */
    private void requireColumns(Map<String, Integer> columns, String... required) {
        for (String name : required)
            if (!columns.containsKey(name)) {
                throw new ValidationException(messageHelper.getMessage(
                        "warehouse.import.column.required", name));
            }
    }

    /** Cột file mẫu theo cấp kho: cột chung đầu + cột riêng của cấp + cột chung cuối (Bảng T2 spec 004). */
    private List<String> fieldHeaders(String level) {
        List<String> levelHeaders = LEVEL_HEADERS.get(level);
        if (levelHeaders == null) {
            throw new IllegalArgumentException("Unsupported warehouse level: " + level);
        }
        List<String> result = new ArrayList<>(TEMPLATE_LEADING_HEADERS);
        result.addAll(levelHeaders);
        result.addAll(TEMPLATE_TRAILING_HEADERS);
        return result;
    }

    /**
     * Chuẩn hóa tiêu đề Excel về tên field kỹ thuật nội bộ.
     * Ví dụ: "Mã" thành CODE, "Tỉnh/Thành" thành PROVINCE.
     * Tiêu đề không nằm trong danh sách ánh xạ được giữ ở dạng in hoa.
     */
    private String canonicalHeader(String value) {
        String v = normalizeWhitespace(value.trim().toUpperCase(Locale.ROOT)
                .replace('—', '-').replace('–', '-').replace('²', '2'));
        return switch (v) {
            case "STT" -> "";
            case "CẤP", WH_LEVEL_HEADER -> WH_LEVEL_HEADER;
            case "MÃ", "MÃ CỤC", "MÃ CHI CỤC", "MÃ ĐIỂM KHO", "MÃ NHÀ KHO", "MÃ NGĂN", "MÃ LÔ", "CODE" -> "CODE";
            case "MÃ CẤP TRÊN", PARENT_CODE_FIELD -> PARENT_CODE_FIELD;
            case "TÊN", "TÊN CỤC", "TÊN CHI CỤC", "TÊN ĐIỂM KHO", "TÊN/SỐ HIỆU NHÀ KHO",
                    "TÊN/SỐ/KÝ HIỆU NGĂN", "TÊN/SỐ/KÝ HIỆU LÔ", "NAME" -> "NAME";
            case "TÊN CẤP TRÊN", "TÊN CẤP TRÊN (CỤC)", "TÊN CẤP TRÊN (CHI CỤC)",
                    "TÊN CẤP TRÊN (ĐIỂM KHO)", "TÊN CẤP TRÊN (NHÀ KHO)",
                    "TÊN CẤP TRÊN (NGĂN)" -> "PARENT_NAME";
            case "BỘ/NGÀNH QUẢN LÝ", MINISTRY_FIELD -> MINISTRY_FIELD;
            case "TỈNH/THÀNH (MÃ)", "TỈNH/THÀNH", PROVINCE_FIELD -> PROVINCE_FIELD;
            case "ĐỊA CHỈ", "TRỤ SỞ/ĐỊA CHỈ", "ĐỊA CHỈ/ĐỊA ĐIỂM", ADDRESS_FIELD -> ADDRESS_FIELD;
            case "GPS KINH ĐỘ", "TỌA ĐỘ GPS - KINH ĐỘ", GPS_LONGITUDE_FIELD -> GPS_LONGITUDE_FIELD;
            case "GPS VĨ ĐỘ", "TỌA ĐỘ GPS - VĨ ĐỘ", GPS_LATITUDE_FIELD -> GPS_LATITUDE_FIELD;
            case "LOẠI KIẾN TRÚC", "LOẠI KIẾN TRÚC/KẾT CẤU KHO", STRUCTURE_TYPE_FIELD -> STRUCTURE_TYPE_FIELD;
            case "DIỆN TÍCH XD (M2)", "DIỆN TÍCH XÂY DỰNG (M2)", BUILD_AREA_FIELD -> BUILD_AREA_FIELD;
            case "TÍCH LƯỢNG KHO THIẾT KẾ THEO KHỐI LƯỢNG (TẤN)", "TÍCH LƯỢNG KHO THIẾT KẾ (TẤN)",
                    DESIGN_CAPACITY_FIELD -> DESIGN_CAPACITY_FIELD;
            case "TÍCH LƯỢNG KHO THỰC TẾ SỬ DỤNG ĐƯỢC THEO KHỐI LƯỢNG (TẤN)",
                    "TÍCH LƯỢNG KHO THỰC TẾ SỬ DỤNG ĐƯỢC (TẤN)", USABLE_CAPACITY_FIELD -> USABLE_CAPACITY_FIELD;
            case "TÍCH LƯỢNG KHO THIẾT KẾ THEO DIỆN TÍCH (M2)", DESIGN_CAPACITY_AREA_FIELD -> DESIGN_CAPACITY_AREA_FIELD;
            case "TÍCH LƯỢNG KHO THỰC TẾ SỬ DỤNG ĐƯỢC THEO DIỆN TÍCH (M2)", USABLE_CAPACITY_AREA_FIELD ->
                    USABLE_CAPACITY_AREA_FIELD;
            case "SỨC CHỨA THIẾT KẾ QUY ĐỔI", "THỂ TÍCH/SỨC CHỨA", "SỨC CHỨA/KHỐI LƯỢNG", CAPACITY_FIELD -> CAPACITY_FIELD;
            case "NĂM HOÀN THÀNH", "NĂM HOÀN THÀNH ĐƯA VÀO SỬ DỤNG", COMPLETION_YEAR_FIELD -> COMPLETION_YEAR_FIELD;
            case "TÌNH TRẠNG KỸ THUẬT", "TÌNH TRẠNG KỸ THUẬT HIỆN TẠI", TECH_CONDITION_FIELD -> TECH_CONDITION_FIELD;
            case "DÃY", ROW_NO_FIELD -> ROW_NO_FIELD;
            case "DIỆN TÍCH NGĂN/LÔ (M2)", "DIỆN TÍCH NGĂN (M2)", "AREA" -> "AREA";
            case "TRẠNG THÁI NGĂN/LÔ", "TRẠNG THÁI NGĂN", "TRẠNG THÁI LÔ", OCCUPANCY_FIELD -> OCCUPANCY_FIELD;
            case "ĐIỀU KIỆN BẢO QUẢN", "ĐIỀU KIỆN BẢO QUẢN ĐẶC THÙ", PRESERVATION_CONDITION_FIELD ->
                    PRESERVATION_CONDITION_FIELD;
            case "THỨ TỰ", SORT_ORDER_FIELD -> SORT_ORDER_FIELD;
            case "GHI CHÚ", "NOTE" -> "NOTE";
            case "TRẠNG THÁI HIỆU LỰC", "TRẠNG THÁI HOẠT ĐỘNG", STATUS_FIELD -> STATUS_FIELD;
            case KEEPER_FIELD -> KEEPER_FIELD;
            case USAGE_STATE_FIELD -> USAGE_STATE_FIELD;
            default -> v;
        };
    }

    /** Chuyển nhãn cấp tiếng Việt hoặc mã kỹ thuật thành mã cấp chuẩn. */
    private String levelCode(String value) {
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "CỤC" -> DEPT_LEVEL;
            case "CHI CỤC" -> BRANCH_LEVEL;
            case "ĐIỂM KHO" -> "SITE";
            case "NHÀ KHO" -> BUILDING_LEVEL;
            case "NGĂN" -> COMPARTMENT_LEVEL;
            case "LÔ" -> "LOT";
            default -> value.trim().toUpperCase(Locale.ROOT);
        };
    }

    /** Chuyển mã cấp kỹ thuật thành nhãn tiếng Việt để ghi ra file mẫu. */
    private String levelLabel(String level) {
        // Node "Bộ" (BCA, BCT...) không có WH_LEVEL; switch trên null sẽ ném NPE
        if (level == null) {
            return "";
        }
        return switch (level) {
            case DEPT_LEVEL -> "Cục";
            case BRANCH_LEVEL -> "Chi cục";
            case "SITE" -> "Điểm kho";
            case BUILDING_LEVEL -> "Nhà kho";
            case COMPARTMENT_LEVEL -> "Ngăn";
            case "LOT" -> "Lô";
            default -> level;
        };
    }

    /** Lấy giá trị của kho tương ứng với tiêu đề hiển thị trong file Excel. */
    private Object templateValue(String header, Warehouse w, Map<Long, Warehouse> warehouseById, CellLabels labels) {
        // Cục dưới nút Bộ: Bộ ghi ở cột "Bộ/ngành quản lý", cột Mã cấp trên để trống
        Warehouse parent = warehouseById.get(w.getParentId());
        Warehouse shownParent = WarehouseMinistryResolver.isMinistryNode(parent) ? null : parent;
        return switch (canonicalHeader(header)) {
            case "PARENT_NAME" -> shownParent == null ? null : shownParent.getName();
            case PARENT_CODE_FIELD -> shownParent == null ? null : shownParent.getCode();
            case MINISTRY_FIELD -> ministryLabel(labels, ministryResolver.ministryOf(w, warehouseById));
            case WH_LEVEL_HEADER -> levelLabel(w.getWhLevel());
            case "CODE" -> w.getCode();
            case "NAME" -> w.getName();
            case PROVINCE_FIELD -> provinceCode(w.getProvince(), labels.provinces());
            case ADDRESS_FIELD -> w.getAddress();
            case GPS_LONGITUDE_FIELD -> w.getGpsLongitude();
            case GPS_LATITUDE_FIELD -> w.getGpsLatitude();
            case STRUCTURE_TYPE_FIELD -> domainLabel(labels.structure(), w.getStructureType(),
                    validator.structureTypeLabel(w.getStructureType()));
            case BUILD_AREA_FIELD -> w.getBuildArea();
            case DESIGN_CAPACITY_FIELD -> w.getDesignCapacity();
            case USABLE_CAPACITY_FIELD -> w.getUsableCapacity();
            case DESIGN_CAPACITY_AREA_FIELD -> w.getDesignCapacityArea();
            case USABLE_CAPACITY_AREA_FIELD -> w.getUsableCapacityArea();
            case COMPLETION_YEAR_FIELD -> w.getCompletionYear();
            case TECH_CONDITION_FIELD -> domainLabel(labels.techCondition(), w.getTechCondition(),
                    w.getTechCondition());
            case ROW_NO_FIELD -> w.getRowNo();
            case "AREA" -> w.getArea();
            case OCCUPANCY_FIELD -> domainLabel(labels.occupancy(), w.getLotOccupancy(),
                    validator.lotOccupancyLabel(w.getLotOccupancy()));
            case PRESERVATION_CONDITION_FIELD -> w.getPreservationCondition();
            case SORT_ORDER_FIELD -> w.getSortOrder();
            case "NOTE" -> w.getNote();
            default -> "";
        };
    }

    /** Nhãn "MÃ — Tên" của Bộ; Bộ không còn trong danh sách combobox thì ghi mã. */
    private static String ministryLabel(CellLabels labels, String ministryCode) {
        return labels.ministry().getOrDefault(ministryCode, ministryCode);
    }

    /**
     * Tỉnh/Thành đọc từ file import (mã 2 chữ số, mã thiếu số 0 đầu, hoặc tên — tương thích file cũ) ⇒ TÊN tỉnh trong
     * {@code SYNC_AREA} để lưu {@code WAREHOUSE.PROVINCE}. Không tra được ⇒ lỗi dòng. Danh mục rỗng (chưa đồng bộ) ⇒ giữ nguyên.
     */
    private String resolveProvince(String value, List<SyncArea> provinces) {
        if (value == null || provinces.isEmpty()) {
            return value;
        }
        SyncArea province = SyncAreaLookup.pick(provinces, null, value);
        if (province == null) {
            throw new ValidationException(messageHelper.getMessage("warehouse.import.province.unknown", value));
        }
        return province.getName();
    }

    /** Mã tỉnh của tên đang lưu (điền sẵn file mẫu); tên không còn trong danh mục thì ghi nguyên tên. */
    private static String provinceCode(String name, List<SyncArea> provinces) {
        if (name == null) {
            return null;
        }
        SyncArea province = SyncAreaLookup.pick(provinces, null, name);
        return province == null ? name : province.getCode();
    }

    /**
     * Sắp xếp danh sách phẳng thành thứ tự duyệt cây: node cha xuất hiện trước toàn
     * bộ node con.
     * Bản ghi không có cha hoặc tham chiếu tới cha không tồn tại được xem như node
     * gốc.
     */
    private List<Warehouse> orderAsTree(List<Warehouse> source) {
        Map<Long, List<Warehouse>> children = new LinkedHashMap<>();
        List<Warehouse> roots = new ArrayList<>();
        Map<Long, Warehouse> byId = new LinkedHashMap<>();
        source.forEach(w -> byId.put(w.getId(), w));
        for (Warehouse w : source) {
            if (w.getParentId() == null || !byId.containsKey(w.getParentId()))
                roots.add(w);
            else
                children.computeIfAbsent(w.getParentId(), ignored -> new ArrayList<>()).add(w);
        }
        List<Warehouse> ordered = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        roots.forEach(root -> appendTree(root, children, ordered, visited));
        source.forEach(w -> appendTree(w, children, ordered, visited));
        return ordered;
    }

    /**
     * Duyệt cây theo chiều sâu và đưa node vào danh sách kết quả.
     * Tập {@code visited} tránh thêm trùng và ngăn đệ quy vô hạn nếu dữ liệu có chu
     * trình.
     */
    private void appendTree(Warehouse node, Map<Long, List<Warehouse>> children,
            List<Warehouse> ordered, Set<Long> visited) {
        if (!visited.add(node.getId()))
            return;
        ordered.add(node);
        children.getOrDefault(node.getId(), List.of()).forEach(c -> appendTree(c, children, ordered, visited));
    }

    /** Nối các nhóm tiêu đề cột thành một danh sách bất biến. */
    @SafeVarargs
    private static List<String> concat(List<String>... parts) {
        return Arrays.stream(parts).flatMap(List::stream).toList();
    }

    /** Đọc một ô theo chỉ số và trả chuỗi đã loại khoảng trắng đầu/cuối. */
    private static String cell(DataFormatter f, Row row, int index) {
        return f.formatCellValue(row.getCell(index)).trim();
    }

    /** Đọc ô theo tên cột chuẩn; trả chuỗi rỗng nếu file không có cột đó. */
    private static String cell(DataFormatter f, Row row, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        return index == null ? "" : cell(f, row, index);
    }

    /**
     * Giống cell nhưng đổi giá trị rỗng thành null để biểu diễn field không được
     * nhập.
     */
    private static String text(DataFormatter f, Row row, Map<String, Integer> columns, String name) {
        String value = cell(f, row, columns, name);
        return value.isBlank() ? null : value;
    }

    /** Chuẩn hóa các chuỗi khoảng trắng liên tiếp thành một dấu cách. */
    private static String normalizeWhitespace(String value) {
        return WHITESPACE_PATTERN.matcher(value).replaceAll(" ");
    }

    /** Chuyển chuỗi số từ Excel thành BigDecimal; ô rỗng được trả về null. */
    private static BigDecimal decimal(String value) {
        return value.isBlank() ? null : new BigDecimal(value.replace(",", ""));
    }

    /**
     * Chuyển chuỗi thành số nguyên chính xác; giá trị có phần thập phân sẽ phát
     * sinh lỗi.
     */
    private static Integer integer(String value) {
        return value.isBlank() ? null : new BigDecimal(value).intValueExact();
    }

    /**
     * Ghi một giá trị vào ô Excel, giữ kiểu số khi value là Number và đổi null
     * thành chuỗi rỗng.
     */
    private static Cell set(Row row, int column, Object value) {
        Cell cell = row.createCell(column);
        if (value instanceof Number n)
            cell.setCellValue(n.doubleValue());
        else
            cell.setCellValue(value == null ? "" : value.toString());
        return cell;
    }
}
