package com.fis.inventory.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.util.VietnameseText;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.DocRegisterAttachmentDto;
import com.fis.inventory.dto.DocRegisterDto;
import com.fis.inventory.dto.DocRegisterImportResultDto;
import com.fis.inventory.dto.DocRegisterOptionDto;
import com.fis.inventory.dto.DocRegisterOptionsDto;
import com.fis.inventory.dto.DocRegisterTreeDto;
import com.fis.inventory.entity.DocRegister;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.DocRegisterMapper;
import com.fis.inventory.model.request.DocRegisterFilterRequest;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.repository.DocRegisterRepository;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocRegisterService;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportColumn;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportRow;
import com.fis.inventory.specification.DocRegisterSpecification;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ màn "Quản lý chứng thư" (DOC_REGISTER) — spec: {@code 6-Quan-ly-chung-thu.md}.
 *
 * <p>Điểm cần nhớ:</p>
 * <ul>
 *   <li><b>Chi cục</b> KHÔNG nhận từ FE: lúc thêm mới tự điền theo tài khoản đăng nhập (đơn vị CHI_CUC gần nhất của
 *       {@code SYNC_USER.ORG_UNIT_ID}; tài khoản chỉ có kho thì đi qua kho → Chi cục). Lúc sửa giữ nguyên.</li>
 *   <li><b>Phạm vi theo Chi cục</b> (anh Tú 16/10, câu A5 + A7): Chi cục chỉ xem / thao tác chứng thư của CHÍNH nó; tài
 *       khoản chưa gán Chi cục thì không xem, không thêm, không nhập được ({@code docRegister.validation.orgUnit.required}).
 *       Chặn ở service ({@link #requireChiCuc}, {@link #findInScope}), không phụ thuộc cấu hình phân quyền dữ liệu.</li>
 *   <li><b>Ngày ký hợp đồng</b> lấy từ {@code SYNC_CONTRACT} theo Số hợp đồng, không tin giá trị FE gửi. Sửa mà Số hợp đồng
 *       KHÔNG đổi và không còn trong {@code SYNC_CONTRACT} thì giữ ngày đã lưu; Loại chứng từ, Điểm kho, Nhà cung cấp, tổ chức
 *       giám định / thử nghiệm không đổi thì không kiểm nguồn (md "Xem và Sửa").</li>
 *   <li><b>Điểm kho</b> chỉ chọn được trong các điểm kho (SITE) thuộc nhánh kho (BRANCH) của Chi cục người đăng nhập;
 *       không dò được nhánh kho thì KHÔNG có điểm kho nào (anh Tú A5: dữ liệu phải đủ sau tích hợp — bỏ dự phòng "mọi điểm
 *       kho").</li>
 *   <li><b>Loại chứng từ</b> lấy từ Danh mục dùng chung {@code AP_DOMAIN TYPE='QUALITY_DOC_TYPE'} — KHÔNG lấy Danh mục
 *       chứng từ ({@code DOC_TYPE}), vì danh mục đó dùng cấu hình số biên bản/phiếu (anh Tú A6).</li>
 *   <li><b>Nhập từ file</b> bắt buộc kèm tệp (anh Tú A2): cột "Tên file đính kèm" phải khớp tệp chọn cùng file nhập.</li>
 *   <li><b>Tổ chức giám định / thử nghiệm</b> lấy từ {@code AP_DOMAIN TYPE='INSPECTIONORG'} (md dòng 25, 86, 87) và lưu
 *       TÊN; cột {@code *_ORG_ID} (khóa bảng INSPECTION_ORG) chưa dùng.</li>
 *   <li><b>Số chứng thư</b> duy nhất toàn bảng, không phân biệt hoa/thường, kể cả bản ghi Hết hiệu lực; bản ghi Hết hiệu
 *       lực không sửa/xóa được (BE chặn, không chỉ ẩn nút). Chưa có UNIQUE ở DB nên kiểm ở service; khi DB có UNIQUE thì
 *       vi phạm được đổi thành cùng thông báo trùng số.</li>
 *   <li><b>Tệp đính kèm</b>: FE upload qua {@code /documents/upload} rồi gửi {@code documentId}; service chỉ gắn/gỡ
 *       {@code DOCUMENT_LINK} và xóa document bị gỡ khỏi bảng. Tệp chưa gắn nơi nào chỉ người upload mới gắn được.</li>
 * </ul>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocRegisterServiceImpl implements DocRegisterService {

    /** {@code OBJECT_TYPE} của tệp đính kèm trong DOCUMENT_LINK. */
    static final String OBJECT_TYPE = "DOC_REGISTER";
    /** {@code LINK_ROLE} quy ước chung của tệp đính kèm (DEV 15/10: QUALITY_CRITERIA_SET, STOCK_ORDER, WAREHOUSE... đều 'ATTACHMENT'). */
    static final String LINK_ROLE_ATTACHMENT = "ATTACHMENT";

    static final int STATUS_ACTIVE = 1;
    static final int STATUS_INACTIVE = 0;

    /** {@code AP_DOMAIN.TYPE} của Danh mục dùng chung Tổ chức giám định / thử nghiệm. */
    static final String INSPECTION_ORG_DOMAIN = "INSPECTIONORG";
    /** {@code AP_DOMAIN.TYPE} của Danh mục dùng chung "Loại chứng từ chất lượng" (Chứng thư giám định, Phiếu ATTP…). */
    static final String QUALITY_DOC_TYPE_DOMAIN = "QUALITY_DOC_TYPE";
    /** {@code DOCUMENT.DOCUMENT_TYPE} của tệp tải lên kèm file nhập — cùng nhãn FE dùng khi upload ở form. */
    static final String ATTACHMENT_DOCUMENT_TYPE = "DOC_REGISTER";

    static final String WH_LEVEL_SITE = "SITE";
    static final String WH_LEVEL_BRANCH = "BRANCH";
    static final String ORG_LEVEL_CHI_CUC = "CHI_CUC";

    /**
     * {@code AP_DOMAIN.TYPE} liệt kê {@code GOODS_CATEGORY.CATEGORY_CODE} của các loại hàng màn này quản lý: Lương thực + Muối
     * trắng (md dòng 6, 18-19, 27, 100). Nhận diện theo MÃ, không so tên — tên loại hàng sửa được ở Danh mục.
     *
     * <p>Mã thật trên DEV (27/10): Lương thực = {@code LT}, Muối = {@code MUOI} (loại tên "Muối" trên DEV chính là "Muối trắng"
     * của md — đã xác nhận 27/10). {@code FLOUR} (Bột mì) và {@code VT-CHCN} (Vật tư, thiết bị cứu hộ, cứu nạn) để ngoài vì md
     * chỉ nêu Lương thực và Muối trắng; muốn thêm loại thì thêm dòng vào danh mục này. Chưa khai dòng nào ⇒ màn không nhận loại
     * hàng nào (health báo thiếu).</p>
     */
    static final String CERT_GOODS_CATEGORY_TYPE = "CERT_GOODS_CATEGORY";

    /** Cây kho / cây đơn vị: DEPT → BRANCH → SITE → ... và CUC → CHI_CUC → ...; chặn vòng nếu dữ liệu trỏ vòng. */
    private static final int MAX_TREE_DEPTH = 8;

    /** Giới hạn theo md (ký tự) và theo cột DB (BYTE; tiếng Việt có dấu 2-3 byte/ký tự). */
    static final int DOC_NO_MAX_CHARS = 50;
    static final int INSPECTION_PLACE_MAX_CHARS = 200;
    static final int BID_PACKAGE_MAX_CHARS = 60;
    private static final int DOC_NO_MAX_BYTES = 50;
    private static final int INSPECTION_PLACE_MAX_BYTES = 600;
    private static final int BID_PACKAGE_MAX_BYTES = 180;
    private static final int NOTE_MAX_BYTES = 1000;
    private static final int DESCRIPTION_MAX_BYTES = 500;
    private static final int ORG_NAME_MAX_BYTES = 255;
    /** {@code DOC_REGISTER.CONTRACT_NO} VARCHAR2(50) — form chọn từ Quản lý hợp đồng nên chỉ nhập file mới cần chặn. */
    private static final int CONTRACT_NO_MAX_BYTES = 50;
    /** Cột chữ của ô danh mục (nhập từ file không khớp danh mục): DOC_TYPE/WAREHOUSE/GOODS_CATEGORY_NAME 255, GOODS/SUPPLIER_NAME 500. */
    private static final int NAME_MAX_BYTES = 255;
    private static final int LONG_NAME_MAX_BYTES = 500;
    /** {@code DOCUMENT.DOCUMENT_NAME} VARCHAR2(500): Tên tài liệu quá dài sẽ nổ ORA-12899 lúc flush nếu không chặn trước. */
    private static final int ATTACHMENT_NAME_MAX = 500;

    /** Số lượng NUMBER(18,3): tối đa 3 số lẻ và 15 chữ số phần nguyên. */
    private static final int QTY_MAX_SCALE = 3;
    private static final int QTY_MAX_INTEGER_DIGITS = 15;
    /** Chữ số tối đa của ô số lượng trong file nhập — chặn chuỗi số dài bất thường trước khi {@code new BigDecimal}. */
    private static final int QTY_MAX_TEXT = 30;

    /**
     * Cột "Tên file đính kèm" của file nhập: nhiều tệp cách nhau bằng dấu phẩy hoặc xuống dòng (KHÔNG dùng dấu chấm phẩy — đó
     * là dấu ngăn cột của file CSV).
     */
    private static final Pattern ATTACHMENT_NAME_SEPARATOR = Pattern.compile("[,\\r\\n]+");
    /** Mỗi tệp đính kèm theo file nhập tối đa 20 MB — cùng mức ô chọn tệp trên form. */
    static final long MAX_IMPORT_ATTACHMENT_BYTES = 20L * 1024 * 1024;

    /** Mỗi lượt tra theo LÔ không quá số phần tử này (Oracle chặn IN > 1000). */
    private static final int LOOKUP_CHUNK = 500;

    /** Trần cỡ trang của lưới: client gửi size lớn hơn vẫn chỉ nhận chừng này dòng/lần. */
    static final int MAX_PAGE_SIZE = 200;
    /** Xuất Excel dựng cả workbook trong bộ nhớ nên chặn số dòng; vượt thì báo người dùng thu hẹp điều kiện lọc. */
    static final int MAX_EXPORT_ROWS = 20_000;
    /** File nhập lớn hơn mức này (byte) bị từ chối ngay, trước khi đọc nội dung. */
    static final long MAX_IMPORT_BYTES = 5L * 1024 * 1024;

    /** Khóa thông báo chung của mọi lỗi "tệp đính kèm không hợp lệ" (id rỗng, không có thật, chưa upload, không thuộc người dùng). */
    private static final String MSG_ATTACHMENTS_INVALID = "docRegister.validation.attachments.invalid";
    private static final String MSG_DOC_NO_DUPLICATE = "docRegister.validation.docNo.duplicate";

    private static final String ID_FIELD = "docRegisterId";
    /** Khóa sắp xếp FE gửi → thuộc tính entity. Cột lấy từ bảng khác (tên loại, kho, hàng...) không sắp xếp được. */
    private static final Map<String, String> SORT_ALIAS = Map.of("id", ID_FIELD);
    private static final Set<String> SORT_FIELDS = Set.of(ID_FIELD, "contractNo", "docTypeCode", "docNo", "docDate",
            "inspectionOrg", "bidPackage", "createdBy", "createdAt", "status", "inspectedQty", "physSampleDate",
            "physResultDate", "foodSafetySampleDate", "foodSafetyResultDate", "reportDate");

    /** Ngày trong file nhập: dd/mm/yyyy (kể cả d/m/yyyy) hoặc yyyy-mm-dd. */
    private static final DateTimeFormatter[] IMPORT_DATE_FORMATS = {
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-M-d").withResolverStyle(ResolverStyle.STRICT),
    };

    /** "1.234" hay "12.345.678": dấu chấm ngăn nhóm 3 chữ số — người Việt thường viết số nghìn kiểu này. */
    private static final Pattern DOT_THOUSANDS = Pattern.compile("\\d{1,3}(\\.\\d{3})+");

    private final DocRegisterRepository repository;
    private final WarehouseRepository warehouseRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsRepository goodsRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final DocumentService documentService;
    private final DocRegisterExcelHelper excelHelper;
    private final DocRegisterMapper mapper;
    private final MessageHelper messageHelper;
    /** Mỗi dòng của file nhập lưu trong MỘT giao dịch riêng nên dòng lỗi không kéo đổ các dòng đúng. */
    private final PlatformTransactionManager transactionManager;
    private final ApDomainCatalog apDomainCatalog;

    // =================================================================================================================
    // Tìm kiếm / xem
    // =================================================================================================================

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DocRegisterDto> search(SearchRequest<DocRegisterFilterRequest> request) {
        DocRegisterFilterRequest filter = filterOf(request);
        log.info("Tìm kiếm chứng thư với filter: {}", filter);
        UserScope scope = requireChiCuc();

        int page = 0;
        int size = 10;
        if (request != null && request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = Math.clamp(request.getPagination().getSize(), 1, MAX_PAGE_SIZE);
        }
        Page<DocRegister> result = repository.findAll(buildSpecification(filter, scope),
                PageRequest.of(page, size, buildSort(request)));
        log.info("Tìm kiếm chứng thư thành công - tổng: {}", result.getTotalElements());
        return PageableResponse.<DocRegisterDto>builder()
                .content(enrich(mapper.toDtos(result.getContent())))
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public DocRegisterDto getById(Long id) {
        log.info("Lấy chi tiết chứng thư: id={}", id);
        findInScope(id, requireChiCuc());
        return loadById(id);
    }

    /** Thân của {@link #getById}; các thao tác ghi gọi thẳng để trả bản ghi (this-call không đi qua proxy readOnly). */
    private DocRegisterDto loadById(Long id) {
        DocRegisterDto dto = mapper.toDto(findOrThrow(id));
        enrich(List.of(dto));
        List<DocRegisterAttachmentDto> attachments = loadAttachments(id);
        dto.setAttachments(attachments);
        dto.setAttachmentCount(attachments.size());
        return dto;
    }

    // =================================================================================================================
    // Thêm / sửa / xóa
    // =================================================================================================================

    @Override
    public DocRegisterDto create(DocRegisterDto dto) {
        log.info("Bắt đầu tạo chứng thư: docNo={}", dto.getDocNo());
        DocRegister saved = createOne(dto, requireChiCuc());
        log.info("Tạo chứng thư thành công: id={}, docNo={}", saved.getDocRegisterId(), saved.getDocNo());
        // Đọc lại KHÔNG qua phân quyền dữ liệu: bản ghi vừa lưu thuộc Chi cục của chính tài khoản (đã kiểm ở trên), không để
        // một quy tắc phân quyền dòng cấu hình lệch làm truy vấn không thấy chính nó và quay lui cả lần thêm.
        return unscoped(() -> loadById(saved.getDocRegisterId()));
    }

    /** Thân thêm mới từ form (bắt buộc có tệp — anh Tú A2). Nhập từ file lưu theo đường riêng ({@link #importRow}). */
    private DocRegister createOne(DocRegisterDto dto, UserScope scope) {
        normalize(dto);
        keepSavedTexts(dto, null);
        validate(dto, null, scope, new ReferenceCache());

        DocRegister entity = new DocRegister();
        entity.setDocRegisterId(null);
        applyFields(entity, dto);
        // Chi cục = đơn vị của TÀI KHOẢN ĐĂNG NHẬP — không nhận từ FE (md dòng 80).
        entity.setOrgUnitId(scope.chiCucId());
        entity.setStatus(STATUS_ACTIVE);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        DocRegister saved = saveAndFlush(entity, dto.getDocNo());
        if (dto.getAttachments() != null) {
            syncAttachments(saved.getDocRegisterId(), dto.getAttachments());
        }
        return saved;
    }

    @Override
    public DocRegisterDto update(DocRegisterDto dto) {
        log.info("Bắt đầu cập nhật chứng thư: id={}", dto.getId());
        if (dto.getId() == null) {
            throw fail("docRegister.validation.id.required");
        }
        UserScope scope = requireChiCuc();
        DocRegister existing = findInScope(dto.getId(), scope);
        requireActive(existing, "docRegister.validation.update.expired");
        normalize(dto);
        keepSavedTexts(dto, existing);
        validate(dto, existing, scope, new ReferenceCache());

        // Load-then-copy: giữ nguyên khóa chính, Chi cục, Trạng thái và audit tạo.
        applyFields(existing, dto);
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        DocRegister saved = saveAndFlush(existing, dto.getDocNo());
        syncAttachments(saved.getDocRegisterId(), dto.getAttachments());
        log.info("Cập nhật chứng thư thành công: id={}", saved.getDocRegisterId());
        return loadById(saved.getDocRegisterId());
    }

    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa mềm chứng thư: id={}", id);
        DocRegister existing = findInScope(id, requireChiCuc());
        requireActive(existing, "docRegister.validation.delete.expired");
        // Xóa MỀM: giữ bản ghi + tệp, chỉ đổi Hiệu lực → Hết hiệu lực (md dòng 120).
        existing.setStatus(STATUS_INACTIVE);
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        repository.save(existing);
        log.info("Xóa mềm chứng thư thành công: id={}", id);
    }

    /**
     * Lưu và đẩy xuống DB NGAY để lỗi ràng buộc nổ ở đây (không đợi commit). Hiện DB chưa có UNIQUE trên Số chứng thư; khi
     * có (đề xuất {@code UK_DOC_REGISTER_DOC_NO}), hai yêu cầu đồng thời cùng số sẽ có một bên vi phạm UNIQUE — đổi thành
     * đúng thông báo "trùng số" thay vì ORA-00001 thô (HTTP 500).
     */
    private DocRegister saveAndFlush(DocRegister entity, String docNo) {
        try {
            return repository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            if (isUniqueViolation(e)) {
                throw fail(MSG_DOC_NO_DUPLICATE, docNo);
            }
            throw e;
        }
    }

    private static boolean isUniqueViolation(DataIntegrityViolationException e) {
        String message = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
        return message != null && (message.contains("ORA-00001") || message.toLowerCase(Locale.ROOT).contains("unique"));
    }

    private DocRegister findOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> fail("docRegister.notFound"));
    }

    /**
     * Bản ghi thuộc Chi cục của người đăng nhập (anh Tú A7: "Chi cục A chỉ được nhìn của chính nó, không thao tác đến các chi
     * cục khác"). Bản ghi của Chi cục khác trả cùng thông báo "không tìm thấy" — không lộ việc bản ghi đó có tồn tại.
     */
    private DocRegister findInScope(Long id, UserScope scope) {
        DocRegister entity = unscoped(() -> findOrThrow(id));
        if (!Objects.equals(entity.getOrgUnitId(), scope.chiCucId())) {
            throw fail("docRegister.notFound");
        }
        return entity;
    }

    /** Chỉ bản ghi Hiệu lực mới sửa/xóa được — chặn ở BE, không dựa vào việc FE ẩn nút (md dòng 59). */
    private void requireActive(DocRegister entity, String messageKey) {
        if (entity.getStatus() == null || entity.getStatus() != STATUS_ACTIVE) {
            throw fail(messageKey);
        }
    }

    /** Chép các trường người dùng được phép sửa từ DTO sang entity (không đụng Chi cục, Trạng thái, audit). */
    private void applyFields(DocRegister entity, DocRegisterDto dto) {
        entity.setContractNo(dto.getContractNo());
        entity.setContractSignDate(dto.getContractSignDate());
        entity.setDocTypeCode(dto.getDocTypeCode());
        entity.setDocTypeName(dto.getDocTypeName());
        entity.setDocNo(dto.getDocNo());
        entity.setDocDate(dto.getDocDate());
        entity.setWarehouseId(dto.getWarehouseId());
        entity.setWarehouseName(dto.getWarehouseName());
        entity.setGoodsCategoryId(dto.getGoodsCategoryId());
        entity.setGoodsCategoryName(dto.getGoodsCategoryName());
        entity.setGoodsId(dto.getGoodsId());
        entity.setGoodsName(dto.getGoodsName());
        entity.setInspectedQty(dto.getInspectedQty());
        entity.setSupplierId(dto.getSupplierId());
        entity.setSupplierName(dto.getSupplierName());
        entity.setInspectionOrg(dto.getInspectionOrg());
        entity.setTestOrg(dto.getTestOrg());
        entity.setInspectionPlace(dto.getInspectionPlace());
        entity.setPhysSampleDate(dto.getPhysSampleDate());
        entity.setPhysResultDate(dto.getPhysResultDate());
        entity.setFoodSafetySampleDate(dto.getFoodSafetySampleDate());
        entity.setFoodSafetyResultDate(dto.getFoodSafetyResultDate());
        entity.setReportDate(dto.getReportDate());
        entity.setBidPackage(dto.getBidPackage());
        entity.setNote(dto.getNote());
        entity.setDescription(dto.getDescription());
    }

    /** Cắt khoảng trắng; ô chỉ có khoảng trắng coi như để trống (null) để kiểm "bắt buộc" đúng. */
    private void normalize(DocRegisterDto dto) {
        dto.setContractNo(trimToNull(dto.getContractNo()));
        dto.setDocTypeCode(trimToNull(dto.getDocTypeCode()));
        dto.setDocNo(trimToNull(dto.getDocNo()));
        dto.setInspectionOrg(trimToNull(dto.getInspectionOrg()));
        dto.setTestOrg(trimToNull(dto.getTestOrg()));
        dto.setInspectionPlace(trimToNull(dto.getInspectionPlace()));
        dto.setBidPackage(trimToNull(dto.getBidPackage()));
        dto.setNote(trimToNull(dto.getNote()));
        dto.setDescription(trimToNull(dto.getDescription()));
    }

    /**
     * Ô danh mục chỉ có CHỮ — bản ghi nhập từ file mà chữ không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị).
     * Form chỉ được GIỮ NGUYÊN chữ đã lưu (md dòng 135: Sửa vẫn hiển thị giá trị đã lưu không có trong danh mục) hoặc chọn
     * giá trị danh mục, không gõ chữ mới: chọn khóa ⇒ bỏ chữ; không chọn khóa ⇒ giữ chữ chỉ khi bản ghi đang sửa không có
     * khóa và có ĐÚNG chữ đó. Thêm mới ({@code existing == null}) không bao giờ nhận chữ.
     */
    private static void keepSavedTexts(DocRegisterDto dto, DocRegister existing) {
        boolean editing = existing != null;
        dto.setDocTypeName(savedText(dto.getDocTypeCode(), dto.getDocTypeName(),
                editing ? existing.getDocTypeCode() : null, editing ? existing.getDocTypeName() : null));
        dto.setWarehouseName(savedText(dto.getWarehouseId(), dto.getWarehouseName(),
                editing ? existing.getWarehouseId() : null, editing ? existing.getWarehouseName() : null));
        dto.setGoodsCategoryName(savedText(dto.getGoodsCategoryId(), dto.getGoodsCategoryName(),
                editing ? existing.getGoodsCategoryId() : null, editing ? existing.getGoodsCategoryName() : null));
        dto.setGoodsName(savedText(dto.getGoodsId(), dto.getGoodsName(),
                editing ? existing.getGoodsId() : null, editing ? existing.getGoodsName() : null));
        dto.setSupplierName(savedText(dto.getSupplierId(), dto.getSupplierName(),
                editing ? existing.getSupplierId() : null, editing ? existing.getSupplierName() : null));
    }

    private static String savedText(Object key, String text, Object savedKey, String savedText) {
        String value = trimToNull(text);
        return key == null && savedKey == null && value != null && value.equals(savedText) ? value : null;
    }

    // =================================================================================================================
    // Kiểm tra dữ liệu (check tay + message key — backend/CLAUDE.md §12)
    // =================================================================================================================

    /**
     * Kiểm tra theo đúng thứ tự trường trên form (md dòng 75-97): bắt buộc → độ dài → số/ngày → tra cứu danh mục →
     * tệp đính kèm → trùng số. Ghi thêm vào {@code dto}: Ngày ký hợp đồng (từ hợp đồng) và TÊN chuẩn của tổ chức giám
     * định / thử nghiệm (theo danh mục).
     *
     * @param existing bản ghi đang sửa, {@code null} khi thêm mới — dùng để chỉ đòi "còn Hiệu lực" ở danh mục khi giá
     *                 trị THAY ĐỔI (sửa chứng thư cũ mà danh mục đã Hết hiệu lực vẫn lưu được nếu không đụng ô đó)
     * @param cache    bộ nhớ đệm tra cứu của MỘT lượt xử lý
     */
    private void validate(DocRegisterDto dto, DocRegister existing, UserScope scope, ReferenceCache cache) {
        boolean create = existing == null;

        validateRequired(dto);
        validateLengths(dto);
        validateQuantityAndDates(dto);

        // --- Tra cứu danh mục (danh mục dùng chung: bỏ enforce phân quyền dữ liệu — §16b)
        unscoped(() -> {
            validateReferences(dto, existing, scope, cache);
            return null;
        });

        // --- Tệp đính kèm
        if (dto.getAttachments() != null && !dto.getAttachments().isEmpty()) {
            validateAttachments(dto.getAttachments(), create ? null : existing.getDocRegisterId());
        }

        // --- Trùng số chứng thư: kể cả bản ghi Hết hiệu lực, không phân biệt hoa/thường. BỎ enforce phân quyền dữ liệu —
        // bị lọc thì bản ghi trùng của người khác không thấy được → INSERT thay vì báo lỗi nghiệp vụ (§16b).
        String normalizedDocNo = docNoKey(dto.getDocNo());
        boolean duplicated = unscoped(() -> create
                ? repository.existsByDocNoNormalized(normalizedDocNo)
                : repository.existsByDocNoNormalizedAndIdNot(normalizedDocNo, existing.getDocRegisterId()));
        if (duplicated) {
            throw fail(MSG_DOC_NO_DUPLICATE, dto.getDocNo());
        }
    }

    /** Ô bắt buộc, theo đúng thứ tự trường trên form; thiếu ô nào báo ô đó trước. */
    private void validateRequired(DocRegisterDto dto) {
        if (dto.getContractNo() == null) {
            throw fail("docRegister.validation.contractNo.required");
        }
        if (dto.getDocTypeCode() == null && dto.getDocTypeName() == null) {
            throw fail("docRegister.validation.docType.required");
        }
        if (dto.getDocNo() == null) {
            throw fail("docRegister.validation.docNo.required");
        }
        if (dto.getDocDate() == null) {
            throw fail("docRegister.validation.docDate.required");
        }
        if (dto.getGoodsCategoryId() == null && dto.getGoodsCategoryName() == null) {
            throw fail("docRegister.validation.goodsCategory.required");
        }
        if (dto.getGoodsId() == null && dto.getGoodsName() == null) {
            throw fail("docRegister.validation.goods.required");
        }
        if (dto.getInspectionOrg() == null) {
            throw fail("docRegister.validation.inspectionOrg.required");
        }
        if (!hasAttachment(dto)) {
            throw fail("docRegister.validation.attachments.required");
        }
    }

    private void validateLengths(DocRegisterDto dto) {
        if (tooLong(dto.getDocNo(), DOC_NO_MAX_CHARS, DOC_NO_MAX_BYTES)) {
            throw fail("docRegister.validation.docNo.tooLong", DOC_NO_MAX_CHARS);
        }
        if (tooLong(dto.getInspectionPlace(), INSPECTION_PLACE_MAX_CHARS, INSPECTION_PLACE_MAX_BYTES)) {
            throw fail("docRegister.validation.inspectionPlace.tooLong", INSPECTION_PLACE_MAX_CHARS);
        }
        if (tooLong(dto.getBidPackage(), BID_PACKAGE_MAX_CHARS, BID_PACKAGE_MAX_BYTES)) {
            throw fail("docRegister.validation.bidPackage.tooLong", BID_PACKAGE_MAX_CHARS);
        }
        if (tooLong(dto.getNote(), Integer.MAX_VALUE, NOTE_MAX_BYTES)) {
            throw fail("docRegister.validation.note.tooLong", NOTE_MAX_BYTES);
        }
        if (tooLong(dto.getDescription(), Integer.MAX_VALUE, DESCRIPTION_MAX_BYTES)) {
            throw fail("docRegister.validation.description.tooLong", DESCRIPTION_MAX_BYTES);
        }
    }

    private void validateQuantityAndDates(DocRegisterDto dto) {
        validateQuantity(dto.getInspectedQty());
        if (isBefore(dto.getPhysResultDate(), dto.getPhysSampleDate())) {
            throw fail("docRegister.validation.physPeriod.invalid");
        }
        if (isBefore(dto.getFoodSafetyResultDate(), dto.getFoodSafetySampleDate())) {
            throw fail("docRegister.validation.foodSafetyPeriod.invalid");
        }
    }

    /** Hợp đồng, loại chứng từ, loại hàng, tên hàng, điểm kho, NCC, tổ chức giám định/thử nghiệm phải có thật trong danh mục. */
    private void validateReferences(DocRegisterDto dto, DocRegister existing, UserScope scope, ReferenceCache cache) {
        validateContract(dto, existing, cache);
        validateDocType(dto, existing, cache);
        validateGoods(dto, existing, cache);
        validateWarehouse(dto, existing, scope, cache);
        validateSupplier(dto, existing, cache);
        validateOrganizations(dto, existing, cache);
    }

    /**
     * Số hợp đồng → Ngày ký hợp đồng (md dòng 75-76: chọn xong tự điền, không nhập tay). Số hợp đồng KHÔNG đổi so với bản
     * ghi đã lưu thì không kiểm nguồn (cùng quy tắc Điểm kho / Nhà cung cấp / tổ chức): hợp đồng đã Hết hiệu lực hay không
     * còn trong Quản lý hợp đồng vẫn lưu được, và Ngày ký giữ giá trị đã lưu (md dòng 89, 135 "Xem và Sửa"). Còn trong nguồn
     * thì Ngày ký theo hợp đồng như cũ.
     */
    private void validateContract(DocRegisterDto dto, DocRegister existing, ReferenceCache cache) {
        boolean unchanged = existing != null && !changed(existing.getContractNo(), dto.getContractNo());
        List<Object[]> contracts = cache.contract(dto.getContractNo());
        if (contracts.isEmpty()) {
            if (!unchanged) {
                throw fail("docRegister.validation.contractNo.invalid", dto.getContractNo());
            }
            dto.setContractSignDate(existing.getContractSignDate());
            return;
        }
        Object[] contract = contracts.get(0);
        if (!unchanged && !isActive(toInt(contract[2]))) {
            throw fail("docRegister.validation.contractNo.invalid", dto.getContractNo());
        }
        dto.setContractSignDate(toLocalDate(contract[1]));
    }

    /**
     * Loại chứng từ: mã mới/đổi phải có trong Danh mục dùng chung QUALITY_DOC_TYPE và còn Hiệu lực. Mã KHÔNG đổi so với bản
     * ghi đã lưu thì không kiểm nguồn (cùng quy tắc Điểm kho / Nhà cung cấp / tổ chức): mã đã Hết hiệu lực hay không còn
     * trong danh mục vẫn lưu được (md dòng 89, 135).
     */
    private void validateDocType(DocRegisterDto dto, DocRegister existing, ReferenceCache cache) {
        // Không có mã = giữ nguyên chữ đã lưu (keepSavedTexts) — không có gì để tra.
        if (dto.getDocTypeCode() == null
                || (existing != null && !changed(existing.getDocTypeCode(), dto.getDocTypeCode()))) {
            return;
        }
        Integer docTypeStatus = cache.docTypeStatuses().get(dto.getDocTypeCode());
        if (docTypeStatus == null || !isActive(docTypeStatus)) {
            throw fail("docRegister.validation.docType.invalid", dto.getDocTypeCode());
        }
    }

    /**
     * Loại hàng + Tên hàng phải có thật, còn Hiệu lực khi đổi, và Tên hàng thuộc Loại hàng đã chọn (md dòng 83: cascade).
     * Loại hàng còn phải là Lương thực hoặc Muối trắng (md dòng 6, 18-19, 27, 100) — chỉ đòi khi Loại hàng mới/đổi, chứng thư
     * cũ thuộc loại khác (lập trước khi giới hạn, hoặc nhập từ file — md: nhập không kiểm danh mục) giữ nguyên loại thì vẫn
     * sửa được.
     */
    private void validateGoods(DocRegisterDto dto, DocRegister existing, ReferenceCache cache) {
        if (dto.getGoodsCategoryId() == null) {
            // Loại hàng chỉ có chữ (giữ nguyên chữ đã lưu): không tra được; Tên hàng khi đó cũng chỉ có thể là chữ.
            if (dto.getGoodsId() != null) {
                throw fail("docRegister.validation.goods.notInCategory");
            }
            return;
        }
        boolean create = existing == null;
        boolean categoryChanged = create || changed(existing.getGoodsCategoryId(), dto.getGoodsCategoryId());
        GoodsCategory category = cache.category(dto.getGoodsCategoryId()).orElse(null);
        if (category == null || (categoryChanged && !isActive(category.getStatus()))) {
            throw fail("docRegister.validation.goodsCategory.invalid");
        }
        if (categoryChanged && !isCertCategory(category)) {
            throw fail("docRegister.validation.goodsCategory.notAllowed");
        }
        if (dto.getGoodsId() == null) {
            return;   // Tên hàng chỉ có chữ (giữ nguyên chữ đã lưu)
        }
        Goods goods = cache.goods(dto.getGoodsId()).orElse(null);
        if (goods == null
                || ((create || changed(existing.getGoodsId(), dto.getGoodsId())) && !isActive(goods.getStatus()))) {
            throw fail("docRegister.validation.goods.invalid");
        }
        if (!Objects.equals(goods.getGoodsCategoryId(), category.getId())) {
            throw fail("docRegister.validation.goods.notInCategory");
        }
    }

    /** Điểm kho (nếu có) phải là SITE còn Hiệu lực thuộc nhánh kho của Chi cục người dùng. */
    private void validateWarehouse(DocRegisterDto dto, DocRegister existing, UserScope scope, ReferenceCache cache) {
        boolean create = existing == null;
        if (dto.getWarehouseId() == null || !(create || changed(existing.getWarehouseId(), dto.getWarehouseId()))) {
            return;
        }
        Warehouse warehouse = cache.warehouse(dto.getWarehouseId()).orElse(null);
        boolean isSite = warehouse != null && WH_LEVEL_SITE.equalsIgnoreCase(warehouse.getWhLevel())
                && isActive(warehouse.getStatus());
        if (!isSite || !cache.allowedSiteIds(scope).contains(dto.getWarehouseId())) {
            throw fail("docRegister.validation.warehouse.invalid");
        }
    }

    private void validateSupplier(DocRegisterDto dto, DocRegister existing, ReferenceCache cache) {
        boolean create = existing == null;
        if (dto.getSupplierId() != null && (create || changed(existing.getSupplierId(), dto.getSupplierId()))
                && !cache.activeSupplier(dto.getSupplierId())) {
            throw fail("docRegister.validation.supplier.invalid");
        }
    }

    /** Tổ chức giám định / thử nghiệm: ghi lại TÊN chuẩn của danh mục vào dto. */
    private void validateOrganizations(DocRegisterDto dto, DocRegister existing, ReferenceCache cache) {
        boolean create = existing == null;
        Map<String, String> orgNames = cache.inspectionOrgNames();
        dto.setInspectionOrg(canonicalOrg(dto.getInspectionOrg(), create ? null : existing.getInspectionOrg(), orgNames,
                "docRegister.validation.inspectionOrg.invalid"));
        dto.setTestOrg(canonicalOrg(dto.getTestOrg(), create ? null : existing.getTestOrg(), orgNames,
                "docRegister.validation.testOrg.invalid"));
    }

    /**
     * Tên tổ chức chuẩn theo danh mục. Giá trị không đổi so với bản ghi cũ thì giữ nguyên (tổ chức đã Hết hiệu lực vẫn
     * hiện đúng ở chứng thư cũ); giá trị mới phải khớp danh mục (không phân biệt dấu/hoa thường).
     */
    private String canonicalOrg(String value, String current, Map<String, String> orgNames, String invalidKey) {
        if (value == null) {
            return null;
        }
        if (Objects.equals(value, current)) {
            return value;
        }
        if (tooLong(value, Integer.MAX_VALUE, ORG_NAME_MAX_BYTES)) {
            throw fail(invalidKey, value);
        }
        String canonical = orgNames.get(normalizeKey(value));
        // Tên chuẩn của danh mục (AP_DOMAIN.NAME rộng 500) cũng phải vừa cột INSPECTION_ORG/TEST_ORG (255 byte).
        if (canonical == null || tooLong(canonical, Integer.MAX_VALUE, ORG_NAME_MAX_BYTES)) {
            throw fail(invalidKey, value);
        }
        return canonical;
    }

    private void validateQuantity(BigDecimal qty) {
        if (qty == null) {
            return;
        }
        if (qty.signum() < 0 || qty.stripTrailingZeros().scale() > QTY_MAX_SCALE
                || qty.precision() - qty.scale() > QTY_MAX_INTEGER_DIGITS) {
            throw fail("docRegister.validation.inspectedQty.invalid");
        }
    }

    /**
     * Mỗi tệp đính kèm phải: là document có thật, đã có file upload xong, Tên tài liệu vừa cột; và hoặc đã gắn CHÍNH chứng
     * thư này, hoặc chưa gắn đâu cả VÀ do chính người đăng nhập upload — chặn việc lấy document của màn khác/của người
     * khác bằng cách đoán id (DOCUMENT_ID tăng tuần tự). Truy vấn kiểm toàn vẹn nên bỏ enforce phân quyền dữ liệu (§16b).
     */
    private void validateAttachments(List<DocRegisterAttachmentDto> attachments, Long registerId) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DocRegisterAttachmentDto attachment : attachments) {
            ids.add(validateAttachment(attachment));
        }
        String user = CoreUtils.getUsername();
        unscoped(() -> {
            validateDocuments(ids, registerId, user);
            return null;
        });
    }

    /** Một tệp đính kèm phải có id tài liệu và Tên tài liệu vừa cột; trả id để gom kiểm tra theo lô. */
    private Long validateAttachment(DocRegisterAttachmentDto attachment) {
        if (attachment == null || attachment.getDocumentId() == null) {
            throw fail(MSG_ATTACHMENTS_INVALID);
        }
        if (tooLong(trimToNull(attachment.getDocumentName()), ATTACHMENT_NAME_MAX, ATTACHMENT_NAME_MAX)) {
            throw fail("docRegister.validation.attachmentName.tooLong", ATTACHMENT_NAME_MAX);
        }
        return attachment.getDocumentId();
    }

    /** Các tài liệu phải có thật, đã có file upload xong và thuộc chứng thư này hoặc do chính người dùng vừa upload. */
    private void validateDocuments(Set<Long> ids, Long registerId, String user) {
        List<Document> documents = documentRepository.findAllById(ids);
        if (documents.size() != ids.size()) {
            throw fail(MSG_ATTACHMENTS_INVALID);
        }
        Set<Long> withFile = documentFileRepository.findByDocumentIdIn(ids).stream()
                .filter(file -> !ValidationUtils.isNullOrBlank(file.getFilePath()))
                .map(DocumentFile::getDocumentId)
                .collect(Collectors.toSet());
        if (!withFile.containsAll(ids)) {
            throw fail(MSG_ATTACHMENTS_INVALID);
        }
        Map<Long, List<DocumentLink>> linksByDocument = documentLinkRepository.findByDocumentIdIn(ids).stream()
                .collect(Collectors.groupingBy(DocumentLink::getDocumentId));
        for (Document document : documents) {
            List<DocumentLink> links = linksByDocument.getOrDefault(document.getDocumentId(), List.of());
            if (!ownedByRegister(links, registerId) && !freshUploadOf(user, document, links)) {
                throw fail(MSG_ATTACHMENTS_INVALID);
            }
        }
    }

    /** Tài liệu đã gắn và CHỈ gắn vào chính chứng thư này (sửa chứng thư: giữ tệp cũ). */
    private static boolean ownedByRegister(List<DocumentLink> links, Long registerId) {
        return !links.isEmpty() && links.stream().allMatch(link ->
                OBJECT_TYPE.equals(link.getObjectType()) && registerId != null
                        && Objects.equals(link.getObjectId(), registerId));
    }

    /** Tài liệu chưa gắn đâu cả và do chính người đăng nhập upload. */
    private static boolean freshUploadOf(String user, Document document, List<DocumentLink> links) {
        return links.isEmpty() && !ValidationUtils.isNullOrBlank(user) && user.equalsIgnoreCase(document.getCreatedBy());
    }

    private static boolean hasAttachment(DocRegisterDto dto) {
        return dto.getAttachments() != null
                && dto.getAttachments().stream().anyMatch(a -> a != null && a.getDocumentId() != null);
    }

    // =================================================================================================================
    // Tệp đính kèm (DOCUMENT + DOCUMENT_FILE + DOCUMENT_LINK)
    // =================================================================================================================

    /**
     * Đưa tệp đính kèm của chứng thư về ĐÚNG danh sách {@code wanted}: gắn document mới, đổi Tên tài liệu nếu người dùng
     * sửa, rồi gỡ (xóa hẳn document + file) các document không còn trong danh sách.
     *
     * <p>Thứ tự có chủ ý: mọi thay đổi DB được {@code flush} TRƯỚC khi xóa tệp ở kho lưu trữ (MinIO) — lỗi DB (độ dài,
     * ràng buộc) nổ sớm khi tệp còn nguyên. Khoảng hở còn lại chỉ là lỗi lúc commit (mất kết nối): lúc đó DB quay lui mà tệp
     * đã xóa; kho lưu trữ không tham gia giao dịch nên không loại bỏ hẳn được.</p>
     */
    private void syncAttachments(Long registerId, List<DocRegisterAttachmentDto> wanted) {
        Map<Long, String> wantedNames = new LinkedHashMap<>();
        for (DocRegisterAttachmentDto attachment : wanted) {
            if (attachment != null && attachment.getDocumentId() != null) {
                wantedNames.putIfAbsent(attachment.getDocumentId(), trimToNull(attachment.getDocumentName()));
            }
        }
        Set<Long> currentIds = unscoped(() -> documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc(OBJECT_TYPE, registerId, LINK_ROLE_ATTACHMENT)
                .stream().map(DocumentLink::getDocumentId).collect(Collectors.toCollection(LinkedHashSet::new)));

        for (Long documentId : wantedNames.keySet()) {
            if (!currentIds.contains(documentId)) {
                documentService.linkDocumentToObject(documentId, OBJECT_TYPE, registerId, LINK_ROLE_ATTACHMENT);
            }
        }
        renameDocuments(wantedNames);
        documentLinkRepository.flush();
        documentRepository.flush();
        for (Long documentId : currentIds) {
            if (!wantedNames.containsKey(documentId)) {
                documentService.deleteDocument(documentId);
            }
        }
    }

    private void renameDocuments(Map<Long, String> names) {
        if (names.isEmpty()) {
            return;
        }
        List<Document> changed = new ArrayList<>();
        for (Document document : documentRepository.findAllById(names.keySet())) {
            String name = names.get(document.getDocumentId());
            if (name != null && !name.equals(document.getDocumentName())) {
                document.setDocumentName(name);
                changed.add(document);
            }
        }
        if (!changed.isEmpty()) {
            documentRepository.saveAll(changed);
        }
    }

    /**
     * Tệp đính kèm theo ĐÚNG thứ tự gắn (LinkId tăng dần) — thứ tự hàng người dùng thấy trong bảng. {@code getDocumentsByObject}
     * không bảo đảm thứ tự nên sắp lại theo thứ tự link: thiếu bước này các hàng đổi chỗ giữa các lần mở popup.
     */
    private List<DocRegisterAttachmentDto> loadAttachments(Long registerId) {
        List<Long> linkOrder = unscoped(() -> documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc(OBJECT_TYPE, registerId, LINK_ROLE_ATTACHMENT)
                .stream().map(DocumentLink::getDocumentId).toList());
        List<DocumentRes> documents = new ArrayList<>(
                documentService.getDocumentsByObject(OBJECT_TYPE, registerId, LINK_ROLE_ATTACHMENT));
        documents.sort(Comparator.comparingInt(document -> {
            int position = linkOrder.indexOf(document.getDocumentId());
            return position < 0 ? Integer.MAX_VALUE : position;
        }));
        List<DocRegisterAttachmentDto> result = new ArrayList<>();
        for (DocumentRes document : documents) {
            var file = document.getFiles() == null || document.getFiles().isEmpty() ? null : document.getFiles().get(0);
            result.add(DocRegisterAttachmentDto.builder()
                    .documentId(document.getDocumentId())
                    .documentName(document.getDocumentName())
                    .fileId(file == null ? null : file.getFileId())
                    .fileName(file == null ? null : file.getFileName())
                    .fileSize(file == null ? null : file.getFileSize())
                    .build());
        }
        return result;
    }

    // =================================================================================================================
    // Làm giàu DTO (tên/nhãn tra từ bảng khác, 1 query mỗi bảng cho cả trang)
    // =================================================================================================================

    private List<DocRegisterDto> enrich(List<DocRegisterDto> dtos) {
        if (dtos.isEmpty()) {
            return dtos;
        }
        // Tên danh mục dùng chung: tra không lọc theo phạm vi dữ liệu của người dùng.
        EnrichLookups lookups = unscoped(() -> loadEnrichLookups(dtos));
        Map<Long, Integer> attachmentCounts = loadAttachmentCounts(dtos);
        for (DocRegisterDto dto : dtos) {
            applyEnrichment(dto, lookups, attachmentCounts);
        }
        return dtos;
    }

    /** Tên/nhãn tra từ các bảng khác cho MỘT trang chứng thư — mỗi bảng đúng một (lô) query. */
    private record EnrichLookups(
            Map<String, String> docTypeNames,
            Map<Long, String> orgNames,
            Map<Long, Warehouse> warehouses,
            Map<Long, String> categoryNames,
            Map<Long, String> goodsNames,
            Map<Long, String> supplierNames) {
    }

    private EnrichLookups loadEnrichLookups(List<DocRegisterDto> dtos) {
        Set<String> typeCodes = distinctNonNull(dtos, DocRegisterDto::getDocTypeCode);
        return new EnrichLookups(
                // Danh mục nhỏ (vài loại): đọc cả loại Hết hiệu lực để chứng thư cũ vẫn hiện đúng tên.
                typeCodes.isEmpty() ? new HashMap<>() : loadDocTypeNames(),
                loadOrgUnitNames(distinctNonNull(dtos, DocRegisterDto::getOrgUnitId)),
                loadWarehouses(distinctNonNull(dtos, DocRegisterDto::getWarehouseId)),
                loadCategoryNames(distinctNonNull(dtos, DocRegisterDto::getGoodsCategoryId)),
                loadGoodsNames(distinctNonNull(dtos, DocRegisterDto::getGoodsId)),
                loadSupplierNames(distinctNonNull(dtos, DocRegisterDto::getSupplierId)));
    }

    private Map<String, String> loadDocTypeNames() {
        Map<String, String> names = new HashMap<>();
        for (Object[] row : repository.findApDomainAll(QUALITY_DOC_TYPE_DOMAIN)) {
            names.putIfAbsent(toText(row[0]), toText(row[1]));
        }
        return names;
    }

    private Map<Long, String> loadOrgUnitNames(Set<Long> orgIds) {
        Map<Long, String> names = new HashMap<>();
        for (List<Long> chunk : partition(orgIds)) {
            for (Object[] row : repository.findOrgUnitNames(chunk)) {
                names.put(toLong(row[0]), toText(row[1]));
            }
        }
        return names;
    }

    private Map<Long, Warehouse> loadWarehouses(Set<Long> warehouseIds) {
        Map<Long, Warehouse> warehouses = new HashMap<>();
        for (List<Long> chunk : partition(warehouseIds)) {
            warehouseRepository.findByIdIn(chunk).forEach(w -> warehouses.put(w.getId(), w));
        }
        return warehouses;
    }

    private Map<Long, String> loadCategoryNames(Set<Long> categoryIds) {
        Map<Long, String> names = new HashMap<>();
        for (List<Long> chunk : partition(categoryIds)) {
            goodsCategoryRepository.findByIdIn(chunk).forEach(c -> names.put(c.getId(), c.getCategoryName()));
        }
        return names;
    }

    private Map<Long, String> loadGoodsNames(Set<Long> goodsIds) {
        Map<Long, String> names = new HashMap<>();
        for (List<Long> chunk : partition(goodsIds)) {
            goodsRepository.findByGoodsIdIn(chunk).forEach(g -> names.put(g.getGoodsId(), g.getGoodsName()));
        }
        return names;
    }

    private Map<Long, String> loadSupplierNames(Set<Long> supplierIds) {
        Map<Long, String> names = new HashMap<>();
        for (List<Long> chunk : partition(supplierIds)) {
            for (Object[] row : repository.findSuppliersByIds(chunk)) {
                names.put(toLong(row[0]), toText(row[1]));
            }
        }
        return names;
    }

    /** Số tệp đính kèm của từng chứng thư — tra THEO phạm vi dữ liệu của người dùng (đếm trên bảng liên kết). */
    private Map<Long, Integer> loadAttachmentCounts(List<DocRegisterDto> dtos) {
        Map<Long, Integer> counts = new HashMap<>();
        List<Long> registerIds = dtos.stream().map(DocRegisterDto::getId).toList();
        for (List<Long> chunk : partition(registerIds)) {
            for (Object[] row : documentLinkRepository.countByObjectIds(OBJECT_TYPE, LINK_ROLE_ATTACHMENT, chunk)) {
                counts.put(toLong(row[0]), row[1] instanceof Number n ? n.intValue() : 0);
            }
        }
        return counts;
    }

    /**
     * Tên/nhãn theo khóa đã lưu. Ô KHÔNG có khóa thì giữ chữ đã lưu (mapper chép từ cột *_NAME — bản ghi nhập từ file mà chữ
     * không khớp danh mục), để danh sách, Xem/Sửa và file xuất hiện đúng giá trị trong file nhập.
     */
    private static void applyEnrichment(DocRegisterDto dto, EnrichLookups lookups, Map<Long, Integer> attachmentCounts) {
        if (dto.getDocTypeCode() != null) {
            dto.setDocTypeName(lookups.docTypeNames().get(dto.getDocTypeCode()));
        }
        dto.setOrgUnitName(lookups.orgNames().get(dto.getOrgUnitId()));
        Warehouse warehouse = lookups.warehouses().get(dto.getWarehouseId());
        if (warehouse != null) {
            dto.setWarehouseCode(warehouse.getCode());
            dto.setWarehouseName(warehouse.getName());
            dto.setWarehouseLabel(warehouseLabel(warehouse));
        } else if (dto.getWarehouseId() == null) {
            dto.setWarehouseLabel(dto.getWarehouseName());
        }
        if (dto.getGoodsCategoryId() != null) {
            dto.setGoodsCategoryName(lookups.categoryNames().get(dto.getGoodsCategoryId()));
        }
        if (dto.getGoodsId() != null) {
            dto.setGoodsName(lookups.goodsNames().get(dto.getGoodsId()));
        }
        if (dto.getSupplierId() != null) {
            dto.setSupplierName(lookups.supplierNames().get(dto.getSupplierId()));
        }
        dto.setAttachmentCount(attachmentCounts.getOrDefault(dto.getId(), 0));
    }

    /** Các giá trị khác null của một cột trên cả trang, bỏ trùng. */
    private static <T> Set<T> distinctNonNull(List<DocRegisterDto> dtos, Function<DocRegisterDto, T> getter) {
        return dtos.stream().map(getter).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static String warehouseLabel(Warehouse warehouse) {
        return warehouse.getCode() + " - " + warehouse.getName();
    }

    // =================================================================================================================
    // Cây Loại hàng / Tên hàng + nguồn combobox
    // =================================================================================================================

    @Override
    @Transactional(readOnly = true)
    public DocRegisterTreeDto getTree() {
        log.info("Lấy cây Loại hàng / Tên hàng kèm số lượng chứng thư");
        UserScope scope = requireChiCuc();
        // Số đếm: chứng thư của Chi cục người đăng nhập (mọi trạng thái), không phụ thuộc bộ lọc — đúng số dòng lưới khi chưa lọc.
        Map<Long, Long> countByCategory = new HashMap<>();
        Map<Long, Long> countByGoods = new HashMap<>();
        long total = 0;
        for (Object[] row : repository.countGroupByCategoryAndGoods(scope.chiCucId())) {
            long count = row[2] instanceof Number n ? n.longValue() : 0L;
            total += count;
            if (row[0] != null) {
                countByCategory.merge(toLong(row[0]), count, Long::sum);
            }
            if (row[1] != null) {
                countByGoods.merge(toLong(row[1]), count, Long::sum);
            }
        }

        // Cây chỉ có 2 loại Lương thực + Muối trắng và hàng con của chúng; tổng "Tất cả chứng thư" vẫn đếm đủ như số dòng lưới.
        List<GoodsCategory> categories = unscoped(this::activeCertCategories);
        List<Goods> goods = unscoped(() -> goodsRepository.findByStatusOrderByGoodsNameAsc(STATUS_ACTIVE));
        Map<Long, List<Goods>> goodsByCategory = goods.stream().filter(g -> g.getGoodsCategoryId() != null)
                .collect(Collectors.groupingBy(Goods::getGoodsCategoryId, LinkedHashMap::new, Collectors.toList()));

        List<DocRegisterTreeDto.CategoryNode> nodes = categories.stream()
                .sorted(Comparator.comparing(c -> nullToEmpty(c.getCategoryName()), VI_ORDER))
                .map(category -> DocRegisterTreeDto.CategoryNode.builder()
                        .id(category.getId())
                        .code(category.getCategoryCode())
                        .name(category.getCategoryName())
                        .count(countByCategory.getOrDefault(category.getId(), 0L))
                        .goods(goodsByCategory.getOrDefault(category.getId(), List.of()).stream()
                                .sorted(Comparator.comparing(g -> nullToEmpty(g.getGoodsName()), VI_ORDER))
                                .map(g -> DocRegisterTreeDto.GoodsNode.builder()
                                        .id(g.getGoodsId())
                                        .code(g.getGoodsCode())
                                        .name(g.getGoodsName())
                                        .count(countByGoods.getOrDefault(g.getGoodsId(), 0L))
                                        .build())
                                .toList())
                        .build())
                .toList();
        return DocRegisterTreeDto.builder().total(total).categories(nodes).build();
    }

    @Override
    @Transactional(readOnly = true)
    public DocRegisterOptionsDto getOptions() {
        log.info("Lấy nguồn combobox màn Quản lý chứng thư");
        UserScope scope = requireChiCuc();
        // Gói thầu là dữ liệu của CHÍNH bảng chứng thư nên chỉ lấy của Chi cục người đăng nhập.
        List<String> bidPackages = repository.findDistinctBidPackages(scope.chiCucId()).stream()
                .map(String::trim).filter(name -> !name.isEmpty()).distinct().sorted(VI_ORDER).toList();
        // Loại hàng chỉ Lương thực + Muối trắng; Tên hàng chỉ gồm hàng con của 2 loại đó.
        List<GoodsCategory> certCategories = unscoped(this::activeCertCategories);
        Set<Long> certCategoryIds = certCategories.stream().map(GoodsCategory::getId).collect(Collectors.toSet());
        return unscoped(() -> DocRegisterOptionsDto.builder()
                .docTypes(docTypeOptions())
                .contracts(contractOptions())
                .warehouses(allowedSites(scope).stream()
                        .map(w -> DocRegisterOptionDto.builder().id(w.getId()).code(w.getCode()).name(w.getName())
                                .label(warehouseLabel(w)).build())
                        .toList())
                .suppliers(supplierOptions())
                .inspectionOrgs(inspectionOrgOptions())
                .goodsCategories(certCategories.stream()
                        .sorted(Comparator.comparing(c -> nullToEmpty(c.getCategoryName()), VI_ORDER))
                        .map(c -> DocRegisterOptionDto.builder().id(c.getId()).code(c.getCategoryCode())
                                .name(c.getCategoryName()).build())
                        .toList())
                .goods(goodsRepository.findByStatusOrderByGoodsNameAsc(STATUS_ACTIVE).stream()
                        .filter(g -> g.getGoodsCategoryId() != null && certCategoryIds.contains(g.getGoodsCategoryId()))
                        .sorted(Comparator.comparing(g -> nullToEmpty(g.getGoodsName()), VI_ORDER))
                        .map(g -> DocRegisterOptionDto.builder().id(g.getGoodsId()).code(g.getGoodsCode())
                                .name(g.getGoodsName()).parentId(g.getGoodsCategoryId()).build())
                        .toList())
                .bidPackages(bidPackages)
                .currentOrgUnitId(scope.chiCucId())
                .currentOrgUnitName(scope.chiCucName())
                .build());
    }

    /** Loại hàng Hiệu lực mà màn chỉ quản lý (Lương thực + Muối trắng), xếp theo tên. Gọi trong ngữ cảnh bỏ phân quyền dữ liệu. */
    private List<GoodsCategory> activeCertCategories() {
        return goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(STATUS_ACTIVE).stream()
                .filter(this::isCertCategory)
                .toList();
    }

    /** Loại hàng màn quản lý — so theo MÃ trong {@link #CERT_GOODS_CATEGORY_TYPE}, không phân biệt hoa/thường, bỏ khoảng trắng hai đầu. */
    private boolean isCertCategory(GoodsCategory category) {
        String code = trimToNull(category.getCategoryCode());
        return code != null && apDomainCatalog.codes(CERT_GOODS_CATEGORY_TYPE).contains(code.toUpperCase(Locale.ROOT));
    }

    /** Loại chứng từ còn hiệu lực của Danh mục dùng chung "Loại chứng từ chất lượng" (anh Tú A6). */
    private List<DocRegisterOptionDto> docTypeOptions() {
        return repository.findApDomainOptions(QUALITY_DOC_TYPE_DOMAIN).stream()
                .filter(row -> !ValidationUtils.isNullOrBlank(toText(row[0])) && !ValidationUtils.isNullOrBlank(toText(row[1])))
                .map(row -> DocRegisterOptionDto.builder().code(toText(row[0]).trim()).name(toText(row[1]).trim()).build())
                .sorted(Comparator.comparing(o -> nullToEmpty(o.getName()), VI_ORDER))
                .toList();
    }

    private List<DocRegisterOptionDto> contractOptions() {
        return repository.findContractOptions().stream()
                .map(row -> DocRegisterOptionDto.builder().code(toText(row[0])).name(toText(row[0]))
                        .date(toLocalDate(row[1])).build())
                .toList();
    }

    private List<DocRegisterOptionDto> supplierOptions() {
        return repository.findSupplierOptions().stream()
                .map(row -> DocRegisterOptionDto.builder().id(toLong(row[0])).code(toText(row[1])).name(toText(row[2]))
                        .build())
                .sorted(Comparator.comparing(o -> nullToEmpty(o.getName()), VI_ORDER))
                .toList();
    }

    private List<DocRegisterOptionDto> inspectionOrgOptions() {
        return repository.findApDomainOptions(INSPECTION_ORG_DOMAIN).stream()
                .filter(row -> !ValidationUtils.isNullOrBlank(toText(row[1])))
                .map(row -> DocRegisterOptionDto.builder().code(toText(row[0])).name(toText(row[1]).trim()).build())
                .sorted(Comparator.comparing(o -> nullToEmpty(o.getName()), VI_ORDER))
                .toList();
    }

    /**
     * Bộ nhớ đệm tra cứu của MỘT lượt xử lý (một lần thêm/sửa, hoặc cả một file nhập): cùng hợp đồng / loại chứng từ / loại
     * hàng / tên hàng / kho lặp ở nhiều dòng chỉ tra DB một lần. Không giữ giữa các request nên không có dữ liệu cũ.
     */
    private final class ReferenceCache {
        private Map<String, String> inspectionOrgNames;
        private Set<Long> allowedSiteIds;
        private final Map<String, List<Object[]>> contracts = new HashMap<>();
        private Map<String, Integer> docTypeStatuses;
        private final Map<Long, Optional<GoodsCategory>> categories = new HashMap<>();
        private final Map<Long, Optional<Goods>> goods = new HashMap<>();
        private final Map<Long, Optional<Warehouse>> warehouses = new HashMap<>();
        private final Map<Long, Boolean> activeSuppliers = new HashMap<>();

        List<Object[]> contract(String contractNo) {
            return contracts.computeIfAbsent(contractNo, repository::findContractByNo);
        }

        /** Mã Loại chứng từ → trạng thái (mọi trạng thái) của Danh mục dùng chung QUALITY_DOC_TYPE. */
        Map<String, Integer> docTypeStatuses() {
            if (docTypeStatuses == null) {
                docTypeStatuses = new HashMap<>();
                for (Object[] row : repository.findApDomainAll(QUALITY_DOC_TYPE_DOMAIN)) {
                    String code = trimToNull(toText(row[0]));
                    if (code != null) {
                        docTypeStatuses.merge(code, toInt(row[2]), (a, b) -> isActive(a) ? a : b);
                    }
                }
            }
            return docTypeStatuses;
        }

        Optional<GoodsCategory> category(Long id) {
            return categories.computeIfAbsent(id, goodsCategoryRepository::findById);
        }

        Optional<Goods> goods(Long id) {
            return goods.computeIfAbsent(id, goodsRepository::findById);
        }

        Optional<Warehouse> warehouse(Long id) {
            return warehouses.computeIfAbsent(id, warehouseRepository::findById);
        }

        boolean activeSupplier(Long id) {
            return activeSuppliers.computeIfAbsent(id, key -> !repository.findActiveSupplierId(key).isEmpty());
        }

        Map<String, String> inspectionOrgNames() {
            if (inspectionOrgNames == null) {
                inspectionOrgNames = loadInspectionOrgNames();
            }
            return inspectionOrgNames;
        }

        /** Tên tổ chức giám định/thử nghiệm còn hiệu lực: khóa chuẩn hóa (bỏ dấu, hoa, khoảng trắng thừa) → tên chuẩn. */
        private Map<String, String> loadInspectionOrgNames() {
            Map<String, String> names = new HashMap<>();
            for (Object[] row : repository.findApDomainOptions(INSPECTION_ORG_DOMAIN)) {
                String name = toText(row[1]);
                if (name != null && !name.isBlank()) {
                    names.putIfAbsent(normalizeKey(name), name.trim());
                }
            }
            return names;
        }

        Set<Long> allowedSiteIds(UserScope scope) {
            if (allowedSiteIds == null) {
                allowedSiteIds = allowedSites(scope).stream().map(Warehouse::getId).collect(Collectors.toSet());
            }
            return allowedSiteIds;
        }
    }

    // =================================================================================================================
    // Chi cục + Điểm kho của người đăng nhập
    // =================================================================================================================

    /** Đơn vị của tài khoản: Chi cục (nếu xác định được) và nút Chi cục trên cây kho (BRANCH) để giới hạn Điểm kho. */
    private record UserScope(Long chiCucId, String chiCucName, Long branchId) {
    }

    private record OrgNode(Long id, String name, Long parentId, String level, Long warehouseId) {
    }

    /**
     * Xác định Chi cục + nhánh kho của tài khoản đăng nhập.
     *
     * <p>Dữ liệu thật không đồng đều (DEV 15/10: 37/96 tài khoản không có {@code ORG_UNIT_ID}, chỉ 2/22 Chi cục gắn kho),
     * nên đi theo thứ tự: (1) Chi cục = CHI_CUC gần nhất đi lên từ {@code SYNC_USER.ORG_UNIT_ID}; (2) nhánh kho = BRANCH
     * đi lên từ {@code SYNC_USER.WAREHOUSE_ID}, không có thì từ kho của Chi cục; (3) thiếu Chi cục mà có nhánh kho thì
     * tìm Chi cục gắn với nhánh đó. Không xác định được thì để null — không đoán.</p>
     */
    private UserScope resolveUserScope() {
        String username = CoreUtils.getUsername();
        return unscoped(() -> scopeOf(userOrgInfo(username)));
    }

    /** Đơn vị + kho gắn trực tiếp với tài khoản ({@code SYNC_USER}); thiếu tài khoản/bản ghi thì cả hai null. */
    private record UserOrgInfo(Long orgUnitId, Long warehouseId) {
        static final UserOrgInfo NONE = new UserOrgInfo(null, null);
    }

    private UserOrgInfo userOrgInfo(String username) {
        if (ValidationUtils.isNullOrBlank(username)) {
            return UserOrgInfo.NONE;
        }
        List<Object[]> rows = repository.findUserOrgInfo(username.trim());
        return rows.isEmpty() ? UserOrgInfo.NONE : new UserOrgInfo(toLong(rows.get(0)[0]), toLong(rows.get(0)[1]));
    }

    private UserScope scopeOf(UserOrgInfo info) {
        OrgNode chiCuc = nearestChiCuc(info.orgUnitId());
        Long branchId = info.warehouseId() == null ? null : branchOf(info.warehouseId());
        if (chiCuc == null && branchId != null) {
            chiCuc = chiCucOfBranch(branchId);
        }
        if (branchId == null && chiCuc != null && chiCuc.warehouseId() != null) {
            branchId = branchOf(chiCuc.warehouseId());
        }
        return new UserScope(chiCuc == null ? null : chiCuc.id(), chiCuc == null ? null : chiCuc.name(), branchId);
    }

    /** Chi cục gắn với một nhánh kho (BRANCH); null nếu không có đơn vị nào gắn. */
    private OrgNode chiCucOfBranch(Long branchId) {
        List<Number> units = repository.findChiCucByWarehouse(branchId);
        return units.isEmpty() ? null : loadOrgNode(units.get(0).longValue());
    }

    /**
     * Phạm vi của người đăng nhập, BẮT BUỘC có Chi cục (anh Tú A5: "sau khi tích hợp thì phải có hết dữ liệu rồi, nếu không có
     * thì không phân quyền và không làm được"). Dùng ở mọi thao tác của màn — xem, thêm, sửa, xóa, nhập, xuất, cây, combobox.
     */
    private UserScope requireChiCuc() {
        UserScope scope = resolveUserScope();
        if (scope.chiCucId() == null) {
            throw fail("docRegister.validation.orgUnit.required");
        }
        return scope;
    }

    private OrgNode loadOrgNode(Long orgUnitId) {
        List<Object[]> rows = repository.findOrgUnitById(orgUnitId);
        if (rows.isEmpty()) {
            return null;
        }
        Object[] row = rows.get(0);
        return new OrgNode(toLong(row[0]), toText(row[1]), toLong(row[2]), toText(row[3]), toLong(row[4]));
    }

    /** Đơn vị CHI_CUC gần nhất, tính từ chính đơn vị đó đi lên; null nếu không có (vd tài khoản cấp Cục). */
    private OrgNode nearestChiCuc(Long orgUnitId) {
        Set<Long> visited = new HashSet<>();
        Long id = orgUnitId;
        for (int depth = 0; id != null && depth < MAX_TREE_DEPTH && visited.add(id); depth++) {
            OrgNode node = loadOrgNode(id);
            if (node == null) {
                return null;
            }
            if (ORG_LEVEL_CHI_CUC.equalsIgnoreCase(node.level())) {
                return node;
            }
            id = node.parentId();
        }
        return null;
    }

    /** Nút BRANCH (Chi cục trên cây kho) của một nút kho, tính từ chính nút đó đi lên; null nếu không có. */
    private Long branchOf(Long warehouseId) {
        Set<Long> visited = new HashSet<>();
        Long id = warehouseId;
        for (int depth = 0; id != null && depth < MAX_TREE_DEPTH && visited.add(id); depth++) {
            Warehouse node = warehouseRepository.findById(id).orElse(null);
            if (node == null) {
                return null;
            }
            if (WH_LEVEL_BRANCH.equalsIgnoreCase(node.getWhLevel())) {
                return node.getId();
            }
            id = node.getParentId();
        }
        return null;
    }

    /**
     * Điểm kho (SITE, Hiệu lực) thuộc nhánh kho (BRANCH) của Chi cục người dùng (md dòng 81: "chỉ liệt kê điểm kho thuộc chi cục
     * đăng nhập"). KHÔNG dò được nhánh kho thì KHÔNG có điểm kho nào — anh Tú A5: dữ liệu phải đủ sau tích hợp, không có thì
     * không làm được; bỏ dự phòng "mọi điểm kho" (DEV 15/10 mới 2/22 Chi cục gắn kho — báo dữ liệu, không đoán).
     */
    private List<Warehouse> allowedSites(UserScope scope) {
        if (scope.branchId() == null) {
            return List.of();
        }
        return unscoped(() -> warehouseRepository.findByParentIdAndWhLevelAndStatusOrderByCodeAsc(
                scope.branchId(), WH_LEVEL_SITE, STATUS_ACTIVE));
    }

    // =================================================================================================================
    // Xuất / nhập Excel
    // =================================================================================================================

    @Override
    @Transactional(readOnly = true)
    public byte[] exportList(SearchRequest<DocRegisterFilterRequest> request) {
        DocRegisterFilterRequest filter = filterOf(request);
        log.info("Xuất danh sách chứng thư với filter: {}", filter);
        Specification<DocRegister> specification = buildSpecification(filter, requireChiCuc());
        long total = repository.count(specification);
        if (total > MAX_EXPORT_ROWS) {
            throw fail("docRegister.export.tooManyRows", MAX_EXPORT_ROWS);
        }
        // Cùng thứ tự với lưới đang xem (sorts của FE), mặc định mới nhất lên đầu.
        List<DocRegister> rows = repository.findAll(specification, buildSort(request));
        log.info("Xuất danh sách chứng thư: {} dòng", rows.size());
        return excelHelper.export(enrich(mapper.toDtos(rows)), preparerName());
    }

    /** Chân "NGƯỜI LẬP BIỂU" (md): họ tên tài khoản đăng nhập; chưa đồng bộ họ tên thì dùng tên đăng nhập. */
    private String preparerName() {
        String username = CoreUtils.getUsername();
        if (ValidationUtils.isNullOrBlank(username)) {
            return "";
        }
        String fullName = unscoped(() -> repository.findUserFullName(username.trim()));
        return ValidationUtils.isNullOrBlank(fullName) ? username : fullName.trim();
    }

    @Override
    public byte[] importTemplate() {
        return excelHelper.buildTemplate();
    }

    /**
     * Nhập từ file (md "Màn hình Nhập từ file"): cột nhận theo nhãn; từng dòng — trùng Số chứng thư / Số phiếu thì GHI ĐÈ
     * bản ghi cũ, dòng không có Số chứng thư / Số phiếu bị bỏ qua, Trạng thái mặc định Hiệu lực ("Hết" → Hết hiệu lực).
     * KHÔNG kiểm giá trị theo danh mục: khớp danh mục thì lưu khóa như form, không khớp vẫn nhập (md).
     *
     * <p>Mỗi dòng lưu trong MỘT giao dịch riêng ({@code REQUIRES_NEW}) nên dòng DB không nhận (thiếu Ngày cấp, quá độ dài
     * cột…) không làm mất các dòng đúng. Vì vậy hàm này KHÔNG chạy trong giao dịch bao ngoài ({@code NOT_SUPPORTED}) — nếu
     * không mỗi dòng sẽ giữ thêm một kết nối trong khi giao dịch ngoài vẫn giữ một kết nối.</p>
     *
     * <p>Tệp đính kèm KHÔNG bắt buộc (md 27/10 bỏ yêu cầu kèm tệp từng dòng). Có gửi kèm tệp thì cột "File tài liệu đính
     * kèm" của dòng ghi tên (các) tệp để gắn vào chứng thư; tệp chỉ tải lên SAU khi dòng đã qua kiểm tra.</p>
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public DocRegisterImportResultDto importFile(MultipartFile file, List<MultipartFile> attachments) {
        UserScope scope = requireChiCuc();
        validateImportFile(file);
        Map<String, MultipartFile> filesByName = indexAttachments(attachments);
        List<ImportRow> rows = readImportRows(file);

        TransactionTemplate perRow = new TransactionTemplate(transactionManager);
        perRow.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        ImportRun run = new ImportRun(scope, new ReferenceCache(), unscoped(() -> loadImportLookups(scope)), perRow,
                filesByName);

        List<String> errors = new ArrayList<>();
        int imported = 0;
        for (ImportRow row : rows) {
            try {
                if (importRow(row, run)) {
                    imported++;
                }
            } catch (ValidationException e) {
                errors.add(rowError(row, e.getMessage()));
            } catch (RuntimeException e) {
                // Lỗi hệ thống ở MỘT dòng (kết nối, ràng buộc DB, kho lưu tệp): ghi log, báo dòng đó, đi tiếp các dòng sau.
                log.error("Nhập chứng thư: lỗi lưu dòng {}: {}", row.line(), e.getMessage(), e);
                errors.add(rowError(row, messageHelper.getMessage("docRegister.import.row.saveFailed")));
            }
        }
        log.info("Nhập chứng thư từ file '{}' kèm {} tệp: nhập {}, lỗi {}", file.getOriginalFilename(),
                filesByName.size(), imported, errors.size());
        return DocRegisterImportResultDto.builder().imported(imported).skipped(errors.size()).errors(errors).build();
    }

    /** Trạng thái dùng chung của MỘT lượt nhập: phạm vi, bộ nhớ đệm tra cứu, bảng tra, giao dịch từng dòng, tệp chọn kèm. */
    private record ImportRun(
            UserScope scope,
            ReferenceCache cache,
            ImportLookups lookups,
            TransactionTemplate perRow,
            Map<String, MultipartFile> filesByName) {
    }

    /** File nhập phải có, đúng định dạng và không quá lớn — kiểm TRƯỚC khi đọc nội dung. */
    private void validateImportFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw fail("docRegister.import.file.required");
        }
        if (!DocRegisterExcelHelper.isSupported(file.getOriginalFilename())) {
            throw fail("docRegister.import.file.unsupported");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw fail("docRegister.import.file.tooLarge", MAX_IMPORT_BYTES / (1024 * 1024));
        }
    }

    private List<ImportRow> readImportRows(MultipartFile file) {
        List<ImportRow> rows;
        try {
            rows = excelHelper.read(file);
        } catch (DocRegisterExcelHelper.HeaderException e) {
            throw new ValidationException(headerError(e));
        } catch (DocRegisterExcelHelper.ImportException e) {
            throw fail(e.getMessageKey(), e.getArgs());
        } catch (IllegalStateException e) {
            throw fail("docRegister.import.file.unreadable");
        }
        if (rows.isEmpty()) {
            throw fail("docRegister.import.file.empty");
        }
        return rows;
    }

    /** md: "File chưa đúng định dạng" kèm "Thiếu cột bắt buộc: …" / "Cột không hợp lệ: …" — mỗi ý một dòng. */
    private String headerError(DocRegisterExcelHelper.HeaderException e) {
        StringBuilder message = new StringBuilder(messageHelper.getMessage(e.getMessageKey()));
        if (!e.getMissing().isEmpty()) {
            message.append('\n').append(messageHelper.getMessage("docRegister.import.header.missing",
                    String.join(", ", e.getMissing())));
        }
        if (!e.getInvalid().isEmpty()) {
            message.append('\n').append(messageHelper.getMessage("docRegister.import.header.invalid",
                    String.join(", ", e.getInvalid())));
        }
        return message.toString();
    }

    /**
     * Nhập MỘT dòng trong giao dịch riêng. Trả {@code false} khi dòng bị BỎ QUA (không có Số chứng thư / Số phiếu — md,
     * không phải lỗi); ném {@link ValidationException} khi DB không nhận được dòng — {@link #importFile} gom thành lỗi dòng.
     *
     * <p>Trùng số (không phân biệt hoa/thường, kể cả bản ghi Hết hiệu lực) ⇒ ghi đè bản ghi đó — kể cả bản ghi vừa nhập ở
     * dòng trên của cùng file (dòng sau thắng, như prototype {@code importRows}). Chỉ ghi đè trong Chi cục của người nhập
     * (anh Tú A7): số đã thuộc Chi cục khác báo trùng, không đụng dữ liệu của Chi cục đó.</p>
     */
    private boolean importRow(ImportRow row, ImportRun run) {
        if (ValidationUtils.isNullOrBlank(row.cell(ImportColumn.DOC_NO))) {
            return false;
        }
        DocRegisterDto dto = unscoped(() -> toImportDto(row, run));
        normalize(dto);
        validateImported(dto);
        List<MultipartFile> rowFiles = rowAttachments(row, run.filesByName());
        run.perRow().execute(status -> {
            DocRegister existing = unscoped(() -> repository.findByDocNoNormalized(docNoKey(dto.getDocNo())))
                    .stream().findFirst().orElse(null);
            if (existing != null && !Objects.equals(existing.getOrgUnitId(), run.scope().chiCucId())) {
                throw fail(MSG_DOC_NO_DUPLICATE, dto.getDocNo());
            }
            DocRegister entity = existing == null ? new DocRegister() : existing;
            applyFields(entity, dto);
            entity.setStatus(dto.getStatus());
            LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
            if (existing == null) {
                // Người tạo / Ngày tạo do hệ thống ghi (tài khoản + thời điểm nhập), bỏ qua giá trị trong file.
                entity.setOrgUnitId(run.scope().chiCucId());
                entity.setCreatedBy(CoreUtils.getUsername());
                entity.setCreatedAt(now);
            } else {
                entity.setUpdatedBy(CoreUtils.getUsername());
                entity.setUpdatedAt(now);
            }
            DocRegister saved = saveAndFlush(entity, dto.getDocNo());
            // Ghi đè chỉ THÊM tệp mới của dòng — tệp đã gắn trước đó giữ nguyên.
            for (DocRegisterAttachmentDto attachment : uploadAttachments(rowFiles)) {
                documentService.linkDocumentToObject(attachment.getDocumentId(), OBJECT_TYPE, saved.getDocRegisterId(),
                        LINK_ROLE_ATTACHMENT);
            }
            return saved;
        });
        return true;
    }

    /**
     * Kiểm một dòng nhập — CHỈ những gì DB bắt buộc (Ngày cấp NOT NULL, độ dài cột, số lượng NUMBER(18,3)); không kiểm ô
     * bắt buộc của form, không kiểm danh mục (md: "Bắt buộc" của file là cột phải có mặt, không phải từng ô).
     */
    private void validateImported(DocRegisterDto dto) {
        if (dto.getDocDate() == null) {
            throw fail("docRegister.validation.docDate.required");
        }
        validateLengths(dto);
        validateQuantity(dto.getInspectedQty());
        checkImportLength(dto.getContractNo(), CONTRACT_NO_MAX_BYTES, ImportColumn.CONTRACT_NO);
        checkImportLength(dto.getInspectionOrg(), ORG_NAME_MAX_BYTES, ImportColumn.INSPECTION_ORG);
        checkImportLength(dto.getTestOrg(), ORG_NAME_MAX_BYTES, ImportColumn.TEST_ORG);
        checkImportLength(dto.getDocTypeName(), NAME_MAX_BYTES, ImportColumn.DOC_TYPE);
        checkImportLength(dto.getWarehouseName(), NAME_MAX_BYTES, ImportColumn.WAREHOUSE);
        checkImportLength(dto.getGoodsCategoryName(), NAME_MAX_BYTES, ImportColumn.GOODS_CATEGORY);
        checkImportLength(dto.getGoodsName(), LONG_NAME_MAX_BYTES, ImportColumn.GOODS);
        checkImportLength(dto.getSupplierName(), LONG_NAME_MAX_BYTES, ImportColumn.SUPPLIER);
    }

    private void checkImportLength(String value, int maxBytes, ImportColumn column) {
        if (tooLong(value, maxBytes, maxBytes)) {
            throw fail("docRegister.import.cell.tooLong", column.label, maxBytes);
        }
    }

    /**
     * Tệp chọn kèm file nhập, tra theo TÊN tệp (không phân biệt hoa/thường, bỏ khoảng trắng hai đầu). Không chọn tệp nào
     * là bình thường (tệp không bắt buộc). Tệp rỗng hoặc quá 20 MB bị từ chối trước khi đọc file nhập.
     */
    private Map<String, MultipartFile> indexAttachments(List<MultipartFile> attachments) {
        Map<String, MultipartFile> byName = new LinkedHashMap<>();
        if (attachments == null) {
            return byName;
        }
        for (MultipartFile attachment : attachments) {
            String original = attachment == null ? null : attachment.getOriginalFilename();
            if (original == null || original.isBlank()) {
                continue;
            }
            String name = original.trim();
            if (attachment.isEmpty()) {
                throw fail("docRegister.import.attachment.empty", name);
            }
            if (attachment.getSize() > MAX_IMPORT_ATTACHMENT_BYTES) {
                throw fail("docRegister.import.attachment.tooLarge", name, MAX_IMPORT_ATTACHMENT_BYTES / (1024 * 1024));
            }
            byName.putIfAbsent(attachmentKey(name), attachment);
        }
        return byName;
    }

    /**
     * Tệp của MỘT dòng theo cột "File tài liệu đính kèm". Không gửi kèm tệp nào thì cột này chỉ là chữ — bỏ qua; có gửi
     * kèm thì mỗi tên ghi trong ô phải có trong các tệp đã chọn.
     */
    private List<MultipartFile> rowAttachments(ImportRow row, Map<String, MultipartFile> filesByName) {
        String cell = row.cell(ImportColumn.ATTACHMENTS);
        if (filesByName.isEmpty() || ValidationUtils.isNullOrBlank(cell)) {
            return List.of();
        }
        List<MultipartFile> files = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String part : ATTACHMENT_NAME_SEPARATOR.split(cell)) {
            String name = part.trim();
            if (name.isEmpty() || !seen.add(attachmentKey(name))) {
                continue;
            }
            MultipartFile match = filesByName.get(attachmentKey(name));
            if (match == null) {
                throw fail("docRegister.import.attachment.notFound", name);
            }
            files.add(match);
        }
        return files;
    }

    /** Tải từng tệp thành một tài liệu (Tên tài liệu = tên tệp), trả danh sách để gắn vào chứng thư. */
    private List<DocRegisterAttachmentDto> uploadAttachments(List<MultipartFile> files) {
        List<DocRegisterAttachmentDto> result = new ArrayList<>();
        for (MultipartFile attachment : files) {
            // Tệp không tên đã bị loại ở indexAttachments — giữ an toàn null nếu lớp gọi đổi về sau.
            String name = Objects.requireNonNullElse(attachment.getOriginalFilename(), "").trim();
            String documentName = name.length() > ATTACHMENT_NAME_MAX ? name.substring(0, ATTACHMENT_NAME_MAX) : name;
            DocumentRes document = documentService.createDocument(DocumentReq.builder()
                    .documentName(documentName)
                    .documentType(ATTACHMENT_DOCUMENT_TYPE)
                    .status(STATUS_ACTIVE)
                    .build(), List.of(attachment));
            result.add(DocRegisterAttachmentDto.builder()
                    .documentId(document.getDocumentId())
                    .documentName(documentName)
                    .build());
        }
        return result;
    }

    private static String attachmentKey(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private String rowError(ImportRow row, String reason) {
        // Số dòng truyền dạng CHUỖI: số nguyên qua MessageFormat bị chèn dấu ngăn nghìn ("Dòng 1.234").
        return messageHelper.getMessage("docRegister.import.row.error", String.valueOf(row.line()), reason);
    }

    /** Bảng tra TÊN/MÃ → khóa, dựng MỘT lần cho cả file nhập. Khóa chuẩn hóa bằng {@link #normalizeKey}; nhiều bản ghi cùng khóa ⇒ mơ hồ. */
    private record ImportLookups(
            Map<String, List<String>> docTypeCodes,
            Map<String, List<Long>> siteIds,
            List<GoodsCategory> categories,
            Map<Long, List<Goods>> goodsByCategory,
            Map<String, List<Long>> supplierIds) {
    }

    private ImportLookups loadImportLookups(UserScope scope) {
        Map<String, List<String>> docTypeCodes = new HashMap<>();
        for (Object[] row : repository.findApDomainOptions(QUALITY_DOC_TYPE_DOMAIN)) {
            String code = trimToNull(toText(row[0]));
            if (code != null) {
                addKey(docTypeCodes, normalizeKey(toText(row[1])), code);
                addKey(docTypeCodes, normalizeKey(code), code);
            }
        }
        Map<String, List<Long>> siteIds = new HashMap<>();
        for (Warehouse site : allowedSites(scope)) {
            addKey(siteIds, normalizeKey(warehouseLabel(site)), site.getId());
            addKey(siteIds, normalizeKey(site.getCode()), site.getId());
            addKey(siteIds, normalizeKey(site.getName()), site.getId());
        }
        List<GoodsCategory> categories = goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(STATUS_ACTIVE);
        Map<Long, List<Goods>> goodsByCategory = goodsRepository.findByStatusOrderByGoodsNameAsc(STATUS_ACTIVE).stream()
                .filter(g -> g.getGoodsCategoryId() != null)
                .collect(Collectors.groupingBy(Goods::getGoodsCategoryId));
        Map<String, List<Long>> supplierIds = new HashMap<>();
        for (Object[] row : repository.findSupplierOptions()) {
            addKey(supplierIds, normalizeKey(toText(row[2])), toLong(row[0]));
            addKey(supplierIds, normalizeKey(toText(row[1])), toLong(row[0]));
        }
        return new ImportLookups(docTypeCodes, siteIds, categories, goodsByCategory, supplierIds);
    }

    private static <T> void addKey(Map<String, List<T>> lookup, String key, T value) {
        if (key.isEmpty() || value == null) {
            return;
        }
        List<T> values = lookup.computeIfAbsent(key, k -> new ArrayList<>());
        if (!values.contains(value)) {
            values.add(value);
        }
    }

    /**
     * Một dòng file → DTO. Ô danh mục (Loại chứng từ, Điểm kho, Loại hàng, Tên hàng, NCC) khớp ĐÚNG MỘT bản ghi thì lưu
     * khóa như form; không khớp hoặc mơ hồ thì lưu NGUYÊN CHỮ vào cột *_NAME, KHÔNG báo lỗi (md: "không kiểm tra giá trị
     * theo danh mục … lưu nguyên giá trị trong file").
     * Tổ chức giám định / thử nghiệm lưu tên chuẩn của danh mục nếu khớp, không thì lưu nguyên chữ trong file. Số hợp đồng
     * có trong Quản lý hợp đồng thì Ngày ký theo hợp đồng (như form), không có thì lấy cột Ngày ký hợp đồng của file.
     */
    private DocRegisterDto toImportDto(ImportRow row, ImportRun run) {
        ImportLookups lookups = run.lookups();
        DocRegisterDto dto = new DocRegisterDto();
        dto.setContractNo(row.cell(ImportColumn.CONTRACT_NO));
        List<Object[]> contracts = ValidationUtils.isNullOrBlank(dto.getContractNo())
                ? List.of() : run.cache().contract(dto.getContractNo().trim());
        dto.setContractSignDate(contracts.isEmpty()
                ? parseDate(row, ImportColumn.CONTRACT_SIGN_DATE) : toLocalDate(contracts.get(0)[1]));
        dto.setDocTypeCode(matchOne(row.cell(ImportColumn.DOC_TYPE), lookups.docTypeCodes()));
        dto.setDocTypeName(textIfNoKey(dto.getDocTypeCode(), row.cell(ImportColumn.DOC_TYPE)));
        dto.setDocNo(row.cell(ImportColumn.DOC_NO));
        dto.setDocDate(parseDate(row, ImportColumn.DOC_DATE));
        dto.setWarehouseId(matchOne(row.cell(ImportColumn.WAREHOUSE), lookups.siteIds()));
        dto.setWarehouseName(textIfNoKey(dto.getWarehouseId(), row.cell(ImportColumn.WAREHOUSE)));
        resolveGoods(dto, row.cell(ImportColumn.GOODS_CATEGORY), row.cell(ImportColumn.GOODS), lookups);
        dto.setGoodsCategoryName(textIfNoKey(dto.getGoodsCategoryId(), row.cell(ImportColumn.GOODS_CATEGORY)));
        dto.setGoodsName(textIfNoKey(dto.getGoodsId(), row.cell(ImportColumn.GOODS)));
        dto.setInspectedQty(parseQuantity(row.cell(ImportColumn.QUANTITY)));
        dto.setSupplierId(matchOne(row.cell(ImportColumn.SUPPLIER), lookups.supplierIds()));
        dto.setSupplierName(textIfNoKey(dto.getSupplierId(), row.cell(ImportColumn.SUPPLIER)));
        Map<String, String> orgNames = run.cache().inspectionOrgNames();
        dto.setInspectionOrg(orgNameOrText(row.cell(ImportColumn.INSPECTION_ORG), orgNames));
        dto.setTestOrg(orgNameOrText(row.cell(ImportColumn.TEST_ORG), orgNames));
        dto.setInspectionPlace(row.cell(ImportColumn.INSPECTION_PLACE));
        dto.setPhysSampleDate(parseDate(row, ImportColumn.PHYS_SAMPLE_DATE));
        dto.setPhysResultDate(parseDate(row, ImportColumn.PHYS_RESULT_DATE));
        dto.setFoodSafetySampleDate(parseDate(row, ImportColumn.FOOD_SAFETY_SAMPLE_DATE));
        dto.setFoodSafetyResultDate(parseDate(row, ImportColumn.FOOD_SAFETY_RESULT_DATE));
        dto.setReportDate(parseDate(row, ImportColumn.REPORT_DATE));
        dto.setBidPackage(row.cell(ImportColumn.BID_PACKAGE));
        dto.setNote(row.cell(ImportColumn.NOTE));
        dto.setDescription(row.cell(ImportColumn.DESCRIPTION));
        // md: mặc định Hiệu lực, cột Trạng thái có chữ "Hết" → Hết hiệu lực (so không dấu/hoa thường).
        dto.setStatus(normalizeKey(row.cell(ImportColumn.STATUS)).contains("HET") ? STATUS_INACTIVE : STATUS_ACTIVE);
        return dto;
    }

    /** Chữ trong file của ô danh mục KHÔNG khớp (khóa trống) — lưu nguyên vào cột *_NAME; khớp thì không lưu chữ. */
    private static String textIfNoKey(Object key, String text) {
        return key == null ? trimToNull(text) : null;
    }

    private static String orgNameOrText(String text, Map<String, String> orgNames) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return Objects.requireNonNullElse(orgNames.get(normalizeKey(text)), text.trim());
    }

    /**
     * Loại hàng + Tên hàng theo TÊN hoặc MÃ, MỌI loại hàng (md: "Loại hàng ngoài Lương thực / Muối trắng vẫn được nhập").
     * Loại hàng có thể trùng tên (DEV 15/10: 2 loại "Lương thực", 2 "Gạo"), nên chọn loại CÓ tên hàng đó; vẫn còn nhiều
     * hàng khớp thì KHÔNG chọn bừa — để trống Tên hàng, chỉ giữ Loại hàng nếu loại là duy nhất.
     */
    private void resolveGoods(DocRegisterDto dto, String categoryText, String goodsText, ImportLookups lookups) {
        if (ValidationUtils.isNullOrBlank(categoryText)) {
            return;
        }
        String categoryKey = normalizeKey(categoryText);
        List<GoodsCategory> matched = lookups.categories().stream()
                .filter(c -> categoryKey.equals(normalizeKey(c.getCategoryName()))
                        || categoryKey.equals(normalizeKey(c.getCategoryCode())))
                .toList();
        List<Goods> hits = new ArrayList<>();
        if (!ValidationUtils.isNullOrBlank(goodsText)) {
            String goodsKey = normalizeKey(goodsText);
            for (GoodsCategory category : matched) {
                for (Goods goods : lookups.goodsByCategory().getOrDefault(category.getId(), List.of())) {
                    if (goodsKey.equals(normalizeKey(goods.getGoodsName())) || goodsKey.equals(normalizeKey(goods.getGoodsCode()))) {
                        hits.add(goods);
                    }
                }
            }
        }
        if (hits.size() == 1) {
            dto.setGoodsCategoryId(hits.get(0).getGoodsCategoryId());
            dto.setGoodsId(hits.get(0).getGoodsId());
        } else if (matched.size() == 1) {
            dto.setGoodsCategoryId(matched.get(0).getId());
        }
    }

    /** Khóa của ô danh mục khi chữ khớp ĐÚNG MỘT bản ghi; trống, không khớp hoặc mơ hồ ⇒ {@code null}. */
    private static <T> T matchOne(String text, Map<String, List<T>> lookup) {
        if (ValidationUtils.isNullOrBlank(text)) {
            return null;
        }
        List<T> hits = lookup.get(normalizeKey(text));
        return hits != null && hits.size() == 1 ? hits.get(0) : null;
    }

    /** Ngày trong file: {@code dd/mm/yyyy}, {@code yyyy-mm-dd} hoặc ô kiểu ngày của Excel (helper đổi ra dd/MM/yyyy). */
    private LocalDate parseDate(ImportRow row, ImportColumn column) {
        String text = row.cell(column);
        if (ValidationUtils.isNullOrBlank(text)) {
            return null;
        }
        for (DateTimeFormatter format : IMPORT_DATE_FORMATS) {
            try {
                return LocalDate.parse(text.trim(), format);
            } catch (DateTimeParseException ignored) {
                // thử định dạng kế tiếp
            }
        }
        throw fail("docRegister.import.date.invalid", column.label);
    }

    /**
     * Ô số lượng dạng chữ (ô Excel định dạng Text). "12,5" và "1.234,5" đọc được; "1.234.567" là dấu chấm ngăn nghìn;
     * riêng "1.234" (một dấu chấm + đúng 3 chữ số) có thể là 1,234 tấn hoặc 1234 tấn nên bị TỪ CHỐI thay vì đoán — sai 1000
     * lần mà không có lỗi nào là kiểu lỗi không ai phát hiện.
     */
    private BigDecimal parseQuantity(String text) {
        if (ValidationUtils.isNullOrBlank(text)) {
            return null;
        }
        String number = text.trim().replace(" ", "");
        if (number.length() > QTY_MAX_TEXT) {
            throw fail("docRegister.import.quantity.invalid");
        }
        if (DOT_THOUSANDS.matcher(number).matches()) {
            if (number.indexOf('.') == number.lastIndexOf('.')) {
                throw fail("docRegister.import.quantity.ambiguous", text.trim());
            }
            number = number.replace(".", "");
        } else if (number.contains(",") && number.contains(".")) {
            number = number.replace(".", "").replace(',', '.');
        } else {
            number = number.replace(',', '.');
        }
        try {
            return new BigDecimal(number);
        } catch (NumberFormatException e) {
            throw fail("docRegister.import.quantity.invalid");
        }
    }

    // =================================================================================================================
    // Tiện ích
    // =================================================================================================================

    private static DocRegisterFilterRequest filterOf(SearchRequest<DocRegisterFilterRequest> request) {
        return request != null && request.getFilter() != null ? request.getFilter() : new DocRegisterFilterRequest();
    }

    private Specification<DocRegister> buildSpecification(DocRegisterFilterRequest filter, UserScope scope) {
        // Chỉ chứng thư của Chi cục người đăng nhập (anh Tú A7).
        return DocRegisterSpecification.hasOrgUnit(scope.chiCucId())
                .and(DocRegisterSpecification.hasKeyword(filter.getKeyword(), docTypeCodesMatching(filter.getKeyword())))
                .and(DocRegisterSpecification.hasWarehouse(filter.getWarehouseId()))
                .and(DocRegisterSpecification.hasSupplier(filter.getSupplierId()))
                .and(DocRegisterSpecification.hasInspectionOrg(filter.getInspectionOrg()))
                .and(DocRegisterSpecification.hasGoodsCategory(filter.getGoodsCategoryId()))
                .and(DocRegisterSpecification.hasGoods(filter.getGoodsId()))
                .and(DocRegisterSpecification.hasContractNo(filter.getContractNo()))
                .and(DocRegisterSpecification.hasBidPackage(filter.getBidPackage()))
                .and(DocRegisterSpecification.docDateFrom(filter.getDocDateFrom()))
                .and(DocRegisterSpecification.docDateTo(filter.getDocDateTo()))
                // Nút cây kết hợp AND với ô tìm nhanh + Lọc nâng cao (md dòng 37).
                .and(DocRegisterSpecification.hasGoodsCategory(filter.getTreeGoodsCategoryId()))
                .and(DocRegisterSpecification.hasGoods(filter.getTreeGoodsId()));
    }

    /**
     * Mã Loại chứng từ có TÊN chứa từ khóa (bỏ dấu, không phân biệt hoa/thường) — vế "Loại chứng từ" của ô tìm nhanh. Danh
     * mục nhỏ nên lọc trong bộ nhớ; tính cả loại đã Hết hiệu lực để chứng thư cũ vẫn tìm được.
     */
    private List<String> docTypeCodesMatching(String keyword) {
        String needle = normalizeKey(keyword);
        if (needle.isEmpty()) {
            return List.of();
        }
        return unscoped(() -> repository.findApDomainAll(QUALITY_DOC_TYPE_DOMAIN)).stream()
                .filter(row -> trimToNull(toText(row[0])) != null && normalizeKey(toText(row[1])).contains(needle))
                .map(row -> toText(row[0]).trim())
                .distinct()
                .toList();
    }

    /**
     * Mới nhất lên đầu. Chỉ nhận cột trong {@link #SORT_FIELDS} (cột lấy từ bảng khác không sắp xếp được); luôn nối khóa
     * chính làm tiêu chí phá hòa để thứ tự giữa các trang ổn định.
     */
    private static Sort buildSort(SearchRequest<?> request) {
        Sort tieBreak = Sort.by(Sort.Direction.DESC, ID_FIELD);
        Sort requested = JpaOrderUtils.buildSort(request, SORT_ALIAS, SORT_FIELDS);
        return requested.isUnsorted() ? tieBreak : requested.and(tieBreak);
    }

    /** Chạy một truy vấn danh mục/kiểm tra toàn vẹn BỎ enforce phân quyền dữ liệu (backend/CLAUDE.md §16b). */
    private static <T> T unscoped(Supplier<T> action) {
        return DataScopeContext.runUnscoped(action);
    }

    /**
     * Dựng ValidationException từ khóa message. Tham số SỐ được đổi sang chuỗi trước khi vào {@code MessageFormat}, nếu
     * không 5000 hiện "5.000" (vi) / "5,000" (en) và số dòng 1234 hiện "1.234".
     */
    private ValidationException fail(String key, Object... args) {
        Object[] formatted = Arrays.stream(args).map(arg -> arg instanceof Number ? String.valueOf(arg) : arg).toArray();
        return new ValidationException(messageHelper.getMessage(key, formatted));
    }

    /** Khóa so trùng Số chứng thư: bỏ khoảng trắng 2 đầu + chữ hoa — đúng dạng {@code upper(trim(DOC_NO))} của truy vấn. */
    private static String docNoKey(String docNo) {
        return docNo.trim().toUpperCase(Locale.ROOT);
    }

    /** So sánh KHÔNG phân biệt dấu/hoa thường/khoảng trắng thừa — cho phép gõ "chung thu giam dinh" ra "Chứng thư giám định". */
    static String normalizeKey(String value) {
        return value == null ? "" : VietnameseText.chuanHoa(value.trim().replaceAll("\\s+", " "));
    }

    private static boolean tooLong(String value, int maxChars, int maxBytes) {
        return value != null && (value.length() > maxChars || value.getBytes(StandardCharsets.UTF_8).length > maxBytes);
    }

    private static boolean isBefore(LocalDate end, LocalDate start) {
        return end != null && start != null && end.isBefore(start);
    }

    private static boolean changed(Object current, Object requested) {
        return !Objects.equals(current, requested);
    }

    private static boolean isActive(Integer status) {
        return status != null && status == STATUS_ACTIVE;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Chia thành từng lô {@link #LOOKUP_CHUNK} phần tử cho truy vấn {@code IN (...)}. */
    private static <T> List<List<T>> partition(Collection<T> items) {
        List<T> all = new ArrayList<>(items);
        List<List<T>> chunks = new ArrayList<>();
        for (int i = 0; i < all.size(); i += LOOKUP_CHUNK) {
            chunks.add(all.subList(i, Math.min(all.size(), i + LOOKUP_CHUNK)));
        }
        return chunks;
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static Integer toInt(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private static String toText(Object value) {
        return value == null ? null : value.toString();
    }

    /** Oracle JDBC trả {@code java.sql.Timestamp} cho cột DATE trong native query. */
    private static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.util.Date date) {
            return new java.sql.Timestamp(date.getTime()).toLocalDateTime().toLocalDate();
        }
        return null;
    }

    /**
     * Xếp theo thứ tự chữ cái tiếng Việt (Oracle xếp nhị phân nên chữ có dấu bị đẩy xuống cuối).
     * {@code Collator.compare} đồng bộ hóa nội bộ nên dùng chung một thể hiện giữa các luồng được.
     */
    private static final Collator VI_COLLATOR = Collator.getInstance(Locale.forLanguageTag("vi"));
    private static final Comparator<String> VI_ORDER = VI_COLLATOR::compare;
}
