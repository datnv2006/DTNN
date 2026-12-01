package com.fis.category.service.impl;

import com.fis.category.constants.PurposeCodes;
import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.dto.GoodsCategoryImportResultDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsCategoryMinistry;
import com.fis.category.model.mapper.GoodsCategoryMapper;
import com.fis.category.model.request.GoodsCategoryFilterRequest;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsCategoryMinistryRepository;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.service.GoodsCategoryService;
import com.fis.category.specification.GoodsCategorySpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.core.exception.NotFoundException;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ Danh mục loại hàng hóa (GOODS_CATEGORY).
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class GoodsCategoryServiceImpl extends BaseServiceImpl<GoodsCategory, Long, GoodsCategoryRepository> implements GoodsCategoryService {

    private final MessageHelper messageHelper;
    private final GoodsCategoryMapper goodsCategoryMapper;
    private final GoodsRepository goodsRepository;
    private final GoodsAttributeRepository goodsAttributeRepository;
    private final GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final ApDomainRepository apDomainRepository;
    private final FileStorageManager fileStorageManager;

    private static final String MSG_NOT_FOUND = "goodsCategory.notFound";
    private static final String DEFAULT_USERNAME = "admin";
    private static final String CATEGORY_PREFIX = "category/";
    private static final String PURPOSE_DOMAIN_TYPE = "PURPOSE";
    private static final String PURPOSE_OTHER_CODE = PurposeCodes.OTHER;
    private static final int PURPOSE_OTHER_MAX_LENGTH = 100;
    /**
     * Mã nhập tay được ghép vào AP_DOMAIN TYPE `{MENU_CODE}_METHOD_{nhóm}` / `{MENU_CODE}_CATEGORY_CODE` và điền thẳng vào query string
     * (core HttpApiService không encode) ⇒ chỉ nhận chữ in hoa, số, `_`, `-`: chặn chèn tham số URL,
     * công thức Excel (`=`, `+`, `@`) và ký tự xuống dòng vào log.
     */
    private static final Pattern CATEGORY_CODE_PATTERN = Pattern.compile("[A-Z0-9_-]+");

    public static final String OBJECT_TYPE_GOODS_CATEGORY = "GOODS_CATEGORY";
    public static final String LINK_ROLE_ATTACHMENT = "ATTACHMENT";

    private static String currentUsername() {
        String username = CoreUtils.getUsername();
        return username != null ? username : DEFAULT_USERNAME;
    }

    @Override
    public GoodsCategoryDto createGoodsCategory(GoodsCategoryDto dto) {
        log.info("Bắt đầu tạo loại hàng hóa: categoryName={}", dto.getCategoryName());
        try {
            // Mã nhập tay khi Thêm mới (md danh-muc-loai-hang.md 21/10); Cập nhật thì khóa.
            if (dto.getCategoryCode() != null) {
                dto.setCategoryCode(dto.getCategoryCode().trim());
            }
            if (dto.getCategoryName() != null) {
                dto.setCategoryName(dto.getCategoryName().trim());
            }
            List<String> ministryCodes = extractMinistryCodes(dto);
            dto.setMinistryCodes(ministryCodes);
            dto.setMinistryCode(!ministryCodes.isEmpty() ? String.join(",", ministryCodes) : null);

            validateGoodsCategory(dto, true);

            GoodsCategory entity = goodsCategoryMapper.toEntity(dto);
            entity.setId(null);
            entity.setStatus(1);

            String currentUser = currentUsername();
            entity.setCreatedBy(currentUser);
            entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            entity.setUpdatedBy(currentUser);
            entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

            GoodsCategory saved = repo.save(entity);
            saveCategoryMinistries(saved.getId(), ministryCodes, currentUser);
            saveAttachments(saved.getId(), dto.getAttachments());
            log.info("Tạo loại hàng hóa thành công: id={}, categoryCode={}", saved.getId(), saved.getCategoryCode());

            return toDtoWithExtra(saved, ministryCodes);
        } catch (Exception e) {
            log.error("Lỗi khi tạo loại hàng hóa: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public GoodsCategoryDto updateGoodsCategory(GoodsCategoryDto dto) {
        log.info("Bắt đầu cập nhật loại hàng hóa: id={}", dto.getId());
        try {
            if (dto.getId() == null) {
                throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.id.required"));
            }

            if (dto.getCategoryName() != null) {
                dto.setCategoryName(dto.getCategoryName().trim());
            }
            List<String> ministryCodes = extractMinistryCodes(dto);
            dto.setMinistryCodes(ministryCodes);
            dto.setMinistryCode(!ministryCodes.isEmpty() ? String.join(",", ministryCodes) : null);

            GoodsCategory existing = repo.findById(dto.getId())
                    .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));

            // Mã khóa: không bao giờ đổi theo DTO (md: "khóa, không nhập tay ở cả Thêm mới và Cập nhật").
            dto.setCategoryCode(existing.getCategoryCode());
            validateGoodsCategory(dto, false);

            existing.setCategoryName(dto.getCategoryName());
            existing.setGoodsClassName(dto.getCategoryName());
            existing.setDescription(dto.getDescription());
            existing.setPurpose(dto.getPurpose());
            existing.setPurposeOther(dto.getPurposeOther());
            if (dto.getStatus() != null) {
                existing.setStatus(dto.getStatus());
            }

            String currentUser = currentUsername();
            existing.setUpdatedBy(currentUser);
            existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

            GoodsCategory saved = repo.save(existing);
            goodsCategoryMinistryRepository.deleteByGoodsCategoryId(saved.getId());
            goodsCategoryMinistryRepository.flush();
            saveCategoryMinistries(saved.getId(), ministryCodes, currentUser);
            syncAttachments(saved.getId(), dto.getAttachments());
            log.info("Cập nhật loại hàng hóa thành công: id={}", saved.getId());

            return toDtoWithExtra(saved, ministryCodes);
        } catch (Exception e) {
            log.error("Lỗi khi cập nhật loại hàng hóa: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public GoodsCategoryDto getGoodsCategoryById(Long id) {
        log.info("Lấy chi tiết loại hàng hóa: id={}", id);
        GoodsCategory entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));
        List<GoodsCategoryMinistry> ministries = goodsCategoryMinistryRepository.findByGoodsCategoryIdOrderBySortOrderAsc(id);
        List<String> ministryCodes = normalizeMinistryCodesForRead(
                ministries.stream().map(GoodsCategoryMinistry::getMinistryCode).toList());
        return toDtoWithExtra(entity, ministryCodes);
    }

    @Override
    public void deleteGoodsCategory(Long id) {
        log.info("Bắt đầu xóa loại hàng hóa: id={}", id);
        GoodsCategory entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND)));

        // Kiểm tra ràng buộc: Loại hàng hóa đang được sử dụng trong danh mục hàng hóa thì không thể xóa (MPI [408])
        if (goodsRepository.existsByGoodsCategoryId(id)) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.hasReference"));
        }

        // DTNN_2026_PM-140: trước đây chỉ kiểm tham chiếu từ HÀNG HÓA nên loại hàng hóa đã gán
        // cho THUỘC TÍNH hàng hóa vẫn xóa mềm được, mất ràng buộc dữ liệu mà không báo gì.
        if (goodsAttributeRepository.existsByGoodsCategoryId(id)) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsCategory.validation.hasAttributeReference", entity.getCategoryName()));
        }

        // Xóa mềm (chuyển status = 0) theo đặc tả BR4
        entity.setStatus(0);
        String currentUser = currentUsername();
        entity.setUpdatedBy(currentUser);
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);

        log.info("Xóa loại hàng hóa thành công: id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<GoodsCategoryDto> searchGoodsCategory(SearchRequest<GoodsCategoryFilterRequest> request) {
        GoodsCategoryFilterRequest filter = request.getFilter() != null ? request.getFilter() : new GoodsCategoryFilterRequest();
        log.info("Tìm kiếm loại hàng hóa với filter: {}", filter);
        try {
            Specification<GoodsCategory> specification = GoodsCategorySpecification.hasKeyword(filter.getKeyword())
                    .and(GoodsCategorySpecification.hasCategoryCode(filter.getCategoryCode()))
                    .and(GoodsCategorySpecification.hasGoodsClassName(filter.getGoodsClassName()))
                    .and(GoodsCategorySpecification.hasMinistryCode(filter.getMinistryCode()))
                    .and(GoodsCategorySpecification.hasPurpose(filter.getPurpose()))
                    .and(GoodsCategorySpecification.hasStatus(filter.getStatus()));

            int page = 0;
            int size = 10;
            if (request.getPagination() != null) {
                page = request.getPagination().getPage() - 1;
                if (page < 0) {
                    page = 0;
                }
                size = request.getPagination().getSize();
            }

            Sort sort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
            if (!CollectionUtils.isEmpty(request.getSorts())) {
                sort = JpaOrderUtils.buildSort(request.getSorts()).and(Sort.by(Sort.Direction.DESC, "id"));
            }
            Pageable pageable = PageRequest.of(page, size, sort);

            Page<GoodsCategory> goodsCategoryPage = repo.findAll(specification, pageable);
            List<Long> ids = goodsCategoryPage.getContent().stream().map(GoodsCategory::getId).toList();
            Map<Long, List<String>> ministryMap = new HashMap<>();
            if (!ids.isEmpty()) {
                List<GoodsCategoryMinistry> allMinistries = goodsCategoryMinistryRepository.findByGoodsCategoryIdIn(ids);
                for (GoodsCategoryMinistry gcm : allMinistries) {
                    ministryMap.computeIfAbsent(gcm.getGoodsCategoryId(), k -> new ArrayList<>()).add(gcm.getMinistryCode());
                }
            }

            Map<Long, List<GoodsCategoryDto.AttachmentDto>> attachmentMap = batchLoadAttachments(ids);

            List<GoodsCategoryDto> content = goodsCategoryPage.getContent().stream().map(gc -> {
                List<String> mCodes = normalizeMinistryCodesForRead(
                        ministryMap.getOrDefault(gc.getId(), Collections.emptyList()));
                GoodsCategoryDto dto = goodsCategoryMapper.toDto(gc);
                dto.setMinistryCodes(mCodes);
                dto.setMinistryCode(!mCodes.isEmpty() ? String.join(",", mCodes) : null);
                dto.setAttachments(attachmentMap.getOrDefault(gc.getId(), new ArrayList<>()));
                return dto;
            }).toList();

            log.info("Tìm kiếm loại hàng hóa thành công - tổng: {}", goodsCategoryPage.getTotalElements());
            return PageableResponse.<GoodsCategoryDto>builder()
                    .content(content)
                    .pageNumber(goodsCategoryPage.getNumber())
                    .pageSize(goodsCategoryPage.getSize())
                    .totalPages(goodsCategoryPage.getTotalPages())
                    .totalElements(goodsCategoryPage.getTotalElements())
                    .numberOfElements(goodsCategoryPage.getNumberOfElements())
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm loại hàng hóa: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public GoodsCategoryImportResultDto importExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || (!filename.toLowerCase().endsWith(".xlsx") && !filename.toLowerCase().endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.invalidFormat"));
        }

        ImportRun run = new ImportRun();
        String base64Content = "";
        String today = LocalDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String logFileName = "log_import_loai_hang_hoa_" + today + ".xlsx";

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            base64Content = runImport(workbook, run);
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception e) {
            log.error("Import Excel failed", e);
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.readError",
                    (e.getMessage() != null ? e.getMessage() : "")));
        }

        log.info("Import Excel Danh mục loại hàng hóa hoàn thành: total={}, success={}, error={}",
                run.totalRows, run.successCount, run.errorCount);
        return GoodsCategoryImportResultDto.builder()
                .totalRows(run.totalRows)
                .successCount(run.successCount)
                .errorCount(run.errorCount)
                .fileContent(base64Content)
                .fileName(logFileName)
                .errorDetails(run.errorDetails)
                .successList(run.successList)
                .build();
    }

    /** Cột cuối (0-based) của file import: Mã · Tên · Bộ/ngành · Trạng thái · Mô tả · Mục đích · Mục đích (Khác). */
    private static final int IMPORT_LAST_COL = 6;

    /** Dữ liệu một dòng import (rowNum là số dòng Excel, 1-based). */
    private record ImportRowData(int rowNum, String code, String name, String statusStr, String description,
                                 List<String> ministryCodes, String purpose, String purposeOther) {
    }

    /** Trạng thái một lượt import: bộ đếm, danh sách kết quả, cột log và style các ô log. */
    private static final class ImportRun {
        private final DataFormatter formatter = new DataFormatter();
        private final List<GoodsCategoryDto> successList = new ArrayList<>();
        private final List<String> errorDetails = new ArrayList<>();
        private final Set<String> seenCodesInFile = new HashSet<>();
        private final LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        private final String username = currentUsername();
        private int totalRows;
        private int successCount;
        private int errorCount;
        private int statusCol;
        private int detailCol;
        private CellStyle successStyle;
        private CellStyle successDetailStyle;
        private CellStyle errorStyle;
        private CellStyle errorDetailStyle;
    }

    /** Đọc workbook, ghi 2 cột log kết quả từng dòng, trả về nội dung file log (base64). */
    private String runImport(Workbook workbook, ImportRun run) throws IOException {
        Sheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.noSheet"));
        }

        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.invalidFormat"));
        }

        validateImportHeader(headerRow, run.formatter);

        if (sheet.getLastRowNum() < 1) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.empty"));
        }

        // STT 45: Tạo cột log kết quả ở cuối sheet
        int maxColIndex = IMPORT_LAST_COL;
        for (Cell cell : headerRow) {
            if (cell != null && !run.formatter.formatCellValue(cell).trim().isEmpty()) {
                maxColIndex = Math.max(maxColIndex, cell.getColumnIndex());
            }
        }
        run.statusCol = maxColIndex + 1;
        run.detailCol = maxColIndex + 2;

        writeLogHeader(workbook, headerRow, run);
        run.successStyle = createLogStyle(workbook, IndexedColors.GREEN, true, true, false);
        run.successDetailStyle = createLogStyle(workbook, IndexedColors.GREY_50_PERCENT, false, false, false);
        run.errorStyle = createLogStyle(workbook, IndexedColors.RED, true, true, false);
        run.errorDetailStyle = createLogStyle(workbook, IndexedColors.RED, false, false, true);

        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            processImportRow(sheet.getRow(i), i, run);
        }

        if (run.totalRows == 0) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.empty"));
        }

        sheet.autoSizeColumn(run.statusCol);
        if (sheet.getColumnWidth(run.statusCol) < 18 * 256) {
            sheet.setColumnWidth(run.statusCol, 18 * 256);
        }
        sheet.autoSizeColumn(run.detailCol);
        if (sheet.getColumnWidth(run.detailCol) < 35 * 256) {
            sheet.setColumnWidth(run.detailCol, 40 * 256);
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        workbook.write(baos);
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    /** Kiểm tra cấu trúc header theo AC10: đủ 3 cột đầu đúng nhãn và không thừa cột lạ từ cột thứ 6. */
    private void validateImportHeader(Row headerRow, DataFormatter formatter) {
        int lastCellNum = headerRow.getLastCellNum();
        if (lastCellNum < 3) {
            List<String> missingCols = new ArrayList<>();
            missingCols.add(messageHelper.getMessage("goodsCategory.field.categoryCode"));
            missingCols.add(messageHelper.getMessage("goodsCategory.field.goodsClassName"));
            missingCols.add(messageHelper.getMessage("goodsCategory.field.ministryCode"));
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.missingRequiredColumns", String.join(", ", missingCols)));
        }

        String col0 = formatter.formatCellValue(headerRow.getCell(0)).trim().toLowerCase();
        String col1 = formatter.formatCellValue(headerRow.getCell(1)).trim().toLowerCase();
        String col2 = formatter.formatCellValue(headerRow.getCell(2)).trim().toLowerCase();
        if (!col0.contains("mã") || !col1.contains("tên") || !col2.contains("bộ")) {
            List<String> missingCols = new ArrayList<>();
            if (!col0.contains("mã")) missingCols.add(messageHelper.getMessage("goodsCategory.field.categoryCode"));
            if (!col1.contains("tên")) missingCols.add(messageHelper.getMessage("goodsCategory.field.goodsClassName"));
            if (!col2.contains("bộ")) missingCols.add(messageHelper.getMessage("goodsCategory.field.ministryCode"));
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.missingRequiredColumns", String.join(", ", missingCols)));
        }

        // Kiểm tra nếu thừa cột thông tin không xác định
        for (int c = IMPORT_LAST_COL + 1; c < lastCellNum; c++) {
            Cell cell = headerRow.getCell(c);
            if (cell != null && !formatter.formatCellValue(cell).trim().isEmpty()) {
                throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.file.invalidColumns", formatter.formatCellValue(cell).trim()));
            }
        }
    }

    private void writeLogHeader(Workbook workbook, Row headerRow, ImportRun run) {
        // Style cho header cột log
        CellStyle headerStyle = workbook.createCellStyle();
        Font hFont = workbook.createFont();
        hFont.setBold(true);
        hFont.setColor(IndexedColors.WHITE.getIndex());
        headerStyle.setFont(hFont);
        headerStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);
        headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
        applyThinBorders(headerStyle);

        Cell headerStatusCell = headerRow.createCell(run.statusCol);
        headerStatusCell.setCellValue(messageHelper.getMessage("goodsCategory.import.log.statusHeader"));
        headerStatusCell.setCellStyle(headerStyle);

        Cell headerDetailCell = headerRow.createCell(run.detailCol);
        headerDetailCell.setCellValue(messageHelper.getMessage("goodsCategory.import.log.detailHeader"));
        headerDetailCell.setCellStyle(headerStyle);
    }

    /** Style ô kết quả import: chữ theo màu, viền mảnh, căn giữa dọc; tuỳ chọn đậm / căn giữa ngang / xuống dòng. */
    private CellStyle createLogStyle(Workbook workbook, IndexedColors color, boolean bold, boolean centered, boolean wrap) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setColor(color.getIndex());
        if (bold) {
            font.setBold(true);
        }
        style.setFont(font);
        if (centered) {
            style.setAlignment(HorizontalAlignment.CENTER);
        }
        if (wrap) {
            style.setWrapText(true);
        }
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        applyThinBorders(style);
        return style;
    }

    private static void applyThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private void processImportRow(Row row, int i, ImportRun run) {
        if (row == null) {
            return;
        }
        DataFormatter formatter = run.formatter;
        String code = formatter.formatCellValue(row.getCell(0)).trim();
        String name = formatter.formatCellValue(row.getCell(1)).trim();
        String minRaw = formatter.formatCellValue(row.getCell(2)).trim();
        String statusStr = formatter.formatCellValue(row.getCell(3)).trim();
        String description = formatter.formatCellValue(row.getCell(4)).trim();
        String purposeRaw = formatter.formatCellValue(row.getCell(5)).trim();
        String purposeOtherRaw = formatter.formatCellValue(row.getCell(6)).trim();

        if (ValidationUtils.isNullOrEmpty(code) && ValidationUtils.isNullOrEmpty(name) && ValidationUtils.isNullOrEmpty(minRaw)) {
            return;
        }
        run.totalRows++;

        int rowNum = i + 1;
        List<String> rowErrors = new ArrayList<>();
        validateImportCode(code, rowNum, run.seenCodesInFile, rowErrors);

        if (ValidationUtils.isNullOrEmpty(name)) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.goodsClassName.required"));
        } else if (name.length() > 100) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.goodsClassName.maxLength"));
        }

        List<String> ministryRaw = extractMinistryCodesFromString(minRaw);
        List<String> unknownMinistry = new ArrayList<>();
        // DTNN_2026_PM-139/-137: trước đây chỉ kiểm độ dài <= 20 nên TÊN bộ ("Bộ Tài Chính")
        // lọt thẳng vào cột mã. Nay quy về CODE của AP_DOMAIN, tên cũng nhận được.
        List<String> ministryCodes = resolveMinistryCodes(ministryRaw, unknownMinistry);
        if (ministryRaw.isEmpty()) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.ministryCode.required"));
        } else if (!unknownMinistry.isEmpty()) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.ministryCode.unknown",
                    String.join(", ", unknownMinistry)));
        }

        if (description.length() > 1000) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.description.maxLength"));
        }
        PurposeValue purpose = checkPurpose(purposeRaw, purposeOtherRaw, rowErrors);

        Cell statusCell = row.createCell(run.statusCol);
        Cell detailCell = row.createCell(run.detailCol);
        ImportRowData data = new ImportRowData(rowNum, code, name, statusStr, description, ministryCodes,
                purpose.purpose(), purpose.purposeOther());

        if (!rowErrors.isEmpty()) {
            recordImportFailure(run, data, statusCell, detailCell, String.join("; ", rowErrors));
            return;
        }
        try {
            saveImportedRow(run, data, statusCell, detailCell);
        } catch (Exception ex) {
            log.error("Lỗi khi lưu bản ghi dòng {}: ", rowNum, ex);
            String dbErrMsg = messageHelper.getMessage("goodsCategory.import.log.dbError",
                    (ex.getMessage() != null ? ex.getMessage() : ""));
            recordImportFailure(run, data, statusCell, detailCell, dbErrMsg);
        }
    }

    private void validateImportCode(String code, int rowNum, Set<String> seenCodesInFile, List<String> rowErrors) {
        // Mã bắt buộc: chưa có thì Thêm mới theo mã này, đã có thì ghi đè (md danh-muc-loai-hang.md 21/10).
        if (ValidationUtils.isNullOrEmpty(code)) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.categoryCode.required"));
        } else if (code.length() > 50) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.categoryCode.maxLength"));
        } else if (!CATEGORY_CODE_PATTERN.matcher(code).matches()) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.categoryCode.pattern"));
        } else if (!seenCodesInFile.add(code.toUpperCase())) {
            rowErrors.add(messageHelper.getMessage("goodsCategory.validation.file.duplicateCodeInFile", rowNum, code));
        }
    }

    /** Ghi kết quả lỗi (validate hoặc DB) vào 2 ô log của dòng và danh sách lỗi chi tiết. */
    private void recordImportFailure(ImportRun run, ImportRowData data, Cell statusCell, Cell detailCell,
                                     String detailMsg) {
        run.errorCount++;
        statusCell.setCellValue(messageHelper.getMessage("goodsCategory.import.log.statusFailed"));
        statusCell.setCellStyle(run.errorStyle);
        detailCell.setCellValue(detailMsg);
        detailCell.setCellStyle(run.errorDetailStyle);
        String codeSnippet = data.code().isEmpty() ? "" : messageHelper.getMessage("goodsCategory.import.log.codeSnippet", data.code());
        run.errorDetails.add(messageHelper.getMessage("goodsCategory.import.log.rowDetail", data.rowNum(), codeSnippet, detailMsg));
    }

    /** Tạo mới hoặc cập nhật theo mã, ghi lại Bộ/ngành và đánh dấu thành công vào 2 ô log. */
    private void saveImportedRow(ImportRun run, ImportRowData data, Cell statusCell, Cell detailCell) {
        Integer status = "Hết hiệu lực".equalsIgnoreCase(data.statusStr()) ? 0 : 1;
        GoodsCategory entity = repo.findByCategoryCode(data.code()).orElse(null);
        boolean isUpdate = (entity != null);
        if (!isUpdate) {
            entity = GoodsCategory.builder()
                    .categoryCode(data.code())
                    .status(status)
                    .createdAt(run.now)
                    .createdBy(run.username)
                    .updatedAt(run.now)
                    .updatedBy(run.username)
                    .build();
        } else {
            entity.setStatus(status);
            entity.setUpdatedAt(run.now);
            entity.setUpdatedBy(run.username);
        }
        entity.setCategoryName(data.name());
        entity.setGoodsClassName(data.name());
        entity.setDescription(data.description());
        entity.setPurpose(data.purpose());
        entity.setPurposeOther(data.purposeOther());

        GoodsCategory saved = repo.save(entity);
        goodsCategoryMinistryRepository.deleteByGoodsCategoryIdIn(Collections.singletonList(saved.getId()));
        goodsCategoryMinistryRepository.flush();
        saveCategoryMinistries(saved.getId(), data.ministryCodes(), run.username);

        run.successCount++;
        statusCell.setCellValue(messageHelper.getMessage("goodsCategory.import.log.statusSuccess"));
        statusCell.setCellStyle(run.successStyle);
        detailCell.setCellValue(messageHelper.getMessage(isUpdate
                ? "goodsCategory.import.log.successUpdated"
                : "goodsCategory.import.log.successCreated"));
        detailCell.setCellStyle(run.successDetailStyle);
        run.successList.add(toDtoWithExtra(saved, data.ministryCodes()));
    }

    @Override
    public byte[] downloadTemplate() {
        String[] templateHeaders = {"Mã loại hàng hóa", "Tên loại hàng hóa", "Bộ/ngành quản lý", "Trạng thái", "Mô tả",
                "Mục đích", "Mục đích (Khác)"};

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Mau");

            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < templateHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(templateHeaders[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < templateHeaders.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Tạo file mẫu Excel thất bại", e);
            throw new RuntimeException(messageHelper.getMessage("goodsCategory.template.createFailed") + ": " + e.getMessage(), e);
        }
    }

    /** Nền xanh của dòng tiêu đề file xuất — DTNN_2026_PM-132. */
    private static final byte[] EXPORT_HEADER_BG_RGB = new byte[] {(byte) 0x1F, (byte) 0x4E, (byte) 0x79};

    /**
     * Style dòng tiêu đề file Excel xuất ra — DTNN_2026_PM-132.
     * Trước đây tiêu đề không có style nào nên lẫn hẳn vào dòng dữ liệu.
     */
    private CellStyle buildExportHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);

        style.setFillForegroundColor(new XSSFColor(EXPORT_HEADER_BG_RGB, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);

        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    /**
     * Bộ/ngành trong file xuất phải ghi giống hệt ngoài giao diện: "MÃ - Tên" (vd "BTC - Bộ Tài chính").
     * Trước đây export chỉ ghi phần Tên nên không khớp danh sách — DTNN_2026_PM-132.
     */
    private String formatMinistryForExport(String code, Map<String, String> ministryNameMap) {
        String name = ministryNameMap.get(code);
        if (name == null) {
            name = ministryNameMap.get(code.toUpperCase());
        }
        return name != null && !name.isBlank() ? code + " - " + name : code;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportToExcel(List<GoodsCategoryDto> listData) {
        // Thứ tự cột bám màn danh sách: Mã · Tên · Bộ/ngành · Ngày cập nhật · Người cập nhật · Trạng thái.
        String[] exportHeaders = {"Mã loại hàng hóa", "Tên loại hàng hóa", "Bộ/ngành quản lý", "Mục đích",
                "Ngày cập nhật", "Người cập nhật", "Trạng thái", "Mô tả"};
        // Cùng định dạng cột "Ngày cập nhật" trên màn danh sách (formatDate của FE → dd/MM/yyyy).
        DateTimeFormatter updatedAtFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        Map<String, String> ministryNameMap = loadDomainNameMap("MINISTRY");
        Map<String, String> purposeNameMap = loadDomainNameMap(PURPOSE_DOMAIN_TYPE);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("LoaiHangHoa");

            // DTNN_2026_PM-132: dòng tiêu đề phải nổi bật — chữ in đậm trắng, nền xanh, căn giữa.
            CellStyle headerStyle = buildExportHeaderStyle(workbook);

            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(22f);
            for (int i = 0; i < exportHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(exportHeaders[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (GoodsCategoryDto dto : listData) {
                writeExportRow(sheet.createRow(rowIdx++), dto, ministryNameMap, purposeNameMap, updatedAtFormatter);
            }

            for (int i = 0; i < exportHeaders.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            log.info("Xuất Excel Danh mục loại hàng hóa thành công - số lượng: {}", listData.size());
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Export Excel failed", e);
            throw new RuntimeException(messageHelper.getMessage("goodsCategory.export.failed") + ": " + e.getMessage(), e);
        }
    }

    /** Bảng tra mã -> tên của một AP_DOMAIN type; lỗi tải thì trả bảng rỗng, file vẫn xuất được. */
    private Map<String, String> loadDomainNameMap(String type) {
        Map<String, String> ministryNameMap = new HashMap<>();
        try {
            List<ApDomain> domains = apDomainRepository.findByTypeActive(type);
            if (domains != null) {
                for (ApDomain domain : domains) {
                    if (domain.getCode() != null && domain.getName() != null) {
                        ministryNameMap.put(domain.getCode().trim().toUpperCase(), domain.getName().trim());
                        ministryNameMap.put(domain.getCode().trim(), domain.getName().trim());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Không thể tải danh mục {} từ ApDomain: {}", type, e.getMessage());
        }
        return ministryNameMap;
    }

    private void writeExportRow(Row row, GoodsCategoryDto dto, Map<String, String> ministryNameMap,
                                Map<String, String> purposeNameMap, DateTimeFormatter updatedAtFormatter) {
        row.createCell(0).setCellValue(dto.getCategoryCode());
        row.createCell(1).setCellValue(dto.getCategoryName() != null ? dto.getCategoryName() : dto.getGoodsClassName());
        row.createCell(2).setCellValue(buildExportMinistryNames(dto, ministryNameMap));
        row.createCell(3).setCellValue(buildExportPurposeLabel(dto, purposeNameMap));
        row.createCell(4).setCellValue(dto.getUpdatedAt() != null ? dto.getUpdatedAt().format(updatedAtFormatter) : "");
        row.createCell(5).setCellValue(dto.getUpdatedBy() != null ? dto.getUpdatedBy() : "");
        row.createCell(6).setCellValue(SheetLegacyCodes.CatStatus.label(dto.getStatus()));
        row.createCell(7).setCellValue(dto.getDescription());
    }

    /** Nhãn Mục đích trong file xuất: tên theo AP_DOMAIN; "Khác" chỉ hiện nhãn "Khác", không kèm mục đích tự nhập. */
    private String buildExportPurposeLabel(GoodsCategoryDto dto, Map<String, String> purposeNameMap) {
        String code = dto.getPurpose();
        if (code == null || code.isBlank()) {
            return "";
        }
        String name = purposeNameMap.get(code.trim());
        // Dữ liệu còn mã cũ mà danh mục đã bật mã mới (hoặc ngược lại): tra theo mã cùng nghĩa.
        for (String alias : PurposeCodes.ALIAS.codesOf(code)) {
            if (name != null && !name.isBlank()) {
                break;
            }
            name = purposeNameMap.get(alias);
        }
        return name != null && !name.isBlank() ? name : code.trim();
    }

    private String buildExportMinistryNames(GoodsCategoryDto dto, Map<String, String> ministryNameMap) {
        if (dto.getMinistryCodes() != null && !dto.getMinistryCodes().isEmpty()) {
            return dto.getMinistryCodes().stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(c -> formatMinistryForExport(c, ministryNameMap))
                    .collect(Collectors.joining(", "));
        }
        if (dto.getMinistryCode() != null && !dto.getMinistryCode().isBlank()) {
            return Arrays.stream(dto.getMinistryCode().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(c -> formatMinistryForExport(c, ministryNameMap))
                    .collect(Collectors.joining(", "));
        }
        return "";
    }

    @Override
    @Transactional(readOnly = true)
    public FileDownloadDto downloadAttachment(Long fileId, String path, String filename) {
        DocumentFile df = fileId == null ? null : documentFileRepository.findById(fileId).orElse(null);
        String actualKey = df != null && isBlank(path) ? df.getFilePath() : path;
        String resolvedName = df != null && isBlank(filename) ? df.getFileName() : filename;

        if (isBlank(actualKey)) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.attachment.notFound"));
        }

        byte[] data = readStoredFile(actualKey);
        if (data == null) {
            throw new NotFoundException(messageHelper.getMessage("goodsCategory.attachment.storageNotFound"));
        }

        if (isBlank(resolvedName)) {
            int slash = actualKey.lastIndexOf('/');
            resolvedName = slash >= 0 ? actualKey.substring(slash + 1) : actualKey;
        }

        return FileDownloadDto.builder()
                .content(data)
                .fileName(resolvedName)
                .build();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** Đọc tệp theo đúng key; không có thì thử lại với/không có tiền tố {@code category/}. Lỗi storage = coi như không thấy. */
    private byte[] readStoredFile(String actualKey) {
        byte[] data = null;
        try {
            FileStorageService storage = fileStorageManager.getDefault();
            data = storage.get(null, actualKey, null);
        } catch (Exception e) {
            // Bỏ qua: lỗi storage coi như chưa thấy tệp, thử lại bằng key có/không tiền tố bên dưới.
            log.debug("Không đọc được tệp theo key {}: {}", actualKey, e.getMessage());
        }
        if (data != null) {
            return data;
        }
        try {
            FileStorageService storage = fileStorageManager.getDefault();
            if (!actualKey.startsWith(CATEGORY_PREFIX) && !actualKey.startsWith("/category/")) {
                data = storage.get(null, CATEGORY_PREFIX + actualKey, null);
            } else if (actualKey.startsWith(CATEGORY_PREFIX)) {
                data = storage.get(null, actualKey.substring(CATEGORY_PREFIX.length()), null);
            }
        } catch (Exception e) {
            // Bỏ qua: không tìm thấy bằng key thay thế thì trả null để caller báo NotFound.
            log.debug("Không đọc được tệp theo key thay thế của {}: {}", actualKey, e.getMessage());
        }
        return data;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getActiveCategoryNames() {
        log.info("Lấy danh sách distinct tên loại hàng hóa đang hiệu lực");
        return repo.findDistinctActiveCategoryNames();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getActiveGoodsClassNames() {
        log.info("Lấy danh sách distinct tên loại hàng hóa đang hiệu lực");
        return repo.findDistinctActiveGoodsClassNames();
    }

    /** Kiểm tra hợp lệ + trùng mã loại hàng hóa. */
    private void validateGoodsCategory(GoodsCategoryDto dto, boolean isCreate) {
        validateRequiredAndLengths(dto, isCreate);
        validateMinistryLengths(dto);
        applyPurpose(dto);
        if (dto.getDescription() != null && dto.getDescription().length() > 1000) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.description.maxLength"));
        }

        // Check trùng: BỎ enforce phân quyền dữ liệu (runUnscoped)
        boolean isDuplicate = DataScopeContext.runUnscoped(() -> isCreate
                ? repo.existsByCategoryCode(dto.getCategoryCode())
                : repo.existsByCategoryCodeAndIdNot(dto.getCategoryCode(), dto.getId()));

        if (isDuplicate) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsCategory.validation.code.duplicate", dto.getCategoryCode()));
        }
    }

    private void validateRequiredAndLengths(GoodsCategoryDto dto, boolean isCreate) {
        if (ValidationUtils.isNullOrEmpty(dto.getCategoryCode())) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.categoryCode.required"));
        }
        if (dto.getCategoryName() == null || dto.getCategoryName().trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.goodsClassName.required"));
        }
        if ((dto.getMinistryCodes() == null || dto.getMinistryCodes().isEmpty())
                && (dto.getMinistryCode() == null || dto.getMinistryCode().trim().isEmpty())) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.ministryCode.required"));
        }

        if (dto.getCategoryCode().length() > 50) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.categoryCode.maxLength"));
        }
        // Chỉ kiểm khi tạo: khi sửa mã lấy lại từ DB (bất biến), không chặn bản ghi cũ.
        if (isCreate && !CATEGORY_CODE_PATTERN.matcher(dto.getCategoryCode()).matches()) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.categoryCode.pattern"));
        }
        if (dto.getCategoryName().length() > 100) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.goodsClassName.maxLength"));
        }
    }

    private void applyPurpose(GoodsCategoryDto dto) {
        List<String> purposeErrors = new ArrayList<>();
        PurposeValue purpose = checkPurpose(dto.getPurpose(), dto.getPurposeOther(), purposeErrors);
        if (!purposeErrors.isEmpty()) {
            throw new ValidationException(purposeErrors.get(0));
        }
        dto.setPurpose(purpose.purpose());
        dto.setPurposeOther(purpose.purposeOther());
    }

    /** Mục đích đã chuẩn hóa: mã AP_DOMAIN + Mục đích (Khác) (chỉ khác null khi mã = KHAC). */
    private record PurposeValue(String purpose, String purposeOther) {
    }

    /**
     * Kiểm Mục đích theo md danh-muc-loai-hang.md (dòng 47-48): bắt buộc, phải là mã (hoặc tên) hiệu lực của
     * AP_DOMAIN TYPE=PURPOSE; chọn "Khác" thì Mục đích (Khác) bắt buộc, trim, tối đa 100 ký tự; mã khác
     * thì Mục đích (Khác) bị bỏ (null). Form và import dùng chung để hai đường luôn cùng luật.
     */
    private PurposeValue checkPurpose(String rawPurpose, String rawOther, List<String> errors) {
        String input = rawPurpose == null ? "" : rawPurpose.trim();
        if (input.isEmpty()) {
            errors.add(messageHelper.getMessage("goodsCategory.validation.purpose.required"));
            return new PurposeValue(null, null);
        }
        String code = resolvePurposeCode(input);
        if (code == null) {
            errors.add(messageHelper.getMessage("goodsCategory.validation.purpose.unknown", input));
            return new PurposeValue(null, null);
        }
        if (!PurposeCodes.ALIAS.is(code, PURPOSE_OTHER_CODE)) {
            return new PurposeValue(code, null);
        }
        String other = rawOther == null ? "" : rawOther.trim();
        if (other.isEmpty()) {
            errors.add(messageHelper.getMessage("goodsCategory.validation.purposeOther.required"));
        } else if (other.length() > PURPOSE_OTHER_MAX_LENGTH) {
            errors.add(messageHelper.getMessage("goodsCategory.validation.purposeOther.maxLength"));
        }
        return new PurposeValue(code, other.isEmpty() ? null : other);
    }

    /**
     * Quy mã hoặc tên Mục đích (không phân biệt hoa thường, dấu) về CODE AP_DOMAIN hiệu lực; không có → null. Nhập mã
     * cũ (KHAC…) khi danh mục đã bật mã mới (hoặc ngược lại) vẫn quy được về dòng cùng nghĩa đang hiệu lực.
     */
    private String resolvePurposeCode(String input) {
        String code = lookupPurposeCode(input);
        if (code != null) {
            return code;
        }
        for (String alias : PurposeCodes.ALIAS.codesOf(input)) {
            code = lookupPurposeCode(alias);
            if (code != null) {
                return code;
            }
        }
        return null;
    }

    private String lookupPurposeCode(String input) {
        List<ApDomain> domains = apDomainRepository.findByTypeActive(PURPOSE_DOMAIN_TYPE);
        if (domains == null) {
            return null;
        }
        String key = foldForMatch(input);
        for (ApDomain d : domains) {
            if (d.getCode() != null && foldForMatch(d.getCode()).equals(key)) {
                return d.getCode().trim();
            }
        }
        for (ApDomain d : domains) {
            if (d.getCode() != null && d.getName() != null && foldForMatch(d.getName()).equals(key)) {
                return d.getCode().trim();
            }
        }
        return null;
    }

    /** Như {@link #normalizeForMatch} nhưng bỏ cả dấu tiếng Việt (kể cả đ/Đ). */
    private String foldForMatch(String s) {
        String decomposed = Normalizer.normalize(normalizeForMatch(s), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('Đ', 'D');
    }

    private void validateMinistryLengths(GoodsCategoryDto dto) {
        if (dto.getMinistryCodes() != null) {
            for (String mc : dto.getMinistryCodes()) {
                if (mc != null && mc.length() > 20) {
                    throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.ministryCode.item.maxLength"));
                }
            }
        }
        if (dto.getMinistryCode() != null && dto.getMinistryCode().length() > 255) {
            throw new ValidationException(messageHelper.getMessage("goodsCategory.validation.ministryCode.maxLength"));
        }
    }

    private List<String> extractMinistryCodes(GoodsCategoryDto dto) {
        List<String> raw;
        if (dto.getMinistryCodes() != null && !dto.getMinistryCodes().isEmpty()) {
            raw = dto.getMinistryCodes().stream()
                    .map(String::trim)
                    .map(this::cleanMinistryCode)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .toList();
        } else if (dto.getMinistryCode() != null && !dto.getMinistryCode().isBlank()) {
            raw = extractMinistryCodesFromString(dto.getMinistryCode());
        } else {
            return new ArrayList<>();
        }

        // DTNN_2026_PM-139/-137: chỉ cho phép lưu đúng CODE của AP_DOMAIN. Nhận cả tên rồi quy
        // về mã, nên bản ghi cũ đang lưu "Bộ Tài Chính" vẫn sửa và lưu lại được.
        List<String> unknown = new ArrayList<>();
        List<String> resolved = resolveMinistryCodes(raw, unknown);
        if (!unknown.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsCategory.validation.ministryCode.unknown",
                            String.join(", ", unknown)));
        }
        return resolved;
    }

    private List<String> extractMinistryCodesFromString(String input) {
        if (input == null || input.isBlank()) return new ArrayList<>();
        return Arrays.stream(input.split("[,;]"))
                .map(String::trim)
                .map(this::cleanMinistryCode)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    /**
     * Chuẩn hoá một chuỗi để SO KHỚP (không phải để lưu): NFC + bỏ khoảng trắng thừa + IN HOA.
     *
     * NFC là bắt buộc với tiếng Việt: "Bộ Tài chính" gõ bằng 2 bộ gõ khác nhau có thể ra 2 dãy
     * byte khác nhau (ký tự dựng sẵn vs ký tự cơ sở + dấu tổ hợp) mà nhìn giống hệt.
     */
    private String normalizeForMatch(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s.trim(), Normalizer.Form.NFC);
        return n.replaceAll("\s+", " ").toUpperCase(Locale.ROOT);
    }

    /**
     * Quy mọi giá trị Bộ/ngành người dùng nhập về đúng CODE trong AP_DOMAIN type=MINISTRY.
     *
     * DTNN_2026_PM-139 / -137: cột GOODS_CATEGORY_MINISTRY.MINISTRY_CODE đang lẫn cả TÊN
     * ("Bộ Tài Chính") lẫn MÃ ("BTC") — 19/32 dòng trên DB test là tên. Trước đây
     * {@code cleanMinistryCode} chỉ cắt hậu tố " - " chứ không đối chiếu danh mục, còn đường
     * nhập từ file chỉ kiểm độ dài ≤ 20, nên chuỗi nào cũng lọt. Hệ quả: multiselect trên
     * popup Cập nhật/Nhân bản không tra được nhãn cho giá trị đã lưu nên hiển thị rỗng; bản
     * ghi mang cả "BTC" lẫn "Bộ Tài Chính" thì nhìn như 2 lần cùng một Bộ.
     *
     * Chấp nhận cả MÃ lẫn TÊN để đường nhập từ file và dữ liệu cũ vẫn lưu lại được;
     * cái gì không tra ra thì trả về qua {@code unknownOut} cho nơi gọi quyết định.
     *
     * @param unknownOut nơi gom các giá trị không tra được (không bao giờ null hoá)
     */
    private List<String> resolveMinistryCodes(List<String> rawCodes, List<String> unknownOut) {
        if (rawCodes == null || rawCodes.isEmpty()) {
            return new ArrayList<>();
        }

        List<ApDomain> domains;
        try {
            domains = apDomainRepository.findByTypeActive("MINISTRY");
        } catch (Exception e) {
            // Không tra được danh mục thì giữ nguyên đầu vào, không chặn người dùng lưu.
            log.warn("Không tải được AP_DOMAIN MINISTRY, bỏ qua bước chuẩn hoá mã Bộ/ngành: {}", e.getMessage());
            return rawCodes.stream().distinct().toList();
        }

        // Danh mục rỗng (chưa seed, hoặc query bị lọc mất) thì KHÔNG được coi mọi mã là sai —
        // làm vậy là chặn đứng mọi thao tác lưu. Không đối chiếu được thì cho qua nguyên trạng.
        if (domains == null || domains.isEmpty()) {
            log.warn("AP_DOMAIN MINISTRY rỗng — bỏ qua bước chuẩn hoá mã Bộ/ngành");
            return rawCodes.stream().distinct().toList();
        }

        Map<String, String> byCode = new HashMap<>();
        Map<String, String> byName = new HashMap<>();
        indexMinistryDomains(domains, byCode, byName);

        List<String> resolved = new ArrayList<>();
        for (String raw : rawCodes) {
            String key = normalizeForMatch(raw);
            if (key.isEmpty()) {
                continue;
            }
            String code = byCode.getOrDefault(key, byName.get(key));
            if (code == null) {
                unknownOut.add(raw);
            } else if (!resolved.contains(code)) {
                resolved.add(code);
            }
        }
        return resolved;
    }

    private void indexMinistryDomains(List<ApDomain> domains, Map<String, String> byCode, Map<String, String> byName) {
        for (ApDomain d : domains) {
            if (d.getCode() == null) {
                continue;
            }
            byCode.put(normalizeForMatch(d.getCode()), d.getCode().trim());
            if (d.getName() != null) {
                byName.put(normalizeForMatch(d.getName()), d.getCode().trim());
            }
        }
    }

    /**
     * Quy mã Bộ/ngành lúc ĐỌC ra cho client — DTNN_2026_PM-139 / -137.
     *
     * Dữ liệu cũ trên DB đang lẫn TÊN ("Bộ Tài Chính") ở cột mã; multiselect của popup
     * Cập nhật/Nhân bản so theo CODE nên không tra được nhãn và hiển thị rỗng. Quy ngay ở
     * tầng đọc để giao diện đúng mà không phải chờ dọn dữ liệu.
     *
     * Khác {@link #resolveMinistryCodes}: ở đây giá trị không tra được thì GIỮ NGUYÊN,
     * tuyệt đối không bỏ đi — mất dữ liệu lúc đọc còn khó lần ra hơn hiển thị sai.
     */
    private List<String> normalizeMinistryCodesForRead(List<String> stored) {
        if (stored == null || stored.isEmpty()) {
            return stored == null ? new ArrayList<>() : stored;
        }
        List<String> unknown = new ArrayList<>();
        List<String> resolved = resolveMinistryCodes(stored, unknown);
        for (String u : unknown) {
            if (!resolved.contains(u)) {
                resolved.add(u);
            }
        }
        return resolved;
    }

    private String cleanMinistryCode(String code) {
        if (code == null) return "";
        String trimmed = code.trim();
        if (trimmed.contains(" - ")) {
            trimmed = trimmed.split(" - ")[0].trim();
        } else if (trimmed.contains("-")) {
            trimmed = trimmed.split("-")[0].trim();
        }
        return trimmed;
    }

    private void saveCategoryMinistries(Long goodsCategoryId, List<String> ministryCodes, String currentUser) {
        if (ministryCodes == null || ministryCodes.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<GoodsCategoryMinistry> entities = new ArrayList<>();
        int order = 1;
        for (String code : ministryCodes) {
            entities.add(GoodsCategoryMinistry.builder()
                    .goodsCategoryId(goodsCategoryId)
                    .ministryCode(code)
                    .sortOrder(order++)
                    .createdBy(currentUser)
                    .createdAt(now)
                    .updatedBy(currentUser)
                    .updatedAt(now)
                    .build());
        }
        goodsCategoryMinistryRepository.saveAll(entities);
    }

    private void saveAttachments(Long categoryId, List<GoodsCategoryDto.AttachmentDto> attachments) {
        if (CollectionUtils.isEmpty(attachments) || categoryId == null) {
            return;
        }
        String username = currentUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        for (GoodsCategoryDto.AttachmentDto att : attachments) {
            saveAttachment(categoryId, att, username, now);
        }
    }

    private void saveAttachment(Long categoryId, GoodsCategoryDto.AttachmentDto att, String username, LocalDateTime now) {
        if (att == null) {
            return;
        }
        if (att.getDocumentId() != null) {
            linkExistingDocument(categoryId, att, username, now);
            return;
        }

        String fileName = pickTrimmed(att.getFileName(), att.getName());
        String key = pickTrimmed(att.getFileUrl(), att.getKey());
        String content = att.getContent() != null ? att.getContent().trim() : "";
        if (fileName.isEmpty() && key.isEmpty() && content.isEmpty()) {
            return;
        }

        Document doc = Document.builder()
                .documentName(fileName.isEmpty() ? "Attachment" : fileName)
                .documentType(LINK_ROLE_ATTACHMENT)
                .description(content)
                .status(1)
                .createdBy(username)
                .createdAt(now)
                .build();
        doc = documentRepository.save(doc);

        DocumentFile docFile = DocumentFile.builder()
                .documentId(doc.getDocumentId())
                .fileName(fileName)
                .filePath(key)
                .fileSize(resolveFileSize(att))
                .uploadedBy(username)
                .uploadedAt(now)
                .build();
        docFile = documentFileRepository.save(docFile);

        DocumentLink link = DocumentLink.builder()
                .documentId(doc.getDocumentId())
                .objectType(OBJECT_TYPE_GOODS_CATEGORY)
                .objectId(categoryId)
                .linkRole(LINK_ROLE_ATTACHMENT)
                .createdBy(username)
                .createdAt(now)
                .build();
        link = documentLinkRepository.save(link);

        att.setLinkId(link.getLinkId());
        att.setDocumentId(doc.getDocumentId());
        att.setFileId(docFile.getFileId());
        att.setContent(content);
    }

    /** Tệp đã có DOCUMENT sẵn (chọn lại từ kho tài liệu): chỉ tạo thêm liên kết nếu loại hàng hóa này chưa có. */
    private void linkExistingDocument(Long categoryId, GoodsCategoryDto.AttachmentDto att, String username,
                                      LocalDateTime now) {
        List<DocumentLink> existingLinks = documentLinkRepository.findByObjectTypeAndObjectId(
                OBJECT_TYPE_GOODS_CATEGORY, categoryId);
        boolean linkExists = existingLinks.stream()
                .anyMatch(l -> att.getDocumentId().equals(l.getDocumentId()));
        if (!linkExists) {
            DocumentLink link = DocumentLink.builder()
                    .documentId(att.getDocumentId())
                    .objectType(OBJECT_TYPE_GOODS_CATEGORY)
                    .objectId(categoryId)
                    .linkRole(LINK_ROLE_ATTACHMENT)
                    .createdBy(username)
                    .createdAt(now)
                    .build();
            link = documentLinkRepository.save(link);
            att.setLinkId(link.getLinkId());
        }
    }

    /** Ưu tiên giá trị chính (đã trim, kể cả rỗng); chỉ khi null mới dùng giá trị dự phòng; cả hai null thì rỗng. */
    private static String pickTrimmed(String primary, String fallback) {
        if (primary != null) {
            return primary.trim();
        }
        return fallback != null ? fallback.trim() : "";
    }

    private static Long resolveFileSize(GoodsCategoryDto.AttachmentDto att) {
        if (att.getFileSize() != null) {
            return att.getFileSize();
        }
        return att.getSize() != null ? att.getSize() : 0L;
    }

    private void syncAttachments(Long categoryId, List<GoodsCategoryDto.AttachmentDto> attachments) {
        if (categoryId == null) return;

        List<DocumentLink> oldLinks = documentLinkRepository.findByObjectTypeAndObjectId(
                OBJECT_TYPE_GOODS_CATEGORY, categoryId);

        Set<Long> keptDocIds = collectKeptDocIds(attachments);

        if (!CollectionUtils.isEmpty(oldLinks)) {
            for (DocumentLink link : oldLinks) {
                Long oldDocId = link.getDocumentId();
                if (oldDocId != null && !keptDocIds.contains(oldDocId)) {
                    deleteAttachmentQuietly(link, oldDocId);
                }
            }
        }

        if (!CollectionUtils.isEmpty(attachments)) {
            List<GoodsCategoryDto.AttachmentDto> newAttachments = attachments.stream()
                    .filter(att -> att != null && att.getDocumentId() == null)
                    .toList();
            saveAttachments(categoryId, newAttachments);
        }
    }

    /** Tập documentId được giữ lại; đồng thời cập nhật mô tả (content) của tài liệu nếu client gửi kèm. */
    private Set<Long> collectKeptDocIds(List<GoodsCategoryDto.AttachmentDto> attachments) {
        Set<Long> keptDocIds = new HashSet<>();
        if (CollectionUtils.isEmpty(attachments)) {
            return keptDocIds;
        }
        for (GoodsCategoryDto.AttachmentDto att : attachments) {
            if (att == null) {
                continue;
            }
            if (att.getDocumentId() != null) {
                keptDocIds.add(att.getDocumentId());
                updateDocumentDescription(att.getDocumentId(), att);
            } else if (att.getFileId() != null) {
                documentFileRepository.findById(att.getFileId())
                        .ifPresent(df -> {
                            if (df.getDocumentId() != null) {
                                keptDocIds.add(df.getDocumentId());
                                att.setDocumentId(df.getDocumentId());
                                updateDocumentDescription(df.getDocumentId(), att);
                            }
                        });
            }
        }
        return keptDocIds;
    }

    private void updateDocumentDescription(Long documentId, GoodsCategoryDto.AttachmentDto att) {
        if (att.getContent() != null) {
            documentRepository.findById(documentId).ifPresent(d -> {
                d.setDescription(att.getContent().trim());
                documentRepository.save(d);
            });
        }
    }

    private void deleteAttachmentQuietly(DocumentLink link, Long oldDocId) {
        try {
            documentLinkRepository.delete(link);
            documentLinkRepository.flush();

            List<DocumentFile> files = documentFileRepository.findByDocumentId(oldDocId);
            if (!files.isEmpty()) {
                documentFileRepository.deleteAll(files);
            }
            documentRepository.deleteById(oldDocId);
        } catch (Exception e) {
            log.warn("Lỗi khi xóa document {}: {}", oldDocId, e.getMessage());
        }
    }

    private Map<Long, List<GoodsCategoryDto.AttachmentDto>> batchLoadAttachments(List<Long> ids) {
        if (CollectionUtils.isEmpty(ids)) return Collections.emptyMap();
        List<DocumentLink> links = documentLinkRepository.findByObjectTypeAndObjectIdIn(OBJECT_TYPE_GOODS_CATEGORY, ids);
        if (CollectionUtils.isEmpty(links)) return Collections.emptyMap();

        List<Long> docIds = links.stream().map(DocumentLink::getDocumentId).filter(Objects::nonNull).distinct().toList();
        if (docIds.isEmpty()) return Collections.emptyMap();

        Map<Long, Document> docMap = new HashMap<>();
        for (Document d : documentRepository.findAllById(docIds)) {
            docMap.put(d.getDocumentId(), d);
        }

        Map<Long, List<DocumentFile>> fileMap = new HashMap<>();
        for (Long docId : docIds) {
            List<DocumentFile> files = documentFileRepository.findByDocumentId(docId);
            if (files != null && !files.isEmpty()) {
                fileMap.put(docId, files);
            }
        }

        Map<Long, List<GoodsCategoryDto.AttachmentDto>> result = new HashMap<>();
        for (DocumentLink link : links) {
            addLinkAttachments(link, docMap, fileMap, result);
        }
        return result;
    }

    /** Một liên kết -> 1 AttachmentDto cho mỗi tệp; tài liệu không có tệp thì 1 dòng theo tên tài liệu. */
    private void addLinkAttachments(DocumentLink link, Map<Long, Document> docMap,
                                    Map<Long, List<DocumentFile>> fileMap,
                                    Map<Long, List<GoodsCategoryDto.AttachmentDto>> result) {
        Long docId = link.getDocumentId();
        Document doc = docMap.get(docId);
        String content = doc != null && doc.getDescription() != null ? doc.getDescription() : "";
        List<DocumentFile> files = fileMap.get(docId);
        if (files != null && !files.isEmpty()) {
            for (DocumentFile f : files) {
                result.computeIfAbsent(link.getObjectId(), k -> new ArrayList<>()).add(
                        GoodsCategoryDto.AttachmentDto.builder()
                                .linkId(link.getLinkId())
                                .documentId(docId)
                                .fileId(f.getFileId())
                                .content(content)
                                .fileName(f.getFileName())
                                .fileUrl(f.getFilePath())
                                .fileSize(f.getFileSize())
                                .contentType("application/octet-stream")
                                .build()
                );
            }
        } else if (doc != null) {
            result.computeIfAbsent(link.getObjectId(), k -> new ArrayList<>()).add(
                    GoodsCategoryDto.AttachmentDto.builder()
                            .linkId(link.getLinkId())
                            .documentId(docId)
                            .content(content)
                            .fileName(doc.getDocumentName())
                            .contentType("application/octet-stream")
                            .build()
            );
        }
    }

    private List<GoodsCategoryDto.AttachmentDto> loadAttachments(Long categoryId) {
        if (categoryId == null) return new ArrayList<>();
        Map<Long, List<GoodsCategoryDto.AttachmentDto>> map = batchLoadAttachments(Collections.singletonList(categoryId));
        return map.getOrDefault(categoryId, new ArrayList<>());
    }

    private GoodsCategoryDto toDtoWithExtra(GoodsCategory entity, List<String> ministryCodes) {
        GoodsCategoryDto dto = goodsCategoryMapper.toDto(entity);
        List<String> codes = ministryCodes != null ? ministryCodes : new ArrayList<>();
        dto.setMinistryCodes(codes);
        dto.setMinistryCode(!codes.isEmpty() ? String.join(",", codes) : null);
        if (entity.getId() != null) {
            dto.setAttachments(loadAttachments(entity.getId()));
        } else {
            dto.setAttachments(new ArrayList<>());
        }
        return dto;
    }
}