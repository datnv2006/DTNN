package com.fis.category.service.impl;

import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.dto.GoodsAttributeAttachmentDto;
import com.fis.category.dto.GoodsAttributeDto;
import com.fis.category.dto.GoodsAttributeImportResultDto;
import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.entity.Goods;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.category.model.mapper.GoodsAttributeMapper;
import com.fis.category.model.request.GoodsAttributeFilterRequest;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsAttributeValueRepository;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.service.GoodsAttributeService;
import com.fis.category.specification.GoodsAttributeSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.core.exception.NotFoundException;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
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
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Triển khai nghiệp vụ cho Danh mục thuộc tính hàng hóa - VTTB (GOODS_ATTRIBUTE + GOODS_ATTRIBUTE_VALUE).
 * Tuân thủ 100% CSDL chuẩn dtnn-db-modern.html:
 * - DATA_TYPE thuộc {SO, CHUOI, DATE, YES/NO, LIST-1, LIST-N, CHECKBOX} (sheet BA; mã cũ NUMBER… vẫn đọc được)
 * - GOODS_ATTRIBUTE_VALUE chỉ khai khi DATA_TYPE in {LIST-1, LIST-N, CHECKBOX}
 * - UNIQUE(ATTRIBUTE_ID, VALUE_CODE)
 * - GOODS_CATEGORY_ID: Tham chiếu bảng GOODS_CATEGORY
 *
 * @author system
 * @since 2026-09-03
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class GoodsAttributeServiceImpl extends BaseServiceImpl<GoodsAttribute, Long, GoodsAttributeRepository>
        implements GoodsAttributeService {

    // Kiểu dữ liệu theo sheet BA (DATA_TYPE): SO · CHUOI · DATE · YES/NO · LIST-1 · LIST-N · CHECKBOX. Mã cũ NUMBER/TEXT/
    // BOOL/DROPDOWN/MULTISELECT/CHECKLIST vẫn đọc được qua normalizeDataType; chỉ ghi mã mới.
    private static final String TYPE_NUMBER = SheetLegacyCodes.DataType.NUMBER;
    private static final String TYPE_TEXT = SheetLegacyCodes.DataType.TEXT;
    private static final String TYPE_DATE = SheetLegacyCodes.DataType.DATE;
    private static final String TYPE_BOOL = SheetLegacyCodes.DataType.BOOL;
    private static final String TYPE_DROPDOWN = SheetLegacyCodes.DataType.DROPDOWN;
    private static final String TYPE_MULTISELECT = SheetLegacyCodes.DataType.MULTISELECT;
    private static final String TYPE_CHECKLIST = SheetLegacyCodes.DataType.CHECKLIST;

    private static final String MSG_NOT_FOUND = "goodsAttribute.notFound";
    private static final String MSG_STATUS_ACTIVE = "goodsAttribute.status.active";
    private static final String MSG_YES = "goodsAttribute.common.yes";
    private static final String MSG_NO = "goodsAttribute.common.no";

    private static final String CATEGORY_PREFIX = "category/";

    /** Mã thuộc tính / mã giá trị: chữ hoa, số, gạch dưới, gạch ngang. */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]+$");

    public static final Set<String> VALUELIST_TYPES = Set.of(TYPE_DROPDOWN, TYPE_MULTISELECT, TYPE_CHECKLIST);

    /** Định dạng ngày trong file Excel xuất ra — DTNN_2026_PM-145. */
    private static final DateTimeFormatter EXPORT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final Set<String> ALLOWED_HEADER_ALIASES = Set.of(
            "mã thuộc tính", "mathuoctinh", "code", "attribute_code", "ma thuoc tinh",
            "tên thuộc tính", "tenthuoctinh", "name", "attribute_name", "ten thuoc tinh",
            "kiểu dữ liệu", "kieudulieu", "datatype", "data_type", "kieu du lieu",
            "danh sách giá trị", "danhsachgiatri", "giá trị danh sách", "giatridanhsach", "valuelist", "value_list", "values", "attribute_values", "danh sach gia tri", "gia tri danh sach", "attribute values", "value list",
            "đơn vị đo", "donvido", "unit", "measureunit", "measure_unit", "don vi do",
            "loại hàng hóa áp dụng", "loaihangapdung", "appliedgoods", "appliedgoodsgroup", "loai hang hoa ap dung",
            "trạng thái", "trangthai", "status", "trang thai",
            "mô tả", "mota", "description", "mo ta",
            "bắt buộc", "batbuoc", "isrequired", "required", "bat buoc",
            "thuộc tính hệ thống", "thuoctinhhethong", "issystem", "system", "thuoc tinh he thong",
            "stt", "no", "order"
    );

    private static final Set<String> LOG_RESULT_HEADER_ALIASES = Set.of(
            "kết quả import", "ket qua import", "ketquaimport", "ket_qua_import",
            "kết quả", "ket qua", "ketqua",
            "import result", "result", "log", "import log", "import_log",
            "thông tin lỗi", "thong tin loi", "lỗi", "loi", "error",
            "trạng thái import", "trang thai import", "trangthaiimport",
            "kết quả xử lý", "ket qua xu ly"
    );

    private final MessageHelper messageHelper;
    private final GoodsAttributeMapper goodsAttributeMapper;
    private final GoodsAttributeValueRepository goodsAttributeValueRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsAttributeImportRowService goodsAttributeImportRowService;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final FileStorageManager fileStorageManager;
    private final GoodsRepository goodsRepository;

    public static final String OBJECT_TYPE_GOODS_ATTRIBUTE = "GOODS_ATTRIBUTE";
    public static final String LINK_ROLE_ATTACHMENT = "ATTACHMENT";

    /** Giới hạn ký tự trên form theo danh-muc-thuoc-tinh-hh.md (20/10). */
    static final int MAX_MEASURE_UNIT = 50;
    static final int MAX_VALUE_CELL = 100;
    /**
     * Nội dung tệp đính kèm — md không ghi giới hạn; DOCUMENT.DESCRIPTION là VARCHAR2(500) đếm BYTE,
     * chữ Việt có dấu tới 3 byte/ký tự ⇒ 150 ký tự để không tràn cột.
     */
    static final int MAX_ATTACHMENT_CONTENT = 150;

    public static String normalizeCode(String code) {
        if (code == null) {
            return null;
        }
        return code.trim().toUpperCase();
    }

    /** Quy mọi cách viết (mã cũ NUMBER…, chữ tiếng Việt, mã mới SO…) về MÃ MỚI của DATA_TYPE (sheet BA). */
    public static String normalizeDataType(String type) {
        return SheetLegacyCodes.DataType.normalize(type);
    }

    public boolean isValuelistType(String dataType) {
        if (dataType == null) return false;
        return VALUELIST_TYPES.contains(normalizeDataType(dataType));
    }

    public String formatDataType(String normType) {
        if (normType == null) return messageHelper.getMessage("goodsAttribute.dataType.text");
        String norm = normalizeDataType(normType);
        return switch (norm) {
            case TYPE_NUMBER -> messageHelper.getMessage("goodsAttribute.dataType.number");
            case TYPE_TEXT -> messageHelper.getMessage("goodsAttribute.dataType.text");
            case TYPE_DATE -> messageHelper.getMessage("goodsAttribute.dataType.date");
            case TYPE_BOOL -> messageHelper.getMessage("goodsAttribute.dataType.bool");
            case TYPE_DROPDOWN -> messageHelper.getMessage("goodsAttribute.dataType.dropdown");
            case TYPE_MULTISELECT -> messageHelper.getMessage("goodsAttribute.dataType.multiselect");
            case TYPE_CHECKLIST -> messageHelper.getMessage("goodsAttribute.dataType.checklist");
            default -> normType;
        };
    }

    private String[] getExportHeaders() {
        return new String[]{
                messageHelper.getMessage("goodsAttribute.field.code"),
                messageHelper.getMessage("goodsAttribute.field.name"),
                messageHelper.getMessage("goodsAttribute.field.dataType"),
                messageHelper.getMessage("goodsAttribute.field.valueList"),
                messageHelper.getMessage("goodsAttribute.field.measureUnit"),
                messageHelper.getMessage("goodsAttribute.field.goodsCategory"),
                messageHelper.getMessage("goodsAttribute.field.status"),
                messageHelper.getMessage("goodsAttribute.field.description"),
                messageHelper.getMessage("goodsAttribute.field.isRequired"),
                messageHelper.getMessage("goodsAttribute.field.isSystem"),
                // DTNN_2026_PM-145: 2 cột audit đã bị ẩn khỏi lưới (DTNN_2026_PM-141) nhưng
                // BẮT BUỘC có trong file xuất ra — đó là nơi duy nhất còn tra được ai sửa, sửa lúc nào.
                messageHelper.getMessage("goodsAttribute.field.updatedAt"),
                messageHelper.getMessage("goodsAttribute.field.updatedBy")
        };
    }

    private void saveAttachments(Long attributeId, List<GoodsAttributeAttachmentDto> fileDinhKem) {
        if (CollectionUtils.isEmpty(fileDinhKem) || attributeId == null) {
            return;
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        for (GoodsAttributeAttachmentDto att : fileDinhKem) {
            saveAttachment(attributeId, att, username, now);
        }
    }

    private void saveAttachment(Long attributeId, GoodsAttributeAttachmentDto att, String username, LocalDateTime now) {
        if (att == null) {
            return;
        }
        String fileName = att.getName() != null ? att.getName().trim() : "";
        String key = att.getKey() != null ? att.getKey().trim() : "";
        if (fileName.isEmpty() && key.isEmpty()) {
            return;
        }

        Document doc = Document.builder()
                .documentName(fileName.isEmpty() ? "Attachment" : fileName)
                .documentType(LINK_ROLE_ATTACHMENT)
                .description(trimToNull(att.getContent()))
                .status(1)
                .createdBy(username)
                .createdAt(now)
                .build();
        doc = documentRepository.save(doc);

        DocumentFile docFile = DocumentFile.builder()
                .documentId(doc.getDocumentId())
                .fileName(fileName)
                .filePath(key)
                .fileSize(att.getSize() != null ? att.getSize() : 0L)
                .uploadedBy(username)
                .uploadedAt(now)
                .build();
        docFile = documentFileRepository.save(docFile);

        DocumentLink link = DocumentLink.builder()
                .documentId(doc.getDocumentId())
                .objectType(OBJECT_TYPE_GOODS_ATTRIBUTE)
                .objectId(attributeId)
                .linkRole(LINK_ROLE_ATTACHMENT)
                .createdBy(username)
                .createdAt(now)
                .build();
        documentLinkRepository.save(link);

        att.setDocumentId(doc.getDocumentId());
        att.setFileId(docFile.getFileId());
    }

    private void syncAttachments(Long attributeId, List<GoodsAttributeAttachmentDto> fileDinhKem) {
        if (attributeId == null) return;

        List<DocumentLink> oldLinks = documentLinkRepository.findByObjectTypeAndObjectId(
                OBJECT_TYPE_GOODS_ATTRIBUTE, attributeId);

        Set<Long> keptDocIds = collectKeptDocIds(fileDinhKem);

        // Xóa cứng các liên kết và tệp cũ mà người dùng đã loại bỏ (Hard delete DOCUMENT_LINK, DOCUMENT_FILE, DOCUMENT)
        if (!CollectionUtils.isEmpty(oldLinks)) {
            for (DocumentLink link : oldLinks) {
                Long oldDocId = link.getDocumentId();
                if (oldDocId != null && !keptDocIds.contains(oldDocId)) {
                    deleteAttachmentQuietly(link, oldDocId);
                }
            }
        }

        updateKeptAttachmentContents(fileDinhKem);

        // Chỉ thêm mới các tệp chưa có trong hệ thống (documentId == null)
        if (!CollectionUtils.isEmpty(fileDinhKem)) {
            List<GoodsAttributeAttachmentDto> newAttachments = fileDinhKem.stream()
                    .filter(att -> att != null && att.getDocumentId() == null)
                    .toList();
            saveAttachments(attributeId, newAttachments);
        }
    }

    /** Tập documentId người dùng giữ lại; tệp chỉ có fileId thì tra ngược documentId và gán vào DTO. */
    private Set<Long> collectKeptDocIds(List<GoodsAttributeAttachmentDto> fileDinhKem) {
        Set<Long> keptDocIds = new HashSet<>();
        if (CollectionUtils.isEmpty(fileDinhKem)) {
            return keptDocIds;
        }
        for (GoodsAttributeAttachmentDto att : fileDinhKem) {
            if (att == null) {
                continue;
            }
            if (att.getDocumentId() != null) {
                keptDocIds.add(att.getDocumentId());
            } else if (att.getFileId() != null) {
                documentFileRepository.findById(att.getFileId())
                        .ifPresent(df -> {
                            if (df.getDocumentId() != null) {
                                keptDocIds.add(df.getDocumentId());
                                att.setDocumentId(df.getDocumentId());
                            }
                        });
            }
        }
        return keptDocIds;
    }

    /** Tệp giữ lại (đã có documentId) vẫn sửa được ô Nội dung — ghi đè DOCUMENT.DESCRIPTION khi khác. */
    private void updateKeptAttachmentContents(List<GoodsAttributeAttachmentDto> fileDinhKem) {
        if (CollectionUtils.isEmpty(fileDinhKem)) {
            return;
        }
        Map<Long, String> contentByDocId = new HashMap<>();
        for (GoodsAttributeAttachmentDto att : fileDinhKem) {
            if (att != null && att.getDocumentId() != null) {
                contentByDocId.put(att.getDocumentId(), trimToNull(att.getContent()));
            }
        }
        if (contentByDocId.isEmpty()) {
            return;
        }
        List<Document> changed = documentRepository.findAllById(contentByDocId.keySet()).stream()
                .filter(doc -> !Objects.equals(doc.getDescription(), contentByDocId.get(doc.getDocumentId())))
                .toList();
        changed.forEach(doc -> doc.setDescription(contentByDocId.get(doc.getDocumentId())));
        if (!changed.isEmpty()) {
            documentRepository.saveAll(changed);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
            log.warn("Lỗi khi xóa cứng document {}: {}", oldDocId, e.getMessage());
        }
    }

    private List<GoodsAttributeAttachmentDto> loadAttachments(Long attributeId) {
        if (attributeId == null) return new ArrayList<>();

        List<DocumentLink> links = documentLinkRepository.findByObjectTypeAndObjectId(
                OBJECT_TYPE_GOODS_ATTRIBUTE, attributeId);
        if (CollectionUtils.isEmpty(links)) {
            return new ArrayList<>();
        }

        List<Long> docIds = links.stream()
                .filter(l -> LINK_ROLE_ATTACHMENT.equalsIgnoreCase(l.getLinkRole()) || l.getLinkRole() == null)
                .map(DocumentLink::getDocumentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (docIds.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Long, String> contentByDocId = new HashMap<>();
        documentRepository.findAllById(docIds).forEach(doc -> {
            if (doc.getDescription() != null) {
                contentByDocId.put(doc.getDocumentId(), doc.getDescription());
            }
        });

        List<GoodsAttributeAttachmentDto> result = new ArrayList<>();
        for (Long docId : docIds) {
            List<DocumentFile> files = documentFileRepository.findByDocumentId(docId);
            if (files == null) {
                continue;
            }
            for (DocumentFile file : files) {
                result.add(toAttachmentDto(file, contentByDocId));
            }
        }
        return result;
    }

    private GoodsAttributeAttachmentDto toAttachmentDto(DocumentFile file, Map<Long, String> contentByDocId) {
        String fileName = file.getFileName() != null ? file.getFileName() : "download";
        return GoodsAttributeAttachmentDto.builder()
                .fileId(file.getFileId())
                .documentId(file.getDocumentId())
                .name(file.getFileName())
                .key(file.getFilePath())
                .size(file.getFileSize())
                .content(contentByDocId.get(file.getDocumentId()))
                .url("/category/api/goods-attribute/file/download?fileId=" + file.getFileId() + "&filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8))
                .build();
    }

    private void populateMetadata(GoodsAttribute entity, GoodsAttributeDto dto) {
        dto.setDescription(entity.getDescription());
        dto.setGoodsCategoryId(entity.getGoodsCategoryId());
        dto.setIsRequired(entity.getIsRequired() != null ? entity.getIsRequired() : 0);
        dto.setIsSystem(entity.getIsSystem() != null ? entity.getIsSystem() : 0);
        dto.setDataType(normalizeDataType(entity.getDataType()));
        if (dto.getFileDinhKem() == null) {
            dto.setFileDinhKem(new ArrayList<>());
        }
    }

    private Long resolveGoodsCategoryId(String appliedRaw) {
        if (appliedRaw == null || appliedRaw.isBlank() || appliedRaw.equalsIgnoreCase("Tất cả") || appliedRaw.equalsIgnoreCase("TatCa")) {
            return null;
        }
        String clean = appliedRaw.trim();
        return goodsCategoryRepository.findAll().stream()
                .filter(g -> clean.equalsIgnoreCase(g.getCategoryCode()) || clean.equalsIgnoreCase(g.getGoodsClassName()))
                .map(GoodsCategory::getId)
                .findFirst()
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GoodsCategoryDto> getGoodsCategories() {
        return goodsCategoryRepository.findByStatusOrderByCategoryCodeAsc(1).stream()
                .map(g -> GoodsCategoryDto.builder()
                        .id(g.getId())
                        .categoryCode(g.getCategoryCode())
                        .goodsClassName(g.getGoodsClassName())
                        .description(g.getDescription())
                        .status(g.getStatus())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public GoodsAttributeDto getGoodsAttributeById(Long id) {
        GoodsAttribute entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(MSG_NOT_FOUND, id)));

        GoodsAttributeDto dto = goodsAttributeMapper.toDto(entity);
        populateMetadata(entity, dto);
        dto.setFileDinhKem(loadAttachments(id));

        // Nạp danh sách giá trị con (GOODS_ATTRIBUTE_VALUE) - chỉ nạp giá trị đang hiệu lực (STATUS = 1)
        if (isValuelistType(entity.getDataType())) {
            List<GoodsAttributeValue> values = goodsAttributeValueRepository
                    .findByAttributeIdAndStatusOrderBySortOrderAsc(id, 1);
            dto.setValues(goodsAttributeMapper.toValueDtos(values));
        }

        // Nạp tên loại hàng hóa áp dụng từ bảng GOODS_CATEGORY
        if (entity.getGoodsCategoryId() != null) {
            goodsCategoryRepository.findById(entity.getGoodsCategoryId()).ifPresent(g -> {
                dto.setGoodsCategoryCode(g.getCategoryCode());
                dto.setGoodsCategoryName(g.getGoodsClassName());
            });
        }
        fillGoodsName(dto);

        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<GoodsAttributeDto> searchGoodsAttributes(
            SearchRequest<GoodsAttributeFilterRequest> request) {

        GoodsAttributeFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new GoodsAttributeFilterRequest();

        String searchDataType = filter.getDataType() != null ? normalizeDataType(filter.getDataType()) : null;

        Specification<GoodsAttribute> specification =
                GoodsAttributeSpecification.hasCode(filter.getCode())
                        .and(GoodsAttributeSpecification.hasName(filter.getName()))
                        .and(GoodsAttributeSpecification.hasDataType(searchDataType))
                        .and(GoodsAttributeSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                        .and(GoodsAttributeSpecification.hasStatus(filter.getStatus()))
                        .and(GoodsAttributeSpecification.hasKeyword(filter.getEffectiveKeyword()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            int p = request.getPagination().getPage();
            page = p > 0 ? p - 1 : 0;
            size = request.getPagination().getSize() > 0 ? request.getPagination().getSize() : 10;
        }

        // Khoá phụ "id": CREATED_AT là DATE (tới giây), seed trùng giây ⇒ thiếu tie-break là
        // lật trang bị trùng/mất dòng (Oracle OFFSET/FETCH không ổn định trên khoá trùng).
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            sort = JpaOrderUtils.buildSort(request.getSorts()).and(Sort.by(Sort.Direction.DESC, "id"));
        }
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<GoodsAttribute> result = repo.findAll(specification, pageable);

        List<GoodsAttribute> entities = result.getContent();
        Set<Long> categoryIds = entities.stream()
                .map(GoodsAttribute::getGoodsCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Long, GoodsCategory> categoryMap = categoryIds.isEmpty()
                ? Collections.emptyMap()
                : goodsCategoryRepository.findAllById(categoryIds).stream()
                        .collect(Collectors.toMap(GoodsCategory::getId, g -> g, (a, b) -> a));

        Set<Long> goodsIds = entities.stream()
                .map(GoodsAttribute::getGoodsId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Goods> goodsMap = loadGoodsWithParents(goodsIds);

        List<GoodsAttributeDto> content = entities.stream()
                .map(entity -> {
                    GoodsAttributeDto dto = goodsAttributeMapper.toDto(entity);
                    populateMetadata(entity, dto);
                    if (dto.getGoodsCategoryId() != null && categoryMap.containsKey(dto.getGoodsCategoryId())) {
                        GoodsCategory g = categoryMap.get(dto.getGoodsCategoryId());
                        dto.setGoodsCategoryCode(g.getCategoryCode());
                        dto.setGoodsCategoryName(g.getGoodsClassName());
                    }
                    applyGoodsSplit(dto, goodsMap);
                    return dto;
                })
                .toList();

        return PageableResponse.<GoodsAttributeDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public GoodsAttributeDto addNewGoodsAttribute(GoodsAttributeDto dto) {
        if (dto != null) {
            dto.setAttributeCode(normalizeCode(dto.getAttributeCode()));
        }
        validateCommon(dto);

        String code = dto.getAttributeCode();
        log.info("Bắt đầu tạo thuộc tính hàng hóa: {}", code);

        // Kiểm tra trùng mã: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của người khác
        // không thấy được -> INSERT -> vỡ unique constraint UK_GOODS_ATTRIBUTE_1 (500) thay vì báo nghiệp vụ.
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByAttributeCode(code)))) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.code.duplicate", code));
        }

        String normDataType = normalizeDataType(dto.getDataType());
        GoodsAttribute entity = goodsAttributeMapper.toEntity(dto);
        entity.setId(null);
        entity.setDataType(normDataType);
        entity.setDescription(dto.getDescription());
        entity.setGoodsCategoryId(normalizeCategoryId(dto.getGoodsCategoryId()));
        entity.setGoodsId(resolveGoodsId(dto));
        if (entity.getStatus() == null) {
            entity.setStatus(1); // Mặc định Hiệu lực
        }
        entity.setIsRequired(toFlag(dto.getIsRequired()));
        entity.setIsSystem(toFlag(dto.getIsSystem()));
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        String username = CoreUtils.getUsername();
        entity.setCreatedAt(now);
        entity.setCreatedBy(username);
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(username);
        GoodsAttribute saved = repo.save(entity);

        // Lưu tệp đính kèm vào DOCUMENT / DOCUMENT_FILE / DOCUMENT_LINK
        saveAttachments(saved.getId(), dto.getFileDinhKem());

        // Bảng GOODS_ATTRIBUTE_VALUE: chỉ lưu khi DATA_TYPE thuộc nhóm kiểu danh sách (DROPDOWN, MULTISELECT, CHECKLIST)
        if (isValuelistType(normDataType)) {
            saveNewValues(saved, dto, new AuditStamp(now, username));
        }

        log.info("Tạo thuộc tính hàng hóa thành công: ID={}", saved.getId());
        return buildResult(saved, dto);
    }

    /** Dấu vết audit (thời điểm + người thao tác) dùng chung cho một lượt ghi. */
    private record AuditStamp(LocalDateTime now, String username) {
    }

    private static Long normalizeCategoryId(Long goodsCategoryId) {
        return goodsCategoryId != null && goodsCategoryId > 0 ? goodsCategoryId : null;
    }

    /**
     * Ô "Tên hàng" + "Quy cách/chủng loại" (thuoc-tinh-hh.md dòng 50-51): GOODS_ID ghi dòng cụ thể nhất đã chọn —
     * Quy cách (cấp 3) nếu có, nếu không thì Tên hàng (cấp 2), không chọn gì = null ("Tất cả"). Mặt hàng phải
     * tồn tại và — khi đã chọn Loại hàng hóa áp dụng — phải thuộc đúng loại đó (cascade); Quy cách phải là con
     * trực tiếp của Tên hàng đã chọn.
     */
    private Long resolveGoodsId(GoodsAttributeDto dto) {
        Long goodsId = positiveOrNull(dto.getGoodsId());
        Long specId = positiveOrNull(dto.getSpecGoodsId());
        if (goodsId == null && specId == null) {
            return null;
        }
        if (goodsId == null) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.specGoods.goodsRequired"));
        }
        Goods goods = goodsRepository.findById(goodsId)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("goodsAttribute.validation.goods.notFound", goodsId)));
        Long categoryId = normalizeCategoryId(dto.getGoodsCategoryId());
        if (categoryId != null && !categoryId.equals(goods.getGoodsCategoryId())) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.goods.categoryMismatch", goods.getGoodsName()));
        }
        if (specId == null) {
            return goodsId;
        }
        Goods spec = goodsRepository.findById(specId)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("goodsAttribute.validation.specGoods.notFound", specId)));
        if (!goodsId.equals(spec.getParentId())) {
            throw new ValidationException(messageHelper.getMessage(
                    "goodsAttribute.validation.specGoods.parentMismatch", spec.getGoodsName(), goods.getGoodsName()));
        }
        return specId;
    }

    private static Long positiveOrNull(Long id) {
        return id != null && id > 0 ? id : null;
    }

    /** Điền Tên hàng / Quy cách cho một DTO (chi tiết, kết quả thêm/sửa). */
    private void fillGoodsName(GoodsAttributeDto dto) {
        if (dto.getGoodsId() == null) {
            return;
        }
        Map<Long, Goods> goodsMap = new HashMap<>();
        goodsRepository.findById(dto.getGoodsId()).ifPresent(g -> {
            goodsMap.put(g.getGoodsId(), g);
            if (g.getParentId() != null) {
                goodsRepository.findById(g.getParentId()).ifPresent(p -> goodsMap.put(p.getGoodsId(), p));
            }
        });
        applyGoodsSplit(dto, goodsMap);
    }

    /** Nạp theo lô các mặt hàng được tham chiếu + cha của chúng (tránh N+1 ở danh sách). */
    private Map<Long, Goods> loadGoodsWithParents(Collection<Long> goodsIds) {
        Map<Long, Goods> goodsMap = new HashMap<>();
        if (goodsIds.isEmpty()) {
            return goodsMap;
        }
        for (Goods g : goodsRepository.findAllById(goodsIds)) {
            goodsMap.put(g.getGoodsId(), g);
        }
        Set<Long> parentIds = goodsMap.values().stream()
                .map(Goods::getParentId)
                .filter(pid -> pid != null && !goodsMap.containsKey(pid))
                .collect(Collectors.toSet());
        if (!parentIds.isEmpty()) {
            for (Goods g : goodsRepository.findAllById(parentIds)) {
                goodsMap.put(g.getGoodsId(), g);
            }
        }
        return goodsMap;
    }

    /**
     * GOODS_ID lưu ở dòng CỤ THỂ NHẤT đã chọn (thuoc-tinh-hh.md dòng 50-51): dòng cấp 3 (có PARENT_ID) nghĩa là
     * đã chọn Quy cách/chủng loại → trả goodsId = cha (Tên hàng), specGoodsId = dòng lưu; dòng cấp 2 → chỉ Tên hàng.
     */
    private void applyGoodsSplit(GoodsAttributeDto dto, Map<Long, Goods> goodsMap) {
        Long storedId = dto.getGoodsId();
        Goods stored = storedId == null ? null : goodsMap.get(storedId);
        if (stored == null) {
            return;
        }
        if (stored.getParentId() == null) {
            dto.setGoodsName(stored.getGoodsName());
            return;
        }
        Goods parent = goodsMap.get(stored.getParentId());
        dto.setGoodsId(stored.getParentId());
        dto.setGoodsName(parent != null ? parent.getGoodsName() : null);
        dto.setSpecGoodsId(storedId);
        dto.setSpecGoodsName(stored.getGoodsName());
    }

    private static int toFlag(Integer value) {
        return value != null && value == 1 ? 1 : 0;
    }

    private void saveNewValues(GoodsAttribute saved, GoodsAttributeDto dto, AuditStamp stamp) {
        List<GoodsAttributeValueDto> valueDtos = dto.getValues();
        validateValues(valueDtos);

        if (CollectionUtils.isEmpty(valueDtos)) {
            return;
        }
        List<GoodsAttributeValue> valueEntities = new ArrayList<>();
        for (int i = 0; i < valueDtos.size(); i++) {
            GoodsAttributeValueDto vDto = valueDtos.get(i);
            GoodsAttributeValue vEntity = goodsAttributeMapper.toValueEntity(vDto);
            vEntity.setId(null);
            vEntity.setAttributeId(saved.getId());
            vEntity.setSortOrder(vEntity.getSortOrder() != null ? vEntity.getSortOrder() : i + 1);
            vEntity.setStatus(vEntity.getStatus() != null ? vEntity.getStatus() : 1);
            vEntity.setCreatedAt(stamp.now());
            vEntity.setCreatedBy(stamp.username());
            vEntity.setUpdatedAt(stamp.now());
            vEntity.setUpdatedBy(stamp.username());
            valueEntities.add(vEntity);
        }
        goodsAttributeValueRepository.saveAll(valueEntities);
    }

    /** DTO trả về sau khi thêm/sửa: metadata + tệp/giá trị như client gửi lên + tên loại hàng hóa. */
    private GoodsAttributeDto buildResult(GoodsAttribute saved, GoodsAttributeDto dto) {
        GoodsAttributeDto resultDto = goodsAttributeMapper.toDto(saved);
        populateMetadata(saved, resultDto);
        resultDto.setFileDinhKem(dto.getFileDinhKem() != null ? dto.getFileDinhKem() : Collections.emptyList());
        resultDto.setValues(dto.getValues() != null ? dto.getValues() : Collections.emptyList());
        if (saved.getGoodsCategoryId() != null) {
            goodsCategoryRepository.findById(saved.getGoodsCategoryId()).ifPresent(g -> {
                resultDto.setGoodsCategoryCode(g.getCategoryCode());
                resultDto.setGoodsCategoryName(g.getGoodsClassName());
            });
        }
        fillGoodsName(resultDto);
        return resultDto;
    }

    @Override
    public GoodsAttributeDto updateGoodsAttribute(GoodsAttributeDto dto) {
        log.info("Bắt đầu cập nhật thuộc tính hàng hóa: ID={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.id.required"));
        }
        if (dto.getAttributeCode() != null) {
            dto.setAttributeCode(normalizeCode(dto.getAttributeCode()));
        }
        validateCommon(dto);

        GoodsAttribute existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(MSG_NOT_FOUND, dto.getId())));

        String code = dto.getAttributeCode() != null && !dto.getAttributeCode().isEmpty()
                ? dto.getAttributeCode()
                : existing.getAttributeCode();
        dto.setAttributeCode(code);

        // Kiểm tra trùng mã trên bản ghi khác (loại trừ ID hiện tại)
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByAttributeCodeAndIdNot(code, dto.getId())))) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.code.duplicate", code));
        }

        // BR4c: Không cho phép sửa thuộc tính đã hết hiệu lực (chỉ được xem)
        if (existing.getStatus() != null && existing.getStatus() == 0) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.status.cannotUpdateExpired"));
        }

        String normDataType = normalizeDataType(dto.getDataType());
        // Mã thuộc tính giữ nguyên khi cập nhật
        existing.setAttributeName(dto.getAttributeName());
        existing.setDataType(normDataType);
        existing.setMeasureUnit(dto.getMeasureUnit());
        existing.setDescription(dto.getDescription());
        existing.setGoodsCategoryId(normalizeCategoryId(dto.getGoodsCategoryId()));
        existing.setGoodsId(resolveGoodsId(dto));
        existing.setIsRequired(toFlag(dto.getIsRequired()));
        existing.setIsSystem(toFlag(dto.getIsSystem()));
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        GoodsAttribute updated = repo.save(existing);

        // Đồng bộ tệp đính kèm vào DOCUMENT / DOCUMENT_FILE / DOCUMENT_LINK
        syncAttachments(updated.getId(), dto.getFileDinhKem());

        syncValues(updated, dto, normDataType);

        log.info("Cập nhật thuộc tính hàng hóa thành công: ID={}", updated.getId());
        return buildResult(updated, dto);
    }

    /** Đồng bộ danh sách giá trị con (GOODS_ATTRIBUTE_VALUE) - Xóa mềm (STATUS = 0) và giữ nguyên tính toàn vẹn. */
    private void syncValues(GoodsAttribute updated, GoodsAttributeDto dto, String normDataType) {
        List<GoodsAttributeValue> existingValues = goodsAttributeValueRepository
                .findByAttributeIdOrderBySortOrderAsc(updated.getId());
        Map<String, GoodsAttributeValue> existingValueMap = existingValues.stream()
                .filter(v -> v.getValueCode() != null)
                .collect(Collectors.toMap(
                        v -> v.getValueCode().trim().toUpperCase(),
                        v -> v,
                        (v1, v2) -> v1
                ));

        List<GoodsAttributeValue> valuesToSave = new ArrayList<>();
        AuditStamp stamp = new AuditStamp(LocalDateTime.now(ZoneId.systemDefault()), CoreUtils.getUsername());

        if (isValuelistType(normDataType)) {
            List<GoodsAttributeValueDto> valueDtos = dto.getValues();
            validateValues(valueDtos);

            Set<String> incomingCodes = new HashSet<>();
            if (!CollectionUtils.isEmpty(valueDtos)) {
                upsertIncomingValues(updated.getId(), valueDtos, existingValueMap, incomingCodes, valuesToSave, stamp);
            }

            // Xóa mềm các giá trị con cũ không còn trong danh sách gửi lên: chuyển STATUS = 0
            deactivateActiveValues(existingValues, incomingCodes, stamp, valuesToSave);
        } else {
            // Khi đổi kiểu không phải danh sách: xóa mềm tất cả các giá trị con cũ (STATUS = 0)
            deactivateActiveValues(existingValues, null, stamp, valuesToSave);
        }

        if (!valuesToSave.isEmpty()) {
            goodsAttributeValueRepository.saveAll(valuesToSave);
        }
    }

    /** Xóa mềm giá trị đang hiệu lực; nếu keepCodes khác null thì bỏ qua các mã còn nằm trong đó. */
    private static void deactivateActiveValues(List<GoodsAttributeValue> existingValues, Set<String> keepCodes,
                                               AuditStamp stamp, List<GoodsAttributeValue> out) {
        for (GoodsAttributeValue oldVal : existingValues) {
            if (keepCodes != null
                    && (oldVal.getValueCode() == null
                    || keepCodes.contains(oldVal.getValueCode().trim().toUpperCase()))) {
                continue;
            }
            if (isActiveValue(oldVal)) {
                deactivateValue(oldVal, stamp, out);
            }
        }
    }

    private static boolean isActiveValue(GoodsAttributeValue v) {
        return v.getStatus() == null || v.getStatus() == 1;
    }

    private static void deactivateValue(GoodsAttributeValue v, AuditStamp stamp, List<GoodsAttributeValue> out) {
        v.setStatus(0);
        v.setUpdatedAt(stamp.now());
        v.setUpdatedBy(stamp.username());
        out.add(v);
    }

    private void upsertIncomingValues(Long attributeId, List<GoodsAttributeValueDto> valueDtos,
                                      Map<String, GoodsAttributeValue> existingValueMap,
                                      Set<String> incomingCodes, List<GoodsAttributeValue> valuesToSave,
                                      AuditStamp stamp) {
        int sortOrder = 1;
        for (GoodsAttributeValueDto vDto : valueDtos) {
            if (vDto == null) {
                continue;
            }
            String vCode = vDto.getValueCode() != null ? vDto.getValueCode().trim() : "";
            String vLabel = vDto.getValueLabel() != null ? vDto.getValueLabel().trim() : "";
            if (!vCode.isEmpty() || !vLabel.isEmpty()) {
                String codeUpper = vCode.toUpperCase();
                incomingCodes.add(codeUpper);
                GoodsAttributeValue existingVal = existingValueMap.get(codeUpper);
                if (existingVal != null) {
                    // Cập nhật giá trị đã tồn tại (kích hoạt lại STATUS = 1 nếu trước đó đã bị xóa mềm)
                    existingVal.setValueLabel(vLabel);
                    existingVal.setSortOrder(sortOrder++);
                    existingVal.setStatus(1);
                    existingVal.setUpdatedAt(stamp.now());
                    existingVal.setUpdatedBy(stamp.username());
                    valuesToSave.add(existingVal);
                } else {
                    // Thêm mới giá trị con
                    valuesToSave.add(GoodsAttributeValue.builder()
                            .attributeId(attributeId)
                            .valueCode(vCode)
                            .valueLabel(vLabel)
                            .sortOrder(sortOrder++)
                            .status(1)
                            .createdAt(stamp.now())
                            .createdBy(stamp.username())
                            .updatedAt(stamp.now())
                            .updatedBy(stamp.username())
                            .build());
                }
            }
        }
    }

    @Override
    public void deleteGoodsAttribute(Long id) {
        log.info("Bắt đầu xóa mềm thuộc tính hàng hóa: ID={}", id);
        GoodsAttribute existing = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(MSG_NOT_FOUND, id)));

        // BR4c: Bản ghi đã hết hiệu lực không xóa lại
        if (existing.getStatus() != null && existing.getStatus() == 0) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.status.alreadyExpired"));
        }

        // Xóa mềm: chuyển STATUS = 0
        existing.setStatus(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);

        // Chuyển STATUS = 0 trên danh sách giá trị con
        List<GoodsAttributeValue> values = goodsAttributeValueRepository.findByAttributeIdOrderBySortOrderAsc(id);
        if (!values.isEmpty()) {
            values.forEach(v -> {
                v.setStatus(0);
                v.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                v.setUpdatedBy(CoreUtils.getUsername());
            });
            goodsAttributeValueRepository.saveAll(values);
        }

        log.info("Xóa mềm thuộc tính hàng hóa thành công: ID={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public FileDownloadDto downloadAttachment(String key, Long fileId, String filename) {
        DocumentFile df = fileId == null ? null : documentFileRepository.findById(fileId).orElse(null);
        String actualKey = df != null && isBlank(key) ? df.getFilePath() : key;
        String resolvedName = df != null && isBlank(filename) ? df.getFileName() : filename;

        if (isBlank(actualKey)) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.attachment.notFound"));
        }

        byte[] data = readStoredFile(actualKey);
        if (data == null) {
            throw new NotFoundException(messageHelper.getMessage("goodsAttribute.attachment.storageNotFound"));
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
    public GoodsAttributeImportResultDto importExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.file.required"));
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !hasAllowedImportExtension(filename)) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.file.invalidFormat"));
        }

        ImportRun run = new ImportRun();
        String base64Content = "";
        String today = LocalDateTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String logFileName = "log_import_thuoc_tinh_VTTB_" + today + ".xlsx";

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            base64Content = runImport(workbook, run);
        } catch (ValidationException ve) {
            throw ve;
        } catch (Exception ex) {
            log.error("Lỗi khi đọc file Excel: ", ex);
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.file.readError", ex.getMessage()));
        }

        return GoodsAttributeImportResultDto.builder()
                .totalRows(run.totalRows)
                .successCount(run.successCount)
                .errorCount(run.errorCount)
                .fileContent(base64Content)
                .fileName(logFileName)
                .errorDetails(run.errorDetails)
                .successList(run.successList)
                .build();
    }

    private static boolean hasAllowedImportExtension(String filename) {
        String lower = filename.toLowerCase();
        return lower.endsWith(".xlsx") || lower.endsWith(".xls") || lower.endsWith(".csv");
    }

    /** Các cột đã định vị trong sheet import (cột tùy chọn = null khi file không có). */
    private record ImportColumns(int codeCol, int nameCol, int typeCol, Integer valueListCol, Integer unitCol,
                                 Integer appliedCol, Integer statusCol, Integer descCol, Integer reqCol,
                                 Integer sysCol, int logCol) {
    }

    private record HeaderScan(Map<String, Integer> colMap, Integer existingLogCol, int maxColIndex) {
    }

    /** Dữ liệu một dòng import đã qua kiểm tra, sẵn sàng lưu. rowNum là số dòng Excel (1-based). */
    private record ImportRowData(Row row, int rowNum, String code, String name, String normType,
                                 String unit, String desc, List<GoodsAttributeValue> values) {
    }

    private record ImportAttrs(Long goodsCategoryId, int statusVal, int reqVal, int sysVal) {
    }

    /** Trạng thái một lượt import: bộ đếm, danh sách kết quả, định vị cột và style ô log. */
    private static final class ImportRun {
        private final DataFormatter formatter = new DataFormatter();
        private final List<GoodsAttributeDto> successList = new ArrayList<>();
        private final List<String> errorDetails = new ArrayList<>();
        private int totalRows;
        private int successCount;
        private int errorCount;
        private ImportColumns cols;
        private CellStyle successStyle;
        private CellStyle errorStyle;
    }

    /** Đọc workbook, ghi cột log kết quả từng dòng, trả về nội dung file log (base64). */
    private String runImport(Workbook workbook, ImportRun run) throws IOException {
        Sheet sheet = workbook.getSheetAt(0);
        if (sheet == null || sheet.getLastRowNum() < 1) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.file.empty"));
        }

        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.file.invalidFormat"));
        }

        run.cols = resolveImportColumns(scanImportHeaders(headerRow, run.formatter));
        int logCol = run.cols.logCol();

        // Tạo cột log kết quả ở cuối sheet hoặc ghi đè cột log đã có từ file log cũ
        writeLogHeader(workbook, headerRow, logCol);
        run.successStyle = createLogResultStyle(workbook, IndexedColors.GREEN);
        run.errorStyle = createLogResultStyle(workbook, IndexedColors.RED);

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            processImportRow(sheet.getRow(r), r, run);
        }

        if (run.totalRows == 0) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.file.empty"));
        }

        sheet.autoSizeColumn(logCol);
        if (sheet.getColumnWidth(logCol) < 30 * 256) {
            sheet.setColumnWidth(logCol, 35 * 256);
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        workbook.write(baos);
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    private HeaderScan scanImportHeaders(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> colMap = new HashMap<>();
        List<String> invalidHeaders = new ArrayList<>();
        Integer existingLogCol = null;
        int maxColIndex = 0;
        for (Cell cell : headerRow) {
            maxColIndex = Math.max(maxColIndex, cell.getColumnIndex());
            String raw = formatter.formatCellValue(cell).trim();
            if (raw.isEmpty()) {
                continue;
            }
            String val = raw.toLowerCase();
            if (isLogResultColumn(val)) {
                // Bỏ qua cột kết quả import nếu người dùng import lại từ file log
                existingLogCol = cell.getColumnIndex();
            } else {
                colMap.put(val, cell.getColumnIndex());
                // BR-Import: Kiểm tra cột lạ không khớp bất kỳ trường nào
                if (!ALLOWED_HEADER_ALIASES.contains(val) && !val.startsWith("stt")) {
                    invalidHeaders.add(raw);
                }
            }
        }

        if (!invalidHeaders.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.file.invalidColumns",
                            String.join(", ", invalidHeaders)));
        }
        return new HeaderScan(colMap, existingLogCol, maxColIndex);
    }

    private ImportColumns resolveImportColumns(HeaderScan scan) {
        Map<String, Integer> colMap = scan.colMap();

        // Kiểm tra các cột bắt buộc: Mã thuộc tính, Tên thuộc tính, Kiểu dữ liệu
        String codeHeader = findColKey(colMap, "mã thuộc tính", "mathuoctinh", "code");
        String nameHeader = findColKey(colMap, "tên thuộc tính", "tenthuoctinh", "name");
        String typeHeader = findColKey(colMap, "kiểu dữ liệu", "kieudulieu", "datatype");

        if (codeHeader == null || nameHeader == null || typeHeader == null) {
            List<String> missing = new ArrayList<>();
            if (codeHeader == null) missing.add(messageHelper.getMessage("goodsAttribute.field.code"));
            if (nameHeader == null) missing.add(messageHelper.getMessage("goodsAttribute.field.name"));
            if (typeHeader == null) missing.add(messageHelper.getMessage("goodsAttribute.field.dataType"));
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.file.missingRequiredColumns",
                            String.join(", ", missing)));
        }

        int logCol = scan.existingLogCol() != null ? scan.existingLogCol() : (scan.maxColIndex() + 1);
        return new ImportColumns(
                colMap.get(codeHeader),
                colMap.get(nameHeader),
                colMap.get(typeHeader),
                findColIndex(colMap, "danh sách giá trị", "danhsachgiatri", "giá trị danh sách", "giatridanhsach", "valuelist", "value_list", "values", "attribute_values", "danh sach gia tri", "gia tri danh sach", "attribute values", "value list"),
                findColIndex(colMap, "đơn vị đo", "donvido", "unit", "measureunit"),
                findColIndex(colMap, "loại hàng hóa áp dụng", "loaihangapdung", "appliedgoods", "appliedgoodsgroup"),
                findColIndex(colMap, "trạng thái", "trangthai", "status"),
                findColIndex(colMap, "mô tả", "mota", "description"),
                findColIndex(colMap, "bắt buộc", "batbuoc", "isrequired", "required"),
                findColIndex(colMap, "thuộc tính hệ thống", "thuoctinhhethong", "issystem", "system"),
                logCol);
    }

    private void writeLogHeader(Workbook workbook, Row headerRow, int logCol) {
        Cell headerLogCell = headerRow.getCell(logCol);
        if (headerLogCell == null) {
            headerLogCell = headerRow.createCell(logCol);
        }
        headerLogCell.setCellValue(messageHelper.getMessage("goodsAttribute.import.log.header"));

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
        headerLogCell.setCellStyle(headerStyle);
    }

    /** Style ô kết quả: chữ đậm theo màu (xanh = thành công, đỏ = lỗi), xuống dòng, viền mảnh. */
    private CellStyle createLogResultStyle(Workbook workbook, IndexedColors color) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setColor(color.getIndex());
        font.setBold(true);
        style.setFont(font);
        style.setWrapText(true);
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

    private String cellText(ImportRun run, Row row, Integer col, String defaultValue) {
        return col != null ? run.formatter.formatCellValue(row.getCell(col)).trim() : defaultValue;
    }

    private void processImportRow(Row row, int r, ImportRun run) {
        if (row == null) {
            return;
        }
        ImportColumns cols = run.cols;
        String rawCode = run.formatter.formatCellValue(row.getCell(cols.codeCol()));
        String code = normalizeCode(rawCode);
        String name = run.formatter.formatCellValue(row.getCell(cols.nameCol())).trim();
        String rawType = run.formatter.formatCellValue(row.getCell(cols.typeCol())).trim();

        if (ValidationUtils.isNullOrBlank(rawCode) && ValidationUtils.isNullOrBlank(name) && ValidationUtils.isNullOrBlank(rawType)) {
            return;
        }
        run.totalRows++;

        List<String> rowErrors = new ArrayList<>();
        validateImportCode(code, rowErrors);

        validateImportName(name, rowErrors);

        if (ValidationUtils.isNullOrBlank(rawType)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.dataType.required"));
        }

        String normType = !ValidationUtils.isNullOrBlank(rawType) ? normalizeDataType(rawType) : TYPE_TEXT;

        List<GoodsAttributeValue> parsedValues = new ArrayList<>();
        if (isValuelistType(normType)) {
            parseValueList(cellText(run, row, cols.valueListCol(), ""), rowErrors, parsedValues);
        }

        String unit = cellText(run, row, cols.unitCol(), "");
        if (unit.length() > MAX_MEASURE_UNIT) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.measureUnit.maxLength", MAX_MEASURE_UNIT));
        }

        String desc = cellText(run, row, cols.descCol(), "");
        if (desc.length() > 1000) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.description.maxLength", 1000));
        }

        Cell logCell = row.getCell(cols.logCol());
        if (logCell == null) {
            logCell = row.createCell(cols.logCol());
        }

        int rowNum = r + 1;
        if (!rowErrors.isEmpty()) {
            run.errorCount++;
            String joined = String.join("; ", rowErrors);
            logCell.setCellValue(messageHelper.getMessage("goodsAttribute.import.log.errorPrefix", joined));
            logCell.setCellStyle(run.errorStyle);
            addImportErrorDetail(run, rowNum, code, joined);
            return;
        }

        ImportRowData data = new ImportRowData(row, rowNum, code, name, normType, unit, desc, parsedValues);
        try {
            saveImportedRow(run, data, logCell);
        } catch (Exception ex) {
            log.error("Lỗi khi lưu bản ghi dòng {}: ", rowNum, ex);
            run.errorCount++;
            String dbErrMsg = messageHelper.getMessage("goodsAttribute.import.log.dbError",
                    (ex.getMessage() != null ? ex.getMessage() : ""));
            logCell.setCellValue(dbErrMsg);
            logCell.setCellStyle(run.errorStyle);
            addImportErrorDetail(run, rowNum, code, dbErrMsg);
        }
    }

    private void addImportErrorDetail(ImportRun run, int rowNum, String code, String detail) {
        String codeSnippet = code.isEmpty() ? "" : messageHelper.getMessage("goodsAttribute.import.log.codeSnippet", code);
        run.errorDetails.add(messageHelper.getMessage("goodsAttribute.import.log.rowDetail", rowNum, codeSnippet, detail));
    }

    private void validateImportCode(String code, List<String> rowErrors) {
        if (ValidationUtils.isNullOrBlank(code)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.code.required"));
        } else if (code.length() > 50) {
            // DTNN_2026_PM-153: BA chốt mã thuộc tính tối đa 50; DB đã nới VARCHAR2(50).
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.code.maxLength", 50));
        } else if (!CODE_PATTERN.matcher(code).matches()) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.code.invalidPattern"));
        }
    }

    private void validateImportName(String name, List<String> rowErrors) {
        if (ValidationUtils.isNullOrBlank(name)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.name.required"));
        } else if (name.length() > 100) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.name.maxLength", 100));
        }
    }

    /** Phân tích cột "Danh sách giá trị" dạng {@code ma:nhan; ma:nhan}; lỗi gom vào rowErrors, giá trị hợp lệ vào parsedValues. */
    private void parseValueList(String rawValueList, List<String> rowErrors, List<GoodsAttributeValue> parsedValues) {
        if (ValidationUtils.isNullOrBlank(rawValueList)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.required"));
            return;
        }
        Set<String> seenCodes = new HashSet<>();
        int sortOrder = 1;
        boolean hasValidItem = false;
        for (String rawItem : rawValueList.split(";")) {
            String item = rawItem.trim();
            if (!item.isEmpty()) {
                hasValidItem = true;
                GoodsAttributeValue parsed = parseValueItem(item, sortOrder, seenCodes, rowErrors);
                if (parsed != null) {
                    parsedValues.add(parsed);
                    sortOrder++;
                }
            }
        }
        if (!hasValidItem) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.required"));
        }
    }

    /** Một mục {@code ma:nhan}; thiếu dấu ':' thì báo lỗi và trả null (không thêm vào danh sách). */
    private GoodsAttributeValue parseValueItem(String item, int sortOrder, Set<String> seenCodes,
                                               List<String> rowErrors) {
        int colonIdx = item.indexOf(':');
        if (colonIdx < 0) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.missingColon", item));
            return null;
        }
        String vCode = item.substring(0, colonIdx).trim();
        String vLabel = item.substring(colonIdx + 1).trim();

        if (ValidationUtils.isNullOrBlank(vCode)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.codeEmpty", item));
        } else if (vCode.length() > MAX_VALUE_CELL) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.codeMaxLength", vCode, MAX_VALUE_CELL));
        } else if (!seenCodes.add(vCode.toUpperCase())) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.codeDuplicate", vCode));
        }

        if (ValidationUtils.isNullOrBlank(vLabel)) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.labelEmpty", item));
        } else if (vLabel.length() > MAX_VALUE_CELL) {
            rowErrors.add(messageHelper.getMessage("goodsAttribute.validation.valueList.labelMaxLength", vLabel, MAX_VALUE_CELL));
        }

        return GoodsAttributeValue.builder()
                .valueCode(vCode)
                .valueLabel(vLabel)
                .sortOrder(sortOrder)
                .status(1)
                .build();
    }

    /** Lưu một dòng import hợp lệ (tạo mới hoặc cập nhật theo mã) và ghi kết quả thành công vào ô log. */
    private void saveImportedRow(ImportRun run, ImportRowData data, Cell logCell) {
        ImportAttrs attrs = readImportAttrs(run, data.row());

        Optional<GoodsAttribute> existingOpt = repo.findByAttributeCode(data.code());
        boolean isUpdate = existingOpt.isPresent();
        GoodsAttribute entity = isUpdate
                ? applyImportUpdate(existingOpt.get(), data, attrs)
                : newImportEntity(data, attrs);

        boolean valuelist = isValuelistType(data.normType());
        GoodsAttribute saved = goodsAttributeImportRowService.saveImportRow(entity, data.values(), valuelist);
        run.successCount++;
        logCell.setCellValue(messageHelper.getMessage(isUpdate
                ? "goodsAttribute.import.log.successUpdated"
                : "goodsAttribute.import.log.successCreated"));
        logCell.setCellStyle(run.successStyle);
        GoodsAttributeDto savedDto = goodsAttributeMapper.toDto(saved);
        if (valuelist) {
            savedDto.setValues(goodsAttributeMapper.toValueDtos(data.values()));
        }
        run.successList.add(savedDto);
    }

    private ImportAttrs readImportAttrs(ImportRun run, Row row) {
        ImportColumns cols = run.cols;
        String appliedRaw = cellText(run, row, cols.appliedCol(), "");
        String statusRaw = cellText(run, row, cols.statusCol(), "Hiệu lực");
        String reqStr = cellText(run, row, cols.reqCol(), "0");
        String sysStr = cellText(run, row, cols.sysCol(), "0");

        String statusLower = statusRaw.toLowerCase();
        int statusVal = statusLower.contains("hết") || statusLower.contains("het") || "0".equals(statusRaw) ? 0 : 1;
        int reqVal = isTruthy(reqStr) ? 1 : 0;
        int sysVal = isTruthy(sysStr) ? 1 : 0;

        return new ImportAttrs(resolveGoodsCategoryId(appliedRaw), statusVal, reqVal, sysVal);
    }

    private GoodsAttribute applyImportUpdate(GoodsAttribute entity, ImportRowData data, ImportAttrs attrs) {
        entity.setAttributeName(data.name());
        entity.setDataType(data.normType());
        entity.setMeasureUnit(data.unit());
        entity.setDescription(data.desc());
        entity.setGoodsCategoryId(attrs.goodsCategoryId());
        // File import không có cột Tên hàng: loại hàng mới không còn chứa mặt hàng đã chọn
        // thì đưa Tên hàng về "Tất cả", tránh cặp loại hàng / tên hàng lệch nhau (luật của resolveGoodsId).
        Long newCategoryId = attrs.goodsCategoryId();
        if (entity.getGoodsId() != null && newCategoryId != null) {
            goodsRepository.findById(entity.getGoodsId())
                    .filter(g -> !newCategoryId.equals(g.getGoodsCategoryId()))
                    .ifPresent(g -> entity.setGoodsId(null));
        }
        entity.setIsRequired(attrs.reqVal());
        if (entity.getIsSystem() == null || entity.getIsSystem() == 0) {
            entity.setIsSystem(attrs.sysVal());
        }
        entity.setStatus(attrs.statusVal());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setUpdatedBy(CoreUtils.getUsername());
        return entity;
    }

    private GoodsAttribute newImportEntity(ImportRowData data, ImportAttrs attrs) {
        return GoodsAttribute.builder()
                .attributeCode(data.code())
                .attributeName(data.name())
                .dataType(data.normType())
                .measureUnit(data.unit())
                .description(data.desc())
                .goodsCategoryId(attrs.goodsCategoryId())
                .isRequired(attrs.reqVal())
                .isSystem(attrs.sysVal())
                .status(attrs.statusVal())
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .createdBy(CoreUtils.getUsername())
                .updatedAt(LocalDateTime.now(ZoneId.systemDefault()))
                .updatedBy(CoreUtils.getUsername())
                .build();
    }

    private String findColKey(Map<String, Integer> colMap, String... aliases) {
        for (String a : aliases) {
            if (colMap.containsKey(a.toLowerCase())) return a.toLowerCase();
        }
        return null;
    }

    private Integer findColIndex(Map<String, Integer> colMap, String... aliases) {
        for (String a : aliases) {
            Integer idx = colMap.get(a.toLowerCase());
            if (idx != null) return idx;
        }
        return null;
    }

    private boolean isTruthy(String str) {
        if (str == null) return false;
        String s = str.trim().toLowerCase();
        return "1".equals(s) || "true".equals(s) || "có".equals(s) || "yes".equals(s);
    }

    private boolean isLogResultColumn(String headerVal) {
        String cleaned = headerVal.trim().toLowerCase();
        if (LOG_RESULT_HEADER_ALIASES.contains(cleaned)) {
            return true;
        }
        try {
            String logHeaderConfig = messageHelper.getMessage("goodsAttribute.import.log.header");
            if (logHeaderConfig != null && logHeaderConfig.trim().equalsIgnoreCase(cleaned)) {
                return true;
            }
        } catch (Exception ignored) {
            // Không đọc được tiêu đề cấu hình thì chỉ dựa vào các alias cố định bên dưới.
        }
        return cleaned.startsWith("kết quả") || cleaned.startsWith("ket qua") || cleaned.startsWith("import result");
    }

    /** Ngày cho file Excel xuất ra — dd/MM/yyyy, chỉ ngày (BR7 tài liệu BA). Rỗng nếu chưa có. */
    private String formatExportDate(LocalDateTime value) {
        return value == null ? "" : value.format(EXPORT_DATE_FORMAT);
    }

    @Override
    public byte[] exportToExcel(List<GoodsAttributeDto> listData) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Thuoc_tinh_VTTB");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(headerFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerCellStyle.setAlignment(HorizontalAlignment.CENTER);
            headerCellStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            String[] exportHeaders = getExportHeaders();
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < exportHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(exportHeaders[i]);
                cell.setCellStyle(headerCellStyle);
            }

            Map<Long, List<GoodsAttributeValue>> valuesByAttrId = loadValuesByAttrId(listData);

            int rowIdx = 1;
            for (GoodsAttributeDto dto : listData) {
                writeExportRow(sheet.createRow(rowIdx++), dto, valuesByAttrId);
            }

            for (int i = 0; i < exportHeaders.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Lỗi khi xuất file Excel: ", ex);
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.export.error", ex.getMessage()));
        }
    }

    /** Nạp trước values (STATUS = 1) cho các thuộc tính dạng danh sách, gom theo attributeId. */
    private Map<Long, List<GoodsAttributeValue>> loadValuesByAttrId(List<GoodsAttributeDto> listData) {
        List<Long> valuelistIds = listData.stream()
                .filter(d -> d.getId() != null && isValuelistType(d.getDataType()))
                .map(GoodsAttributeDto::getId)
                .toList();
        if (valuelistIds.isEmpty()) {
            return new HashMap<>();
        }
        return goodsAttributeValueRepository
                .findByAttributeIdInAndStatusOrderBySortOrderAsc(valuelistIds, 1).stream()
                .collect(Collectors.groupingBy(GoodsAttributeValue::getAttributeId));
    }

    private void writeExportRow(Row row, GoodsAttributeDto dto, Map<Long, List<GoodsAttributeValue>> valuesByAttrId) {
        row.createCell(0).setCellValue(dto.getAttributeCode() != null ? dto.getAttributeCode() : "");
        row.createCell(1).setCellValue(dto.getAttributeName() != null ? dto.getAttributeName() : "");
        row.createCell(2).setCellValue(formatDataType(dto.getDataType()));
        row.createCell(3).setCellValue(buildExportValueList(dto, valuesByAttrId));
        row.createCell(4).setCellValue(dto.getMeasureUnit() != null ? dto.getMeasureUnit() : "");
        row.createCell(5).setCellValue(dto.getGoodsCategoryName() != null && !dto.getGoodsCategoryName().isEmpty()
                ? dto.getGoodsCategoryName() : messageHelper.getMessage("goodsAttribute.goodsCategory.all"));
        row.createCell(6).setCellValue(messageHelper.getMessage(dto.getStatus() != null && dto.getStatus() == 1
                ? MSG_STATUS_ACTIVE
                : "goodsAttribute.status.inactive"));
        row.createCell(7).setCellValue(dto.getDescription() != null ? dto.getDescription() : "");
        row.createCell(8).setCellValue(yesNo(dto.getIsRequired()));
        row.createCell(9).setCellValue(yesNo(dto.getIsSystem()));

        // DTNN_2026_PM-145: Ngày cập nhật / Người cập nhật.
        // Định dạng dd/MM/yyyy (chỉ ngày, không giờ) theo BR7 của tài liệu BA.
        row.createCell(10).setCellValue(formatExportDate(dto.getUpdatedAt()));
        row.createCell(11).setCellValue(dto.getUpdatedBy() != null ? dto.getUpdatedBy() : "");
    }

    private String yesNo(Integer flag) {
        return messageHelper.getMessage(flag != null && flag == 1 ? MSG_YES : MSG_NO);
    }

    /** Cột Danh sách giá trị (chỉ xuất cho kiểu danh sách), dạng {@code ma:nhan; ma:nhan;}. */
    private String buildExportValueList(GoodsAttributeDto dto, Map<Long, List<GoodsAttributeValue>> valuesByAttrId) {
        if (!isValuelistType(dto.getDataType())) {
            return "";
        }
        List<GoodsAttributeValueDto> valDtos = dto.getValues();
        if ((valDtos == null || valDtos.isEmpty()) && dto.getId() != null && valuesByAttrId.containsKey(dto.getId())) {
            valDtos = goodsAttributeMapper.toValueDtos(valuesByAttrId.get(dto.getId()));
        }
        if (valDtos == null || valDtos.isEmpty()) {
            return "";
        }
        return valDtos.stream()
                .filter(v -> v.getValueCode() != null && v.getValueLabel() != null)
                .map(v -> v.getValueCode().trim() + ":" + v.getValueLabel().trim())
                .collect(Collectors.joining("; ")) + ";";
    }

    @Override
    public byte[] generateTemplateExcel() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String sheetName = messageHelper.getMessage("goodsAttribute.template.sheetName");
            Sheet sheet = workbook.createSheet(sheetName != null ? sheetName : "Mau_nhap");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerCellStyle = workbook.createCellStyle();
            headerCellStyle.setFont(headerFont);
            headerCellStyle.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            headerCellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerCellStyle.setAlignment(HorizontalAlignment.CENTER);
            headerCellStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            String[] templateHeaders = getExportHeaders();
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < templateHeaders.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(templateHeaders[i]);
                cell.setCellStyle(headerCellStyle);
            }

            // Dòng mẫu 1: Thuộc tính dropdown
            Row sampleRow1 = sheet.createRow(1);
            sampleRow1.createCell(0).setCellValue("TT-MAU-01");
            sampleRow1.createCell(1).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample1.name"));
            sampleRow1.createCell(2).setCellValue(messageHelper.getMessage("goodsAttribute.dataType.dropdown"));
            sampleRow1.createCell(3).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample1.valueList"));
            sampleRow1.createCell(4).setCellValue("");
            sampleRow1.createCell(5).setCellValue(messageHelper.getMessage("goodsAttribute.goodsCategory.all"));
            sampleRow1.createCell(6).setCellValue(messageHelper.getMessage(MSG_STATUS_ACTIVE));
            sampleRow1.createCell(7).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample1.desc"));
            sampleRow1.createCell(8).setCellValue(messageHelper.getMessage(MSG_NO));
            sampleRow1.createCell(9).setCellValue(messageHelper.getMessage(MSG_NO));

            // Dòng mẫu 2: Thuộc tính số
            Row sampleRow2 = sheet.createRow(2);
            sampleRow2.createCell(0).setCellValue("TT-MAU-02");
            sampleRow2.createCell(1).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample2.name"));
            sampleRow2.createCell(2).setCellValue(messageHelper.getMessage("goodsAttribute.dataType.number"));
            sampleRow2.createCell(3).setCellValue("");
            sampleRow2.createCell(4).setCellValue("%");
            sampleRow2.createCell(5).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample2.goodsCategory"));
            sampleRow2.createCell(6).setCellValue(messageHelper.getMessage(MSG_STATUS_ACTIVE));
            sampleRow2.createCell(7).setCellValue(messageHelper.getMessage("goodsAttribute.template.sample2.desc"));
            sampleRow2.createCell(8).setCellValue(messageHelper.getMessage(MSG_YES));
            sampleRow2.createCell(9).setCellValue(messageHelper.getMessage(MSG_NO));

            for (int i = 0; i < templateHeaders.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi tạo file Excel mẫu: ", e);
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.template.error", e.getMessage()));
        }
    }

    private void validateCommon(GoodsAttributeDto dto) {
        if (ValidationUtils.isNullOrBlank(dto.getAttributeCode())) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.code.required"));
        }
        // DTNN_2026_PM-153: BA chốt mã thuộc tính tối đa 50; DB đã nới VARCHAR2(50).
        if (dto.getAttributeCode().trim().length() > 50) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.code.maxLength", 50));
        }
        if (!CODE_PATTERN.matcher(dto.getAttributeCode()).matches()) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.code.invalidPattern"));
        }
        if (ValidationUtils.isNullOrBlank(dto.getAttributeName())) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.name.required"));
        }
        if (dto.getAttributeName().trim().length() > 100) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.name.maxLength", 100));
        }
        if (ValidationUtils.isNullOrBlank(dto.getDataType())) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.dataType.required"));
        }
        if (dto.getMeasureUnit() != null && dto.getMeasureUnit().trim().length() > MAX_MEASURE_UNIT) {
            throw new ValidationException(
                    messageHelper.getMessage("goodsAttribute.validation.measureUnit.maxLength", MAX_MEASURE_UNIT));
        }
        if (dto.getDescription() != null && dto.getDescription().trim().length() > 1000) {
            throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.description.maxLength", 1000));
        }
        validateAttachmentContents(dto.getFileDinhKem());
    }

    private void validateAttachmentContents(List<GoodsAttributeAttachmentDto> attachments) {
        if (attachments == null) {
            return;
        }
        for (GoodsAttributeAttachmentDto att : attachments) {
            if (att != null && att.getContent() != null && att.getContent().trim().length() > MAX_ATTACHMENT_CONTENT) {
                throw new ValidationException(messageHelper.getMessage(
                        "goodsAttribute.validation.attachmentContent.maxLength", MAX_ATTACHMENT_CONTENT));
            }
        }
    }

    private void validateValues(List<GoodsAttributeValueDto> valueDtos) {
        if (CollectionUtils.isEmpty(valueDtos)) return;
        Set<String> seenCodes = new HashSet<>();
        for (GoodsAttributeValueDto v : valueDtos) {
            if (ValidationUtils.isNullOrBlank(v.getValueCode())) {
                throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.valueCode.required"));
            }
            if (ValidationUtils.isNullOrBlank(v.getValueLabel())) {
                throw new ValidationException(messageHelper.getMessage("goodsAttribute.validation.valueLabel.required"));
            }
            if (v.getValueCode().trim().length() > MAX_VALUE_CELL) {
                throw new ValidationException(
                        messageHelper.getMessage("goodsAttribute.validation.valueCode.maxLength", MAX_VALUE_CELL));
            }
            if (v.getValueLabel().trim().length() > MAX_VALUE_CELL) {
                throw new ValidationException(
                        messageHelper.getMessage("goodsAttribute.validation.valueLabel.maxLength", MAX_VALUE_CELL));
            }
            String codeUpper = v.getValueCode().trim().toUpperCase();
            if (!seenCodes.add(codeUpper)) {
                throw new ValidationException(
                        messageHelper.getMessage("goodsAttribute.validation.valueCode.duplicate", v.getValueCode()));
            }
        }
    }

    @Override
    public List<GoodsAttributeDto> getAttributesByGoodsCategoryId(Long goodsCategoryId) {
        List<GoodsAttribute> attributes = repo.findApplicableAttributes(goodsCategoryId, null, null, 1);
        List<GoodsAttributeDto> result = attributes.stream()
                .map(attribute -> {
                    GoodsAttributeDto dto = goodsAttributeMapper.toDto(attribute);
                    populateMetadata(attribute, dto);
                    return dto;
                })
                .toList();

        Map<Long, List<GoodsAttributeValue>> valuesByAttrId = loadValuesByAttrId(result);
        for (GoodsAttributeDto dto : result) {
            if (isValuelistType(dto.getDataType())) {
                List<GoodsAttributeValue> values = valuesByAttrId.getOrDefault(dto.getId(), Collections.emptyList());
                dto.setValues(goodsAttributeMapper.toValueDtos(values));
            }
        }
        return result;
    }

    @Override
    public List<GoodsAttributeDto> getAttributesByGoodsId(Long goodsId) {
        Goods goods = goodsRepository.findById(goodsId).orElse(null);
        if (goods == null) {
            return Collections.emptyList();
        }
        Long parentGoodsId = goods.getParentId();
        List<GoodsAttribute> attributes = repo.findApplicableAttributes(
                goods.getGoodsCategoryId(), goods.getGoodsId(), parentGoodsId, 1);
        return attributes.stream().map(goodsAttributeMapper::toDto).toList();
    }

}
