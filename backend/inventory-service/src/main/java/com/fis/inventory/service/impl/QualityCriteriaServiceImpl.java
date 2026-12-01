package com.fis.inventory.service.impl;

import com.fis.inventory.constants.QualityApplyScope;
import com.fis.inventory.dto.QualityCriteriaImportResultDto;
import com.fis.inventory.dto.QualityCriteriaItemDto;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.QualityCriteriaItem;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.entity.QualityCriteriaSetMethod;
import com.fis.inventory.entity.RegulationType;
import com.fis.inventory.model.mapper.QualityCriteriaMapper;
import com.fis.inventory.model.request.QualityCriteriaSetFilterRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetMethodRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.RegulationTypeRepository;
import com.fis.inventory.service.QualityCriteriaService;
import com.fis.inventory.specification.QualityCriteriaSetSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.text.Normalizer;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ danh mục Bộ chỉ tiêu chất lượng — dùng chung cho màn "Yêu cầu về chất lượng hàng"
 * (CRITERIA_GROUP = HANG) và màn "Yêu cầu về nhà kho" (CRITERIA_GROUP = KHO).
 *
 * <p>Từ md 21/10 màn HANG theo cùng mô hình với màn KHO (md 12/10): mỗi bộ gắn đúng 1 tên hàng CẤP CUỐI của Danh mục
 * hàng DTQG; "Mã bộ chỉ tiêu" hiển thị là Mã hàng DTQG (có thể lặp) còn {@code CRITERIA_CODE} là mã nội bộ duy nhất tự
 * sinh; Loại hàng, Ngày hiệu lực, Văn bản pháp lý do server ép theo hàng/ngày lưu. Khác biệt còn lại giữa hai màn:
 * Hình thức bảo quản (chỉ KHO) và tiền tố mã nội bộ.</p>
 *
 * <p>Điểm dễ sai nếu đọc lướt:</p>
 * <ol>
 *   <li><b>Trạng thái hiệu lực KHÔNG do client quyết và KHÔNG lưu.</b> Bộ hết hiệu lực khi Ngày hết hiệu lực nhỏ hơn
 *       ngày hiện tại — tính LÚC ĐỌC từ {@code EXPIRY_DATE} ({@link #validityOf}, {@code hasValidity}), nên bộ quá hạn
 *       tự chuyển Hết hiệu lực mà không cần job. Cột {@code STATUS} của bảng chỉ còn là <b>cờ xóa mềm</b>
 *       (1 = còn, 0 = đã xóa): bộ đã xóa không hiện ở danh sách (md 21/10), khác với bộ hết hiệu lực.</li>
 *   <li><b>Tên loại hàng / tên hàng hóa là field CHỈ ĐỌC</b>, tra theo LÔ từ GOODS_CATEGORY và GOODS
 *       lúc trả về ({@link #enrich}). Bảng chỉ lưu khóa; client gửi kèm tên thì bị bỏ qua.</li>
 *   <li><b>criteriaGroup do backend ép</b> theo màn gọi (cột không có ô trên UI). Giá trị chốt
 *       2026-09-12 chỉ còn HANG | KHO; FE gửi mã cũ (LUONG_THUC/MUOI/VAT_TU) thì quy về HANG để dữ
 *       liệu không rơi khỏi cả hai màn.</li>
 * </ol>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class QualityCriteriaServiceImpl implements QualityCriteriaService {
    private static final String CRITERIA_SET_ID = "criteriaSetId";
    private static final String CRITERIA_SET_NOT_FOUND = "qualityCriteriaSet.notFound";
    private static final String IMPORT_ROW_PREFIX = "Dòng ";


    /**
     * 1 = hiệu lực. Dùng cho trạng thái của danh mục hàng/loại hàng và — với bảng bộ chỉ tiêu — cho cờ "CHƯA bị xóa mềm".
     * Trạng thái hiệu lực của bộ chỉ tiêu không lưu mà tính từ Ngày hết hiệu lực ({@link #validityOf}).
     */
    private static final int STATUS_ACTIVE = 1;
    /** 0 = hết hiệu lực; ở bảng bộ chỉ tiêu là cờ ĐÃ XÓA MỀM (xem javadoc lớp). */
    private static final int STATUS_INACTIVE = 0;
    /** 3 = chưa hiệu lực (CAT_STATUS của sheet BA): Ngày hiệu lực còn ở tương lai. Chỉ suy ra lúc đọc, không lưu. */
    static final int STATUS_NOT_YET_EFFECTIVE = 3;

    /** Bộ chỉ tiêu của HÀNG — màn "Yêu cầu về chất lượng hàng". */
    private static final String GROUP_GOODS = "HANG";
    /** Bộ chỉ tiêu của KHO — màn "Yêu cầu về nhà kho". */
    private static final String GROUP_WAREHOUSE = "KHO";

    /**
     * Mã nội bộ tự sinh của bộ: tiền tố + 4 chữ số (Danh-muc-chi-tieu-kho.md, prototype nextMaChiTieu). Mã hiển thị là
     * Mã hàng DTQG nên có thể lặp, còn cột CRITERIA_CODE UNIQUE toàn bảng cần một mã riêng cho mỗi bộ.
     */
    private static final String WAREHOUSE_CODE_PREFIX = "CTK-";
    private static final String GOODS_CODE_PREFIX = "CTH-";

    private final QualityCriteriaSetRepository criteriaSetRepository;
    private final QualityCriteriaItemRepository criteriaItemRepository;
    private final QualityCriteriaSetMethodRepository criteriaSetMethodRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsRepository goodsRepository;
    private final RegulationTypeRepository regulationTypeRepository;
    private final QualityCriteriaExcelHelper excelHelper;
    private final QualityCriteriaMapper criteriaMapper;
    private final MessageHelper messageHelper;

    @Override
    @Transactional(readOnly = true)
    public List<QualityCriteriaSetDto> getActiveSets(Long goodsCategoryId) {
        // "Đang hiệu lực" tính theo ngày hiện tại (không đọc cột STATUS): bộ đã quá hạn không được lọt vào dropdown.
        Specification<QualityCriteriaSet> specification = QualityCriteriaSetSpecification.notDeleted()
                .and(QualityCriteriaSetSpecification.hasValidity(STATUS_ACTIVE, today()))
                .and(QualityCriteriaSetSpecification.hasGoodsCategoryId(goodsCategoryId));
        var sets = criteriaSetRepository.findAll(specification, Sort.by(Sort.Direction.ASC, "criteriaSetName"));
        return enrich(new ArrayList<>(criteriaMapper.toSetDtos(sets)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<QualityCriteriaItemDto> getItems(Long criteriaSetId) {
        return criteriaMapper.toItemDtos(
                criteriaItemRepository.findByCriteriaSetIdOrderByItemIdAsc(criteriaSetId));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<QualityCriteriaSetDto> searchSets(
            SearchRequest<QualityCriteriaSetFilterRequest> request) {
        QualityCriteriaSetFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new QualityCriteriaSetFilterRequest();
        log.info("Tìm kiếm bộ chỉ tiêu chất lượng với filter: {}", filter);

        Specification<QualityCriteriaSet> specification = buildSpecification(filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, CRITERIA_SET_ID));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            // Nối khóa chính làm sort phá hòa: hai bản ghi cùng giá trị cột sắp xếp mà không có
            // tiêu chí phụ thì thứ tự giữa các trang không ổn định, dòng nhảy qua lại khi lật trang.
            // FE KHÔNG gửi kèm được vì mỗi bảng một tên khóa (gửi `id` -> Spring Data ném
            // "No property 'id' found for type ...").
            Sort sort = JpaOrderUtils.buildSort(request.getSorts())
                    .and(Sort.by(Sort.Direction.DESC, CRITERIA_SET_ID));
            pageable = PageRequest.of(page, size, sort);
        }

        Page<QualityCriteriaSet> sets = criteriaSetRepository.findAll(specification, pageable);
        List<QualityCriteriaSetDto> content = enrich(sets.getContent().stream()
                .map(this::toDtoWithMethods)
                .collect(Collectors.toCollection(ArrayList::new)));

        log.info("Tìm kiếm bộ chỉ tiêu chất lượng thành công - tổng: {}", sets.getTotalElements());
        return PageableResponse.<QualityCriteriaSetDto>builder()
                .content(content)
                .pageNumber(sets.getNumber())
                .pageSize(sets.getSize())
                .totalPages(sets.getTotalPages())
                .totalElements(sets.getTotalElements())
                .numberOfElements(sets.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public QualityCriteriaSetDto getSetById(Long criteriaSetId) {
        log.info("Lấy chi tiết bộ chỉ tiêu chất lượng: id={}", criteriaSetId);
        QualityCriteriaSet entity = findNotDeleted(criteriaSetId);
        return enrichOne(toDtoWithMethods(entity));
    }

    @Override
    public QualityCriteriaSetDto createSet(QualityCriteriaSetDto dto) {
        // Mã bộ chỉ tiêu TỰ SINH: ô trên form bị khóa (hiển thị là Mã hàng DTQG, không kiểm trùng) nên client gửi rỗng.
        // Sinh trước khi validate để các check bắt buộc/trùng mã chạy trên đúng mã sẽ lưu.
        if (ValidationUtils.isNullOrEmpty(dto.getCriteriaCode())) {
            dto.setCriteriaCode(nextInternalCode(internalCodePrefix(dto.getCriteriaGroup())));
        }
        log.info("Bắt đầu tạo bộ chỉ tiêu chất lượng: criteriaCode={}", dto.getCriteriaCode());
        // Ngày hiệu lực = NGÀY LƯU khi tạo (ô khoá trên form), không tin ngày client gửi.
        dto.setEffectiveDate(today());
        applyGoodsRules(dto, null);
        validateSet(dto, true);

        QualityCriteriaSet entity = criteriaMapper.toEntity(dto);
        entity.setCriteriaSetId(null);
        entity.setCriteriaGroup(normalizeGroup(dto.getCriteriaGroup()));
        // Điều kiện áp dụng: ghi mã mới (APPLY_COND 0/1), client cũ gửi NhapHang/XuatHang vẫn được quy về.
        entity.setApplyScope(QualityApplyScope.normalize(dto.getApplyScope()));
        // STATUS = cờ xóa mềm: bộ mới luôn là "chưa xóa". Hiệu lực/hết hiệu lực tính từ Ngày hết hiệu lực lúc đọc.
        entity.setStatus(STATUS_ACTIVE);
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        QualityCriteriaSet saved = criteriaSetRepository.save(entity);

        replaceMethods(saved.getCriteriaSetId(), dto.getPreservationMethods());

        log.info("Tạo bộ chỉ tiêu chất lượng thành công: id={}, criteriaCode={}",
                saved.getCriteriaSetId(), saved.getCriteriaCode());
        return enrichOne(toDtoWithMethods(saved));
    }

    @Override
    public QualityCriteriaSetDto updateSet(QualityCriteriaSetDto dto) {
        log.info("Bắt đầu cập nhật bộ chỉ tiêu chất lượng: id={}", dto.getCriteriaSetId());
        if (dto.getCriteriaSetId() == null) {
            throw new ValidationException(messageHelper.getMessage("qualityCriteriaSet.validation.id.required"));
        }
        QualityCriteriaSet existing = findNotDeleted(dto.getCriteriaSetId());
        // md: chỉ bộ Hiệu lực được sửa. FE đã ẩn nút Sửa của bộ hết hiệu lực, chặn ở đây vì gọi thẳng API vẫn ghi được.
        if (isExpired(existing.getExpiryDate())) {
            throw new ValidationException(messageHelper.getMessage("qualityCriteriaSet.validation.inactive"));
        }
        // Sửa: Mã bộ, Loại hàng, Tên hàng, Ngày hiệu lực là ô khoá — giữ giá trị đã lưu, chỉ để client điền khi bản ghi
        // cũ chưa có hàng/ngày.
        dto.setCriteriaCode(existing.getCriteriaCode());
        if (existing.getGoodsId() != null) {
            dto.setGoodsId(existing.getGoodsId());
        }
        if (existing.getEffectiveDate() != null) {
            dto.setEffectiveDate(existing.getEffectiveDate());
        }
        applyGoodsRules(dto, existing);
        validateSet(dto, false);

        // Load-then-copy: set từng field, KHÔNG map đè cả entity (giữ audit tạo + khóa chính).
        existing.setCriteriaSetName(dto.getCriteriaSetName());
        existing.setCriteriaGroup(normalizeGroup(dto.getCriteriaGroup()));
        existing.setGoodsCategoryId(dto.getGoodsCategoryId());
        existing.setGoodsId(dto.getGoodsId());
        existing.setWarehouseTypeId(dto.getWarehouseTypeId());
        existing.setApplyScope(QualityApplyScope.normalize(dto.getApplyScope()));
        existing.setRiceType(dto.getRiceType());
        existing.setBrokenRate(dto.getBrokenRate());
        existing.setVersion(dto.getVersion());
        existing.setEffectiveDate(dto.getEffectiveDate());
        existing.setExpiryDate(dto.getExpiryDate());
        existing.setLegalDoc(dto.getLegalDoc());
        existing.setNote(dto.getNote());
        // STATUS (cờ xóa mềm) giữ nguyên: bộ đã xóa không tới được đây, còn hiệu lực/hết hiệu lực tính từ ngày hết hạn.
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        QualityCriteriaSet saved = criteriaSetRepository.save(existing);

        replaceMethods(saved.getCriteriaSetId(), dto.getPreservationMethods());

        log.info("Cập nhật bộ chỉ tiêu chất lượng thành công: id={}", saved.getCriteriaSetId());
        return enrichOne(toDtoWithMethods(saved));
    }

    @Override
    public void deleteSet(Long criteriaSetId) {
        log.info("Bắt đầu xóa (mềm) bộ chỉ tiêu chất lượng: id={}", criteriaSetId);
        QualityCriteriaSet existing = findNotDeleted(criteriaSetId);
        // Xóa mềm = bộ (cùng chỉ tiêu con) không còn hiển thị; KHÔNG chuyển sang Hết hiệu lực (md 21/10).
        existing.setStatus(STATUS_INACTIVE);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        criteriaSetRepository.save(existing);
        log.info("Xóa (mềm) bộ chỉ tiêu chất lượng thành công: id={}", criteriaSetId);
    }

    @Override
    public List<QualityCriteriaItemDto> saveItems(Long criteriaSetId, List<QualityCriteriaItemDto> items) {
        log.info("Bắt đầu ghi đè dòng chỉ tiêu: criteriaSetId={}, số dòng={}",
                criteriaSetId, items == null ? 0 : items.size());
        QualityCriteriaSet set = findNotDeleted(criteriaSetId);
        // Bộ hết hiệu lực: prototype ẩn toàn bộ nút thêm/sửa/xóa chỉ tiêu con. Chặn thêm ở đây vì
        // ẩn nút mới chỉ là UI — gọi thẳng API vẫn ghi được.
        if (isExpired(set.getExpiryDate())) {
            throw new ValidationException(messageHelper.getMessage("qualityCriteriaSet.validation.inactive"));
        }

        // Ghi đè cả tập: xóa dòng cũ rồi insert lại theo đúng thứ tự FE gửi.
        criteriaItemRepository.deleteByCriteriaSetId(criteriaSetId);
        if (CollectionUtils.isEmpty(items)) {
            return List.of();
        }

        // Thứ tự dòng = thứ tự trong payload: bảng không có SORT_ORDER, insert lần lượt với
        // sequence allocationSize = 1 nên ITEM_ID tăng dần đúng thứ tự FE gửi (repo ORDER BY ITEM_ID).
        List<QualityCriteriaItem> entities = new ArrayList<>(items.size());
        Set<String> seenCodes = new HashSet<>();
        for (QualityCriteriaItemDto dto : items) {
            validateItem(dto, seenCodes);
            QualityCriteriaItem entity = criteriaMapper.toEntity(dto);
            entity.setItemId(null);
            entity.setCriteriaSetId(criteriaSetId);
            fillRuleFromRequirement(entity);
            entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            entity.setCreatedBy(CoreUtils.getUsername());
            entities.add(entity);
        }
        List<QualityCriteriaItem> saved = criteriaItemRepository.saveAll(entities);

        log.info("Ghi đè dòng chỉ tiêu thành công: criteriaSetId={}, số dòng={}", criteriaSetId, saved.size());
        return criteriaMapper.toItemDtos(saved);
    }

    // ----- Nhập / xuất Excel ---------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public byte[] exportSets(SearchRequest<QualityCriteriaSetFilterRequest> request) {
        QualityCriteriaSetFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new QualityCriteriaSetFilterRequest();
        log.info("Xuất danh sách bộ chỉ tiêu chất lượng với filter: {}", filter);
        boolean warehouseScope = isWarehouseGroup(filter.getCriteriaGroup());

        // Xuất theo ĐÚNG điều kiện lọc đang áp dụng nhưng KHÔNG phân trang: người dùng bấm "Xuất
        // danh sách" là muốn cả kết quả lọc, không phải 10 dòng đang nhìn thấy.
        List<QualityCriteriaSet> sets = criteriaSetRepository.findAll(buildSpecification(filter),
                Sort.by(Sort.Direction.DESC, CRITERIA_SET_ID));
        // Chỉ màn kho có cột Hình thức bảo quản — màn chất lượng không tốn thêm query bảng con.
        Function<QualityCriteriaSet, QualityCriteriaSetDto> toDto = warehouseScope
                ? this::toDtoWithMethods
                : criteriaMapper::toDto;
        List<QualityCriteriaSetDto> rows = enrich(sets.stream()
                .map(toDto)
                .collect(Collectors.toCollection(ArrayList::new)));

        log.info("Xuất danh sách bộ chỉ tiêu chất lượng: {} dòng", rows.size());
        return excelHelper.export(rows, warehouseScope);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] importTemplate(String criteriaGroup) {
        return excelHelper.buildTemplate(isWarehouseGroup(criteriaGroup));
    }

    @Override
    public QualityCriteriaImportResultDto importSets(MultipartFile file, String criteriaGroup) {
        boolean warehouseScope = isWarehouseGroup(criteriaGroup);
        String targetGroup = warehouseScope ? GROUP_WAREHOUSE : GROUP_GOODS;
        List<QualityCriteriaExcelHelper.ImportRow> rows = excelHelper.read(file, warehouseScope);
        log.info("Bắt đầu nhập bộ chỉ tiêu nhóm {} từ file: {} dòng dữ liệu", targetGroup, rows.size());

        List<String> errors = new ArrayList<>();
        int imported = 0;
        // Nạp danh mục loại hàng MỘT lần cho cả file.
        Map<String, List<GoodsCategory>> categoriesByName = loadCategoriesByName();

        // Con trỏ mã nội bộ (CTK-xxxx / CTH-xxxx) cho các bộ mới của file này: tra DB MỘT lần rồi tăng dần trong bộ nhớ.
        String codePrefix = internalCodePrefix(targetGroup);
        int[] codeCursor = { maxInternalCodeNumber(codePrefix) };
        // Khoá bộ đã ghi trong file này → số dòng ghi nó: dòng sau trùng hẳn khoá bị báo trùng, không ghi đè dòng trước.
        Map<String, Integer> importedKeys = new HashMap<>();

        for (QualityCriteriaExcelHelper.ImportRow row : rows) {
            // Cả hai màn: dòng file khớp bộ theo (Mã hàng + Điều kiện áp dụng + Ngày hiệu lực + Tên bộ) — xem importGoodsRow.
            String error = importGoodsLine(row, targetGroup, codePrefix, categoriesByName, codeCursor, importedKeys);
            if (error == null) {
                imported++;
            } else {
                errors.add(error);
            }
        }

        log.info("Nhập bộ chỉ tiêu chất lượng xong: ghi {} dòng, bỏ qua {} dòng", imported, errors.size());
        return QualityCriteriaImportResultDto.builder()
                .imported(imported)
                .skipped(errors.size())
                .errors(errors)
                .build();
    }

    /** Kiểm cột bắt buộc rồi nhập một dòng file; trả câu lỗi có tiền tố "Dòng n: " hoặc {@code null} khi ghi được. */
    private String importGoodsLine(QualityCriteriaExcelHelper.ImportRow row, String targetGroup, String codePrefix,
                                   Map<String, List<GoodsCategory>> categoriesByName, int[] codeCursor,
                                   Map<String, Integer> importedKeys) {
        String error = validateImportRow(row);
        if (error == null) {
            error = importGoodsRow(row, targetGroup, codePrefix, categoriesByName, codeCursor, importedKeys);
        }
        return error == null ? null : IMPORT_ROW_PREFIX + row.lineNumber() + ": " + error;
    }

    /**
     * Nhập MỘT dòng file (cả màn Yêu cầu về nhà kho lẫn màn Yêu cầu về chất lượng hàng). Trả {@code null} khi ghi được,
     * ngược lại là lý do bỏ qua dòng.
     *
     * <p>Cột "Mã bộ chỉ tiêu" của file là MÃ HÀNG DTQG (md 12/10 và 21/10) nên mặt hàng tra theo mã; Loại hàng/Tên hàng hóa
     * trong file chỉ để đối chiếu. 1 tên hàng có nhiều bộ (cả nhiều bộ cùng Điều kiện áp dụng), nên bộ cần ghi đè được
     * chọn bằng (Mã hàng + Điều kiện áp dụng + Ngày hiệu lực + Tên bộ chỉ tiêu) trong nhóm của màn; không khớp thì tạo bộ
     * mới. Trước 28/10 khoá chỉ là (Mã hàng + Điều kiện áp dụng): file nhiều dòng cùng mã hàng thì dòng sau ghi đè dòng
     * trước, mỗi điều kiện chỉ còn 1 bộ. Khớp nhiều hơn 1 bộ thì báo lỗi chứ không đoán. Bộ đã xóa mềm không được khớp.
     * Bộ mới nhận mã nội bộ duy nhất, không dùng mã hàng làm {@code CRITERIA_CODE} (cột UNIQUE dùng chung 2 màn). Văn bản
     * pháp lý luôn lấy theo hàng.</p>
     */
    private String importGoodsRow(QualityCriteriaExcelHelper.ImportRow row, String targetGroup, String codePrefix,
                                  Map<String, List<GoodsCategory>> categoriesByName, int[] codeCursor,
                                  Map<String, Integer> importedKeys) {
        String goodsCode = row.criteriaCode().trim();
        Goods goods = DataScopeContext.runUnscoped(() -> goodsRepository.findFirstByGoodsCodeIgnoreCase(goodsCode))
                .orElse(null);
        if (goods == null) {
            return "Mã hàng DTQG \"" + goodsCode + "\" không có trong danh mục hàng";
        }
        List<GoodsCategory> categories =
                categoriesByName.getOrDefault(normalizeName(row.goodsCategoryName()), List.of());
        if (categories.isEmpty()) {
            return "Loại hàng \"" + row.goodsCategoryName() + "\" không có trong danh mục";
        }
        if (categories.stream().noneMatch(category -> Objects.equals(category.getId(), goods.getGoodsCategoryId()))) {
            return "Mã hàng \"" + goodsCode + "\" (" + goods.getGoodsName() + ") không thuộc loại hàng \""
                    + row.goodsCategoryName() + "\"";
        }
        if (!row.goodsName().isBlank() && !normalizeName(row.goodsName()).equals(normalizeName(goods.getGoodsName()))) {
            return "Tên hàng hóa \"" + row.goodsName() + "\" không khớp mã hàng \"" + goodsCode
                    + "\" (tên trong danh mục: " + goods.getGoodsName() + ")";
        }
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                () -> goodsRepository.existsByParentIdAndStatus(goods.getGoodsId(), STATUS_ACTIVE)))) {
            return "Mã hàng \"" + goodsCode + "\" không phải tên hàng cấp cuối — chỉ nhập bộ cho hàng cấp cuối";
        }

        String setName = normalizeName(row.criteriaSetName());
        String key = goods.getGoodsId() + "|" + row.applyScope() + "|" + row.effectiveDate() + "|" + setName;
        Integer firstLine = importedKeys.get(key);
        if (firstLine != null) {
            return "Trùng dòng " + firstLine + " (cùng Mã hàng, Điều kiện áp dụng, Ngày hiệu lực và Tên bộ chỉ tiêu)";
        }

        List<QualityCriteriaSet> matches = DataScopeContext.runUnscoped(() -> criteriaSetRepository
                        .findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate(
                                // Bộ cũ có thể còn mã NhapHang/XuatHang — ghi đè phải tìm cả hai.
                                targetGroup, goods.getGoodsId(), QualityApplyScope.codesOf(row.applyScope()),
                                row.effectiveDate()))
                .stream()
                .filter(set -> !isDeleted(set) && normalizeName(set.getCriteriaSetName()).equals(setName))
                .toList();
        if (matches.size() > 1) {
            return "Có " + matches.size() + " bộ cùng Mã hàng \"" + goodsCode + "\", Điều kiện áp dụng, Ngày hiệu lực và"
                    + " Tên bộ chỉ tiêu, không xác định được bộ cần ghi đè — hãy sửa trực tiếp trên màn hình";
        }

        QualityCriteriaSet entity = matches.isEmpty() ? new QualityCriteriaSet() : matches.get(0);
        boolean isNew = entity.getCriteriaSetId() == null;
        if (isNew) {
            entity.setCriteriaCode(String.format("%s%04d", codePrefix, ++codeCursor[0]));
        }
        entity.setCriteriaSetName(row.criteriaSetName());
        entity.setCriteriaGroup(targetGroup);
        entity.setGoodsCategoryId(goods.getGoodsCategoryId());
        entity.setGoodsId(goods.getGoodsId());
        entity.setApplyScope(row.applyScope());
        entity.setEffectiveDate(row.effectiveDate());
        entity.setExpiryDate(row.expiryDate());
        entity.setLegalDoc(legalDocOf(goods));
        // STATUS = cờ xóa mềm: bộ nhập từ file luôn "chưa xóa"; hết hiệu lực tính từ ngày hết hạn lúc đọc.
        entity.setStatus(STATUS_ACTIVE);
        if (isNew) {
            entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            entity.setCreatedBy(CoreUtils.getUsername());
        } else {
            entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            entity.setUpdatedBy(CoreUtils.getUsername());
        }
        QualityCriteriaSet saved = criteriaSetRepository.save(entity);
        // Ô Hình thức bảo quản trống thì GIỮ giá trị cũ, chỉ ghi đè khi file có khai (prototype importRows).
        if (!row.preservationMethods().isEmpty()) {
            replaceMethods(saved.getCriteriaSetId(), row.preservationMethods());
        }
        importedKeys.put(key, row.lineNumber());
        return null;
    }

    /**
     * Danh mục loại hàng gom theo tên đã chuẩn hóa, loại đang hiệu lực đứng trước.
     *
     * <p>Sửa 23/09 theo tester: file nhập từng tra bằng {@code findFirstByCategoryNameIgnoreCase} —
     * lấy BỪA một bản khi có nhiều loại hàng cùng tên, và so khớp nguyên chuỗi nên chữ Việt gõ từ
     * Excel khác dạng mã hóa (dựng sẵn / tổ hợp) hay thừa khoảng trắng là trượt. Kết quả: chọn
     * "Lương thực" + "muối test" trên form thì lưu được, còn nhập file cùng hai giá trị đó thì báo
     * "không thuộc loại hàng". Giờ giữ MỌI loại hàng trùng tên để tra mặt hàng trong cả nhóm.</p>
     *
     * <p>Bảng loại hàng là danh mục nhỏ nên nạp một lần cho cả file; bỏ phân quyền dữ liệu vì đây là
     * danh mục dùng chung, bị lọc thì dòng hợp lệ sẽ bị báo "không có trong danh mục".</p>
     */
    private Map<String, List<GoodsCategory>> loadCategoriesByName() {
        Map<String, List<GoodsCategory>> byName = new HashMap<>();
        // findAll bị overload: truyền thẳng method reference vào runUnscoped sẽ lập lờ giữa bản Supplier và bản Runnable.
        Supplier<List<GoodsCategory>> findAllCategories = goodsCategoryRepository::findAll;
        for (GoodsCategory category : DataScopeContext.runUnscoped(findAllCategories)) {
            if (category.getCategoryName() != null) {
                byName.computeIfAbsent(normalizeName(category.getCategoryName()), key -> new ArrayList<>())
                        .add(category);
            }
        }
        byName.values().forEach(list -> list.sort(
                Comparator.comparing((GoodsCategory c) -> !Integer.valueOf(1).equals(c.getStatus()))));
        return byName;
    }

    /**
     * Chuẩn hóa tên để so: cùng dạng Unicode NFC, bỏ khoảng trắng thừa, không phân biệt hoa thường.
     * "Muối  test " và "muối test" (gõ bằng bộ gõ khác nhau) phải ra cùng một chuỗi.
     */
    static String normalizeName(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    /** Các cột bắt buộc của file nhập — khớp đúng phần bắt buộc trên form. */
    private String validateImportRow(QualityCriteriaExcelHelper.ImportRow row) {
        if (!row.readError().isBlank()) {
            return row.readError();
        }
        if (row.criteriaCode().isBlank() || row.criteriaSetName().isBlank()) {
            return "Thiếu Mã bộ chỉ tiêu hoặc Tên bộ chỉ tiêu";
        }
        if (row.goodsCategoryName().isBlank()) {
            return "Thiếu Loại hàng";
        }
        if (row.applyScope().isBlank()) {
            return "Điều kiện áp dụng phải là \"Nhập hàng\" hoặc \"Xuất hàng\"";
        }
        // Ngày hết hiệu lực KHÔNG bắt buộc ở cả hai màn (md 12/10 và 21/10): để trống = không có hạn, vẫn Hiệu lực.
        if (row.effectiveDate() == null) {
            return "Thiếu Ngày hiệu lực";
        }
        if (row.expiryDate() != null && row.expiryDate().isBefore(row.effectiveDate())) {
            return "Ngày hết hiệu lực nhỏ hơn Ngày hiệu lực";
        }
        return null;
    }

    /**
     * Dựng specification dùng chung cho tìm kiếm phân trang và xuất file. Bộ đã xóa mềm luôn bị loại; ô lọc "Trạng thái"
     * (Hiệu lực / Hết hiệu lực) lọc theo Ngày hết hiệu lực so với hôm nay chứ không theo cột lưu.
     */
    private Specification<QualityCriteriaSet> buildSpecification(QualityCriteriaSetFilterRequest filter) {
        return QualityCriteriaSetSpecification.notDeleted()
                .and(QualityCriteriaSetSpecification.hasKeyword(filter.getKeyword(), goodsIdsMatchingCode(filter.getKeyword())))
                .and(QualityCriteriaSetSpecification.hasCriteriaGroup(normalizeGroup(filter.getCriteriaGroup())))
                .and(QualityCriteriaSetSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(QualityCriteriaSetSpecification.hasGoodsId(filter.getGoodsId()))
                .and(QualityCriteriaSetSpecification.hasGoodsIdIn(filter.getGoodsIds()))
                .and(QualityCriteriaSetSpecification.hasApplyScope(filter.getApplyScope()))
                .and(QualityCriteriaSetSpecification.hasValidity(filter.getStatus(), today()));
    }

    /**
     * Id các mặt hàng có Mã hàng DTQG chứa từ khoá. Mã bộ chỉ tiêu hiển thị là mã hàng còn {@code CRITERIA_CODE} là
     * mã nội bộ, nên ô tìm nhanh phải tra danh mục hàng mới ra bộ khi người dùng gõ mã hàng. Từ khoá trống thì
     * không tốn truy vấn.
     */
    private List<Long> goodsIdsMatchingCode(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        return DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsCodeContainingIgnoreCase(keyword.trim()))
                .stream()
                .map(Goods::getGoodsId)
                .filter(Objects::nonNull)
                .toList();
    }

    /** Ghép danh sách hình thức bảo quản vào DTO — lưới con nằm ở bảng riêng nên mapper không tự lấy. */
    private QualityCriteriaSetDto toDtoWithMethods(QualityCriteriaSet entity) {
        QualityCriteriaSetDto dto = criteriaMapper.toDto(entity);
        dto.setPreservationMethods(
                criteriaSetMethodRepository
                        .findByCriteriaSetIdOrderBySortOrderAscSetMethodIdAsc(entity.getCriteriaSetId())
                        .stream()
                        .map(QualityCriteriaSetMethod::getMethodName)
                        .toList());
        return dto;
    }

    private QualityCriteriaSetDto enrichOne(QualityCriteriaSetDto dto) {
        List<QualityCriteriaSetDto> rows = new ArrayList<>(1);
        rows.add(dto);
        return enrich(rows).get(0);
    }

    /**
     * Bơm tên Loại hàng + Tên hàng hóa vào danh sách DTO.
     *
     * <p>Tra theo LÔ (một query cho cả trang) thay vì mỗi dòng một lần: trang 100 dòng sẽ thành 200
     * round-trip nếu tra lẻ. Bọc runUnscoped vì GOODS/GOODS_CATEGORY là danh mục dùng chung — nếu
     * rơi vào phạm vi phân quyền dữ liệu của người dùng thì cột "Loại hàng" sẽ trống ở những dòng
     * họ không sở hữu, trong khi bản thân bộ chỉ tiêu vẫn hiện.</p>
     */
    private List<QualityCriteriaSetDto> enrich(List<QualityCriteriaSetDto> rows) {
        if (CollectionUtils.isEmpty(rows)) {
            return rows;
        }
        List<Long> categoryIds = rows.stream()
                .map(QualityCriteriaSetDto::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<Long> goodsIds = rows.stream()
                .map(QualityCriteriaSetDto::getGoodsId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        // Map rỗng phải là HashMap, KHÔNG dùng Map.of(): map bất biến ném NullPointerException khi
        // get(null) — dòng chưa khai Loại hàng/Tên hàng hóa (bộ chỉ tiêu kho cũ) làm cả trang lỗi 500.
        Map<Long, String> categoryNames = categoryIds.isEmpty()
                ? new HashMap<>()
                : DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findByIdIn(categoryIds).stream()
                        .collect(Collectors.toMap(GoodsCategory::getId, GoodsCategory::getCategoryName,
                                (first, second) -> first, HashMap::new)));
        Map<Long, Goods> goodsById = goodsIds.isEmpty()
                ? new HashMap<>()
                : DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsIdIn(goodsIds).stream()
                        .collect(Collectors.toMap(Goods::getGoodsId, goods -> goods,
                                (first, second) -> first, HashMap::new)));

        for (QualityCriteriaSetDto row : rows) {
            row.setGoodsCategoryName(categoryNames.get(row.getGoodsCategoryId()));
            Goods goods = goodsById.get(row.getGoodsId());
            row.setGoodsName(goods == null ? null : goods.getGoodsName());
            row.setGoodsCode(goods == null ? null : goods.getGoodsCode());
            // Trạng thái hiệu lực tính LÚC ĐỌC từ Ngày hết hiệu lực — bộ quá hạn tự thành Hết hiệu lực, không chờ lần ghi sau.
            row.setStatus(validityOf(row.getEffectiveDate(), row.getExpiryDate()));
        }
        return rows;
    }

    /**
     * Ghi đè cả tập hình thức bảo quản của một bộ (bảng con không có nghiệp vụ sửa từng dòng).
     *
     * <p>PHẢI flush ngay sau khi xóa: bảng có UNIQUE (CRITERIA_SET_ID, METHOD_NAME), còn Hibernate lúc
     * flush chạy INSERT TRƯỚC DELETE — sửa bộ mà giữ lại một hình thức cũ (vd vẫn chọn "Đổ rời") sẽ
     * chèn dòng mới khi dòng cũ chưa bị xóa và vỡ ORA-00001. Bỏ trùng trong payload cùng lý do.</p>
     */
    private void replaceMethods(Long criteriaSetId, List<String> methodNames) {
        criteriaSetMethodRepository.deleteByCriteriaSetId(criteriaSetId);
        criteriaSetMethodRepository.flush();
        if (CollectionUtils.isEmpty(methodNames)) {
            return;
        }
        List<QualityCriteriaSetMethod> methods = new ArrayList<>(methodNames.size());
        Set<String> seen = new HashSet<>();
        int order = 1;
        for (String methodName : methodNames) {
            if (ValidationUtils.isNullOrEmpty(methodName) || !seen.add(methodName.trim())) {
                continue;
            }
            methods.add(QualityCriteriaSetMethod.builder()
                    .criteriaSetId(criteriaSetId)
                    .methodName(methodName.trim())
                    .sortOrder(order++)
                    .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                    .createdBy(CoreUtils.getUsername())
                    .build());
        }
        criteriaSetMethodRepository.saveAll(methods);
    }

    /** Ngày hiện tại theo múi giờ máy chủ — mốc để tính hiệu lực / hết hiệu lực. */
    private static LocalDate today() {
        return LocalDate.now(ZoneId.systemDefault());
    }

    /** Đã quá hạn: Ngày hết hiệu lực nhỏ hơn HÔM NAY. Chưa khai ngày hết hạn thì không bao giờ hết hạn. */
    private static boolean isExpired(LocalDate expiryDate) {
        return expiryDate != null && expiryDate.isBefore(today());
    }

    /**
     * Hiệu lực (1) hay hết hiệu lực (0) — so Ngày hết hiệu lực với HÔM NAY, TÍNH LÚC ĐỌC (md 21/10: "Ngày hết hiệu lực
     * nhỏ hơn ngày hiện tại → Hết hiệu lực; còn lại (kể cả để trống) → Hiệu lực").
     *
     * <p>Giống computeTrangThai() của prototype: ngày hết hiệu lực rơi đúng hôm nay vẫn còn hiệu lực (hết từ ngày hôm
     * sau). Không lưu xuống cột {@code STATUS} — cột đó là cờ xóa mềm; lưu ngày thì phải có job quét hằng đêm mới đúng.</p>
     */
    static int validityOf(LocalDate expiryDate) {
        return validityOf(null, expiryDate);
    }

    /**
     * Như {@link #validityOf(LocalDate)} nhưng thêm trạng thái 3 "Chưa hiệu lực" (sheet BA: tính từ ngày ban hành đến
     * ngày hiệu lực): Ngày hiệu lực lớn hơn HÔM NAY. Đã quá hạn thì vẫn là Hết hiệu lực (0) dù ngày nhập lệch.
     */
    static int validityOf(LocalDate effectiveDate, LocalDate expiryDate) {
        if (isExpired(expiryDate)) {
            return STATUS_INACTIVE;
        }
        return effectiveDate != null && effectiveDate.isAfter(today()) ? STATUS_NOT_YET_EFFECTIVE : STATUS_ACTIVE;
    }

    /** Bộ đã bị xóa mềm (cờ {@code STATUS} = 0). {@code STATUS} rỗng của dữ liệu cũ tính là còn. */
    private static boolean isDeleted(QualityCriteriaSet entity) {
        return Objects.equals(entity.getStatus(), STATUS_INACTIVE);
    }

    /** Bộ theo id, coi bộ đã xóa mềm như không tồn tại (không xem/sửa/xóa/ghi chỉ tiêu được nữa). */
    private QualityCriteriaSet findNotDeleted(Long criteriaSetId) {
        return criteriaSetRepository.findById(criteriaSetId)
                .filter(entity -> !isDeleted(entity))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(CRITERIA_SET_NOT_FOUND)));
    }

    /**
     * Quy mã nhóm về tập đã chốt 2026-09-12: HANG | KHO.
     *
     * <p>Mọi mã cũ (LUONG_THUC/MUOI/VAT_TU) rơi về HANG. Không ném lỗi: bản FE cũ còn gửi mã cũ, ném
     * ra thì màn chết hẳn, còn quy về HANG thì bản ghi vẫn nằm đúng màn của nó.</p>
     */
    private String normalizeGroup(String criteriaGroup) {
        if (ValidationUtils.isNullOrEmpty(criteriaGroup)) {
            return null;
        }
        return GROUP_WAREHOUSE.equalsIgnoreCase(criteriaGroup.trim()) ? GROUP_WAREHOUSE : GROUP_GOODS;
    }

    /** `true` khi nhóm là KHO (màn Chỉ tiêu kho); mọi giá trị khác, kể cả rỗng, là bộ của HÀNG. */
    private boolean isWarehouseGroup(String criteriaGroup) {
        return GROUP_WAREHOUSE.equals(normalizeGroup(criteriaGroup));
    }

    /** Tiền tố mã nội bộ theo nhóm: KHO thì CTK-, HÀNG (kể cả nhóm rỗng/mã cũ) thì CTH-. */
    private String internalCodePrefix(String criteriaGroup) {
        return isWarehouseGroup(criteriaGroup) ? WAREHOUSE_CODE_PREFIX : GOODS_CODE_PREFIX;
    }

    /**
     * Mã nội bộ kế tiếp của bộ chỉ tiêu: lấy số lớn nhất trong các mã {@code <tiền tố>xxxx} rồi cộng 1.
     *
     * <p>Tra unscoped vì mã UNIQUE toàn bảng — bị lọc theo phân quyền dữ liệu thì không thấy mã của
     * người khác và sinh trùng; bộ đã xóa mềm vẫn giữ mã nên cũng được tính. Hai người lưu đúng cùng lúc vẫn có thể
     * trùng số; khi đó {@link #validateSet} báo "Mã đã tồn tại" và người dùng chỉ cần bấm Lưu lại.</p>
     */
    private String nextInternalCode(String prefix) {
        return String.format("%s%04d", prefix, maxInternalCodeNumber(prefix) + 1);
    }

    /** Số lớn nhất trong các mã {@code <tiền tố>xxxx} đang có (0 nếu chưa có mã nào). */
    private int maxInternalCodeNumber(String prefix) {
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "(\\d{1,9})$");
        return DataScopeContext.runUnscoped(() -> criteriaSetRepository.findCriteriaCodesStartingWith(prefix))
                .stream()
                .map(pattern::matcher)
                .filter(Matcher::matches)
                .mapToInt(matcher -> Integer.parseInt(matcher.group(1)))
                .max()
                .orElse(0);
    }

    /**
     * Luật gắn bộ vào mặt hàng — CẢ HAI màn (md Danh-muc-chi-tieu-kho.md 12/10, Danh-muc-chi-tieu-chat-luong.md 21/10): bộ
     * thuộc đúng 1 tên hàng CẤP CUỐI; Loại hàng lấy theo mặt hàng đó; Văn bản pháp lý tự điền theo "Quy chuẩn, tiêu
     * chuẩn" của hàng. Form chỉ là UI nên server ép lại — gửi thẳng API với loại hàng/văn bản tự gõ vẫn bị ghi đè.
     *
     * <p>Chưa chọn hàng thì bỏ qua: {@link #validateSet} sẽ báo "Vui lòng chọn Tên hàng hóa". Kiểm "cấp cuối" chỉ khi
     * TẠO ({@code existing == null}) — bộ đã lưu trên hàng sau này mới có hàng con vẫn phải sửa được. Khi SỬA mà hàng
     * không khai Quy chuẩn thì giữ Văn bản pháp lý đã lưu (md: "Danh mục hàng DTQG không có giá trị → giữ giá trị đã lưu").</p>
     */
    private void applyGoodsRules(QualityCriteriaSetDto dto, QualityCriteriaSet existing) {
        if (dto.getGoodsId() == null) {
            return;
        }
        boolean isCreate = existing == null;
        Goods goods = DataScopeContext.runUnscoped(() -> goodsRepository.findById(dto.getGoodsId()))
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("qualityCriteriaSet.validation.goods.invalid")));
        if (isCreate && Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                () -> goodsRepository.existsByParentIdAndStatus(goods.getGoodsId(), STATUS_ACTIVE)))) {
            throw new ValidationException(messageHelper.getMessage("qualityCriteriaSet.validation.goods.notLeaf"));
        }
        dto.setGoodsCategoryId(goods.getGoodsCategoryId());
        String legalDoc = legalDocOf(goods);
        dto.setLegalDoc(legalDoc == null && !isCreate ? existing.getLegalDoc() : legalDoc);
    }

    /** Số/Ký hiệu văn bản trong danh mục QCVN-TCVN mà hàng khai ở "Quy chuẩn, tiêu chuẩn"; chưa khai thì null. */
    private String legalDocOf(Goods goods) {
        if (goods.getRegulationTypeId() == null) {
            return null;
        }
        RegulationType regulation = DataScopeContext.runUnscoped(
                () -> regulationTypeRepository.findById(goods.getRegulationTypeId())).orElse(null);
        if (regulation == null) {
            return null;
        }
        for (String text : new String[] { regulation.getSymbol(), regulation.getDocCode(), regulation.getDocName() }) {
            if (!ValidationUtils.isNullOrEmpty(text)) {
                // Cột LEGAL_DOC dài 500: cắt cho chắc, tên văn bản dài không được làm vỡ lệnh lưu.
                return text.trim().length() > 500 ? text.trim().substring(0, 500) : text.trim();
            }
        }
        return null;
    }

    /** Check tay theo phong cách chủ đạo của dự án (§12): ném ValidationException + message key. */
    private void validateSet(QualityCriteriaSetDto dto, boolean isCreate) {
        if (ValidationUtils.isNullOrEmpty(dto.getCriteriaCode())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.criteriaCode.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getCriteriaSetName())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.criteriaSetName.required"));
        }
        if (dto.getGoodsCategoryId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.goodsCategory.required"));
        }
        // Tên hàng hóa bắt buộc ở CẢ HAI màn (Danh-muc-chi-tieu-chat-luong.md và
        // Danh-muc-chi-tieu-kho.md đều ghi "Có"); file nhập thì suy hàng từ Mã hàng DTQG — xem importGoodsRow.
        if (dto.getGoodsId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.goods.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getApplyScope())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.applyScope.required"));
        }
        if (dto.getEffectiveDate() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.effectiveDate.required"));
        }
        boolean warehouse = isWarehouseGroup(dto.getCriteriaGroup());
        validateExpiryDate(dto);
        validatePreservationMethods(dto, warehouse);
        // Check trùng mã: BỎ enforce phân quyền dữ liệu — bị lọc thì bản ghi trùng của người khác
        // không thấy được -> INSERT -> vỡ UNIQUE (500) thay vì báo lỗi nghiệp vụ.
        boolean duplicated = DataScopeContext.runUnscoped(() -> isCreate
                ? criteriaSetRepository.existsByCriteriaCode(dto.getCriteriaCode())
                : criteriaSetRepository.existsByCriteriaCodeAndCriteriaSetIdNot(
                        dto.getCriteriaCode(), dto.getCriteriaSetId()));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage(
                    "qualityCriteriaSet.validation.duplicate", dto.getCriteriaCode()));
        }
    }

    /** Ngày hết hiệu lực — gọi SAU khi đã chắc Ngày hiệu lực không null (xem {@link #validateSet}). */
    private void validateExpiryDate(QualityCriteriaSetDto dto) {
        // Ngày hết hiệu lực KHÔNG bắt buộc ở cả hai màn (md 12/10 và 21/10): trống = chưa có hạn, vẫn Hiệu lực.
        if (dto.getExpiryDate() != null && dto.getExpiryDate().isBefore(dto.getEffectiveDate())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.expiryDate.beforeEffective"));
        }
    }

    /** Hình thức bảo quản: màn kho phải có ít nhất 1 giá trị; mọi giá trị gửi lên phải nằm trong danh mục. */
    private void validatePreservationMethods(QualityCriteriaSetDto dto, boolean warehouse) {
        if (warehouse && (dto.getPreservationMethods() == null || dto.getPreservationMethods().stream()
                .allMatch(ValidationUtils::isNullOrEmpty))) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.preservationMethod.required"));
        }
        // Form chỉ cho chọn 5 hình thức, nhưng API nhận chuỗi bất kỳ — chặn cùng luật với file nhập.
        List<String> unknownMethods = dto.getPreservationMethods() == null ? List.of()
                : dto.getPreservationMethods().stream()
                        .filter(code -> !ValidationUtils.isNullOrEmpty(code))
                        .map(String::trim)
                        .filter(code -> !QualityCriteriaExcelHelper.isKnownMethod(code))
                        .distinct()
                        .toList();
        if (!unknownMethods.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "qualityCriteriaSet.validation.preservationMethod.invalid",
                    String.join(", ", unknownMethods), QualityCriteriaExcelHelper.allowedMethodLabels()));
        }
    }

    /**
     * Validate một dòng chỉ tiêu con.
     *
     * <p>Trùng mã được soát NGAY TRONG payload chứ không hỏi DB: cả tập đã bị xóa trước khi ghi lại
     * nên bảng lúc này rỗng, existsByCriteriaSetIdAndItemCode sẽ luôn trả false.</p>
     */
    /** Yêu cầu dạng "≤ 14" / "≥ 97,5" — mức số để chứng từ tự chấm Đạt/Không đạt. */
    private static final Pattern BOUND_REQUIREMENT =
            Pattern.compile("^\\s*(≤|<=|≥|>=)\\s*(-?\\d+(?:[.,]\\d+)?)\\s*$");

    /**
     * Màn Yêu cầu chất lượng chỉ gửi chuỗi Yêu cầu, không gửi RULE_TYPE/RULE_MAX/RULE_MIN ⇒ chỉ tiêu lưu ra bị
     * Phiếu kiểm nghiệm coi là cảm quan (Đạt/Không đạt bằng mã 0/1). Chưa có luật thì suy từ Yêu cầu ≤/≥ số;
     * Yêu cầu chữ giữ nguyên (chấm Đạt/Không đạt). Đã có luật thì không đụng.
     */
    static void fillRuleFromRequirement(QualityCriteriaItem item) {
        if (!ValidationUtils.isNullOrEmpty(item.getRuleType()) || item.getRequirement() == null) {
            return;
        }
        Matcher m = BOUND_REQUIREMENT.matcher(item.getRequirement());
        if (!m.matches()) {
            return;
        }
        java.math.BigDecimal bound = new java.math.BigDecimal(m.group(2).replace(',', '.'));
        if ("≤".equals(m.group(1)) || "<=".equals(m.group(1))) {
            item.setRuleType("MAX");
            item.setRuleMax(bound);
        } else {
            item.setRuleType("MIN");
            item.setRuleMin(bound);
        }
    }

    private void validateItem(QualityCriteriaItemDto dto, Set<String> seenCodes) {
        if (ValidationUtils.isNullOrEmpty(dto.getSectionTitle())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.item.sectionTitle.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getItemCode())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.item.itemCode.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(
                    messageHelper.getMessage("qualityCriteriaSet.validation.item.name.required"));
        }
        if (!seenCodes.add(dto.getItemCode().trim().toUpperCase())) {
            throw new ValidationException(messageHelper.getMessage(
                    "qualityCriteriaSet.validation.item.duplicate", dto.getItemCode()));
        }
    }
}
