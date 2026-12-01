package com.fis.inventory.service.impl;

import com.fis.inventory.constants.PreservationCodes;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationContractGoodsDto;
import com.fis.inventory.dto.PreservationDecisionGoodsDto;
import com.fis.inventory.dto.PreservationStockInfoDto;
import com.fis.inventory.entity.DocSignature;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.PreservationLog;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.model.request.PreservationBookFilterRequest;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.PreservationBookService;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.inventory.specification.PreservationBookSpecification;
import com.fis.file.document.pdf.PdfConverter;
import com.fis.common.constants.ZoneIdConstants;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Nghiệp vụ Sổ theo dõi bảo quản (Mẫu M05-HD) + nhật ký bảo quản. */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class PreservationBookServiceImpl implements PreservationBookService {
    private static final String BOOK_ID = "bookId";


    private static final String STATUS_DRAFT = "DuThao";
    /** Cùng bộ mã trạng thái với biên bản và phiếu — lệch mã là FE phải rẽ nhánh theo bảng. */
    private static final String STATUS_PENDING = "ChoDuyet";
    private static final String STATUS_APPROVED = "DaDuyet";
    private static final String STATUS_REJECTED = "TuChoi";

    /** Giá trị "Đột xuất" mà bộ lọc Loại kiểm tra của màn gửi lên (chữ), KHÔNG phải mã STORAGE_CHECK của lần ghi chép. */
    private static final String INSPECTION_KIND_DOT_XUAT = "DOT_XUAT";
    private static final String INSPECTION_KIND_DINH_KY = "DINH_KY";
    private static final String INSPECTION_KIND_PERIODIC = "PERIODIC";
    private static final String INSPECTION_KIND_ADHOC = "ADHOC";
    private static final String LABEL_DINH_KY = "Định kỳ";
    private static final String LABEL_DOT_XUAT = "Đột xuất";
    private static final String LABEL_DA_DUYET = "Đã duyệt";

    private static final Map<String, String> INSPECTION_KIND_CODE_MAP = Map.of(
            "0", "Trước khi nhập kho",
            "1", "Sau khi nhập kho",
            "2", LABEL_DINH_KY,
            "3", LABEL_DOT_XUAT,
            "4", "Trước khi xuất kho",
            "5", "Sau khi xuất kho",
            "6", "Sau khi nhập tạm",
            "7", "Trước khi hết hạn lưu kho"
    );

    /** Gửi duyệt BÊN NGOÀI hệ thống: sổ sang thẳng Đã duyệt, kèm số văn bản + ngày phê duyệt. */
    private static final String SUBMIT_MODE_EXTERNAL = "EXTERNAL";

    /** Khóa thông báo "chỉ sổ Dự thảo mới được gửi duyệt" — dùng ở mọi bước gửi duyệt (trong/ngoài hệ thống, kiểm số lượng). */
    private static final String MSG_SUBMIT_INVALID_STATUS = "preservationBook.validation.submit.invalidStatus";

    /**
     * Trạng thái sổ — mã AP_DOMAIN TYPE=LOG_STATUS (hanx chốt 30/09: lưu cột trạng thái). Sheet BA: 2 Chưa mở · 1 Đang mở ·
     * 0 Đã đóng; mã cũ chua-mo/da-mo/da-dong vẫn đọc được ({@link PreservationCodes.LogStatus#ALIAS}), chỉ ghi mã mới.
     */
    static final String LOG_STATUS_NOT_OPEN = PreservationCodes.LogStatus.NOT_OPEN;
    static final String LOG_STATUS_OPEN = PreservationCodes.LogStatus.OPEN;
    static final String LOG_STATUS_CLOSED = PreservationCodes.LogStatus.CLOSED;

    /** Mã loại chứng từ của Sổ theo dõi bảo quản trong DOC_TYPE — quy tắc số {@code STD-<số>-<năm>-<chi cục>-<phòng>}. */
    private static final String DOC_TYPE_CODE = "STD";

    /** {@code OWNER_TABLE} của sổ trong DOC_STATUS_LOG. */
    private static final String OWNER_TABLE = "PRESERVATION_BOOK";
    /** {@code DOC_SIGNATURE.SIGN_RESULT} của một bước ký thành công (fis-approval {@code SignatureRow.RESULT_SIGNED}). */
    private static final String SIGN_RESULT_SIGNED = "SIGNED";
    /**
     * Chức danh khi thủ kho chưa có chức vụ trong tài khoản đồng bộ: So-bao-quan.md ghi "Người thực hiện — tự
     * điền theo thủ kho phụ trách lô/ngăn/kho", nên người thực hiện mặc định là Thủ kho.
     */
    static final String DEFAULT_KEEPER_POSITION = "Thủ kho";

    private static final Locale VI_LOCALE = Locale.forLanguageTag("vi");

    /** Cây kho DEPT -> BRANCH -> SITE -> BUILDING -> COMPARTMENT -> LOT; chặn vòng nếu cây trỏ vòng. */
    private static final int MAX_WAREHOUSE_DEPTH = 8;

    private static final String WH_LEVEL_SITE = "SITE";
    private static final String WH_LEVEL_BUILDING = "BUILDING";
    private static final String WH_LEVEL_COMPARTMENT = "COMPARTMENT";
    private static final String WH_LEVEL_LOT = "LOT";

    private final PreservationBookRepository bookRepository;
    private final PreservationLogRepository logRepository;
    private final WarehouseRepository warehouseRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final PreservationBookExcelHelper excelHelper;
    private final PreservationDiaryExcelHelper diaryExcelHelper;
    private final PreservationBookMapper mapper;
    private final MessageHelper messageHelper;
    private final GoodsRepository goodsRepository;
    private final DocNoGenerator docNoGenerator;
    private final DocSignatureRepository signatureRepository;
    private final PreservationBookApprovalFlow approvalFlow;
    private final PreservationBookDocumentService documents;
    private final PdfConverter pdfConverter;
    private final PreservationDocConfig docConfig;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<PreservationBookDto> search(SearchRequest<PreservationBookFilterRequest> request) {
        PreservationBookFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new PreservationBookFilterRequest();
        log.info("Tìm kiếm sổ theo dõi bảo quản với filter: {}", filter);

        Specification<PreservationBook> specification = buildSpecification(filter);

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, BOOK_ID));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            // Nối khóa chính làm sort phá hòa: hai bản ghi cùng giá trị cột sắp xếp mà không có
            // tiêu chí phụ thì thứ tự giữa các trang không ổn định, dòng nhảy qua lại khi lật trang.
            // FE KHÔNG gửi kèm được vì mỗi bảng một tên khóa (gửi `id` -> Spring Data ném
            // "No property 'id' found for type ...").
            Sort sort = JpaOrderUtils.buildSort(request.getSorts())
                    .and(Sort.by(Sort.Direction.DESC, BOOK_ID));
            pageable = PageRequest.of(page, size, sort);
        }

        Page<PreservationBook> books = bookRepository.findAll(specification, pageable);
        log.info("Tìm kiếm sổ theo dõi bảo quản thành công - tổng: {}", books.getTotalElements());
        List<PreservationBookDto> content = toEnrichedDtos(books.getContent());
        approvalFlow.markCanSign(content, books.getContent());
        markReopenBlocked(content);
        return PageableResponse.<PreservationBookDto>builder()
                .content(content)
                .pageNumber(books.getNumber())
                .pageSize(books.getSize())
                .totalPages(books.getTotalPages())
                .totalElements(books.getTotalElements())
                .numberOfElements(books.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PreservationBookDto getById(Long id) {
        return loadById(id);
    }

    /**
     * Thân của {@link #getById}. Các thao tác ghi (gửi duyệt, phê duyệt, đóng, mở lại, từ chối) gọi
     * thẳng hàm này để trả bản ghi: gọi {@code getById} bằng {@code this} không đi qua proxy Spring, nên
     * {@code @Transactional(readOnly = true)} của {@code getById} không áp dụng được ở các chỗ đó.
     */
    private PreservationBookDto loadById(Long id) {
        log.info("Lấy chi tiết sổ theo dõi bảo quản: id={}", id);
        PreservationBook entity = findOrThrow(id);
        PreservationBookDto dto = mapper.toDto(entity);
        enrich(List.of(dto));
        approvalFlow.markCanSign(List.of(dto), List.of(entity));
        markReopenBlocked(List.of(dto));
        return dto;
    }

    /**
     * Cờ {@code reopenBlocked} — FE ẨN nút "Mở lại sổ" khi sổ Đã đóng mà đã có sổ hiệu lực khác cho cùng lô/ngăn/kho + mặt
     * hàng (So-bao-quan.md dòng 49, 147). Cùng câu hỏi {@code existsActiveOther} với {@link #reopen}, nên nút ẩn đi đúng lúc
     * bấm vào sẽ bị chặn.
     *
     * <p>Chỉ gọi ở danh sách ({@link #search}) và chi tiết ({@link #loadById}: mọi thao tác Đóng sổ / Mở lại sổ / Gửi duyệt /
     * Phê duyệt / Từ chối trả bản ghi qua đó nên FE nhận cờ mới ngay sau Đóng sổ). KHÔNG đặt trong {@link #enrich}: xuất
     * Excel dùng chung hàm đó cho cả nghìn dòng. Chỉ hỏi repository với sổ Đã đóng (trạng thái hiệu lực sau
     * {@link #enrich}); BỎ enforce phân quyền dữ liệu như {@link #reopen}.</p>
     */
    private void markReopenBlocked(List<PreservationBookDto> rows) {
        for (PreservationBookDto row : rows) {
            row.setReopenBlocked(PreservationCodes.LogStatus.ALIAS.is(row.getLogStatus(), LOG_STATUS_CLOSED)
                    && DataScopeContext.runUnscoped(() -> bookRepository.existsActiveOther(
                            row.getId(), row.getWarehouseId(), row.getGoodsId())));
        }
    }

    @Override
    public PreservationBookDto create(PreservationBookDto dto) {
        log.info("Bắt đầu tạo sổ theo dõi bảo quản: bookNo={}", dto.getBookNo());
        // Ô "Số sổ" trên form khóa và ghi "Tự sinh": sinh TRƯỚC khi validate, nếu không người dùng
        // luôn bị chặn bởi lỗi "Số sổ không được để trống".
        if (ValidationUtils.isNullOrEmpty(dto.getBookNo())) {
            dto.setBookNo(nextBookNo(dto.getWarehouseId()));
        }
        validate(dto, true);

        PreservationBook entity = mapper.toEntity(dto);
        entity.setBookId(null);
        if (ValidationUtils.isNullOrEmpty(entity.getApprovalStatus())) {
            entity.setApprovalStatus(STATUS_DRAFT);
        }
        // Trạng thái sổ do hệ thống quản: bìa chưa duyệt = Chưa mở, không nhận giá trị FE gửi lên.
        entity.setLogStatus(LOG_STATUS_NOT_OPEN);
        entity.setClosedAt(null);
        entity.setReopenedAt(null);
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        applyInspector(entity);
        applyDefaultUom(entity);
        PreservationBook saved = bookRepository.save(entity);

        log.info("Tạo sổ theo dõi bảo quản thành công: id={}, bookNo={}", saved.getBookId(), saved.getBookNo());
        // Trả về bản ĐÃ bơm tên: FE dùng ngay bản ghi này cho badge, bản in M05-HD và
        // dòng vừa lưu trên lưới — trả bản trần thì các ô tên kho/loại hàng trống trơn.
        return enrich(List.of(mapper.toDto(saved))).get(0);
    }

    @Override
    public PreservationBookDto update(PreservationBookDto dto) {
        log.info("Bắt đầu cập nhật sổ theo dõi bảo quản: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.id.required"));
        }
        PreservationBook existing = findOrThrow(dto.getId());
        requireDraft(existing, "preservationBook.validation.update.invalidStatus");
        validate(dto, false);

        // Load-then-copy: giữ nguyên khóa chính + audit tạo.
        existing.setBookNo(dto.getBookNo());
        // Số QĐ nhập chỉ còn ở sổ lập trước 14/10 (nguồn của sổ nay là Số hợp đồng): FE không gửi thì GIỮ giá trị cũ.
        if (dto.getDecisionNo() != null) {
            existing.setDecisionNo(dto.getDecisionNo());
        }
        existing.setContractNo(dto.getContractNo());
        existing.setWarehouseId(dto.getWarehouseId());
        existing.setInventoryLotId(dto.getInventoryLotId());
        existing.setGoodsId(dto.getGoodsId());
        existing.setGoodsCategoryId(dto.getGoodsCategoryId());
        existing.setKeeperUserId(dto.getKeeperUserId());
        existing.setKeeper(dto.getKeeper());
        // Cán bộ kiểm tra không nhận từ FE: sổ lập trước 12/10 chưa có thì điền theo người sửa.
        if (ValidationUtils.isNullOrBlank(existing.getInspector())) {
            applyInspector(existing);
        }
        existing.setQty(dto.getQty());
        existing.setUom(dto.getUom());
        applyDefaultUom(existing);
        existing.setImportFromDate(dto.getImportFromDate());
        existing.setImportToDate(dto.getImportToDate());
        existing.setQualitySpec(dto.getQualitySpec());
        existing.setPreservationMethod(dto.getPreservationMethod());
        existing.setSignSubmitMode(dto.getSignSubmitMode());
        existing.setExtApprovalNo(dto.getExtApprovalNo());
        existing.setExtApprovalDate(dto.getExtApprovalDate());
        existing.setNote(dto.getNote());
        if (dto.getApprovalStatus() != null) {
            existing.setApprovalStatus(dto.getApprovalStatus());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        PreservationBook saved = bookRepository.save(existing);

        log.info("Cập nhật sổ theo dõi bảo quản thành công: id={}", saved.getBookId());
        // Trả về bản ĐÃ bơm tên: FE dùng ngay bản ghi này cho badge, bản in M05-HD và
        // dòng vừa lưu trên lưới — trả bản trần thì các ô tên kho/loại hàng trống trơn.
        return enrich(List.of(mapper.toDto(saved))).get(0);
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa sổ theo dõi bảo quản: id={}", id);
        requireDraft(findOrThrow(id), "preservationBook.validation.delete.invalidStatus");
        // Đặc tả 30/09: sổ đã có chi tiết nhật ký thì KHÔNG được xóa (trước đây xóa kèm nhật ký).
        if (logRepository.countByBookId(id) > 0) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.delete.hasLogs"));
        }
        bookRepository.deleteById(id);
        log.info("Xóa sổ theo dõi bảo quản thành công: id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public PreservationStockInfoDto getStockInfo(Long warehouseId) {
        log.info("Lấy dữ liệu tự điền trang bìa sổ theo nút kho: warehouseId={}", warehouseId);
        if (warehouseId == null) {
            return PreservationStockInfoDto.builder().build();
        }

        // Cây kho là danh mục dùng chung, không thuộc phạm vi dữ liệu của người dùng -> bỏ enforce.
        List<Warehouse> chain = DataScopeContext.runUnscoped(() -> warehouseChain(warehouseId));
        PreservationStockInfoDto.PreservationStockInfoDtoBuilder builder = PreservationStockInfoDto.builder()
                .binName(nameOfLevel(chain, WH_LEVEL_LOT, WH_LEVEL_COMPARTMENT))
                .buildingName(nameOfLevel(chain, WH_LEVEL_BUILDING))
                .siteName(nameOfLevel(chain, WH_LEVEL_SITE))
                // "Phương thức bảo quản" khai trên nút Kho; thiếu thì lấy nút đang chọn.
                .preservationMethod(firstNonBlank(chain, WH_LEVEL_BUILDING, Warehouse::getPreservationCondition));
        // Thủ kho theo NHÀ KHO (So-bao-quan.md 01/10: "Chọn tới Nhà kho → tự điền Họ và tên thủ kho", ô
        // khóa). Nhà kho chưa khai thì lấy nút gần nhất có khai, đi từ Lô/Ngăn lên.
        applyKeeper(builder, firstNonBlank(chain, WH_LEVEL_BUILDING, Warehouse::getKeeper));

        List<Object[]> stock = DataScopeContext.runUnscoped(
                () -> bookRepository.findStockInfoByWarehouse(warehouseId));
        if (stock.isEmpty()) {
            // Khối kho chưa có dữ liệu trên DEV (3 bảng 0 dòng, đo 16/09) -> 4 ô kia trả null,
            // FE phải cho nhập tay. KHÔNG bịa số liệu tồn kho.
            log.info("Không có tồn kho cho nút kho {} — 4 ô suy từ khối kho trả null", warehouseId);
            return builder.build();
        }

        Object[] row = stock.get(0);
        Long stockInventoryId = toLong(row[0]);
        builder.stockInventoryId(stockInventoryId)
                .goodsId(toLong(row[1]))
                .qty(toDecimal(row[2]))
                .goodsName(toText(row[3]))
                .uom(toText(row[4]))
                .uomName(uomName(loadUomNames(), toText(row[4])))
                .goodsCategoryId(toLong(row[5]))
                .goodsCategoryName(toText(row[6]));

        List<Object[]> period = bookRepository.findImportPeriod(stockInventoryId);
        if (!period.isEmpty()) {
            builder.importFromDate(toLocalDate(period.get(0)[0]))
                    .importToDate(toLocalDate(period.get(0)[1]));
        }
        List<String> grades = bookRepository.findQualityGrades(stockInventoryId);
        if (!grades.isEmpty()) {
            builder.qualitySpec(String.join("; ", grades));
        }
        return builder.build();
    }

    /**
     * Họ tên + chức danh thủ kho. {@code WAREHOUSE.KEEPER} là chuỗi tự do và có nơi khai TÊN ĐĂNG NHẬP (vd
     * {@code thukho09}) trong khi đặc tả đòi "Họ và tên" (tester báo 16/10). Khớp được tài khoản đồng bộ thì đổi
     * sang Họ tên và lấy chức vụ của tài khoản đó; không khớp (đã khai sẵn họ tên, hoặc tài khoản chưa đồng bộ) thì
     * giữ nguyên chữ đã khai và chức danh mặc định {@link #DEFAULT_KEEPER_POSITION}. Chưa khai thủ kho: để trống.
     */
    private void applyKeeper(PreservationStockInfoDto.PreservationStockInfoDtoBuilder builder, String declaredKeeper) {
        if (ValidationUtils.isNullOrBlank(declaredKeeper)) {
            return;
        }
        String fullName = signatureRepository.findFullName(declaredKeeper);
        boolean matchedAccount = !ValidationUtils.isNullOrBlank(fullName);
        String position = matchedAccount ? signatureRepository.findPositionName(declaredKeeper) : null;
        builder.keeper(matchedAccount ? fullName.trim() : declaredKeeper)
                .keeperPosition(ValidationUtils.isNullOrBlank(position) ? DEFAULT_KEEPER_POSITION : position.trim());
    }

    /**
     * Bơm các trường CHỈ ĐỌC của sổ: tên loại hàng và tên các cấp kho (Ngăn/Lô · Kho · Điểm kho ·
     * Chi cục).
     *
     * <p>Bảng `PRESERVATION_BOOK` chỉ lưu MỘT `WAREHOUSE_ID` là nút lá, nên cột "Điểm kho dự trữ"
     * và "Số lô/ngăn/kho" của màn danh sách (và của file xuất Excel) BẮT BUỘC phải suy ngược qua
     * `PARENT_ID` — thiếu bước này thì 2 cột đó luôn trống.</p>
     *
     * <p>Tra theo LÔ và theo TỪNG TẦNG cây: trang 100 dòng vẫn chỉ tốn vài query thay vì vài trăm.
     * Cùng cách {@code EquipmentMaintenanceServiceImpl.toEnrichedDtos} đang làm.</p>
     */
    private List<PreservationBookDto> toEnrichedDtos(List<PreservationBook> entities) {
        if (CollectionUtils.isEmpty(entities)) {
            return new ArrayList<>();
        }
        return enrich(mapper.toDtos(entities));
    }

    /** Bơm tên vào các DTO ĐÃ map — tách khỏi {@link #toEnrichedDtos} để dùng lại cho 1 bản ghi. */
    private List<PreservationBookDto> enrich(List<PreservationBookDto> rows) {
        if (CollectionUtils.isEmpty(rows)) {
            return new ArrayList<>();
        }
        Map<Long, String> categoryNames = loadCategoryNames(rows);
        Map<Long, Goods> goodsById = loadGoods(rows);
        Map<String, String> uomNames = loadUomNames();
        Map<Long, Long> logCounts = loadLogCounts(rows);
        Map<Long, Long> docHeaderCounts = loadDocHeaderCounts(rows);
        Map<Long, Warehouse> warehouses = loadWarehouseChains(rows);
        Map<String, Object[]> contractGoods = loadContractGoods(rows);
        List<DocSignature> signatures = loadBookSignatures(rows);
        Map<Long, String> rejectReasons = rejectReasons(signatures);
        Map<Long, LocalDate> signedOpenDates = signedOpenDates(signatures);
        Map<Long, List<DocSignature>> signaturesByBook = signatures.stream()
                .filter(signature -> signature.getOwnerId() != null)
                .collect(java.util.stream.Collectors.groupingBy(DocSignature::getOwnerId));
        Map<String, String> keeperNames = loadKeeperNames(rows);
        for (PreservationBookDto row : rows) {
            row.setGoodsCategoryName(categoryNames.get(row.getGoodsCategoryId()));
            if (!ValidationUtils.isNullOrBlank(row.getKeeper())) {
                row.setKeeper(keeperNames.getOrDefault(row.getKeeper().trim().toUpperCase(Locale.ROOT), row.getKeeper()));
            }
            Goods goods = goodsById.get(row.getGoodsId());
            row.setGoodsName(goods == null ? null : goods.getGoodsName());
            // Sổ lập khi chưa có đơn vị tính (ô trước đây không được tự điền, tester 16/10) thì lấy theo mặt hàng, để
            // màn Xem / danh sách / bản in M05-HD vẫn hiện "<số lượng> kg" thay vì số lượng trơn.
            if (ValidationUtils.isNullOrBlank(row.getUom()) && goods != null) {
                row.setUom(goods.getUom());
            }
            row.setUomName(uomName(uomNames, row.getUom()));
            long logs = logCounts.getOrDefault(row.getId(), 0L);
            long docHeaders = docHeaderCounts.getOrDefault(row.getId(), 0L);
            row.setLogCount(logs);
            row.setTotalDocCount(logs + docHeaders);
            row.setLogStatus(effectiveLogStatus(row.getLogStatus(), row.getApprovalStatus()));
            applyWarehouseNames(row, warehouses);
            applyContractGoods(row, contractGoods);
            row.setRejectReason(rejectReasons.get(row.getId()));
            row.setOpenedDate(openedDate(row, signedOpenDates));
            row.setSignSlots(PreservationBookSignSlots.of(row.getApprovalStatus(),
                    PreservationApprovalAdapter.SUBMIT_EXTERNAL.equals(row.getSignSubmitMode()),
                    signaturesByBook.get(row.getId())));
        }
        return rows;
    }

    /** Ngày mở sổ: chỉ sổ Đã duyệt; gửi duyệt bên ngoài lấy Ngày phê duyệt, trong hệ thống lấy ngày chữ ký cuối. */
    private static LocalDate openedDate(PreservationBookDto row, Map<Long, LocalDate> signedOpenDates) {
        if (!STATUS_APPROVED.equals(row.getApprovalStatus())) {
            return null;
        }
        if (PreservationApprovalAdapter.SUBMIT_EXTERNAL.equals(row.getSignSubmitMode())) {
            return row.getExtApprovalDate();
        }
        return signedOpenDates.get(row.getId());
    }

    /** Ngày chữ ký SIGNED cuối của từng sổ — với sổ Đã duyệt, bước ký cuối chính là lúc bìa được duyệt. */
    private static Map<Long, LocalDate> signedOpenDates(List<DocSignature> signatures) {
        Map<Long, LocalDate> dates = new HashMap<>();
        signatures.stream()
                .filter(signature -> SIGN_RESULT_SIGNED.equals(signature.getSignResult()))
                .filter(signature -> signature.getSignedAt() != null)
                .forEach(signature -> dates.merge(signature.getOwnerId(), signature.getSignedAt().toLocalDate(),
                        (a, b) -> a.isAfter(b) ? a : b));
        return dates;
    }

    /**
     * Chữ ký bìa ({@code DOC_SIGNATURE}) của các sổ cần đọc — MỘT truy vấn cho cả trang: sổ Từ chối (lý do từ chối, trả cả
     * ở danh sách vì màn chi tiết mở bằng dòng danh sách), sổ Đã duyệt trong hệ thống (Ngày mở sổ) và sổ Chờ duyệt trong hệ
     * thống (Bảng chữ ký: chân nào đã ký). Sổ khác không đọc.
     */
    private List<DocSignature> loadBookSignatures(List<PreservationBookDto> rows) {
        List<Long> ids = rows.stream()
                .filter(row -> STATUS_REJECTED.equals(row.getApprovalStatus())
                        || ((STATUS_APPROVED.equals(row.getApprovalStatus()) || STATUS_PENDING.equals(row.getApprovalStatus()))
                                && !PreservationApprovalAdapter.SUBMIT_EXTERNAL.equals(row.getSignSubmitMode())))
                .map(PreservationBookDto::getId)
                .filter(Objects::nonNull)
                .toList();
        return ids.isEmpty() ? List.of() : signatureRepository.findByOwnerTableAndOwnerIdIn(OWNER_TABLE, ids);
    }

    /** Lý do từ chối theo sổ: dòng REJECTED có lý do, lấy dòng ký sau cùng. */
    private static Map<Long, String> rejectReasons(List<DocSignature> signatures) {
        Map<Long, String> reasons = new HashMap<>();
        signatures.stream()
                // Dòng REJECTED: vai = bước BPMN bị từ chối (luồng 4 bước) hoặc APPROVER (sổ trình trước 17/10).
                .filter(signature -> "REJECTED".equals(signature.getSignResult()))
                .sorted(Comparator.comparing(DocSignature::getSignedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .filter(signature -> !ValidationUtils.isNullOrBlank(signature.getRejectReason()))
                .forEach(signature -> reasons.put(signature.getOwnerId(), signature.getRejectReason()));
        return reasons;
    }

    /**
     * Dòng hàng hợp đồng của các sổ — 3 ô tự điền Năm sản xuất / Xuất xứ / Mùa vụ. Khóa map là
     * {@code CONTRACT_NO|GOODS_ID}; dòng không gắn {@code GOODS_ID} đứng ở khóa {@code CONTRACT_NO|} để
     * hợp đồng 1 dòng hàng chưa map danh mục vẫn tự điền được.
     */
    private Map<String, Object[]> loadContractGoods(List<PreservationBookDto> rows) {
        Map<String, Object[]> result = new HashMap<>();
        List<String> contractNos = rows.stream().map(PreservationBookDto::getContractNo)
                .filter(no -> !ValidationUtils.isNullOrBlank(no)).distinct().toList();
        if (!contractNos.isEmpty()) {
            for (Object[] row : DataScopeContext.runUnscoped(() -> bookRepository.findContractGoods(contractNos))) {
                result.putIfAbsent(row[0] + "|" + Objects.toString(toLong(row[1]), ""), row);
            }
        }
        return result;
    }

    private static void applyContractGoods(PreservationBookDto row, Map<String, Object[]> contractGoods) {
        if (ValidationUtils.isNullOrBlank(row.getContractNo())) {
            return;
        }
        Object[] goods = contractGoods.get(row.getContractNo() + "|" + Objects.toString(row.getGoodsId(), ""));
        if (goods == null) {
            goods = contractGoods.get(row.getContractNo() + "|");
        }
        if (goods != null) {
            row.setManufactureYear(goods[2] == null ? null : ((Number) goods[2]).intValue());
            row.setOrigin(toText(goods[3]));
            row.setCropSeason(toText(goods[4]));
        }
    }

    /**
     * Mặt hàng của các sổ — cột "Tên hàng" (đặc tả 30/09) và đơn vị tính; bảng sổ chỉ lưu {@code GOODS_ID}.
     */
    private Map<Long, Goods> loadGoods(List<PreservationBookDto> rows) {
        Map<Long, Goods> byId = new HashMap<>();
        List<Long> ids = rows.stream().map(PreservationBookDto::getGoodsId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsIdIn(ids))
                    .forEach((Goods goods) -> byId.put(goods.getGoodsId(), goods));
        }
        return byId;
    }

    private Map<Long, Long> loadLogCounts(List<PreservationBookDto> rows) {
        Map<Long, Long> counts = new HashMap<>();
        List<Long> ids = rows.stream().map(PreservationBookDto::getId).filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            for (Object[] pair : logRepository.countByBookIds(ids)) {
                counts.put(toLong(pair[0]), toLong(pair[1]));
            }
        }
        return counts;
    }

    /**
     * Đếm số lượng biên bản/phiếu (DOC_HEADER) cho các sổ.
     * Cột "Tổng số BB/phiếu" trên màn Tra cứu nhật ký bảo quản (tra-cuu-nhat-ky-bao-quan.md:142) = logCount + docHeaderCount.
     */
    private Map<Long, Long> loadDocHeaderCounts(List<PreservationBookDto> rows) {
        Map<Long, Long> counts = new HashMap<>();
        List<Long> ids = rows.stream().map(PreservationBookDto::getId).filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            for (Object[] pair : bookRepository.countDocHeadersByBookIds(ids)) {
                counts.put(toLong(pair[0]), toLong(pair[1]));
            }
        }
        return counts;
    }

    /**
     * Ô thủ kho đang lưu TÊN ĐĂNG NHẬP (sổ lập trước 16/10) → đổi sang Họ tên khi hiển thị / in. Ô đã là họ tên thì
     * không khớp tài khoản nào và giữ nguyên — cùng quy tắc {@code applyKeeper}.
     */
    private Map<String, String> loadKeeperNames(List<PreservationBookDto> rows) {
        List<String> usernames = rows.stream().map(PreservationBookDto::getKeeper)
                .filter(keeper -> !ValidationUtils.isNullOrBlank(keeper))
                .map(keeper -> keeper.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        Map<String, String> names = new HashMap<>();
        if (!usernames.isEmpty()) {
            for (Object[] row : bookRepository.findFullNamesByUsernames(usernames)) {
                String fullName = toText(row[1]);
                if (!ValidationUtils.isNullOrBlank(fullName)) {
                    names.put(toText(row[0]), fullName.trim());
                }
            }
        }
        return names;
    }

    private Map<Long, String> loadCategoryNames(List<PreservationBookDto> rows) {
        Map<Long, String> names = new HashMap<>();
        List<Long> ids = rows.stream().map(PreservationBookDto::getGoodsCategoryId)
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findByIdIn(ids))
                    .forEach(category -> names.put(category.getId(), category.getCategoryName()));
        }
        return names;
    }

    /** Nạp nút kho của các sổ cùng toàn bộ tổ tiên — mỗi TẦNG cây 1 query. */
    private Map<Long, Warehouse> loadWarehouseChains(List<PreservationBookDto> rows) {
        Map<Long, Warehouse> nodes = new HashMap<>();
        List<Long> pending = rows.stream().map(PreservationBookDto::getWarehouseId)
                .filter(Objects::nonNull).distinct().toList();
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !pending.isEmpty(); depth++) {
            List<Long> batch = pending;
            List<Warehouse> loaded = DataScopeContext.runUnscoped(() -> warehouseRepository.findByIdIn(batch));
            loaded.forEach(node -> nodes.put(node.getId(), node));
            pending = loaded.stream().map(Warehouse::getParentId)
                    .filter(Objects::nonNull)
                    .filter(parentId -> !nodes.containsKey(parentId))
                    .distinct()
                    .toList();
        }
        return nodes;
    }

    /**
     * Leo từ nút đã ghi lên gốc, gán tên theo cấp.
     *
     * <p>Ngăn và Lô GỘP vào một chuỗi ("Ngăn 113 / Lô 02-1") vì đặc tả chỉ có một cột
     * "Số lô/ngăn/kho" và bản in M05-HD cũng ghép sẵn như vậy.</p>
     */
    private void applyWarehouseNames(PreservationBookDto row, Map<Long, Warehouse> nodes) {
        Warehouse node = row.getWarehouseId() == null ? null : nodes.get(row.getWarehouseId());
        List<String> binParts = new ArrayList<>();
        // Chặn theo nút ĐÃ ĐI QUA, không chỉ theo độ sâu: danh mục kho khai lỗi thành vòng
        // (A là cha của B, B là cha của A) thì chặn bằng độ sâu vẫn ra "Ngăn A / Ngăn A / ..."
        // — dừng đúng chỗ mới cho ra tên sạch.
        Set<Long> visited = new HashSet<>();
        for (int depth = 0; node != null && depth < MAX_WAREHOUSE_DEPTH && visited.add(node.getId()); depth++) {
            switch (Objects.toString(node.getWhLevel(), "")) {
                case WH_LEVEL_LOT -> {
                    binParts.add(0, node.getName());
                    row.setLotName(node.getName());
                    row.setLotId(node.getId());
                }
                case WH_LEVEL_COMPARTMENT -> {
                    binParts.add(0, node.getName());
                    row.setCompartmentName(node.getName());
                    row.setCompartmentId(node.getId());
                }
                case WH_LEVEL_BUILDING -> {
                    row.setBuildingName(node.getName());
                    row.setWarehouseName(node.getName());
                    row.setBuildingId(node.getId());
                }
                case WH_LEVEL_SITE -> {
                    row.setSiteName(node.getName());
                    row.setSiteId(node.getId());
                }
                case "BRANCH" -> row.setBranchName(node.getName());
                default -> {
                    // DEPT: không hiển thị trên màn này.
                }
            }
            node = node.getParentId() == null ? null : nodes.get(node.getParentId());
        }
        row.setBinName(binParts.isEmpty() ? null : String.join(" / ", binParts));
    }

    /**
     * Chặn mọi thao tác SỬA của một sổ không còn ở trạng thái Dự thảo.
     *
     * <p>Đặc tả `So-bao-quan.md` cập nhật 2026-09-16 (BA chốt cho cả 10 biên bản QLCL): trạng thái
     * **Từ chối KHÔNG cho sửa/xóa** — sổ bị từ chối chỉ được Xem, muốn lập lại thì lập sổ mới. Trước
     * đó tài liệu tự mâu thuẫn (mục danh sách cho sửa, mục chi tiết không) và code chọn bản CHO
     * SỬA; nay theo bản đã chốt.</p>
     *
     * <p>Phải chặn ở BACKEND chứ không chỉ ẩn nút: ẩn nút trên UI không ngăn được request gọi
     * thẳng vào endpoint.</p>
     */
    private void requireDraft(PreservationBook entity, String messageKey) {
        if (!STATUS_DRAFT.equals(entity.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    /** Nút kho đang chọn và các nút cha của nó, thứ tự từ dưới lên. */
    private List<Warehouse> warehouseChain(Long warehouseId) {
        List<Warehouse> chain = new ArrayList<>();
        Long currentId = warehouseId;
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && currentId != null; depth++) {
            Long lookupId = currentId;
            Warehouse node = warehouseRepository.findById(lookupId).orElse(null);
            if (node == null) {
                break;
            }
            chain.add(node);
            currentId = node.getParentId();
        }
        return chain;
    }

    /** Tên nút đầu tiên khớp một trong các cấp truyền vào. */
    private String nameOfLevel(List<Warehouse> chain, String... levels) {
        for (String level : levels) {
            for (Warehouse node : chain) {
                if (level.equalsIgnoreCase(node.getWhLevel())) {
                    return node.getName();
                }
            }
        }
        return null;
    }

    /**
     * Giá trị đầu tiên không rỗng khi đi từ nút đang chọn lên trên.
     *
     * @param preferLevel ưu tiên nút ở cấp này trước; null = xét lần lượt từ dưới lên
     */
    private String firstNonBlank(List<Warehouse> chain, String preferLevel,
            java.util.function.Function<Warehouse, String> getter) {
        if (preferLevel != null) {
            for (Warehouse node : chain) {
                if (preferLevel.equalsIgnoreCase(node.getWhLevel())
                        && !ValidationUtils.isNullOrBlank(getter.apply(node))) {
                    return getter.apply(node).trim();
                }
            }
        }
        for (Warehouse node : chain) {
            if (!ValidationUtils.isNullOrBlank(getter.apply(node))) {
                return getter.apply(node).trim();
            }
        }
        return null;
    }

    /** Dòng chứng từ của sổ; cột CLOB (ABSTRACT/NOTE/CONCLUSION) đọc thành chuỗi — tránh {@code oracle.sql.CLOB@…}. */
    private List<Object[]> docHeaderRows(java.util.Collection<Long> bookIds) {
        List<Object[]> rows = bookRepository.findDocHeadersByBookIds(bookIds);
        for (Object[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                if (row[i] instanceof java.sql.Clob clob) {
                    row[i] = readClob(clob);
                }
            }
        }
        return rows;
    }

    private static String readClob(java.sql.Clob clob) {
        try {
            return clob.length() == 0 ? "" : clob.getSubString(1, (int) clob.length());
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Không đọc được cột CLOB của chứng từ", e);
        } finally {
            try {
                clob.free();
            } catch (java.sql.SQLException | RuntimeException ignored) {
                // giải phóng tạm — không ảnh hưởng kết quả
            }
        }
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return value instanceof Number number ? BigDecimal.valueOf(number.doubleValue()) : null;
    }

    private static String toText(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /** Native query trả java.sql.Timestamp hoặc java.sql.Date tùy driver — nhận cả hai (và cả LocalDateTime/LocalDate/java.util.Date). */
    private static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.toLocalDate();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof java.util.Date utilDate) {
            return Instant.ofEpochMilli(utilDate.getTime()).atZone(ZoneId.systemDefault()).toLocalDate();
        }
        return null;
    }

    /** Điều kiện lọc dùng chung cho tìm kiếm và xuất danh sách — hai chỗ phải ra cùng tập bản ghi. */
    private Specification<PreservationBook> buildSpecification(PreservationBookFilterRequest filter) {
        // Sổ gắn vào nút Lô/Ngăn nên lọc theo Điểm kho phải lấy cả cây con của điểm kho đó.
        List<Long> siteWarehouseIds = filter.getSiteId() == null ? null : selfAndDescendantIds(filter.getSiteId());

        String docTypeCode = (filter.getDocTypeCode() != null && !filter.getDocTypeCode().trim().isEmpty())
                ? filter.getDocTypeCode().trim() : null;
        String inspectionKind = (filter.getInspectionKind() != null && !filter.getInspectionKind().trim().isEmpty())
                ? filter.getInspectionKind().trim() : null;

        List<Long> matchedDocBookIds = null;
        if (docTypeCode != null || inspectionKind != null) {
            matchedDocBookIds = bookRepository.findBookIdsMatchingDocs(docTypeCode, inspectionKind);
        }

        return PreservationBookSpecification.hasKeyword(filter.getKeyword())
                .and(PreservationBookSpecification.hasWarehouseId(filter.getWarehouseId()))
                .and(PreservationBookSpecification.warehouseIdIn(siteWarehouseIds))
                .and(PreservationBookSpecification.hasBinName(filter.getBinName()))
                .and(PreservationBookSpecification.hasKeeper(filter.getKeeper()))
                .and(PreservationBookSpecification.inQtyRange(filter.getQtyFrom(), filter.getQtyTo()))
                .and(PreservationBookSpecification.qtyContains(filter.getQtyKeyword()))
                .and(PreservationBookSpecification.hasQualitySpec(filter.getQualitySpec()))
                .and(PreservationBookSpecification.hasPreservationMethod(filter.getPreservationMethod()))
                .and(PreservationBookSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(PreservationBookSpecification.goodsCategoryIdIn(filter.getGoodsCategoryIds()))
                .and(PreservationBookSpecification.hasGoodsName(filter.getGoodsName()))
                .and(PreservationBookSpecification.hasLogOfCheckType(filter.getCheckType()))
                .and(PreservationBookSpecification.hasLogStatus(filter.getLogStatus()))
                .and(PreservationBookSpecification.hasApprovalStatus(filter.getApprovalStatus()))
                .and(PreservationBookSpecification.inImportDateRange(filter.getFromDate(), filter.getToDate()))
                .and(PreservationBookSpecification.bookIdIn(matchedDocBookIds));
    }

    /** Điểm kho + mọi nút con của nó, duyệt theo từng tầng (1 query/tầng). */
    private List<Long> selfAndDescendantIds(Long rootId) {
        List<Long> result = new ArrayList<>();
        List<Long> level = List.of(rootId);
        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !level.isEmpty(); depth++) {
            result.addAll(level);
            List<Long> parents = level;
            // Danh mục kho dùng chung, không thuộc phạm vi dữ liệu của người dùng -> bỏ enforce.
            level = DataScopeContext.runUnscoped(() -> warehouseRepository.findByParentIdIn(parents)).stream()
                    .map(Warehouse::getId)
                    .filter(id -> !result.contains(id))
                    .toList();
        }
        return result;
    }

    @Override
    public PreservationBookDto submit(Long id, PreservationBookDto dto) {
        log.info("Gửi duyệt sổ theo dõi bảo quản: id={}", id);
        PreservationBook entity = findForUpdateOrThrow(id);
        requireDraft(entity, MSG_SUBMIT_INVALID_STATUS);
        // Sổ Dự thảo lập trước khi có luật "số lượng > 0" (hoặc để trống số lượng) phải sửa lại mới gửi duyệt được.
        requirePositiveQty(entity.getQty());
        requireNoOtherActive(entity);

        if (dto != null && SUBMIT_MODE_EXTERNAL.equalsIgnoreCase(dto.getSignSubmitMode())) {
            approvalFlow.submitExternal(entity, dto);
        } else {
            approvalFlow.submitInternal(entity, () -> loadById(id));
        }
        touch(entity);
        bookRepository.save(entity);

        log.info("Gửi duyệt sổ thành công: id={}, trạng thái={}", id, entity.getApprovalStatus());
        PreservationBookDto result = loadById(id);
        result.setSimSignRequired(approvalFlow.simSignRequired(entity));
        return result;
    }

    @Override
    public PreservationBookDto approve(Long id, String pin) {
        log.info("Phê duyệt sổ theo dõi bảo quản: id={}", id);
        PreservationBook entity = findForUpdateOrThrow(id);
        requireNoOtherActive(entity);
        String signedStep = approvalFlow.callerStepName(entity);
        String warning = approvalFlow.approve(entity, pin);
        touch(entity);
        bookRepository.save(entity);

        log.info("Phê duyệt sổ thành công: id={}, trạng thái={}", id, entity.getApprovalStatus());
        PreservationBookDto dto = loadById(id);
        dto.setWarning(warning);
        dto.setSignedStepName(signedStep);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PreservationBookDocumentService.RenderedFile render(Long id) {
        return documents.view(findOrThrow(id), () -> loadById(id));
    }

    /**
     * "Xem văn bản" ở Thêm mới / Chỉnh sửa (So-bao-quan.md dòng 129): sinh PDF từ mẫu theo dữ liệu ĐANG CÓ trên form —
     * KHÔNG validate, KHÔNG lưu; form trống vẫn xem được (ô trống in "……"). Chỉ bơm tên các cấp kho / loại hàng / tên
     * hàng theo khóa form gửi lên; ghi chép (nếu sổ đã có id) lấy theo sổ đã lưu.
     */
    @Override
    @Transactional(readOnly = true)
    public PreservationBookDocumentService.RenderedFile preview(PreservationBookDto form) {
        PreservationBookDto dto = form == null ? new PreservationBookDto() : form;
        log.info("Xem trước văn bản sổ theo dữ liệu form (không lưu): id={}", dto.getId());
        enrich(List.of(dto));
        return documents.render(dto);
    }

    @Override
    @Transactional(readOnly = true)
    public SignerPlanService.SignerPlan signerPlan(Long id) {
        PreservationBook entity = findOrThrow(id);
        requireDraft(entity, MSG_SUBMIT_INVALID_STATUS);
        return approvalFlow.plan(entity);
    }

    @Override
    public SignerPlanService.SignerPlan saveSigners(Long id, Map<String, String> choices) {
        PreservationBook entity = findForUpdateOrThrow(id);
        requireDraft(entity, MSG_SUBMIT_INVALID_STATUS);
        return approvalFlow.saveSigners(entity, choices);
    }

    @Override
    public PreservationBookDto close(Long id) {
        log.info("Đóng sổ theo dõi bảo quản: id={}", id);
        PreservationBook entity = findOrThrow(id);
        if (!LOG_STATUS_OPEN.equals(effectiveLogStatus(entity))) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.close.invalidStatus"));
        }
        entity.setLogStatus(LOG_STATUS_CLOSED);
        entity.setClosedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        touch(entity);
        bookRepository.save(entity);

        log.info("Đóng sổ thành công: id={}", id);
        return loadById(id);
    }

    @Override
    public PreservationBookDto reopen(Long id) {
        log.info("Mở lại sổ theo dõi bảo quản: id={}", id);
        PreservationBook entity = findOrThrow(id);
        if (!LOG_STATUS_CLOSED.equals(effectiveLogStatus(entity))) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.reopen.invalidStatus"));
        }
        // So-bao-quan.md: chặn nếu đã có sổ khác còn hiệu lực (chưa đóng, chưa hủy — kể cả Dự thảo / Chờ duyệt) cho cùng
        // lô/ngăn/kho + mặt hàng; cùng định nghĩa "hiệu lực" với bước Lưu (validate).
        // BỎ enforce phân quyền dữ liệu: sổ trùng của người khác mà bị lọc mất thì chặn thành vô nghĩa.
        boolean otherOpen = DataScopeContext.runUnscoped(() -> bookRepository.existsActiveOther(
                id, entity.getWarehouseId(), entity.getGoodsId()));
        if (otherOpen) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.reopen.otherOpen"));
        }
        entity.setLogStatus(LOG_STATUS_OPEN);
        entity.setReopenedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        touch(entity);
        bookRepository.save(entity);

        log.info("Mở lại sổ thành công: id={}", id);
        return loadById(id);
    }

    /**
     * Mỗi lô/ngăn/kho + mặt hàng chỉ 01 sổ hiệu lực (So-bao-quan.md, Validate) — kiểm lại ở Gửi duyệt và Phê duyệt chứ không
     * chỉ lúc Lưu: tester 27/10 (TC_QLCL_STDBQ_0303) thấy 2 sổ cùng "Đã mở" trên cùng ngăn + mặt hàng. Cùng định nghĩa
     * "hiệu lực" với bước Lưu; BỎ enforce phân quyền dữ liệu (sổ trùng của người khác bị lọc mất thì chặn thành vô nghĩa).
     */
    private void requireNoOtherActive(PreservationBook entity) {
        boolean activeOther = DataScopeContext.runUnscoped(() -> bookRepository.existsActiveOther(
                entity.getBookId(), entity.getWarehouseId(), entity.getGoodsId()));
        if (activeOther) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.activeExists"));
        }
    }

    /**
     * Trạng thái sổ hiện hành. Sổ lập TRƯỚC 30/09 chưa có cột {@code LOG_STATUS} (NULL): suy theo
     * đúng quy tắc của prototype — bìa Đã duyệt = Đã mở, còn lại = Chưa mở.
     */
    static String effectiveLogStatus(String logStatus, String approvalStatus) {
        if (!ValidationUtils.isNullOrBlank(logStatus)) {
            // Quy mã cũ (da-mo…) về mã mới để mọi so sánh phía sau chỉ cần biết mã mới.
            return PreservationCodes.LogStatus.ALIAS.normalize(logStatus);
        }
        return STATUS_APPROVED.equals(approvalStatus) ? LOG_STATUS_OPEN : LOG_STATUS_NOT_OPEN;
    }

    private static String effectiveLogStatus(PreservationBook entity) {
        return effectiveLogStatus(entity.getLogStatus(), entity.getApprovalStatus());
    }

    @Override
    public PreservationBookDto reject(Long id, String reason) {
        log.info("Từ chối sổ theo dõi bảo quản: id={}", id);
        // isNullOrBlank chứ KHÔNG phải isNullOrEmpty: isNullOrEmpty dùng hasLength nên chuỗi
        // toàn khoảng trắng vẫn lọt, trim() xong thành "" mà Oracle coi '' là NULL ->
        // vỡ CK_DOC_STATUS_LOG_1 (REASON bắt buộc với TuChoi/Huy).
        if (ValidationUtils.isNullOrBlank(reason)) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.reject.reasonRequired"));
        }
        PreservationBook entity = findForUpdateOrThrow(id);
        // Lý do + người từ chối ghi vào DOC_SIGNATURE (SIGN_RESULT=REJECTED) qua fis-approval.
        approvalFlow.reject(entity, reason.trim());
        touch(entity);
        bookRepository.save(entity);

        log.info("Từ chối sổ thành công: id={}", id);
        return loadById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportList(SearchRequest<PreservationBookFilterRequest> request) {
        PreservationBookFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new PreservationBookFilterRequest();
        log.info("Xuất danh sách sổ theo dõi bảo quản với filter: {}", filter);

        List<PreservationBook> rows = bookRepository.findAll(
                buildSpecification(filter), Sort.by(Sort.Direction.DESC, BOOK_ID));
        log.info("Xuất danh sách sổ theo dõi bảo quản: {} dòng", rows.size());
        return excelHelper.export(toEnrichedDtos(rows));
    }

    // Nếu DOC_TYPE chưa có dữ liệu thì giữ nguyên mã code (docTypeCode) theo yêu cầu nghiệp vụ.

    /** Nhãn kỳ kiểm tra theo mã STORAGE_CHECK MỚI (0..5); mã cũ NGAY… được quy về mã mới trước khi tra. */
    private static final Map<String, String> DIARY_CHECK_TYPE_LABELS = Map.of(
            "0", "Hàng ngày",
            "1", "Hàng tuần",
            "2", "Hàng tháng",
            "3", "Hàng quý",
            "4", "Hàng năm",
            PreservationCodes.CheckType.ADHOC, LABEL_DOT_XUAT
    );

    private static final Map<String, String> APPROVAL_STATUS_LABELS = Map.of(
            STATUS_DRAFT, "Dự thảo",
            STATUS_PENDING, "Chờ duyệt",
            STATUS_APPROVED, LABEL_DA_DUYET,
            STATUS_REJECTED, "Từ chối",
            "DaHuy", "Đã hủy"
    );

    private static String labelOf(String code) {
        if (code == null || code.trim().isEmpty() || "-".equals(code) || "—".equals(code)) {
            return "-";
        }
        return APPROVAL_STATUS_LABELS.getOrDefault(code, code);
    }

    private static boolean matchesInspectionKind(String docKind, String filterKind) {
        if (filterKind == null || filterKind.isBlank()) {
            return true;
        }
        if (docKind == null || docKind.isBlank()) {
            return false;
        }
        String dk = docKind.trim();
        String fk = filterKind.trim();
        if (dk.equalsIgnoreCase(fk)) {
            return true;
        }
        String normFk = INSPECTION_KIND_CODE_MAP.getOrDefault(fk, fk);
        String normDk = INSPECTION_KIND_CODE_MAP.getOrDefault(dk, dk);
        if (normDk.equalsIgnoreCase(normFk)) {
            return true;
        }
        boolean fIsDinhKy = "2".equals(fk) || normFk.equalsIgnoreCase(INSPECTION_KIND_DINH_KY) || normFk.equalsIgnoreCase(LABEL_DINH_KY) || normFk.equalsIgnoreCase(INSPECTION_KIND_PERIODIC);
        boolean dIsDinhKy = "2".equals(dk) || normDk.equalsIgnoreCase(INSPECTION_KIND_DINH_KY) || normDk.equalsIgnoreCase(LABEL_DINH_KY) || normDk.equalsIgnoreCase(INSPECTION_KIND_PERIODIC);
        if (fIsDinhKy && dIsDinhKy) {
            return true;
        }
        boolean fIsDotXuat = "3".equals(fk) || normFk.equalsIgnoreCase(INSPECTION_KIND_DOT_XUAT) || normFk.equalsIgnoreCase(LABEL_DOT_XUAT) || normFk.equalsIgnoreCase(INSPECTION_KIND_ADHOC);
        boolean dIsDotXuat = "3".equals(dk) || normDk.equalsIgnoreCase(INSPECTION_KIND_DOT_XUAT) || normDk.equalsIgnoreCase(LABEL_DOT_XUAT) || normDk.equalsIgnoreCase(INSPECTION_KIND_ADHOC);
        return fIsDotXuat && dIsDotXuat;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportDiary(SearchRequest<PreservationBookFilterRequest> request) {
        try {
            PreservationBookFilterRequest filter = request != null && request.getFilter() != null
                    ? request.getFilter()
                    : new PreservationBookFilterRequest();
            log.info("Xuất Excel nhật ký bảo quản với filter: {}", filter);

            List<com.fis.inventory.dto.PreservationDiaryFlatRow> flatRows = getDiaryFlatRows(filter);
            log.info("Tổng số dòng chi tiết xuất Excel: {}", flatRows.size());
            return diaryExcelHelper.export(flatRows);
        } catch (Exception e) {
            log.error("Lỗi xuất Excel nhật ký bảo quản: ", e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportDiaryPdf(SearchRequest<PreservationBookFilterRequest> request) {
        try {
            PreservationBookFilterRequest filter = request != null && request.getFilter() != null
                    ? request.getFilter()
                    : new PreservationBookFilterRequest();
            log.info("Xuất PDF nhật ký bảo quản với filter: {}", filter);

            List<com.fis.inventory.dto.PreservationDiaryFlatRow> flatRows = getDiaryFlatRows(filter);
            log.info("Tổng số dòng chi tiết xuất PDF: {}", flatRows.size());
            byte[] xlsxBytes = diaryExcelHelper.export(flatRows);
            return pdfConverter.toPdf(xlsxBytes, "nhat-ky-bao-quan.xlsx");
        } catch (Exception e) {
            log.error("Lỗi xuất PDF nhật ký bảo quản: ", e);
            throw e;
        }
    }

    private List<com.fis.inventory.dto.PreservationDiaryFlatRow> getDiaryFlatRows(PreservationBookFilterRequest filter) {
        List<PreservationBook> books = bookRepository.findAll(
                buildSpecification(filter), Sort.by(Sort.Direction.DESC, BOOK_ID));
        log.info("Tìm thấy {} lô hàng phù hợp", books.size());

        List<PreservationBookDto> enrichedBooks = toEnrichedDtos(books);
        List<Long> bookIds = enrichedBooks.stream().map(PreservationBookDto::getId).filter(Objects::nonNull).distinct().toList();

        Map<Long, List<Object[]>> logsByBook = new HashMap<>();
        Map<Long, List<Object[]>> docsByBook = new HashMap<>();
        batchFetchLogsAndDocs(bookIds, logsByBook, docsByBook);

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        List<com.fis.inventory.dto.PreservationDiaryFlatRow> flatRows = new ArrayList<>();

        for (PreservationBookDto book : enrichedBooks) {
            flatRows.addAll(buildFlatRowsForBook(book, docsByBook.getOrDefault(book.getId(), List.of()),
                    logsByBook.getOrDefault(book.getId(), List.of()), filter, dtf));
        }
        return flatRows;
    }

    private void batchFetchLogsAndDocs(List<Long> bookIds, Map<Long, List<Object[]>> logsByBook, Map<Long, List<Object[]>> docsByBook) {
        int batchSize = 900;
        for (int from = 0; from < bookIds.size(); from += batchSize) {
            List<Long> chunk = bookIds.subList(from, Math.min(from + batchSize, bookIds.size()));
            for (Object[] logRow : logRepository.findLogsByBookIds(chunk)) {
                Long bId = toLong(logRow[0]);
                if (bId != null) {
                    logsByBook.computeIfAbsent(bId, k -> new ArrayList<>()).add(logRow);
                }
            }
            for (Object[] docRow : docHeaderRows(chunk)) {
                Long bId = toLong(docRow[0]);
                if (bId != null) {
                    docsByBook.computeIfAbsent(bId, k -> new ArrayList<>()).add(docRow);
                }
            }
        }
    }

    private List<com.fis.inventory.dto.PreservationDiaryFlatRow> buildFlatRowsForBook(
            PreservationBookDto book, List<Object[]> rawDocs, List<Object[]> rawLogs,
            PreservationBookFilterRequest filter, DateTimeFormatter dtf) {
        String filterDocType = filter.getDocTypeCode() != null ? filter.getDocTypeCode().trim() : null;
        String filterInspectionKind = filter.getInspectionKind() != null ? filter.getInspectionKind().trim() : null;

        List<Object[]> docs = filterDocs(rawDocs, filterDocType, filterInspectionKind);
        List<Object[]> logs = (filterDocType != null && !filterDocType.isEmpty())
                ? List.of()
                : filterLogs(rawLogs, filterInspectionKind);

        List<com.fis.inventory.dto.PreservationDiaryFlatRow> rows = new ArrayList<>();
        for (Object[] doc : docs) {
            rows.add(buildDocFlatRow(book, doc, dtf));
        }
        for (Object[] logRow : logs) {
            rows.add(buildLogFlatRow(book, logRow, dtf));
        }
        if (rows.isEmpty()) {
            rows.add(buildEmptyFlatRow(book));
        }
        return rows;
    }

    private List<Object[]> filterDocs(List<Object[]> docs, String filterDocType, String filterInspectionKind) {
        List<Object[]> result = docs;
        if (filterDocType != null && !filterDocType.isEmpty()) {
            result = result.stream().filter(d -> filterDocType.equalsIgnoreCase(Objects.toString(d[2], ""))).toList();
        }
        if (filterInspectionKind != null && !filterInspectionKind.isEmpty()) {
            result = result.stream().filter(d -> {
                String docKind = d.length > 12 && d[12] != null ? d[12].toString() : "";
                return matchesInspectionKind(docKind, filterInspectionKind);
            }).toList();
        }
        return result;
    }

    /** Lần ghi chép Đột xuất — mã STORAGE_CHECK mới (5) hoặc mã cũ DOT_XUAT. */
    private static boolean isAdhocCheckType(String checkType) {
        return PreservationCodes.CheckType.ALIAS.is(checkType, PreservationCodes.CheckType.ADHOC);
    }

    private List<Object[]> filterLogs(List<Object[]> logs, String filterInspectionKind) {
        if (filterInspectionKind == null || filterInspectionKind.isEmpty()) {
            return logs;
        }
        String fk = filterInspectionKind.trim();
        String normFk = INSPECTION_KIND_CODE_MAP.getOrDefault(fk, fk);
        boolean fIsDinhKy = "2".equals(fk) || normFk.equalsIgnoreCase(INSPECTION_KIND_DINH_KY) || normFk.equalsIgnoreCase(LABEL_DINH_KY) || normFk.equalsIgnoreCase(INSPECTION_KIND_PERIODIC);
        boolean fIsDotXuat = "3".equals(fk) || normFk.equalsIgnoreCase(INSPECTION_KIND_DOT_XUAT) || normFk.equalsIgnoreCase(LABEL_DOT_XUAT) || normFk.equalsIgnoreCase(INSPECTION_KIND_ADHOC);
        if (fIsDinhKy) {
            return logs.stream().filter(l -> !isAdhocCheckType(Objects.toString(l[2], ""))).toList();
        }
        if (fIsDotXuat) {
            return logs.stream().filter(l -> isAdhocCheckType(Objects.toString(l[2], ""))).toList();
        }
        return List.of();
    }

    private com.fis.inventory.dto.PreservationDiaryFlatRow buildDocFlatRow(
            PreservationBookDto book, Object[] doc, DateTimeFormatter dtf) {
        String docTypeCode = Objects.toString(doc[2], "");
        // Nếu không lấy được tên bên bảng DOC_TYPE (null hoặc rỗng) thì giữ nguyên mã code (docTypeCode).
        String docNameFromDb = doc.length > 11 && doc[11] != null ? Objects.toString(doc[11], "").trim() : null;
        String docName = (docNameFromDb != null && !docNameFromDb.isEmpty()) ? docNameFromDb : docTypeCode;
        String docNo = Objects.toString(doc[3], "—");

        // Nghiệp vụ Ngày lập chứng từ (database-design §B0c):
        // Bảng DOC_HEADER không có cột DOC_DATE cố định.
        // Ưu tiên 1: Lấy ngày duyệt (APPROVED_DATE) của chứng từ đã duyệt.
        // Fallback 2: Nếu chưa duyệt (APPROVED_DATE null) thì lấy ngày tạo (CREATED_AT) trên hệ thống.
        // (Oracle JDBC trả java.sql.Timestamp cho cột DATE nên dùng toLocalDate() để parse chuẩn xác, tránh bị trống)
        LocalDate docDate = toLocalDate(doc[4]);
        if (docDate == null) {
            docDate = toLocalDate(doc[5]);
        }
        String docDateStr = docDate != null ? docDate.format(dtf) : "—";

        String creator = Objects.toString(doc[6], "—");
        String rawStatus = (doc[7] != null && !doc[7].toString().trim().isEmpty()) ? doc[7].toString().trim() : null;
        String approvalStatus = labelOf(rawStatus);
        String content = Objects.toString(doc[8], Objects.toString(doc[9], "—"));
        String result = Objects.toString(doc[10], "—");
        String subsystem = docConfig.subsystemOf(docTypeCode);

        // Loại kiểm tra: lấy động từ AP_DOMAIN qua SQL JOIN, không có thì để rỗng "".
        String inspectionKind = (doc.length > 12 && doc[12] != null)
                ? Objects.toString(doc[12], "").trim()
                : "";

        return com.fis.inventory.dto.PreservationDiaryFlatRow.builder()
                .siteName(book.getSiteName())
                .buildingName(book.getBuildingName())
                .lotName(book.getLotName())
                .goodsCategoryName(book.getGoodsCategoryName())
                .goodsName(book.getGoodsName())
                .inspectionKind(inspectionKind)
                .docType(docName)
                .docNo(docNo)
                .logPeriod("—")
                .subsystem(subsystem)
                .docDate(docDateStr)
                .creator(creator)
                .content(content)
                .result(result)
                .approvalStatus(approvalStatus)
                .build();
    }

    private com.fis.inventory.dto.PreservationDiaryFlatRow buildLogFlatRow(
            PreservationBookDto book, Object[] logRow, DateTimeFormatter dtf) {
        String checkType = Objects.toString(logRow[2], "");
        String logPeriod = DIARY_CHECK_TYPE_LABELS.getOrDefault(
                Objects.toString(PreservationCodes.CheckType.ALIAS.normalize(checkType), ""), "—");
        boolean isAdHoc = isAdhocCheckType(checkType);

        LocalDate logDate = toLocalDate(logRow[1]);
        String dateStr = logDate != null ? logDate.format(dtf) : "—";

        String performer = Objects.toString(logRow[3], "—");
        String content = Objects.toString(logRow[4], "—");
        String result = Objects.toString(logRow[5], "—");

        return com.fis.inventory.dto.PreservationDiaryFlatRow.builder()
                .siteName(book.getSiteName())
                .buildingName(book.getBuildingName())
                .lotName(book.getLotName())
                .goodsCategoryName(book.getGoodsCategoryName())
                .goodsName(book.getGoodsName())
                .inspectionKind(isAdHoc ? LABEL_DOT_XUAT : LABEL_DINH_KY)
                .docType("Sổ theo dõi bảo quản")
                .docNo(book.getBookNo())
                .logPeriod(logPeriod)
                .subsystem("Sổ theo dõi bảo quản")
                .docDate(dateStr)
                .creator(performer)
                .content(content)
                .result(result)
                .approvalStatus(LABEL_DA_DUYET)
                .build();
    }

    private com.fis.inventory.dto.PreservationDiaryFlatRow buildEmptyFlatRow(PreservationBookDto book) {
        return com.fis.inventory.dto.PreservationDiaryFlatRow.builder()
                .siteName(book.getSiteName())
                .buildingName(book.getBuildingName())
                .lotName(book.getLotName())
                .goodsCategoryName(book.getGoodsCategoryName())
                .goodsName(book.getGoodsName())
                .inspectionKind("—")
                .docType("—")
                .docNo("—")
                .logPeriod("—")
                .subsystem("—")
                .docDate("—")
                .creator(book.getKeeper())
                .content("—")
                .result("—")
                .approvalStatus(labelOf(book.getApprovalStatus()))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<com.fis.inventory.dto.PreservationDocHistoryDto> getDocHistory(Long bookId) {
        if (bookId == null) {
            return List.of();
        }
        log.info("Lấy lịch sử biên bản/phiếu cho lô hàng bookId={}", bookId);
        List<Object[]> rows = docHeaderRows(List.of(bookId));
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        List<com.fis.inventory.dto.PreservationDocHistoryDto> result = rows.stream()
                .map(row -> mapToDocHistoryDto(row, bookId, dtf))
                .toList();
        log.info("Tìm thấy {} biên bản/phiếu cho lô bookId={}", result.size(), bookId);
        return result;
    }

    private com.fis.inventory.dto.PreservationDocHistoryDto mapToDocHistoryDto(
            Object[] row, Long bookId, DateTimeFormatter dtf) {
        Long docHeaderId = toLong(row[1]);
        String docTypeCode = Objects.toString(row[2], "");
        // Nếu không lấy được tên bên bảng DOC_TYPE (null hoặc rỗng) thì giữ nguyên mã code (docTypeCode).
        String docNameFromDb = row.length > 11 && row[11] != null ? Objects.toString(row[11], "").trim() : null;
        String docName = (docNameFromDb != null && !docNameFromDb.isEmpty()) ? docNameFromDb : docTypeCode;
        String docNo = Objects.toString(row[3], "—");

        // Nghiệp vụ Ngày lập chứng từ (database-design §B0c):
        // Bảng DOC_HEADER không có cột DOC_DATE cố định.
        // Ưu tiên 1: Lấy ngày duyệt (APPROVED_DATE) của chứng từ đã duyệt.
        // Fallback 2: Nếu chưa duyệt (APPROVED_DATE null) thì lấy ngày tạo (CREATED_AT) trên hệ thống.
        // (Oracle JDBC trả java.sql.Timestamp cho cột DATE nên dùng toLocalDate() để parse chuẩn xác, tránh bị trống)
        LocalDate docDate = toLocalDate(row[4]);
        if (docDate == null) {
            docDate = toLocalDate(row[5]);
        }
        String docDateStr = docDate != null ? docDate.format(dtf) : "";

        String creator = Objects.toString(row[6], "—");
        String approvalStatus = (row[7] != null && !row[7].toString().trim().isEmpty()) ? row[7].toString().trim() : null;
        String content = Objects.toString(row[8], Objects.toString(row[9], ""));
        String res = Objects.toString(row[10], "");
        String subsystem = docConfig.subsystemOf(docTypeCode);

        // Loại kiểm tra: lấy động từ AP_DOMAIN qua SQL JOIN, không có thì để rỗng "".
        String inspectionKind = (row.length > 12 && row[12] != null)
                ? Objects.toString(row[12], "").trim()
                : "";
        // Lấy trực tiếp từ h.CONTRACT_NO của chứng từ DOC_HEADER. Không fallback sang sổ bảo quản.
        String contractNo = (row.length > 13 && row[13] != null) ? Objects.toString(row[13], "").trim() : "";

        return com.fis.inventory.dto.PreservationDocHistoryDto.builder()
                .id(docHeaderId)
                .lotId(bookId)
                .contractNo(contractNo)
                .inspectionKind(inspectionKind)
                .docType(docName)
                .docTypeCode(docTypeCode)
                .docNo(docNo)
                .docDate(docDateStr)
                .creator(creator)
                .creatorPosition("Cán bộ kiểm tra")
                .approvalStatus(approvalStatus)
                .subsystem(subsystem)
                .content(content)
                .result(res)
                .build();
    }

    /**
     * Số sổ kế tiếp theo quy tắc của Danh mục chứng từ (đặc tả 30/09):
     * {@code STD-<số 4 chữ số>-<năm>-<mã chi cục>-<mã phòng>}, vd {@code STD-0001-2026-CCKVX-QLCL}.
     *
     * <p>Số thứ tự cấp theo từng Chi cục qua {@link DocNoGenerator} (bộ đếm có khóa). Khi chưa cấp
     * được — DOC_TYPE chưa khai mã {@code STD} hoặc vị trí kho không thuộc Chi cục nào — vẫn phải
     * ra một số duy nhất để lưu được sổ: dùng dãy dự phòng {@code STD-<số>-<năm>}.</p>
     */
    private String nextBookNo(Long warehouseId) {
        Warehouse branch = warehouseId == null ? null
                : DataScopeContext.runUnscoped(() -> warehouseChain(warehouseId)).stream()
                        .filter(node -> "BRANCH".equalsIgnoreCase(node.getWhLevel()))
                        .findFirst()
                        .orElse(null);
        if (branch != null) {
            String generated = docNoGenerator.next(DOC_TYPE_CODE, branch.getId(), branch.getCode());
            if (!ValidationUtils.isNullOrBlank(generated)
                    && Boolean.FALSE.equals(DataScopeContext.runUnscoped(() -> bookRepository.existsByBookNo(generated)))) {
                return generated;
            }
        }
        String prefix = DOC_TYPE_CODE + "-";
        String year = String.valueOf(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear());
        long seq = DataScopeContext.runUnscoped(() -> bookRepository.countByBookNoStartingWith(prefix)) + 1;
        for (int attempt = 0; attempt < 1000; attempt++, seq++) {
            String candidate = String.format("%s%04d-%s", prefix, seq, year);
            if (Boolean.FALSE.equals(DataScopeContext.runUnscoped(() -> bookRepository.existsByBookNo(candidate)))) {
                return candidate;
            }
        }
        throw new ValidationException(messageHelper.getMessage("preservationBook.validation.bookNo.required"));
    }

    private void touch(PreservationBook entity) {
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreservationDecisionGoodsDto> getDecisionGoods() {
        log.info("Lấy danh sách quyết định nhập + dòng hàng cho trang bìa sổ bảo quản");
        // Chứng từ QĐ và danh mục hàng là dữ liệu dùng chung để chọn — không lọc theo phạm vi kho người dùng.
        return DataScopeContext.runUnscoped(() -> bookRepository.findDecisionGoods(docConfig.decisionDocTypes())).stream()
                .map(row -> PreservationDecisionGoodsDto.builder()
                        .decisionNo(toText(row[0]))
                        .decisionDate(toLocalDate(row[1]))
                        .summary(toText(row[2]))
                        .goodsCategoryId(toLong(row[3]))
                        .goodsId(toLong(row[4]))
                        .goodsName(toText(row[5]))
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreservationContractGoodsDto> getContractGoods() {
        log.info("Lấy danh sách hợp đồng + dòng hàng cho trang bìa sổ bảo quản");
        Map<String, String> uomNames = loadUomNames();
        // Hợp đồng và danh mục hàng là dữ liệu dùng chung để chọn — không lọc theo phạm vi kho người dùng.
        List<PreservationContractGoodsDto> lines = DataScopeContext.runUnscoped(bookRepository::findContractGoodsOptions)
                .stream()
                .map(row -> PreservationContractGoodsDto.builder()
                        .contractNo(toText(row[0]))
                        .contractDate(toLocalDate(row[1]))
                        .summary(toText(row[2]))
                        .goodsCategoryId(toLong(row[3]))
                        .goodsId(toLong(row[4]))
                        .goodsName(toText(row[5]))
                        .manufactureYear(row[6] instanceof Number year ? year.intValue() : null)
                        .origin(toText(row[7]))
                        .cropSeason(toText(row[8]))
                        .uom(trimToNull(columnText(row, 9)))
                        .goodsCategoryName(columnText(row, 10))
                        .build())
                .toList();
        matchUnmappedLinesByName(lines, uomNames);
        lines.forEach(line -> line.setUomName(uomName(uomNames, line.getUom())));
        return lines;
    }

    /**
     * Dòng hợp đồng đồng bộ về mà CHƯA gắn mặt hàng ({@code SYNC_CONTRACT_GOODS.GOODS_ID} trống — tester 16/10: HĐ-2026-003
     * chọn xong Loại hàng trống, Tên hàng "No results found") thì thử khớp TÊN hàng ghi trên hợp đồng với Danh mục
     * hàng đang hiệu lực (bỏ hoa/thường và khoảng trắng thừa), lấy luôn loại hàng + đơn vị tính của mặt hàng đó.
     * CHỈ nhận khi khớp ĐÚNG MỘT mặt hàng: trùng tên thì để trống, tốt hơn gán nhầm hàng cho một sổ không sửa được ô.
     * Tên trên hợp đồng "có thể chi tiết hơn" tên danh mục (schema SYNC_CONTRACT_GOODS) nên không khớp được thì vẫn
     * để trống — phần đó là dữ liệu hợp đồng phải được ánh xạ sang danh mục, không đoán theo tiền tố.
     */
    private void matchUnmappedLinesByName(List<PreservationContractGoodsDto> lines, Map<String, String> uomNames) {
        List<PreservationContractGoodsDto> unmapped = lines.stream()
                .filter(line -> line.getGoodsId() == null && !ValidationUtils.isNullOrBlank(line.getGoodsName()))
                .toList();
        if (unmapped.isEmpty()) {
            return;
        }
        Map<String, List<Goods>> byName = new HashMap<>();
        for (Goods goods : DataScopeContext.runUnscoped(() -> goodsRepository.findByStatusOrderByGoodsNameAsc(1))) {
            byName.computeIfAbsent(goodsNameKey(goods.getGoodsName()), key -> new ArrayList<>()).add(goods);
        }
        for (PreservationContractGoodsDto line : unmapped) {
            List<Goods> matches = byName.get(goodsNameKey(line.getGoodsName()));
            if (matches == null || matches.size() != 1) {
                continue;
            }
            Goods goods = matches.get(0);
            line.setGoodsId(goods.getGoodsId());
            if (line.getGoodsCategoryId() == null) {
                line.setGoodsCategoryId(goods.getGoodsCategoryId());
            }
            if (ValidationUtils.isNullOrBlank(line.getUom())) {
                line.setUom(goods.getUom());
            }
        }
    }

    /** Khóa so tên hàng: bỏ khoảng trắng thừa + không phân biệt hoa/thường. */
    private static String goodsNameKey(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(VI_LOCALE);
    }

    /** Mã đơn vị tính → tên hiển thị, nguồn {@code AP_DOMAIN TYPE='UNIT'}. */
    private Map<String, String> loadUomNames() {
        Map<String, String> names = new HashMap<>();
        for (Object[] row : bookRepository.findUomNames()) {
            String code = toText(row[0]);
            String name = toText(row[1]);
            if (code != null && !code.isBlank() && name != null && !name.isBlank()) {
                names.putIfAbsent(code.trim(), name.trim());
            }
        }
        return names;
    }

    /**
     * Tên ĐVT theo mã UNIT ({@code GOODS.UOM}, {@code PRESERVATION_BOOK.UOM}); chưa khai trong danh mục thì giữ nguyên mã.
     * Trống → null (ô Đơn vị tính để người dùng tự nhập).
     */
    private static String uomName(Map<String, String> uomNames, String uomCode) {
        if (ValidationUtils.isNullOrBlank(uomCode)) {
            return null;
        }
        String trimmed = uomCode.trim();
        return uomNames.getOrDefault(trimmed, trimmed);
    }

    private static String trimToNull(String value) {
        return ValidationUtils.isNullOrBlank(value) ? null : value.trim();
    }

    /** Cột của dòng native query, trả null khi mảng ngắn hơn (bản test cũ chỉ có 9 cột). */
    private static String columnText(Object[] row, int index) {
        return index < row.length ? toText(row[index]) : null;
    }

    /**
     * Đơn vị tính để trống (FE khóa ô và chờ tự điền, hoặc mặt hàng chọn tay nên FE chưa biết đơn vị) thì lấy theo mặt
     * hàng của sổ: lưu MÃ UNIT của {@code GOODS.UOM} (không lưu tên). Người dùng đã nhập/được tự điền sẵn thì giữ nguyên.
     */
    private void applyDefaultUom(PreservationBook entity) {
        if (!ValidationUtils.isNullOrBlank(entity.getUom())) {
            entity.setUom(entity.getUom().trim());
            return;
        }
        entity.setUom(null);
        if (entity.getGoodsId() == null) {
            return;
        }
        DataScopeContext.runUnscoped(() -> goodsRepository.findByGoodsIdIn(List.of(entity.getGoodsId()))).stream()
                .findFirst()
                .ifPresent(goods -> entity.setUom(ValidationUtils.isNullOrBlank(goods.getUom()) ? null : goods.getUom().trim()));
    }

    /** Cán bộ kiểm tra = tài khoản đang đăng nhập (So-bao-quan.md 12/10: "Tự điền theo tài khoản đăng nhập"). */
    private void applyInspector(PreservationBook entity) {
        String username = CoreUtils.getUsername();
        if (ValidationUtils.isNullOrBlank(username)) {
            return;
        }
        String fullName = signatureRepository.findFullName(username);
        entity.setInspector(ValidationUtils.isNullOrBlank(fullName) ? username : fullName);
        entity.setInspectorUserId(signatureRepository.findUserId(username));
    }

    private PreservationBook findOrThrow(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("preservationBook.notFound")));
    }

    /** Như {@link #findOrThrow} nhưng KHOÁ dòng tới hết transaction — dùng cho thao tác đổi trạng thái duyệt. */
    private PreservationBook findForUpdateOrThrow(Long id) {
        return bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("preservationBook.notFound")));
    }

    /**
     * Số lượng hàng lưu kho trên bìa: bắt buộc và LỚN HƠN 0. md So-bao-quan.md (mục Sửa) liệt kê Số lượng là trường bắt
     * buộc của bìa; "lớn hơn 0" theo tester 16/10 — sổ số lượng 0/âm làm sai số liệu tồn và đối chiếu.
     */
    private void requirePositiveQty(BigDecimal qty) {
        if (qty == null) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.qty.required"));
        }
        if (qty.signum() <= 0) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.qty.positive"));
        }
    }

    /** Check tay + message key theo phong cách chủ đạo của dự án (§12). */
    private void validate(PreservationBookDto dto, boolean isCreate) {
        if (ValidationUtils.isNullOrEmpty(dto.getBookNo())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.bookNo.required"));
        }
        // BA 14/10 (câu 16): nguồn của sổ là SỐ HỢP ĐỒNG — ô bắt buộc đầu trang bìa (dẫn Loại hàng + Tên hàng), thay Số
        // quyết định nhập của bản 06/10. Số QĐ chỉ còn ở sổ cũ: không bắt buộc, có thì cắt khoảng trắng.
        if (ValidationUtils.isNullOrBlank(dto.getContractNo())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.contract.required"));
        }
        dto.setContractNo(dto.getContractNo().trim());
        dto.setDecisionNo(ValidationUtils.isNullOrBlank(dto.getDecisionNo()) ? null : dto.getDecisionNo().trim());
        if (dto.getWarehouseId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.warehouse.required"));
        }
        // So-bao-quan.md 01/10: vị trí lưu kho "bắt buộc chọn tới nút Ngăn/Lô" — sổ gắn vào Điểm kho / Nhà
        // kho là sai đơn vị theo dõi. Cây kho là danh mục dùng chung -> bỏ enforce phân quyền dữ liệu.
        Warehouse location = DataScopeContext.runUnscoped(
                () -> warehouseRepository.findById(dto.getWarehouseId()).orElse(null));
        if (location == null || !(WH_LEVEL_LOT.equalsIgnoreCase(location.getWhLevel())
                || WH_LEVEL_COMPARTMENT.equalsIgnoreCase(location.getWhLevel()))) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.warehouse.leaf"));
        }
        // Thời gian nhập: "đến ngày" không được trước "từ ngày" (người dùng báo 30/09 — lưu được khoảng ngược).
        if (dto.getImportFromDate() != null && dto.getImportToDate() != null
                && dto.getImportToDate().isBefore(dto.getImportFromDate())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.importPeriod.invalid"));
        }
        requirePositiveQty(dto.getQty());
        // Check trùng: BỎ enforce phân quyền dữ liệu — bị lọc thì bản ghi trùng của người khác
        // không thấy được -> INSERT -> vỡ UNIQUE (500) thay vì báo lỗi nghiệp vụ.
        boolean duplicated = DataScopeContext.runUnscoped(() -> isCreate
                ? bookRepository.existsByBookNo(dto.getBookNo())
                : bookRepository.existsByBookNoAndBookIdNot(dto.getBookNo(), dto.getId()));
        if (duplicated) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.duplicate", dto.getBookNo()));
        }
        // So-bao-quan.md (Validate): mỗi lô/ngăn/kho + mặt hàng chỉ 1 sổ hiệu lực. Bỏ enforce phân quyền như trên.
        Long selfId = isCreate ? null : dto.getId();
        boolean activeOther = DataScopeContext.runUnscoped(
                () -> bookRepository.existsActiveOther(selfId, dto.getWarehouseId(), dto.getGoodsId()));
        if (activeOther) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.activeExists"));
        }
    }
}
