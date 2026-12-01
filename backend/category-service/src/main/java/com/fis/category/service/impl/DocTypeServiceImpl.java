package com.fis.category.service.impl;

import com.fis.category.constants.EndpointConfigConstants;
import com.fis.integration.repository.ItgEndpointRepository;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.DocTypeConfigCountDto;
import com.fis.category.dto.DocTypeDto;
import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.dto.DocTypeSectionDto;
import com.fis.category.entity.DocType;
import com.fis.category.entity.DocTypeField;
import com.fis.category.model.mapper.DocTypeMapper;
import com.fis.category.model.request.DocTypeFilterRequest;
import com.fis.category.repository.DocTemplateFieldRepository;
import com.fis.category.repository.DocTypeFieldRepository;
import com.fis.category.repository.DocTypeGridRepository;
import com.fis.category.repository.DocTypeListColRepository;
import com.fis.category.repository.DocTypeRepository;
import com.fis.category.repository.DocTypeSectionRepository;
import com.fis.category.service.DocTypeService;
import com.fis.category.specification.DocTypeSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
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
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * @author system
 * @since 2026-07-28
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocTypeServiceImpl
        extends BaseServiceImpl<DocType, Long, DocTypeRepository>
        implements DocTypeService {
    private static final ZoneId APPLICATION_ZONE =
            ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String CODE_REQUIRED = "docType.validation.code.required";
    private static final String APPROVED_STATUS = "APPROVED";

    private static final String CREATED_AT = "createdAt";
    private static final String DOC_TYPE_NOT_FOUND_MESSAGE_KEY =
            "docType.notFound";
    private static final String DOC_TYPE_VALIDATION_NAME_REQUIRED =
            "docType.validation.name.required";
    private static final String DOC_TYPE_VALIDATION_NUMBERING_RULE_REQUIRED =
            "docType.validation.numberingRule.required";

    private static final String DOC_TYPE_VALIDATION_STOCK_EFFECT_INVALID =
            "docType.validation.stockEffect.invalid";

    private static final String DOC_TYPE_VALIDATION_FILE_INVALID_FORMAT =
            "docType.validation.file.invalidFormat";
    private static final String[] EXPORT_HEADERS = {
            "Mã chứng từ",
            "Tên chứng từ",
            "Nguyên tắc sinh số tự động",
            "Ngày cập nhật",
            "Người cập nhật",
            "Trạng thái"
    };

    /** Tên cột nhập (không có dấu *): A Mã · B Tên · C Mã thành phần (bắt buộc) · D Mô tả. */
    private static final String[] IMPORT_HEADERS = {
            "Mã chứng từ", "Tên chứng từ", "Mã thành phần sinh số", "Mô tả"
    };
    private static final String[] TEMPLATE_HEADERS = {
            "Mã chứng từ (*)", "Tên chứng từ (*)", "Mã thành phần sinh số (*)", "Mô tả"
    };
    /** Dòng 2 của file mẫu: hướng dẫn từng cột (khớp thứ tự {@link #TEMPLATE_HEADERS}). */
    private static final String[] TEMPLATE_HINTS = {
            "XÓA DÒNG NÀY trước khi nhập — chỉ để hướng dẫn. Nhập tay, tối đa 50 ký tự, dùng tên viết tắt (VD: PNK). "
                    + "Trùng mã dòng khác trong file → lỗi; trùng mã đã có trên danh mục → báo lỗi, không ghi đè.",
            "Bắt buộc, tối đa 100 ký tự",
            "Bắt buộc: các mã ở sheet DM Thành phần sinh số, cách nhau dấu phẩy, đúng thứ tự muốn ghép. VD: MaChungTu,So,Nam,ChiCuc,Phong",
            "Không bắt buộc, tối đa 500 ký tự"
    };
    /** Độ rộng chung cho mọi cột của file mẫu (đơn vị 1/256 ký tự → ~30 ký tự). */
    private static final int TEMPLATE_COLUMN_WIDTH = 7680;
    private static final String TEMPLATE_MAIN_SHEET = "Chứng từ";
    private static final String TEMPLATE_TOKEN_SHEET = "DM Thành phần sinh số";
    private static final String NUMBERING_RULE_DOMAIN = "NUMBERING_RULE";

    /**
     * Format ngày khi export/import.
     *
     * Người dùng có thể nhập:
     *
     * 23/09/2026 15:30:00
     */
    private static final DateTimeFormatter EXPORT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private static final String CODE_REGEX = "^[^\\s]+$";

    private static final Set<String> STOCK_EFFECTS =
            Set.of("NONE", "IN", "OUT", "TRANSFER", "ADJUST");

    /** AP_DOMAIN.TYPE của cột DOC_TYPE.DOC_GROUP (luật 22/09: TYPE = tên cột). */
    private static final String DOC_GROUP_DOMAIN = "DOC_GROUP";

    private final MessageHelper messageHelper;
    private final DocTypeMapper docTypeMapper;

    private final DocTypeSectionSync docTypeSectionSync;
    private final DocTypeGridSync docTypeGridSync;
    private final DocTypeFieldSync docTypeFieldSync;
    private final DocFieldRuleSync docFieldRuleSync;
    private final DocTypeLookupSync docTypeLookupSync;
    private final DocTemplateFieldSync docTemplateFieldSync;
    private final DocTypeListColSync docTypeListColSync;

    private final DocTypeSectionRepository docTypeSectionRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocTypeGridRepository docTypeGridRepository;
    private final DocTemplateFieldRepository docTemplateFieldRepository;
    private final DocTypeListColRepository docTypeListColRepository;

    private final DocTypeConfigValidator configValidator;
    private final ItgEndpointRepository endpointRepository;

    private final ApDomainRepository apDomainRepository;

    /* In-memory cache để giảm thiểu 8 round trips tới Oracle DB qua mạng khi xem form/chứng từ */
    private final Map<String, DocTypeDto> docTypeByCodeCache = new ConcurrentHashMap<>();
    private final Map<Long, DocTypeDto> docTypeByIdCache = new ConcurrentHashMap<>();

    private void evictCache() {
        docTypeByCodeCache.clear();
        docTypeByIdCache.clear();
        if (docTypeFieldSync != null) {
            docTypeFieldSync.evictFieldKeyCache();
        }
    }

    @Override
    public void refreshCache() {
        evictCache();
    }

    /**
     * Bản cache còn mới khi {@code DOC_TYPE.UPDATED_AT} trong DB vẫn bằng của bản đã nạp. Mọi lần lưu cấu hình đều
     * đổi mốc này, nên dù lưu ở tiến trình/phiên bản khác của service (cache nằm trong bộ nhớ từng tiến trình,
     * {@link #evictCache()} chỉ xoá được cache của chính tiến trình đó) thì lần đọc kế tiếp vẫn nạp lại — không phải
     * khởi động lại service. Giá phải trả: một truy vấn một cột cho mỗi lần đọc thay vì 8 truy vấn nạp cấu hình.
     * Sửa thẳng bằng SQL mà không đổi UPDATED_AT thì cache giữ bản cũ tới khi gọi {@link #refreshCache()}.
     */
    private static boolean isFresh(DocTypeDto cached, Optional<LocalDateTime> dbUpdatedAt) {
        return dbUpdatedAt.isPresent()
                ? dbUpdatedAt.get().equals(cached.getUpdatedAt())
                : cached.getUpdatedAt() == null;
    }

    // =========================================================
    // GET DETAIL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public DocTypeDto getDocTypeById(Long id) {
        DocTypeDto cached = docTypeByIdCache.get(id);
        if (cached != null && isFresh(cached, repo.findUpdatedAtById(id))) {
            return cached;
        }

        log.info("Bắt đầu lấy chi tiết loại chứng từ, id={}", id);

        DocType entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(
                                DOC_TYPE_NOT_FOUND_MESSAGE_KEY,
                                id
                        )
                ));

        DocTypeDto dto = docTypeMapper.toDocTypeDto(entity);

        loadFullConfig(dto, id);

        docTypeByIdCache.put(id, dto);
        if (dto.getCode() != null) {
            docTypeByCodeCache.put(dto.getCode(), dto);
        }

        log.info("Lấy chi tiết loại chứng từ thành công, id={}", id);

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public DocTypeDto getDocTypeByCode(String code) {
        DocTypeDto cached = docTypeByCodeCache.get(code);
        if (cached != null && isFresh(cached, repo.findUpdatedAtByCode(code))) {
            return cached;
        }

        log.info("Bắt đầu lấy chi tiết loại chứng từ theo mã, code={}", code);

        DocType entity = repo.findByCode(code)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(
                                DOC_TYPE_NOT_FOUND_MESSAGE_KEY,
                                code
                        )
                ));

        DocTypeDto dto = docTypeMapper.toDocTypeDto(entity);
        loadFullConfig(dto, entity.getDocTypeId());

        docTypeByCodeCache.put(code, dto);
        if (entity.getDocTypeId() != null) {
            docTypeByIdCache.put(entity.getDocTypeId(), dto);
        }

        log.info("Lấy chi tiết loại chứng từ thành công, code={}", code);

        return dto;
    }

    // =========================================================
    // SEARCH
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DocTypeDto> searchDocTypes(
            SearchRequest<DocTypeFilterRequest> request) {

        log.info("Bắt đầu tìm kiếm loại chứng từ");

        if (request == null) {
            request = new SearchRequest<>();
        }

        DocTypeFilterRequest filter =
                request.getFilter() != null
                        ? request.getFilter()
                        : new DocTypeFilterRequest();

        Specification<DocType> specification =
                DocTypeSpecification.hasCode(filter.getCode())
                        .and(DocTypeSpecification.hasName(filter.getName()))
                        .and(DocTypeSpecification.hasStatus(filter.getStatus()))
                        .and(DocTypeSpecification.hasStockEffect(filter.getStockEffect()))
                        .and(DocTypeSpecification.hasDocGroup(filter.getDocGroup()))
                        .and(DocTypeSpecification.hasKeyword(filter.getKeyword()));

        int page = 0;
        int size = 10;

        if (request.getPagination() != null) {

            page = Math.max(
                    0,
                    request.getPagination().getPage() - 1
            );

            if (request.getPagination().getSize() > 0) {
                size = request.getPagination().getSize();
            }
        }

        Sort defaultSort = Sort.by(
                Sort.Order.desc(CREATED_AT)
        );

        Pageable pageable = PageRequest.of(
                page,
                size,
                defaultSort
        );

        if (!CollectionUtils.isEmpty(request.getSorts())) {

            pageable = PageRequest.of(
                    page,
                    size,
                    JpaOrderUtils.buildSort(request.getSorts())
            );
        }

        Page<DocType> result = repo.findAll(
                specification,
                pageable
        );

        List<DocTypeDto> content = result.getContent()
                .stream()
                .map(docTypeMapper::toDocTypeDto)
                .toList();

        attachConfigCounts(content);

        log.info(
                "Tìm kiếm loại chứng từ thành công, totalElements={}",
                result.getTotalElements()
        );

        return PageableResponse.<DocTypeDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocTypeDto> listDocTypesLite() {
        log.info("Lấy danh sách biểu mẫu gọn (lite) — không kèm configCount");
        return repo.findAll(Sort.by(Sort.Order.desc(CREATED_AT)))
                .stream()
                .map(docTypeMapper::toDocTypeDto)
                .toList();
    }

    // =========================================================
    // CREATE
    // =========================================================

    @Override
    public DocTypeDto addNewDocType(DocTypeDto dto) {

        log.info(
                "Bắt đầu tạo loại chứng từ, code={}",
                dto != null ? dto.getCode() : null
        );

        if (dto == null) {
            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.validation.required"
                    )
            );
        }

        normalizeDto(dto);

        validateCommon(dto);

        boolean exists = DataScopeContext.runUnscoped(
                () -> repo.existsByCode(dto.getCode())
        );

        if (exists) {
            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.validation.code.duplicate",
                            dto.getCode()
                    )
            );
        }

        DocType entity = docTypeMapper.toDocTypeEntity(dto);

        entity.setDocTypeId(null);
        entity.setDocGroup(resolveDocGroup(dto.getDocGroup()));

        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }

        entity.setCreatedAt(LocalDateTime.now(APPLICATION_ZONE));
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(APPLICATION_ZONE));
        entity.setUpdatedBy(CoreUtils.getUsername());

        DocType saved = repo.save(entity);

        syncFullConfig(
                saved.getDocTypeId(),
                dto
        );

        // Request không mang cấu hình (màn Danh mục chứng từ chỉ khai thông tin chung) → cấu hình mặc định (§4).
        seedDefaultConfig(saved.getDocTypeId(), dto.getSections() == null, dto.getListCols() == null);

        log.info(
                "Tạo loại chứng từ thành công, id={}, code={}",
                saved.getDocTypeId(),
                saved.getCode()
        );

        DocTypeDto result = docTypeMapper.toDocTypeDto(saved);
        loadFullConfig(result, saved.getDocTypeId());
        evictCache();
        return result;
    }

    // =========================================================
    // UPDATE
    // =========================================================

    @Override
    public DocTypeDto updateDocType(DocTypeDto dto) {

        if (dto == null || dto.getDocTypeId() == null) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.validation.id.required"
                    )
            );
        }

        DocType existing = repo.findByIdForConfigUpdate(dto.getDocTypeId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(
                                DOC_TYPE_NOT_FOUND_MESSAGE_KEY,
                                dto.getDocTypeId()
                        )
                ));

        /*
         * Chụp cột cấu hình request THỰC SỰ mang theo TRƯỚC normalizeDto: normalizeDto điền mặc định
         * (NONE/APPROVED/DOCX/PDF) cho cột trống nên sau đó không còn phân biệt được "không gửi" với
         * "gửi đúng giá trị mặc định". Request chỉ sửa thông tin chung (màn Danh mục chứng từ, ngừng
         * hiệu lực) không được xoá hành vi kho/duyệt và mẫu in của chứng từ.
         */
        ConfigColumns carried = ConfigColumns.carriedBy(dto);

        normalizeDto(dto);

        if (ValidationUtils.isNullOrEmpty(dto.getName())) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_NAME_REQUIRED
                    )
            );
        }

        if (ValidationUtils.isNullOrEmpty(dto.getNumberingRule())) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_NUMBERING_RULE_REQUIRED
                    )
            );
        }

        if (!STOCK_EFFECTS.contains(dto.getStockEffect())) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_STOCK_EFFECT_INVALID,
                            dto.getStockEffect()
                    )
            );
        }

        existing.setName(dto.getName());

        /*
         * NGUYÊN TẮC SINH SỐ
         */
        existing.setNumberingRule(dto.getNumberingRule());

        // null = request không mang mô tả (vd ngừng hiệu lực) → giữ nguyên; "" = chủ động xoá.
        if (dto.getDescription() != null) {
            existing.setDescription(dto.getDescription());
        }

        // Cùng quy ước với mô tả: null = không mang → giữ nguyên; "" = chủ động bỏ nhóm.
        if (dto.getDocGroup() != null) {
            existing.setDocGroup(resolveDocGroup(dto.getDocGroup()));
        }

        existing.setStatus(dto.getStatus());

        carried.applyTo(existing, dto);

        existing.setUpdatedAt(
                LocalDateTime.now(APPLICATION_ZONE)
        );

        existing.setUpdatedBy(
                CoreUtils.getUsername()
        );

        DocType updated =
                repo.save(existing);

        syncFullConfig(
                updated.getDocTypeId(),
                dto
        );

        DocTypeDto result = docTypeMapper.toDocTypeDto(updated);
        loadFullConfig(result, updated.getDocTypeId());
        evictCache();
        return result;
    }

    // =========================================================
    // SOFT DELETE
    // =========================================================

    @Override
    public void deleteDocType(Long id) {

        log.info(
                "Bắt đầu xóa mềm loại chứng từ, id={}",
                id
        );

        DocType existing = repo.findByIdForConfigUpdate(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(
                                DOC_TYPE_NOT_FOUND_MESSAGE_KEY,
                                id
                        )
                ));

        existing.setStatus(0);

        existing.setUpdatedAt(
                LocalDateTime.now(APPLICATION_ZONE)
        );

        existing.setUpdatedBy(
                CoreUtils.getUsername()
        );

        repo.save(existing);
        evictCache();

        log.info(
                "Xóa mềm loại chứng từ thành công, id={}",
                id
        );
    }

    // =========================================================
    // UPDATE CONFIG — màn Hệ thống › Cấu hình chứng từ
    // =========================================================

    /**
     * Lưu PHẦN CẤU HÌNH của một chứng từ đã có: hành vi kho/duyệt, mẫu in và 7 danh sách con.
     *
     * <p>Thông tin chung (Mã · Tên · Nguyên tắc sinh số · Mô tả · Trạng thái) chỉ đọc ở màn này
     * (cau-hinh-chung-tu.md §4.1, §5): request mang giá trị khác với DB là bị chặn, request không
     * mang thì bỏ qua. Cột cấu hình ở đây được ghi ĐỦ — không như {@link #updateDocType}, chỗ
     * "không gửi" nghĩa là giữ nguyên.
     */
    @Override
    public DocTypeDto updateDocTypeConfig(DocTypeDto dto) {

        if (dto == null || dto.getDocTypeId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.validation.id.required"));
        }

        DocType existing = repo.findByIdForConfigUpdate(dto.getDocTypeId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(DOC_TYPE_NOT_FOUND_MESSAGE_KEY, dto.getDocTypeId())));

        requireActive(existing);
        assertGeneralInfoUnchanged(existing, dto);

        normalizeDto(dto);

        if (!STOCK_EFFECTS.contains(dto.getStockEffect())) {
            throw new ValidationException(
                    messageHelper.getMessage(DOC_TYPE_VALIDATION_STOCK_EFFECT_INVALID, dto.getStockEffect()));
        }

        existing.setStockEffect(dto.getStockEffect());
        existing.setStockPostOn(dto.getStockPostOn());
        existing.setRequireApproval(Integer.valueOf(1).equals(dto.getRequireApproval()) ? 1 : 0);
        existing.setExtSignEndpoint(validExtSignEndpoint(dto.getExtSignEndpoint()));
        existing.setTemplatePath(dto.getTemplatePath());
        existing.setTemplateEngine(dto.getTemplateEngine());
        existing.setOutputFormat(dto.getOutputFormat());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());

        DocType updated = repo.save(existing);

        syncFullConfig(updated.getDocTypeId(), dto);

        log.info("Lưu cấu hình chứng từ thành công, id={}, code={}", updated.getDocTypeId(), updated.getCode());

        DocTypeDto result = docTypeMapper.toDocTypeDto(updated);
        loadFullConfig(result, updated.getDocTypeId());
        evictCache();
        return result;
    }

    /**
     * Cấu hình mặc định của chứng từ mới tạo (cau-hinh-chung-tu.md §4): 1 khối `BASIS` + 4 cột danh sách.
     * Các phần khác (trường, lưới, luật, lấy dữ liệu ngoài, mẫu in) để trống cho người cấu hình khai.
     */
    private void seedDefaultConfig(Long docTypeId, boolean sections, boolean listCols) {
        if (sections) {
            docTypeSectionSync.seedDefault(docTypeId);
        }
        if (listCols) {
            docTypeListColSync.seedDefaults(docTypeId);
        }
    }

    /** Chứng từ Hết hiệu lực chỉ được Xem — chặn cả khi client không ẩn nút. */
    private void requireActive(DocType docType) {
        if (!Integer.valueOf(1).equals(docType.getStatus())) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.config.validation.inactive", docType.getCode()));
        }
    }

    private void assertGeneralInfoUnchanged(DocType existing, DocTypeDto dto) {
        assertUnchanged("code", existing.getCode(), dto.getCode(), true);
        assertUnchanged("name", existing.getName(), dto.getName(), false);
        assertUnchanged("numberingRule", existing.getNumberingRule(), dto.getNumberingRule(), false);
        assertUnchanged("description", existing.getDescription(), dto.getDescription(), false);
        assertUnchanged("docGroup", existing.getDocGroup(), dto.getDocGroup(), true);
        if (dto.getStatus() != null && !dto.getStatus().equals(existing.getStatus())) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.config.validation.generalInfoReadonly", "status"));
        }
    }

    /** {@code sent == null} = request không mang cột này → bỏ qua; có mang thì phải bằng giá trị đang lưu. */
    private void assertUnchanged(String column, String current, String sent, boolean ignoreCase) {
        if (sent == null) {
            return;
        }
        String left = blankToNull(current);
        String right = blankToNull(sent);
        boolean same = ignoreCase
                ? Objects.equals(upperOrNull(left), upperOrNull(right))
                : Objects.equals(left, right);
        if (!same) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.config.validation.generalInfoReadonly", column));
        }
    }

    /**
     * Chuẩn hoá + kiểm mã nhóm chứng từ: rỗng → null (không thuộc tab nào); có giá trị thì phải là
     * mã đang có trong AP_DOMAIN TYPE=DOC_GROUP — tham chiếu mềm, DB không chặn giá trị lạ.
     */
    private String resolveDocGroup(String docGroup) {
        String code = upperOrNull(blankToNull(docGroup));
        if (code != null && !apDomainRepository.existsByTypeAndCode(DOC_GROUP_DOMAIN, code)) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.validation.docGroup.invalid", code));
        }
        return code;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Ô "Ký qua QLVB" (tab Hành vi, hanx 12/10): rỗng = ký trong hệ thống; có giá trị phải là điểm kết nối đang hoạt động
     * loại {@code EXTERNAL_SEND} — sai mã thì Gửi duyệt mới lỗi, chặn ngay lúc lưu cấu hình.
     */
    private String validExtSignEndpoint(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String trimmed = code.trim();
        boolean ok = endpointRepository.findByCodeAndActive(trimmed, 1)
                .map(e -> EndpointConfigConstants.TYPE_EXTERNAL_SEND.equals(e.getEndpointType()))
                .orElse(false);
        if (!ok) {
            throw new ValidationException(messageHelper.getMessage("docType.validation.extSignEndpoint.invalid", trimmed));
        }
        return trimmed;
    }

    private static String upperOrNull(String value) {
        return value == null ? null : value.toUpperCase();
    }

    /**
     * Cột cấu hình (hành vi kho/duyệt + mẫu in) mà một request cập nhật thông tin chung THỰC SỰ mang
     * theo; {@code null} = không gửi. Dựng từ DTO trước {@code normalizeDto}.
     */
    private record ConfigColumns(String stockEffect, String stockPostOn, Integer requireApproval,
                                 String templatePath, String templateEngine, String outputFormat) {

        static ConfigColumns carriedBy(DocTypeDto dto) {
            return new ConfigColumns(
                    blankToNull(dto.getStockEffect()),
                    blankToNull(dto.getStockPostOn()),
                    dto.getRequireApproval(),
                    blankToNull(dto.getTemplatePath()),
                    blankToNull(dto.getTemplateEngine()),
                    blankToNull(dto.getOutputFormat()));
        }

        /** Chỉ ghi cột request có mang; giá trị lấy từ {@code normalized} (đã chuẩn hoá). */
        void applyTo(DocType target, DocTypeDto normalized) {
            if (stockEffect != null) {
                target.setStockEffect(normalized.getStockEffect());
            }
            if (stockPostOn != null) {
                target.setStockPostOn(normalized.getStockPostOn());
            }
            if (requireApproval != null) {
                target.setRequireApproval(Integer.valueOf(1).equals(requireApproval) ? 1 : 0);
            }
            if (templatePath != null) {
                target.setTemplatePath(normalized.getTemplatePath());
            }
            if (templateEngine != null) {
                target.setTemplateEngine(normalized.getTemplateEngine());
            }
            if (outputFormat != null) {
                target.setOutputFormat(normalized.getOutputFormat());
            }
        }
    }

    // =========================================================
    // COPY CONFIG — nhân bản cấu hình sang chứng từ ĐÃ CÓ
    // =========================================================

    /**
     * Chứng từ đích của popup Nhân bản cấu hình: Hiệu lực, KHÁC chứng từ gốc và CHƯA có cấu hình
     * (cau-hinh-chung-tu.md §3.3). Dùng đúng {@link #hasConfig} mà {@link #copyDocTypeConfig} kiểm lại
     * lúc ghi, để danh sách và API không lệch nhau.
     */
    @Override
    @Transactional(readOnly = true)
    public List<DocTypeDto> listCopyTargets(String sourceCode) {

        String source = normalizeCode(sourceCode);

        List<DocType> all = DataScopeContext.runUnscoped(
                () -> repo.findAll(Sort.by(Sort.Order.asc("code"))));

        return all.stream()
                .filter(t -> Integer.valueOf(1).equals(t.getStatus()))
                .filter(t -> !t.getCode().equalsIgnoreCase(source))
                .filter(t -> !hasConfig(t))
                .map(docTypeMapper::toDocTypeDto)
                .toList();
    }

    /**
     * Sao chép PHẦN CẤU HÌNH của {@code sourceCode} sang {@code targetCode} — KHÔNG tạo {@code DOC_TYPE}
     * mới, KHÔNG đụng thông tin chung của đích, KHÔNG ghi đè (đích đã có cấu hình thì chặn).
     * Sau đó hai bên độc lập: sửa bên này không ảnh hưởng bên kia.
     */
    @Override
    public DocTypeDto copyDocTypeConfig(String sourceCode, String targetCode) {

        String sourceKey = normalizeCode(sourceCode);
        String targetKey = normalizeCode(targetCode);

        if (ValidationUtils.isNullOrEmpty(sourceKey) || ValidationUtils.isNullOrEmpty(targetKey)) {
            throw new ValidationException(
                    messageHelper.getMessage(CODE_REQUIRED));
        }

        if (sourceKey.equalsIgnoreCase(targetKey)) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.copyConfig.validation.sameDocType"));
        }

        // Cùng thứ tự khoá cho A→B và B→A. Giữ khoá tới khi đã ghi hết cấu hình con.
        DocType first = findByCodeForConfigUpdate(sourceKey.compareTo(targetKey) < 0 ? sourceKey : targetKey);
        DocType second = findByCodeForConfigUpdate(sourceKey.compareTo(targetKey) < 0 ? targetKey : sourceKey);
        DocType source = sourceKey.equalsIgnoreCase(first.getCode()) ? first : second;
        DocType target = targetKey.equalsIgnoreCase(first.getCode()) ? first : second;

        requireActive(source);
        requireActive(target);

        // Kiểm lại ở backend: hai người cùng nhân bản vào một đích thì người sau bị chặn.
        if (hasConfig(target)) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.copyConfig.validation.targetConfigured", target.getCode()));
        }

        DocTypeDto sourceConfig = new DocTypeDto();
        loadFullConfig(sourceConfig, source.getDocTypeId());

        target.setStockEffect(source.getStockEffect());
        target.setStockPostOn(source.getStockPostOn());
        target.setRequireApproval(source.getRequireApproval());
        target.setExtSignEndpoint(source.getExtSignEndpoint());
        target.setTemplatePath(source.getTemplatePath());
        target.setTemplateEngine(source.getTemplateEngine());
        target.setOutputFormat(source.getOutputFormat());
        target.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        target.setUpdatedBy(CoreUtils.getUsername());

        DocType saved = repo.save(target);

        syncFullConfig(saved.getDocTypeId(), sourceConfig, false,
                docTypeFieldSync.loadAllWithParams(source.getDocTypeId()));

        log.info("Nhân bản cấu hình chứng từ thành công, nguồn={}, đích={}", source.getCode(), saved.getCode());

        DocTypeDto result = docTypeMapper.toDocTypeDto(saved);
        loadFullConfig(result, saved.getDocTypeId());
        evictCache();
        return result;
    }

    private DocType findByCodeForConfigUpdate(String code) {
        DocType found = DataScopeContext.runUnscoped(() -> repo.findByCodeForConfigUpdate(code).orElse(null));
        if (found == null) {
            throw new ValidationException(messageHelper.getMessage("docType.notFound.byCode", code));
        }
        return found;
    }

    /**
     * "Đã có cấu hình" = người dùng đã khai gì đó vượt cấu hình mặc định (§4): hành vi khác mặc định, đã
     * gắn mẫu in, có trường/lưới/luật/lấy dữ liệu ngoài/ánh xạ mẫu in, hoặc khối/cột danh sách ngoài bộ
     * mặc định ({@code BASIS} và 4 cột tối thiểu). DB chưa có cờ "đã Lưu cấu hình" nên đây là suy từ nội dung.
     */
    private boolean hasConfig(DocType docType) {

        if (!hasDefaultBehaviour(docType)) {
            return true;
        }

        DocTypeDto config = new DocTypeDto();
        loadFullConfig(config, docType.getDocTypeId());

        return !CollectionUtils.isEmpty(config.getFields())
                || !CollectionUtils.isEmpty(config.getGrids())
                || !CollectionUtils.isEmpty(config.getRules())
                || !CollectionUtils.isEmpty(config.getLookups())
                || !CollectionUtils.isEmpty(config.getTemplateFields())
                || !onlyDefaultSections(config.getSections())
                || !onlyDefaultListCols(config.getListCols());
    }

    private boolean hasDefaultBehaviour(DocType t) {
        return blankToNull(t.getTemplatePath()) == null
                && blankToNull(t.getExtSignEndpoint()) == null
                && isDefaultOrNull(t.getStockEffect(), "NONE")
                && isDefaultOrNull(t.getStockPostOn(), APPROVED_STATUS)
                && (t.getRequireApproval() == null || t.getRequireApproval() == 0)
                && isDefaultOrNull(t.getTemplateEngine(), "DOCX")
                && isDefaultOrNull(t.getOutputFormat(), "PDF");
    }

    private static boolean isDefaultOrNull(String value, String defaultValue) {
        return blankToNull(value) == null || defaultValue.equalsIgnoreCase(value.trim());
    }

    private static boolean onlyDefaultSections(List<DocTypeSectionDto> sections) {
        if (sections == null || sections.isEmpty()) return true;
        if (sections.size() != 1) return false;
        DocTypeSectionDto s = sections.getFirst();
        return "BASIS".equals(s.getSectionCode()) && "FIELDS".equals(s.getKind())
                && "Căn cứ và đối tượng nhập".equals(s.getName()) && blankToNull(s.getGridKey()) == null
                && Objects.equals(s.getColCount(), 2) && Objects.equals(s.getCollapsible(), 0)
                && Objects.equals(s.getDefaultOpen(), 1) && blankToNull(s.getVisibleWhen()) == null
                && Objects.equals(s.getStatus(), 1);
    }

    private static boolean onlyDefaultListCols(List<DocTypeListColDto> listCols) {
        if (listCols == null || listCols.isEmpty()) return true;
        if (listCols.size() != DocTypeListColSync.DEFAULT_COLUMNS.size()) return false;
        for (int i = 0; i < listCols.size(); i++) {
            DocTypeListColDto c = listCols.get(i);
            DocTypeListColDto d = DocTypeListColSync.DEFAULT_COLUMNS.get(i);
            if (!Objects.equals(c.getFieldKey(), d.getFieldKey()) || !Objects.equals(c.getLabel(), d.getLabel())
                    || !Objects.equals(c.getWidthPx(), d.getWidthPx()) || !Objects.equals(c.getIsDefault(), d.getIsDefault())
                    || !Objects.equals(c.getInAdvFilter(), d.getInAdvFilter()) || !Objects.equals(c.getFilterOp(), d.getFilterOp())
                    || !Objects.equals(blankToNull(c.getClickAction()), d.getClickAction())
                    || blankToNull(c.getClickTarget()) != null || c.getFilterSortOrder() != null
                    || blankToNull(c.getFilterLabel()) != null || Integer.valueOf(1).equals(c.getInQuickSearch())
                    || Integer.valueOf(0).equals(c.getIsSortable()) || Integer.valueOf(0).equals(c.getStatus())
                    || c.getSortOrder() != null && c.getSortOrder() != i + 1) return false;
        }
        return true;
    }

    // =========================================================
    // CONFIG
    // =========================================================

    private void loadFullConfig(
            DocTypeDto dto,
            Long docTypeId) {

        dto.setSections(
                docTypeSectionSync.load(
                        docTypeId
                )
        );

        DocTypeFieldSync.FieldsWithParams fieldsWithParams = docTypeFieldSync.loadAllWithParams(docTypeId);
        List<DocTypeField> allFields = fieldsWithParams.allFields();

        List<DocTypeGridDto> grids = docTypeGridSync.load(docTypeId);
        Map<String, List<String>> colsByGridKey = docTypeFieldSync.loadGridColsByGridKey(allFields);
        Map<String, Map<String, String>> leadRowFromByGridKey = docTypeFieldSync.loadGridColLeadRowFrom(allFields);
        grids.forEach(g -> {
            g.setCols(colsByGridKey.getOrDefault(g.getGridKey(), List.of()));
            g.setColLeadRowFrom(leadRowFromByGridKey.getOrDefault(g.getGridKey(), Map.of()));
        });
        dto.setGrids(grids);

        dto.setFields(docTypeFieldSync.loadHeaderFields(allFields, fieldsWithParams.paramsByFieldId()));
        dto.setRules(docFieldRuleSync.load(allFields));

        dto.setLookups(
                docTypeLookupSync.load(
                        docTypeId
                )
        );

        dto.setTemplateFields(
                docTemplateFieldSync.load(
                        docTypeId
                )
        );

        dto.setListCols(
                docTypeListColSync.load(
                        docTypeId
                )
        );
    }

    private void syncFullConfig(
            Long docTypeId,
            DocTypeDto dto) {

        syncFullConfig(docTypeId, dto, true);
    }

    /**
     * @param validateReferences {@code false} khi chép nguyên cấu hình đã lưu của chứng từ khác (nhân bản):
     *                           nó đã qua kiểm tra lúc được lưu, nay chỉ sao chép — lỗi dữ liệu cũ của
     *                           chứng từ gốc không nên chặn người dùng nhân bản.
     */
    private void syncFullConfig(
            Long docTypeId,
            DocTypeDto dto,
            boolean validateReferences) {
        syncFullConfig(docTypeId, dto, validateReferences, null);
    }

    private void syncFullConfig(Long docTypeId, DocTypeDto dto, boolean validateReferences,
            DocTypeFieldSync.FieldsWithParams copySource) {

        DocTypeGridSync.normalizeGridSections(dto.getSections(), dto.getGrids());

        if (validateReferences) {
            configValidator.validate(dto);
        }

        docTypeSectionSync.replace(
                docTypeId,
                dto.getSections()
        );

        Map<String, String> sectionCodeByGridKey =
                buildSectionCodeByGridKey(
                        dto.getGrids()
                );

        docTypeGridSync.replace(
                docTypeId,
                dto.getGrids()
        );

        List<Long> oldFieldIds =
                docTypeFieldSync.findExistingFieldIds(
                        docTypeId
                );

        docFieldRuleSync.deleteForFieldIds(
                oldFieldIds
        );

        Map<String, Long> fieldIdMap = copySource == null
                ? docTypeFieldSync.replace(docTypeId, dto.getFields(), dto.getGrids(), sectionCodeByGridKey)
                : docTypeFieldSync.replace(docTypeId, dto.getFields(), dto.getGrids(), sectionCodeByGridKey, copySource);

        docFieldRuleSync.insert(
                dto.getRules(),
                fieldIdMap
        );

        docTypeLookupSync.replace(
                docTypeId,
                dto.getLookups()
        );

        docTemplateFieldSync.replace(
                docTypeId,
                dto.getTemplateFields()
        );

        docTypeListColSync.replace(
                docTypeId,
                dto.getListCols()
        );
    }

    /** Khối của từng lưới (khoá = GRID_KEY đã trim) để cột lưới mang cùng SECTION_CODE với lưới. */
    private Map<String, String> buildSectionCodeByGridKey(List<DocTypeGridDto> grids) {
        if (grids == null) {
            return Map.of();
        }
        return grids.stream()
                .filter(g -> g != null && !ValidationUtils.isNullOrEmpty(g.getGridKey())
                        && !ValidationUtils.isNullOrEmpty(g.getSectionCode()))
                .collect(Collectors.toMap(g -> g.getGridKey().trim(), g -> g.getSectionCode().trim(), (a, b) -> a));
    }

    // =========================================================
    // CONFIG COUNT
    // =========================================================

    private void attachConfigCounts(
            List<DocTypeDto> dtos) {

        if (dtos.isEmpty()) {
            return;
        }

        List<Long> ids =
                dtos.stream()
                        .map(DocTypeDto::getDocTypeId)
                        .toList();

        Map<Long, Long> sectionCounts =
                toCountMap(
                        docTypeSectionRepository
                                .countGroupByDocTypeId(ids)
                );

        Map<Long, Long> fieldCounts =
                toCountMap(
                        docTypeFieldRepository
                                .countHeaderFieldsGroupByDocTypeId(
                                        ids
                                )
                );

        Map<Long, Long> gridCounts =
                toCountMap(
                        docTypeGridRepository
                                .countGroupByDocTypeId(ids)
                );

        Map<Long, Long> templateCounts =
                toCountMap(
                        docTemplateFieldRepository
                                .countGroupByDocTypeId(ids)
                );

        Map<Long, Long> listColCounts =
                toCountMap(
                        docTypeListColRepository
                                .countGroupByDocTypeId(ids)
                );

        for (DocTypeDto dto : dtos) {

            Long id =
                    dto.getDocTypeId();

            dto.setConfigCount(
                    DocTypeConfigCountDto.builder()
                            .sectionCount(
                                    sectionCounts.getOrDefault(
                                            id,
                                            0L
                                    )
                            )
                            .fieldCount(
                                    fieldCounts.getOrDefault(
                                            id,
                                            0L
                                    )
                            )
                            .gridCount(
                                    gridCounts.getOrDefault(
                                            id,
                                            0L
                                    )
                            )
                            .templateFieldCount(
                                    templateCounts.getOrDefault(
                                            id,
                                            0L
                                    )
                            )
                            .listColCount(
                                    listColCounts.getOrDefault(
                                            id,
                                            0L
                                    )
                            )
                            .missingTemplate(
                                    ValidationUtils.isNullOrEmpty(
                                            dto.getTemplatePath()
                                    )
                            )
                            .build()
            );
        }
    }

    private Map<Long, Long> toCountMap(
            List<Object[]> rows) {

        Map<Long, Long> map =
                new HashMap<>();

        for (Object[] row : rows) {

            map.put(
                    (Long) row[0],
                    (Long) row[1]
            );
        }

        return map;
    }

    // =========================================================
    // IMPORT EXCEL
    // =========================================================

    @Override
    public List<DocTypeDto> importExcel(MultipartFile file) {
        log.info("Bắt đầu import Excel loại chứng từ");
        validateImportFile(file);

        String currentUsername = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(APPLICATION_ZONE);
        List<DocType> toSave;

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            toSave = readImportWorkbook(workbook, now, currentUsername);
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi parse Excel loại chứng từ", e);
            throw new ValidationException(
                    messageHelper.getMessage(DOC_TYPE_VALIDATION_FILE_INVALID_FORMAT)
            );
        }

        List<DocType> saved = saveImportedDocTypes(toSave);

        evictCache();
        log.info("Import Excel loại chứng từ thành công - số lượng: {}", saved.size());

        return docTypeMapper.toDocTypeDtos(saved);
    }

    /** Đọc sheet đầu tiên: kiểm tra cột rồi dữ liệu; có lỗi ở bất kỳ dòng nào → ném, không ghi gì. */
    private List<DocType> readImportWorkbook(
            Workbook workbook,
            LocalDateTime now,
            String currentUsername) {

        if (workbook.getNumberOfSheets() == 0) {
            throw new ValidationException("File không có dữ liệu");
        }

        Sheet sheet = workbook.getSheetAt(0);
        DataFormatter formatter = new DataFormatter();

        int[] cols = resolveImportColumns(sheet, formatter);

        Map<String, String> tokenByCode = loadNumberingTokens();

        List<DocType> result = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Map<String, Integer> codeRows = new HashMap<>();

        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null || isEmptyRow(row, formatter)) {
                continue;
            }

            List<String> rowErrors = new ArrayList<>();
            DocType entity = parseImportRow(row, rowIndex, cols,
                    new ImportRowContext(formatter, tokenByCode, codeRows, rowErrors, now, currentUsername));
            if (rowErrors.isEmpty()) {
                result.add(entity);
            } else {
                errors.add("Dòng " + (rowIndex + 1) + ": " + String.join("; ", rowErrors));
            }
        }

        requireImportData(result, errors);
        return result;
    }

    /** Mã thành phần sinh số (AP_DOMAIN NUMBERING_RULE, viết thường) → token dùng trong quy tắc sinh số. */
    private Map<String, String> loadNumberingTokens() {
        Map<String, String> tokenByCode = new HashMap<>();
        for (ApDomain d : apDomainRepository.findByTypeActive(NUMBERING_RULE_DOMAIN)) {
            tokenByCode.put(d.getCode().trim().toLowerCase(), numberingToken(d));
        }
        // Mã chữ hoa cũ (MA_CHUNG_TU, CHI_CUC…) bị tắt sau khi bật bộ mã theo sheet BA nhưng cùng VALUE (token) với mã mới:
        // file mẫu cũ vẫn nhập được. Chỉ nhận dòng đã tắt có token trùng một dòng đang hiệu lực (không mở lại mã bị tắt thật).
        Set<String> activeTokens = new HashSet<>(tokenByCode.values());
        for (ApDomain d : apDomainRepository.findByTypeAndStatusOrderByCodeAsc(NUMBERING_RULE_DOMAIN, 0)) {
            if (d.getCode() != null && activeTokens.contains(numberingToken(d))) {
                tokenByCode.putIfAbsent(d.getCode().trim().toLowerCase(), numberingToken(d));
            }
        }
        return tokenByCode;
    }

    private static String numberingToken(ApDomain d) {
        return ValidationUtils.isNullOrEmpty(d.getValue()) ? "{" + d.getCode() + "}" : d.getValue().trim();
    }

    private static void requireImportData(List<DocType> result, List<String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(
                    "Dữ liệu trong file không hợp lệ\n- " + String.join("\n- ", errors)
            );
        }
        if (result.isEmpty()) {
            throw new ValidationException("File không có dữ liệu");
        }
    }

    /** Map tên cột (bỏ dấu *) → chỉ số cột: [mã, tên, mã thành phần, mô tả (-1 nếu không có)]. */
    private int[] resolveImportColumns(Sheet sheet, DataFormatter formatter) {
        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            throw new ValidationException("File không có dữ liệu");
        }

        int[] cols = {-1, -1, -1, -1};
        List<String> invalid = new ArrayList<>();
        int last = Math.max(headerRow.getLastCellNum(), 0);

        for (int i = 0; i < last; i++) {
            String raw = getCellValue(headerRow, i, formatter);
            if (ValidationUtils.isNullOrEmpty(raw)) {
                continue;
            }
            int idx = importHeaderIndex(raw);
            if (idx < 0 || cols[idx] >= 0) {
                invalid.add(raw);
            } else {
                cols[idx] = i;
            }
        }

        requireValidImportColumns(cols, invalid);
        return cols;
    }

    /** @return chỉ số trong {@code IMPORT_HEADERS} của tiêu đề (bỏ dấu *), hoặc -1 nếu không nhận ra. */
    private static int importHeaderIndex(String raw) {
        String name = raw.replace("(*)", "").replace("*", "").trim();
        for (int k = 0; k < IMPORT_HEADERS.length; k++) {
            if (IMPORT_HEADERS[k].equalsIgnoreCase(name)) {
                return k;
            }
        }
        return -1;
    }

    private static void requireValidImportColumns(int[] cols, List<String> invalid) {
        List<String> missing = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            if (cols[k] < 0) {
                missing.add(IMPORT_HEADERS[k]);
            }
        }

        List<String> errors = new ArrayList<>();
        if (!missing.isEmpty()) {
            errors.add("Thiếu cột bắt buộc: " + String.join(", ", missing));
        }
        if (!invalid.isEmpty()) {
            errors.add("Cột không hợp lệ: " + String.join(", ", invalid));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(
                    "File chưa đúng định dạng\n- " + String.join("\n- ", errors)
            );
        }
    }

    /** Ngữ cảnh dùng chung khi đọc từng dòng import (gom lại để method không quá 7 tham số). */
    private record ImportRowContext(
            DataFormatter formatter,
            Map<String, String> tokenByCode,
            Map<String, Integer> codeRows,
            List<String> errors,
            LocalDateTime now,
            String currentUsername) {
    }

    private DocType parseImportRow(Row row, int rowIndex, int[] cols, ImportRowContext ctx) {
        DataFormatter formatter = ctx.formatter();
        List<String> errors = ctx.errors();

        String code = normalizeCode(normalizeText(getCellValue(row, cols[0], formatter)));
        String name = normalizeText(getCellValue(row, cols[1], formatter));
        String componentsRaw = normalizeText(getCellValue(row, cols[2], formatter));
        String description = cols[3] >= 0
                ? normalizeText(getCellValue(row, cols[3], formatter)) : null;

        if (rowIndex == 1 && TEMPLATE_HINTS[0].equals(getCellValue(row, cols[0], formatter))) {
            errors.add("đây là dòng hướng dẫn của file mẫu, hãy xóa trước khi nhập dữ liệu thật");
            return null;
        }

        validateImportCode(code, rowIndex, ctx);
        validateImportName(name, errors);
        String numberingRule = buildImportNumberingRule(componentsRaw, ctx);
        if (description != null && description.length() > 500) {
            errors.add("Mô tả quá 500 ký tự");
        }

        if (!errors.isEmpty()) {
            return null;
        }

        return DocType.builder()
                .code(code)
                .name(name)
                .numberingRule(numberingRule)
                .description(ValidationUtils.isNullOrEmpty(description) ? null : description)
                .status(1)
                .stockEffect("NONE")
                .stockPostOn(APPROVED_STATUS)
                .requireApproval(0)
                .templateEngine("DOCX")
                .outputFormat("PDF")
                .updatedAt(ctx.now())
                .updatedBy(ctx.currentUsername())
                .createdAt(ctx.now())
                .createdBy(ctx.currentUsername())
                .build();
    }

    private void validateImportCode(String code, int rowIndex, ImportRowContext ctx) {
        List<String> errors = ctx.errors();
        if (ValidationUtils.isNullOrEmpty(code)) {
            errors.add("thiếu Mã chứng từ");
            return;
        }
        if (code.length() > 50) {
            errors.add("Mã chứng từ quá 50 ký tự");
        }
        Integer firstRow = ctx.codeRows().putIfAbsent(code, rowIndex + 1);
        if (firstRow != null) {
            errors.add("Mã chứng từ \"" + code + "\" trùng dòng " + firstRow + " trong file");
        } else if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCode(code)))) {
            // Trùng bản ghi đã có → báo lỗi, không ghi đè.
            errors.add(messageHelper.getMessage("docType.validation.code.duplicate", code));
        }
    }

    private static void validateImportName(String name, List<String> errors) {
        if (ValidationUtils.isNullOrEmpty(name)) {
            errors.add("thiếu Tên chứng từ");
        } else if (name.length() > 100) {
            errors.add("Tên chứng từ quá 100 ký tự");
        }
    }

    /** Ghép token các thành phần sinh số; null (kèm lỗi) nếu để trống. Mã không có trong NUMBERING_RULE ghi lỗi. */
    private String buildImportNumberingRule(String componentsRaw, ImportRowContext ctx) {
        if (ValidationUtils.isNullOrEmpty(componentsRaw)) {
            ctx.errors().add("thiếu Mã thành phần sinh số");
            return null;
        }
        List<String> tokens = new ArrayList<>();
        for (String part : componentsRaw.split(",")) {
            String c = part.trim();
            if (c.isEmpty()) {
                continue;
            }
            String token = ctx.tokenByCode().get(c.toLowerCase());
            if (token == null) {
                ctx.errors().add("Mã thành phần \"" + c + "\" không có trong NUMBERING_RULE "
                        + "(sheet " + TEMPLATE_TOKEN_SHEET + ")");
            } else {
                tokens.add(token);
            }
        }
        return String.join("/", tokens);
    }

    private List<DocType> saveImportedDocTypes(List<DocType> importedItems) {

        for (DocType imported : importedItems) {
            log.info("Thêm mới chứng từ khi import Excel, code={}", imported.getCode());
        }
        return repo.saveAll(importedItems);
    }





    // =========================================================
    // EXPORT EXCEL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public byte[] exportToExcel(
            SearchRequest<DocTypeFilterRequest> request) {

        log.info(
                "Bắt đầu export Excel loại chứng từ"
        );

        try {

            if (request == null) {
                request =
                        new SearchRequest<>();
            }

            DocTypeFilterRequest filter =
                    request.getFilter() != null
                            ? request.getFilter()
                            : new DocTypeFilterRequest();

            Specification<DocType> specification =
                    DocTypeSpecification.hasCode(
                                    filter.getCode()
                            )
                            .and(
                                    DocTypeSpecification.hasName(
                                            filter.getName()
                                    )
                            )
                            .and(
                                    DocTypeSpecification.hasStatus(
                                            filter.getStatus()
                                    )
                            )
                            .and(
                                    DocTypeSpecification.hasStockEffect(
                                            filter.getStockEffect()
                                    )
                            )
                            .and(
                                    DocTypeSpecification.hasDocGroup(
                                            filter.getDocGroup()
                                    )
                            )
                            .and(
                                    DocTypeSpecification.hasKeyword(
                                            filter.getKeyword()
                                    )
                            );

            List<DocTypeDto> listData =
                    repo.findAll(
                                    specification,
                                    Sort.by(
                                            Sort.Order.desc(
                                                    CREATED_AT
                                            )
                                    )
                            )
                            .stream()
                            .map(
                                    docTypeMapper::toDocTypeDto
                            )
                            .toList();

            return buildExcel(
                    listData
            );

        } catch (ValidationException e) {

            throw e;

        } catch (Exception e) {

            log.error(
                    "Lỗi export Excel loại chứng từ",
                    e
            );

            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.message.exportFailed"
                    )
            );
        }
    }

    // =========================================================
    // DOWNLOAD TEMPLATE
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public byte[] downloadTemplate() {

        log.info(
                "Bắt đầu tạo file template loại chứng từ"
        );

        try {

            // Sheet "Chứng từ": dòng 1 tiêu đề + dòng 2 hướng dẫn; sheet tham chiếu thành phần sinh số.
            try (Workbook workbook = new XSSFWorkbook()) {
                Sheet sheet = workbook.createSheet(TEMPLATE_MAIN_SHEET);
                Row header = sheet.createRow(0);
                Row hint = sheet.createRow(1);
                for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                    header.createCell(i).setCellValue(TEMPLATE_HEADERS[i]);
                    hint.createCell(i).setCellValue(TEMPLATE_HINTS[i]);
                    sheet.setColumnWidth(i, TEMPLATE_COLUMN_WIDTH);
                }

                // Sheet tham chiếu: lấy từ Danh mục dùng chung (NUMBERING_RULE, Hiệu lực).
                Sheet tokens = workbook.createSheet(TEMPLATE_TOKEN_SHEET);
                Row tokenHeader = tokens.createRow(0);
                tokenHeader.createCell(0).setCellValue("Loại danh mục");
                tokenHeader.createCell(1).setCellValue("Mã");
                tokenHeader.createCell(2).setCellValue("Tên thành phần");
                int r = 1;
                for (ApDomain d : apDomainRepository.findByTypeActive(NUMBERING_RULE_DOMAIN)) {
                    Row row = tokens.createRow(r++);
                    row.createCell(0).setCellValue(NUMBERING_RULE_DOMAIN);
                    row.createCell(1).setCellValue(d.getCode());
                    row.createCell(2).setCellValue(safeString(d.getName()));
                }
                for (int i = 0; i < 3; i++) {
                    tokens.setColumnWidth(i, TEMPLATE_COLUMN_WIDTH);
                }

                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                workbook.write(out);
                return out.toByteArray();
            }

        } catch (Exception e) {

            log.error(
                    "Lỗi tạo template Excel loại chứng từ",
                    e
            );

            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.message.exportFailed"
                    )
            );
        }
    }

    // =========================================================
    // BUILD EXCEL
    // =========================================================

    private byte[] buildExcel(
            List<DocTypeDto> listData)
            throws Exception {

        try (
                Workbook workbook =
                        new XSSFWorkbook()
        ) {

            Sheet sheet =
                    workbook.createSheet(
                            "DocType"
                    );

            /*
             * =================================================
             * HEADER
             * =================================================
             */

            Row headerRow =
                    sheet.createRow(0);

            for (
                    int i = 0;
                    i < EXPORT_HEADERS.length;
                    i++
            ) {

                headerRow
                        .createCell(i)
                        .setCellValue(
                                EXPORT_HEADERS[i]
                        );
            }

            /*
             * =================================================
             * DATA
             * =================================================
             */

            int rowIndex = 1;

            for (DocTypeDto dto : listData) {

                Row row =
                        sheet.createRow(
                                rowIndex
                        );

                /*
                 * 0 - Mã chứng từ
                 */
                row.createCell(0)
                        .setCellValue(
                                safeString(
                                        dto.getCode()
                                )
                        );

                /*
                 * 1 - Tên chứng từ
                 */
                row.createCell(1)
                        .setCellValue(
                                safeString(
                                        dto.getName()
                                )
                        );

                /*
                 * 2 - NGUYÊN TẮC SINH SỐ
                 *
                 * Đây chính là phần bạn hỏi.
                 */
                row.createCell(2)
                        .setCellValue(
                                safeString(
                                        dto.getNumberingRule()
                                )
                        );

                /*
                 * 3 - Ngày cập nhật
                 */
                row.createCell(3)
                        .setCellValue(
                                dto.getUpdatedAt() != null
                                        ? dto.getUpdatedAt()
                                        .format(
                                                EXPORT_DATE_FORMAT
                                        )
                                        : ""
                        );

                /*
                 * 4 - Người cập nhật
                 */
                row.createCell(4)
                        .setCellValue(
                                safeString(
                                        dto.getUpdatedBy()
                                )
                        );

                /*
                 * 5 - Trạng thái
                 */
                row.createCell(5)
                        .setCellValue(
                                Integer.valueOf(1)
                                        .equals(
                                                dto.getStatus()
                                        )
                                        ? "Hiệu lực"
                                        : "Hết hiệu lực"
                        );

                rowIndex++;
            }

            /*
             * =================================================
             * AUTO SIZE
             * =================================================
             */

            for (
                    int i = 0;
                    i < EXPORT_HEADERS.length;
                    i++
            ) {

                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out =
                    new ByteArrayOutputStream();

            workbook.write(out);

            log.info(
                    "Tạo Excel thành công - số lượng: {}",
                    listData.size()
            );

            return out.toByteArray();
        }
    }

    // =========================================================
    // VALIDATION
    // =========================================================

    private void validateCommon(
            DocTypeDto dto) {

        if (
                ValidationUtils.isNullOrEmpty(
                        dto.getCode()
                )
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            CODE_REQUIRED
                    )
            );
        }

        if (
                ValidationUtils.isNullOrEmpty(
                        dto.getName()
                )
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_NAME_REQUIRED
                    )
            );
        }

        /*
         * NGUYÊN TẮC SINH SỐ
         */
        if (
                ValidationUtils.isNullOrEmpty(
                        dto.getNumberingRule()
                )
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_NUMBERING_RULE_REQUIRED
                    )
            );
        }

        if (
                !STOCK_EFFECTS.contains(
                        dto.getStockEffect()
                )
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_STOCK_EFFECT_INVALID,
                            dto.getStockEffect()
                    )
            );
        }
    }

    // =========================================================
    // NORMALIZE CODE
    // =========================================================


    private String normalizeCode(String code) {
        String normalized = code == null ? null : code.trim();

        // Kiểm tra null trực tiếp để SonarQube nhận diện được.
        if (normalized == null || normalized.isEmpty()) {
            return normalized;
        }

        if (!normalized.matches(CODE_REGEX)) {
            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.validation.code.invalid"
                    )
            );
        }

        return normalized;
    }


    // =========================================================
    // NORMALIZE TEXT
    // =========================================================

    private String normalizeText(
            String value) {

        return value == null
                ? null
                : value.trim();
    }

    // =========================================================
    // NORMALIZE DTO
    // =========================================================

    private void normalizeDto(
            DocTypeDto dto) {

        dto.setCode(
                normalizeCode(
                        dto.getCode()
                )
        );

        dto.setName(
                normalizeText(
                        dto.getName()
                )
        );

        dto.setNumberingRule(
                normalizeText(
                        dto.getNumberingRule()
                )
        );

        dto.setDescription(
                normalizeText(
                        dto.getDescription()
                )
        );

        dto.setStockEffect(
                ValidationUtils.isNullOrEmpty(
                        dto.getStockEffect()
                )
                        ? "NONE"
                        : dto.getStockEffect()
                        .trim()
                        .toUpperCase()
        );

        dto.setStockPostOn(
                ValidationUtils.isNullOrEmpty(
                        dto.getStockPostOn()
                )
                        ? APPROVED_STATUS
                        : dto.getStockPostOn()
                        .trim()
                        .toUpperCase()
        );

        dto.setTemplatePath(
                normalizeText(
                        dto.getTemplatePath()
                )
        );

        dto.setTemplateEngine(
                ValidationUtils.isNullOrEmpty(
                        dto.getTemplateEngine()
                )
                        ? "DOCX"
                        : dto.getTemplateEngine()
                        .trim()
                        .toUpperCase()
        );

        dto.setOutputFormat(
                ValidationUtils.isNullOrEmpty(
                        dto.getOutputFormat()
                )
                        ? "PDF"
                        : dto.getOutputFormat()
                        .trim()
                        .toUpperCase()
        );
    }

    // =========================================================
    // IMPORT FILE VALIDATION
    // =========================================================

    private void validateImportFile(
            MultipartFile file) {

        if (
                file == null
                        || file.isEmpty()
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            "docType.validation.file.required"
                    )
            );
        }

        String filename =
                file.getOriginalFilename();

        if (
                filename == null
                        || (
                        !filename
                                .toLowerCase()
                                .endsWith(".xlsx")
                                && !filename
                                .toLowerCase()
                                .endsWith(".xls")
                )
        ) {

            throw new ValidationException(
                    messageHelper.getMessage(
                            DOC_TYPE_VALIDATION_FILE_INVALID_FORMAT
                    )
            );
        }
    }

    // =========================================================
    // IMPORT HEADER
    // =========================================================








    // =========================================================
    // EMPTY ROW
    // =========================================================

    private boolean isEmptyRow(
            Row row,
            DataFormatter formatter) {

        for (
                int i = 0;
                i < Math.max(
                        row.getLastCellNum(),
                        0
                );
                i++
        ) {

            if (
                    !ValidationUtils.isNullOrEmpty(
                            getCellValue(
                                    row,
                                    i,
                                    formatter
                            )
                    )
            ) {

                return false;
            }
        }

        return true;
    }

    // =========================================================
    // GET CELL VALUE
    // =========================================================

    private String getCellValue(
            Row row,
            int columnIndex,
            DataFormatter formatter) {

        if (row == null) {
            return "";
        }

        Cell cell =
                row.getCell(
                        columnIndex
                );

        if (cell == null) {
            return "";
        }

        return formatter
                .formatCellValue(cell)
                .trim();
    }

    // =========================================================
    // COMMON
    // =========================================================

    private String safeString(
            String value) {

        return value != null
                ? value
                : "";
    }
}
