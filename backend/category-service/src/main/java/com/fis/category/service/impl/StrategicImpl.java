package com.fis.category.service.impl;

import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.dto.GoodsDto;
import com.fis.category.dto.StrategicDto;
import com.fis.category.entity.*;
import com.fis.category.model.mapper.StrategicMapper;
import com.fis.category.model.request.StrategicFilterRequest;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.repository.StrategicRepository;
import com.fis.category.repository.WarehouseRepository;
import com.fis.category.service.StrategicService;
import com.fis.category.specification.StrategicSpecification;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class StrategicImpl extends BaseServiceImpl<Strategic,Long, StrategicRepository>
        implements StrategicService {

    private static final String ACTIVE_STATUS_LABEL = "Hiệu lực";
    private static final String DATE_FORMAT_DD_MM_YYYY = "dd/MM/yyyy";
    private static final String[] EXPORT_HEADERS = {
            "Mã chiến lược", "Tên chiến lược", "Loại hàng hóa","Tên hàng hóa","Mã hàng hóa",
            "Năm kế hoạch", "Thời hạn từ","Thời hạn đến","Đơn vị phụ trách","Mục tiêu dự trữ ","Trạng thái","Nội dung","Ngày cập nhật","Người cập nhật" };

    private final MessageHelper messageHelper;
    private final StrategicMapper strategicMapper;
    private final WarehouseRepository warehouseRepo;
    private final GoodsCategoryRepository goodsCategoryRepo;
    private final GoodsRepository goodsRepo;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<StrategicDto> searchStrategic(SearchRequest<StrategicFilterRequest> request){
        StrategicFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new StrategicFilterRequest();

        Specification<Strategic> specification = StrategicSpecification.hasCode(filter.getCode())
                .and(StrategicSpecification.hasName(filter.getName()))
                .and(StrategicSpecification.hasStatus(filter.getStatus()))
                .and(StrategicSpecification.hasKeyword(filter.getKeyword()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<Strategic> result = repo.findAll(specification, pageable);
        List<StrategicDto> content = result.getContent().stream().map(strategicMapper::toStrategicDto).toList();

                            // ---- Enrich tên warehouse ----
        Set<Long> unitIds = content.stream()
                .map(StrategicDto::getResponsibleUnit)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (!unitIds.isEmpty()) {
            Map<Long, String> nameByUnitId = warehouseRepo.findAllById(unitIds).stream()
                    .collect(Collectors.toMap(Warehouse::getId, Warehouse::getName));

            content.forEach(dto -> dto.setResponsibleUnitName(
                    nameByUnitId.get(dto.getResponsibleUnit())
            ));
        }
                        // -------------------------------

                        // ---- Enrich tên goodsCategory ----
        Set<Long> categoryIds = content.stream()
                .map(StrategicDto::getCategoryCode)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (!categoryIds.isEmpty()) {
            Map<Long, String> nameByCategoryId = goodsCategoryRepo.findAllById(categoryIds).stream()
                    .collect(Collectors.toMap(GoodsCategory::getId, GoodsCategory::getCategoryName));

            content.forEach(dto -> dto.setCategoryName(
                    nameByCategoryId.get(dto.getCategoryCode())
            ));
        }
                        // -------------------------------

                        // ---- Enrich tên goodsName & goodsCode ----
        Set<Long> goodsIds = content.stream()
                .map(StrategicDto::getGoodsId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (!goodsIds.isEmpty()) {
            Map<Long, Goods> goodsById = goodsRepo.findAllById(goodsIds).stream()
                    .collect(Collectors.toMap(Goods::getGoodsId, Function.identity()));

            content.forEach(dto -> {
                Goods goods = goodsById.get(dto.getGoodsId());
                if (goods != null) {
                    dto.setGoodsName(goods.getGoodsName());
                    dto.setGoodsCode(goods.getGoodsCode());
                }
            });
        }
                        // -------------------------------

        return PageableResponse.<StrategicDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();

    }

    @Override
    public List<GoodsDto> goodsNameAndCode(Long categoryCode){
        if (categoryCode == null) {
            return Collections.emptyList();
        }
        List<Goods> goodsList = repo.findNameAndCodeByCategoryCode(categoryCode);

        return goodsList.stream()
                .map(g -> GoodsDto.builder()
                        .id(g.getGoodsId())
                        .name(g.getGoodsName())
                        .code(g.getGoodsCode())
                        .build())
                .toList();
    }

    @Override
    public void deleteStrategic(Long id){
        log.info("Bắt đầu xóa chiến lược: {}", id);

        Strategic existing = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("strategic.message.notFound", id)));

        existing.setStatus(0);
        log.info("Xóa chiến thành công: {}", id);
    }

    @Override
    public StrategicDto updateStrategic(StrategicDto dto) {
        log.info("Bắt đầu cập nhật chiến lược: {}", dto.getStrategicId());

        if (dto.getStrategicId() == null) {
            throw new ValidationException(messageHelper.getMessage("strategic.validation.id.required"));
        }
        validateCommon(dto);

        Strategic existing = repo.findById(dto.getStrategicId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("strategic.message.notFound", dto.getStrategicId())));

        // Mã (code) readonly khi update — KHÔNG set lại existing.setCode(...)
        existing.setName(dto.getName());
        existing.setCategoryCode(dto.getCategoryCode());
        existing.setGoodsId(dto.getGoodsId());
        existing.setContent(dto.getContent());
        existing.setPlanningYear(dto.getPlanningYear());
        existing.setStartingFrom(dto.getStartingFrom());
        existing.setStartingTo(dto.getStartingTo());
        existing.setReserveTarget(dto.getReserveTarget());
        existing.setResponsibleUnit(dto.getResponsibleUnit());
        existing.setStatus(dto.getStatus());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());

        Strategic updated = repo.save(existing);


        log.info("Cập nhật chiến lược thành công: {}", updated.getStrategicId());
        return strategicMapper.toStrategicDto(updated);
    }

    @Override
    public StrategicDto createStrategic(StrategicDto dto){
        log.info("Bắt đầu tạo chiến lược: {}", dto.getCode());
        validateCommon(dto);

        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCode(dto.getCode())))) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.code.duplicate", dto.getCode()));
        }
        Strategic entity = strategicMapper.toStrategicEntity(dto);
        entity.setStrategicId(null);
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setCreatedBy(CoreUtils.getUsername());
        Strategic saved=repo.save(entity);
        log.info("Tạo chiến lược thành công: {}", saved.getStrategicId());
        return strategicMapper.toStrategicDto(saved);
    }

    @Override
    public List<StrategicDto> importExcel(MultipartFile file){
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("strategic.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".xlsx")) {
            throw new ValidationException(messageHelper.getMessage("strategic.validation.file.invalidFormat"));
        }

        List<Strategic> toSave = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            String username = CoreUtils.getUsername();
            LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Strategic entity = importExcelRow(sheet.getRow(i), i, formatter, username, now);
                if (entity != null) {
                    toSave.add(entity);
                }
            }
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception e) {
            log.error("Lỗi khi import Excel chiến lược: {}", e.getMessage(), e);
            throw new ValidationException(messageHelper.getMessage("strategic.validation.file.invalidFormat"));
        }

        List<Strategic> saved = repo.saveAll(toSave);
        // Chỉ ghi lại checklist cho dòng Excel CÓ cột checklist; ô trống -> giữ nguyên dữ liệu cũ.
        log.info("Import Excel chiến lược thành công - số lượng: {}", saved.size());
        return strategicMapper.toStrategicDtos(saved);
    }

    private Strategic importExcelRow(Row row, int rowIndex, DataFormatter formatter,
                                     String username, LocalDateTime now) {
        if (row == null) {
            return null;
        }
        String code = formatter.formatCellValue(row.getCell(0)).trim();
        if (ValidationUtils.isNullOrEmpty(code)) {
            return null;
        }

        String name = formatter.formatCellValue(row.getCell(1)).trim();
        String categoryCodeRaw = formatter.formatCellValue(row.getCell(2)).trim();
        String goodsIdRaw = formatter.formatCellValue(row.getCell(3)).trim();
        String planningYearRaw = formatter.formatCellValue(row.getCell(5)).trim();
        LocalDate startingFrom = getDateCell(row.getCell(6), rowIndex, "startingFrom");
        LocalDate startingTo = getDateCell(row.getCell(7), rowIndex, "startingTo");
        String responsibleUnitRaw = formatter.formatCellValue(row.getCell(8)).trim();
        String reserveTargetRaw = formatter.formatCellValue(row.getCell(9)).trim();

        Long goodsId = parseLong(goodsIdRaw, rowIndex, "goodsId");
        Long categoryCode = parseLong(categoryCodeRaw, rowIndex, "categoryCode");
        Integer planningYear = parseInteger(planningYearRaw, rowIndex, "planningYear");
        Long responsibleUnit = parseLong(responsibleUnitRaw, rowIndex, "responsibleUnit");
        BigDecimal reserveTarget = parseBigDecimal(reserveTargetRaw, rowIndex, "reserveTarget");
        Integer status = parseStatus(formatter.formatCellValue(row.getCell(10)).trim());
        String content = formatter.formatCellValue(row.getCell(11)).trim();
        Strategic entity = repo.findByCode(code).orElse(null);

        if (entity == null) {
            entity = Strategic.builder()
                    .code(code)
                    .status(status != null ? status : 1)
                    .createdAt(now)
                    .createdBy(username)
                    .build();
        } else {
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(username);
            if (status != null) {
                entity.setStatus(status);
            }
        }
        entity.setName(name);
        entity.setCategoryCode(categoryCode);
        entity.setGoodsId(goodsId);
        entity.setPlanningYear(planningYear);
        entity.setStartingFrom(startingFrom);
        entity.setStartingTo(startingTo);
        entity.setResponsibleUnit(responsibleUnit);
        entity.setReserveTarget(reserveTarget);
        entity.setContent(content);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(username);
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setCreatedBy(username);
        return entity;
    }

    @Override
    public byte[] generateTemplateExcel() {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Mau");

            // Danh sách tiêu đề cột theo đúng file mẫu
            String[] headers = {
                    "Mã chiến lược",
                    "Tên chiến lược",
                    "Loại hàng hóa",
                    "Tên hàng hóa",
                    "Mã hàng hóa",
                    "Năm kế hoạch",
                    "Thời hạn từ",
                    "Thời hạn đến",
                    "Đơn vị phụ trách",
                    "Mục tiêu dự trữ",
                    "Trạng thái",
                    "Nội dung",
            };

            // Style cho dòng tiêu đề (in đậm + nền xám nhạt + border)
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            // Style cho dòng dữ liệu mẫu (chữ nghiêng, màu xanh nhạt để phân biệt)
            CellStyle sampleStyle = workbook.createCellStyle();
            Font sampleFont = workbook.createFont();
            sampleFont.setItalic(true);
            sampleFont.setColor(IndexedColors.BLUE_GREY.getIndex());
            sampleStyle.setFont(sampleFont);
            sampleStyle.setBorderBottom(BorderStyle.THIN);
            sampleStyle.setBorderTop(BorderStyle.THIN);
            sampleStyle.setBorderLeft(BorderStyle.THIN);
            sampleStyle.setBorderRight(BorderStyle.THIN);
            sampleStyle.setAlignment(HorizontalAlignment.CENTER);
            sampleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            sampleStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            sampleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Tạo dòng đầu tiên (row index 0) chứa tiêu đề
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Tạo dòng thứ hai (row index 1) chứa dữ liệu mẫu
            Object[] sampleData = {
                    "CL-2026-LT-01",
                    "Chiến lược dự trữ lương thực miền Bắc 2026",
                    38,
                    1,
                    101,
                    2026,
                    "25/12/2026",
                    "26/12/2026",
                    5,
                    5000,
                    ACTIVE_STATUS_LABEL,
                    "nội dung ghi tự do",
            };

            Row sampleRow = sheet.createRow(1);
            for (int i = 0; i < sampleData.length; i++) {
                Cell cell = sampleRow.createCell(i);
                Object value = sampleData[i];
                if (value instanceof Integer integerValue) {
                    cell.setCellValue(integerValue);
                } else {
                    cell.setCellValue(String.valueOf(value));
                }
                cell.setCellStyle(sampleStyle);
            }

            // Tự động co giãn độ rộng cột theo nội dung (tính cả dòng mẫu)
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                // Thêm chút khoảng đệm để không bị sát chữ
                int currentWidth = sheet.getColumnWidth(i);
                sheet.setColumnWidth(i, currentWidth + 500);
            }

            // Cố định dòng tiêu đề + dòng mẫu khi cuộn
            sheet.createFreezePane(0, 2);

            workbook.write(out);
            return out.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Lỗi khi tạo file Excel mẫu", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportToExcel(List<StrategicDto> listData){
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Strategic");

            // Style định dạng ngày dd/MM/yyyy
            CreationHelper createHelper = workbook.getCreationHelper();
            CellStyle dateCellStyle = workbook.createCellStyle();
            dateCellStyle.setDataFormat(createHelper.createDataFormat().getFormat(DATE_FORMAT_DD_MM_YYYY));

            // Style định dạng ngày dd/MM/yyyy HH:mm:ss
            CellStyle dateTimeCellStyle = workbook.createCellStyle();
            dateTimeCellStyle.setDataFormat(createHelper.createDataFormat().getFormat("dd/MM/yyyy HH:mm:ss"));

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                headerRow.createCell(i).setCellValue(EXPORT_HEADERS[i]);
            }

            int rowIdx = 1;
            for (StrategicDto dto : listData) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(dto.getCode());
                row.createCell(1).setCellValue(dto.getName());
                row.createCell(2).setCellValue(dto.getCategoryName());
                row.createCell(3).setCellValue(dto.getGoodsName());
                row.createCell(4).setCellValue(dto.getGoodsCode());
                row.createCell(5).setCellValue(dto.getPlanningYear());
                Cell fromCell = row.createCell(6);
                if (dto.getStartingFrom() != null) {
                    fromCell.setCellValue(dto.getStartingFrom());
                    fromCell.setCellStyle(dateCellStyle);
                }

                Cell toCell = row.createCell(7);
                if (dto.getStartingTo() != null) {
                    toCell.setCellValue(dto.getStartingTo());
                    toCell.setCellStyle(dateCellStyle);
                }
                row.createCell(8).setCellValue(dto.getResponsibleUnitName());
                row.createCell(9).setCellValue(
                        dto.getReserveTarget() != null ? dto.getReserveTarget().doubleValue() : 0
                );
                row.createCell(10)
                        .setCellValue(SheetLegacyCodes.CatStatus.label(dto.getStatus()));
                row.createCell(11).setCellValue(dto.getContent());

                Cell updateAtCell = row.createCell(12);
                if (dto.getUpdatedAt() != null) {
                    updateAtCell.setCellValue(dto.getUpdatedAt()); // LocalDateTime
                    updateAtCell.setCellStyle(dateTimeCellStyle);
                }

                row.createCell(13).setCellValue(dto.getUpdatedBy());
            }



            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            log.info("Xuất Excel chiến lợc thành công - số lượng: {}", listData.size());
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Export Excel failed: " + e.getMessage(), e);
        }
    }

    // ===================== helpers =====================
    private void validateCommon(StrategicDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getCode())) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.code.required"));
        }
        if (dto.getCode().length() > 50) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.code.maxLength"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.name.required"));
        }
        if (dto.getName().length() > 100) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.name.maxLength"));
        }

        if (dto.getPlanningYear() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.planningYear.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getStartingFrom())) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.startingFrom.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getStartingTo())) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.startingTo.required"));
        }

        if (dto.getReserveTarget() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.reserveTarget.required"));
        }

        if (dto.getReserveTarget().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.reserveTarget.negative"));
        }

        if (dto.getReserveTarget().toPlainString().length() > 50) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.reserveTarget.maxLength"));
        }

        if (dto.getContent() != null && dto.getContent().length() > 1000) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.content.maxLength"));
        }
    }
    private Integer parseStatus(String raw) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null;
        }
        String v = raw.trim();
        if ("1".equals(v) || v.equalsIgnoreCase(ACTIVE_STATUS_LABEL) || v.equalsIgnoreCase("active")) {
            return 1;
        }
        if ("0".equals(v) || v.equalsIgnoreCase("Hết hiệu lực") || v.equalsIgnoreCase("inactive")) {
            return 0;
        }
        if ("3".equals(v) || v.equalsIgnoreCase("Chưa hiệu lực")) {
            return SheetLegacyCodes.CatStatus.NOT_YET_EFFECTIVE;
        }
        return null;
    }

    private Integer parseInteger(String raw, int rowIndex, String field) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null; // ô trống -> không set / giữ nguyên giá trị cũ
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.invalidNumber", rowIndex + 1, field));
        }
    }
    private Long parseLong(String raw, int rowIndex, String field) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.invalidNumber", rowIndex + 1, field));
        }
    }
    private BigDecimal parseBigDecimal(String raw, int rowIndex, String field) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null;
        }
        try {
            // Nếu Excel có định dạng số kiểu "1,000.50" cần replace dấu phẩy trước khi parse
            return new BigDecimal(raw.replace(",", ""));
        } catch (NumberFormatException e) {
            throw new ValidationException(
                    messageHelper.getMessage("strategic.validation.invalidBigDecimal", rowIndex + 1, field));
        }
    }

    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern(DATE_FORMAT_DD_MM_YYYY),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
    };

    private LocalDate parseDate(String raw, int rowIndex, String field) {
        if (ValidationUtils.isNullOrEmpty(raw)) {
            return null;
        }
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(raw, fmt);
            } catch (DateTimeParseException ignored) {
                // thử format tiếp theo
            }
        }
        throw new ValidationException(
                messageHelper.getMessage("strategic.validation.invalidDate", rowIndex + 1, field));
    }

    private LocalDate getDateCell(Cell cell, int rowIndex, String field) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();

        if (type == CellType.BLANK) {
            return null;
        }
        // Ô định dạng Date (hoặc công thức trả về ngày) -> lấy giá trị thật
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        // Ô text (General / Text) -> parse chuỗi như cũ
        String raw = new DataFormatter().formatCellValue(cell).trim();
        return parseDate(raw, rowIndex, field);
    }

}
