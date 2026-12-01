package com.fis.category.service.impl;

import com.fis.category.repository.GoodsCategoryRepository;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.constants.AppConstants;
import com.fis.category.dto.RegulationTypeDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.RegulationType;
import com.fis.category.enums.StandardType;
import com.fis.category.model.mapper.RegulationTypeMapper;
import com.fis.category.model.request.DocumentReq;
import com.fis.category.model.request.RegulationTypeAttachmentReq;
import com.fis.category.model.request.RegulationTypeFilterRequest;
import com.fis.category.model.request.RegulationTypeReq;
import com.fis.category.model.response.DocumentRes;
import com.fis.category.model.response.RegulationTypeAttachmentRes;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.RegulationTypeRepository;
import com.fis.category.service.DocumentService;
import com.fis.category.service.RegulationTypeService;
import com.fis.category.specification.RegulationTypeSpecification;
import com.fis.category.util.RegulationTypeExcelUtil;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import com.fis.core.util.CoreUtils;
import com.fis.category.entity.DocumentLink;
import org.springframework.web.multipart.MultipartFile;

import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.function.Predicate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegulationTypeServiceImpl extends BaseServiceImpl<RegulationType, Long, RegulationTypeRepository> implements RegulationTypeService {
    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]+$");
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final RegulationTypeMapper regulationTypeMapper;
    private final RegulationTypeRepository regulationTypeRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final DocumentRepository documentRepository;
    private final DocumentService documentService;
    private final MessageHelper messageHelper;
    private final ApDomainRepository apDomainRepository;
    private final RegulationTypeExcelUtil regulationTypeExcelUtil;
    private final PlatformTransactionManager transactionManager;

    /** Dung lượng tối đa mỗi file đính kèm (MB) theo tài liệu danh mục QCVN-TCVN */
    private static final long MAX_ATTACHMENT_SIZE_MB = 20;
    private static final long MAX_ATTACHMENT_SIZE_BYTES = MAX_ATTACHMENT_SIZE_MB * 1024 * 1024;
    private static final String DOC_CODE = "docCode";
    private static final String MSG_SYMBOL_DUPLICATE = "regulationType.validation.symbol.duplicate";
    private static final String DOMAIN_MINISTRY = "MINISTRY";
    private static final String DOMAIN_ISSUINGBODY = "ISSUINGBODY";

    @Override
    @Transactional
    public PageableResponse<RegulationTypeDto> searchRegulationType(SearchRequest<RegulationTypeFilterRequest> request) {
        RegulationTypeFilterRequest filterRequest = request.getFilter() != null ? request.getFilter()
                : new RegulationTypeFilterRequest();

        Specification<RegulationType> specification = RegulationTypeSpecification.hasStandardType(filterRequest.getStandardType())
                .and(RegulationTypeSpecification.hasIssuerCode(filterRequest.getIssuerCode()))
                .and(RegulationTypeSpecification.hasStatus(filterRequest.getStatus()))
                .and(RegulationTypeSpecification.hasKeyword(filterRequest.getKeyword()));

        int page = 0;
        int pageSize = 10;

        if(request.getPagination() != null){
            // Frontend gửi page 1-based, chuyển về 0-based cho Spring
            page = Math.max(0, request.getPagination().getPage() - 1);
            pageSize = request.getPagination().getSize();
        }

        Sort defaultSort = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc(DOC_CODE));

        Pageable pageable = PageRequest.of(page, pageSize, defaultSort);

        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, pageSize, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<RegulationType> result = regulationTypeRepository.findAll(specification, pageable);

        // Map entity -> DTO (không có documentLinks ở bước này)
        List<RegulationTypeDto> content = result.getContent().stream()
                .map(regulationTypeMapper::toRegulationTypeDto)
                .toList();

        enrichIssuerNames(content);

        // Batch-fetch toàn bộ documentLinks cho tất cả record trong trang — tránh N+1
        List<Long> ids = result.getContent().stream()
                .map(RegulationType::getId)
                .toList();

        if (!ids.isEmpty()) {
            List<RegulationTypeAttachmentRes> attachments = documentLinkRepository
                    .findAttachmentsByObjectTypeAndObjectIds(AppConstants.ObjectType.REGULATION_TYPES, ids);

            // Group attachments theo objectId
            Map<Long, List<RegulationTypeAttachmentRes>> attachmentMap = attachments.stream()
                    .collect(Collectors.groupingBy(RegulationTypeAttachmentRes::getObjectId));

            // Gắn documentLinks vào từng DTO
            content.forEach(dto -> dto.setDocumentLinks(attachmentMap.getOrDefault(dto.getId(), Collections.emptyList())));
        }

        // PageableResponse trả về page number 0-based giống Spring
        return PageableResponse.<RegulationTypeDto>builder()
                .content(content)
                .pageNumber(result.getNumber()) // 0-based
                .totalPages(result.getTotalPages())
                .numberOfElements(result.getNumberOfElements())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .build();
    }


    @Override
    @Transactional
    public void deleteRegulationType(Long id) {
        RegulationType entity = regulationTypeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(messageHelper.getMessage("regulationType.delete.notFound", id)));

        entity.setStatus(0);
        entity.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        entity.setUpdatedBy(CoreUtils.getUsername());

        regulationTypeRepository.save(entity);
    }

    @Override
    @Transactional
    public RegulationTypeDto updateRegulationType(RegulationTypeReq request, List<MultipartFile> files){
        validate(request);

        if(ValidationUtils.isNull(request.getId())){
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.id.required"));
        }

        RegulationType entity = regulationTypeRepository.findById(request.getId())
                .orElseThrow(() -> new RuntimeException(messageHelper.getMessage("regulationType.delete.notFound", request.getId())));

        // Bản ghi Hết hiệu lực (status = 0) chỉ được Xem, không thể cập nhật (đồng bộ quy ước danh mục)
        if (entity.getStatus() != null && entity.getStatus() == 0) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.status.inactiveReadonly"));
        }

        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsByCodeAndIdNot(request.getDocCode(), request.getId())))) {
            throw new ValidationException(
                    messageHelper.getMessage("regulationType.validation.docCode.duplicate", request.getDocCode()));
        }

        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsBySymbolAndIdNot(request.getSymbol(), request.getId())))) {
            throw new ValidationException(
                    messageHelper.getMessage(MSG_SYMBOL_DUPLICATE, request.getSymbol()));
        }

        // Cập nhật các trường từ request
        try {
            entity.setStandardType(StandardType.fromString(request.getStandardType(), messageHelper));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }
        entity.setStandardTypeOther(request.getStandardTypeOther());
        entity.setDocName(request.getDocName());
        entity.setSymbol(request.getSymbol());
        entity.setGoodsCategoryId(quyVeCategoryId(request.getGoodClassName()));
        entity.setIssuerCode(quyVeIssuerCode(request.getIssuerCode()));
        entity.setIssuedDate(request.getIssuedDate());
        entity.setEffectiveDate(request.getEffectiveDate());
        entity.setCircularNo(cleanText(request.getCircularNo()));
        entity.setCircularEffectiveDate(request.getCircularEffectiveDate());
        if (request.getCircularIssuerCode() != null && !request.getCircularIssuerCode().equals(entity.getCircularIssuerCode())) {
            entity.setCircularIssuerCode(quyVeCircularIssuerCode(request.getCircularIssuerCode()));
        } else if (request.getCircularIssuerCode() == null) {
            entity.setCircularIssuerCode(null);
        }
        entity.setNote(request.getNote());
        // Giữ nguyên trạng thái của bản ghi (chỉ đổi trạng thái qua API xóa mềm)
        entity.setStatus(entity.getStatus());

        entity.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        entity.setUpdatedBy(CoreUtils.getUsername());

        List<RegulationTypeAttachmentReq> safeReqLinks = Optional.ofNullable(request.getDocumentLinks()).orElse(Collections.emptyList());
        List<MultipartFile> safeFiles = Optional.ofNullable(files).orElse(Collections.emptyList());
        validateAttachmentRows(safeReqLinks, safeFiles);

        RegulationType updated = regulationTypeRepository.save(entity);

        // Xử lý lưu các link document đính kèm + upload files
        updateDocumentLinks(updated.getId(), safeReqLinks, safeFiles);

        RegulationTypeDto result = regulationTypeMapper.toRegulationTypeDto(updated);
        // Set ngược lại links mới vào result để trả về UI
        result.setDocumentLinks(documentLinkRepository
                    .findAttachmentsByObjectTypeAndObjectIds(AppConstants.ObjectType.REGULATION_TYPES,
                            Collections.singletonList(updated.getId())));
        enrichIssuerNames(result);

        return result;
    }

    private void updateDocumentLinks(Long regulationTypeId, List<RegulationTypeAttachmentReq> requestedLinks, List<MultipartFile> files) {
        String objectType = AppConstants.ObjectType.REGULATION_TYPES;

        // 1. Lấy danh sách link đang có trong DB
        List<DocumentLink> existingLinks = documentLinkRepository.findByObjectTypeAndObjectId(objectType, regulationTypeId);

        List<RegulationTypeAttachmentReq> safeReqLinks = Optional.ofNullable(requestedLinks).orElse(Collections.emptyList());
        List<MultipartFile> safeFiles = Optional.ofNullable(files).orElse(Collections.emptyList());

        // 0. Validate trước khi ghi DB: mỗi dòng mới (chưa có documentId) phải có file, file <= 20MB.
        //    FE gửi files theo đúng thứ tự các dòng mới -> file thứ i ứng với dòng mới thứ i.
        validateAttachmentRows(safeReqLinks, safeFiles);

        Set<Long> requestedDocIds = safeReqLinks.stream()
                .map(RegulationTypeAttachmentReq::getDocumentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // 1. Xóa các liên kết bị gỡ
        deleteRemovedLinks(existingLinks, requestedDocIds);

        // 2. XỬ LÝ DÒNG ĐÃ CÓ documentId (liên kết tài liệu sẵn có hoặc sao chép)
        linkExistingDocuments(regulationTypeId, objectType, existingLinks, safeReqLinks);

        // 3. XỬ LÝ DÒNG MỚI (chưa có documentId -> tạo Document + upload file)
        createAndLinkNewAttachments(regulationTypeId, objectType, safeReqLinks, safeFiles);

        // 4. CẬP NHẬT MÔ TẢ CHO BẢNG DOCUMENT (những document đã tồn tại)
        updateExistingDocumentDescriptions(requestedDocIds, safeReqLinks);
    }

    private void deleteRemovedLinks(List<DocumentLink> existingLinks, Set<Long> requestedDocIds) {
        List<DocumentLink> linksToDelete = existingLinks.stream()
                .filter(link -> !requestedDocIds.contains(link.getDocumentId()))
                .toList();

        if (linksToDelete.isEmpty()) {
            return;
        }

        List<Long> docIdsToDelete = linksToDelete.stream()
                .map(DocumentLink::getDocumentId)
                .toList();

        documentLinkRepository.deleteAll(linksToDelete);

        // Xóa mềm status = 0 cho các Document bị gỡ (chỉ khi không còn link nào khác trỏ tới)
        List<Long> orphanDocIds = docIdsToDelete.stream()
                .filter(docId -> documentLinkRepository.findByDocumentId(docId).isEmpty())
                .toList();
        if (!orphanDocIds.isEmpty()) {
            List<Document> docsToDisable = documentRepository.findAllById(orphanDocIds);
            docsToDisable.forEach(doc -> doc.setStatus(0));
            documentRepository.saveAll(docsToDisable);
        }
    }

    private void linkExistingDocuments(Long regulationTypeId, String objectType,
                                       List<DocumentLink> existingLinks,
                                       List<RegulationTypeAttachmentReq> safeReqLinks) {
        Set<Long> existingDocIds = existingLinks.stream()
                .map(DocumentLink::getDocumentId)
                .collect(Collectors.toSet());

        for (RegulationTypeAttachmentReq req : safeReqLinks) {
            if (req.getDocumentId() != null && !existingDocIds.contains(req.getDocumentId())) {
                DocumentLink newLink = DocumentLink.builder()
                        .documentId(req.getDocumentId())
                        .objectType(objectType)
                        .objectId(regulationTypeId)
                        .createdBy(CoreUtils.getUsername())
                        .createdAt(LocalDateTime.now(ZONE_VN))
                        .build();
                documentLinkRepository.save(newLink);
                existingDocIds.add(req.getDocumentId());
            }
        }
    }

    private void createAndLinkNewAttachments(Long regulationTypeId, String objectType,
                                             List<RegulationTypeAttachmentReq> safeReqLinks,
                                             List<MultipartFile> safeFiles) {
        int fileIndex = 0;
        for (RegulationTypeAttachmentReq req : safeReqLinks) {
            if (req.getDocumentId() != null) {
                continue;
            }

            MultipartFile file = safeFiles.get(fileIndex);
            fileIndex++;

            DocumentRes documentRes = createAttachmentDocument(req, file);

            DocumentLink newLink = DocumentLink.builder()
                    .documentId(documentRes.getDocumentId())
                    .objectType(objectType)
                    .objectId(regulationTypeId)
                    .createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZONE_VN))
                    .build();
            documentLinkRepository.save(newLink);
        }
    }

    private DocumentRes createAttachmentDocument(RegulationTypeAttachmentReq req, MultipartFile file) {
        String description = req.getContent();
        String fileName = req.getFileName();
        if (fileName == null || fileName.isBlank()) {
            fileName = file.getOriginalFilename();
        }

        DocumentReq docReq = DocumentReq.builder()
                .documentName(fileName != null && !fileName.isBlank() ? fileName : "Attachment")
                .documentType("ATTACHMENT")
                .description(description)
                .status(1)
                .build();

        DocumentRes documentRes = documentService.createDocument(docReq, Collections.singletonList(file));

        boolean uploaded = documentService.getFilesByDocumentId(documentRes.getDocumentId()).stream()
                .anyMatch(f -> f.getFilePath() != null && !f.getFilePath().isBlank());
        if (!uploaded) {
            throw new ValidationException(
                    messageHelper.getMessage("regulationType.validation.attachment.uploadFailed", file.getOriginalFilename()));
        }
        return documentRes;
    }

    private void updateExistingDocumentDescriptions(Set<Long> requestedDocIds,
                                                    List<RegulationTypeAttachmentReq> safeReqLinks) {
        if (requestedDocIds.isEmpty()) {
            return;
        }

        Map<Long, String> contentMap = safeReqLinks.stream()
                .filter(req -> req.getDocumentId() != null && req.getContent() != null)
                .collect(Collectors.toMap(
                        RegulationTypeAttachmentReq::getDocumentId,
                        RegulationTypeAttachmentReq::getContent,
                        (oldVal, newVal) -> newVal
                ));

        List<Document> docsToUpdate = documentRepository.findAllById(new ArrayList<>(requestedDocIds));
        boolean hasChange = false;
        for (Document doc : docsToUpdate) {
            String newContent = contentMap.get(doc.getDocumentId());
            if (newContent != null && !newContent.equals(doc.getDescription())) {
                doc.setDescription(newContent);
                hasChange = true;
            }
        }
        if (hasChange) {
            documentRepository.saveAll(docsToUpdate);
        }
    }

    /**
     * Validate các dòng đính kèm mới (chưa có documentId):
     * - Phải có file tương ứng (dòng không có file không được lưu)
     * - Dung lượng file không vượt quá {@link #MAX_ATTACHMENT_SIZE_MB} MB
     */
    private void validateAttachmentRows(List<RegulationTypeAttachmentReq> reqLinks, List<MultipartFile> files) {
        int fileIndex = 0;
        for (int i = 0; i < reqLinks.size(); i++) {
            RegulationTypeAttachmentReq linkReq = reqLinks.get(i);
            if (linkReq.getContent() != null && linkReq.getContent().length() > 500) {
                throw new ValidationException(messageHelper.getMessage(
                        "regulationType.validation.attachment.content.maxLength", i + 1, 500));
            }
            if (reqLinks.get(i).getDocumentId() != null) {
                continue;
            }
            MultipartFile file = fileIndex < files.size() ? files.get(fileIndex) : null;
            fileIndex++;
            if (file == null) {
                throw new ValidationException(
                        messageHelper.getMessage("regulationType.validation.attachment.fileRequired", i + 1));
            }
            if (file.isEmpty() || file.getSize() == 0) {
                throw new ValidationException(
                        messageHelper.getMessage("regulationType.validation.attachment.fileEmpty", i + 1));
            }
            if (file.getSize() > MAX_ATTACHMENT_SIZE_BYTES) {
                throw new ValidationException(messageHelper.getMessage(
                        "regulationType.validation.attachment.maxSize", file.getOriginalFilename(), MAX_ATTACHMENT_SIZE_MB));
            }
        }
    }

    /**
     * Chuẩn hoá chuỗi văn bản:
     * - Bỏ khoảng trắng 2 đầu
     * - Chuẩn hoá Unicode về dạng dựng sẵn NFC (tránh lỗi xung đột NFD từ bộ gõ)
     */
    private String cleanText(String s) {
        if (s == null) {
            return null;
        }
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFC);
    }

    /**
     * Validate request from client
     * @param dto
     */
    private void validate(RegulationTypeReq dto){
        if(ValidationUtils.isNull(dto)){
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.request.required"));
        }

        cleanRequestFields(dto);
        validateRequiredFields(dto);
        validateFieldLengthsAndPatterns(dto);
        validateDates(dto);
    }

    private void cleanRequestFields(RegulationTypeReq dto) {
        if(dto.getDocCode() != null) dto.setDocCode(cleanText(dto.getDocCode()));
        if(dto.getSymbol() != null) dto.setSymbol(cleanText(dto.getSymbol()));
        if(dto.getDocName() != null) dto.setDocName(cleanText(dto.getDocName()));
        if(dto.getStandardTypeOther() != null) dto.setStandardTypeOther(cleanText(dto.getStandardTypeOther()));
        if(dto.getNote() != null) dto.setNote(cleanText(dto.getNote()));
        if(dto.getCircularNo() != null) dto.setCircularNo(cleanText(dto.getCircularNo()));
        if(dto.getCircularIssuerCode() != null) dto.setCircularIssuerCode(cleanText(dto.getCircularIssuerCode()));
    }

    private void validateRequiredFields(RegulationTypeReq dto) {
        if (ValidationUtils.isBlank(dto.getDocCode())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.required"));
        }

        validateStandardTypeField(dto);

        if (ValidationUtils.isBlank(dto.getSymbol())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.symbol.required"));
        }

        if (ValidationUtils.isBlank(dto.getDocName())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docName.required"));
        }

        // Bỏ bắt buộc goodClassName (theo đặc tả danh-muc-QCVN-TCVN.md & commit 9e414849)

        if (ValidationUtils.isBlank(dto.getIssuerCode())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.issuerCode.required"));
        }

        if (ValidationUtils.isNull(dto.getIssuedDate())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.issuedDate.required"));
        }

        if (ValidationUtils.isNull(dto.getEffectiveDate())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.effectiveDate.required"));
        }
    }

    private void validateStandardTypeField(RegulationTypeReq dto) {
        if (ValidationUtils.isBlank(dto.getStandardType())) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardType.required"));
        }

        if (isStandardTypeOther(dto.getStandardType())) {
            if (ValidationUtils.isBlank(dto.getStandardTypeOther())) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardTypeOther.required"));
            }
            return;
        }

        dto.setStandardTypeOther(null);
    }

    private boolean isStandardTypeOther(String standardType) {
        return StandardType.Khac.name().equalsIgnoreCase(standardType)

                || StandardType.Khac.getLabel().equalsIgnoreCase(standardType);
    }

    private void validateFieldLengthsAndPatterns(RegulationTypeReq dto) {
        if (dto.getDocCode() != null) {
            if (dto.getDocCode().length() > 100) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.maxLength", 100));
            }
            if (!CODE_PATTERN.matcher(dto.getDocCode().trim()).matches()) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.pattern"));
            }
        }

        if (dto.getSymbol() != null && dto.getSymbol().length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.symbol.maxLength", 100));
        }

        if (dto.getDocName() != null && dto.getDocName().length() > 255) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docName.maxLength", 255));
        }

        if (dto.getStandardTypeOther() != null && dto.getStandardTypeOther().length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardTypeOther.maxLength", 100));
        }

        if (dto.getCircularNo() != null && dto.getCircularNo().length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.circularNo.maxLength", 100));
        }

        if (dto.getNote() != null && dto.getNote().length() > 1000) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.note.maxLength", 1000));
        }
    }

    private void validateDates(RegulationTypeReq dto) {
        if(dto.getEffectiveDate().isBefore(dto.getIssuedDate())){
            throw new ValidationException(
                messageHelper.getMessage("regulationType.validation.effectiveDate.beforeIssuedDate"));
        }
    }

    /**
     * Lấy danh sách các loại tiêu chuẩn từ StandardType enum
     * Trả về List<Map<String, String>> với code=enum name, name=label
     * Frontend sẽ map thành [{label, value}, ...]
     *
     * @return List<Map<String, String>> - [{"code": "QCVN", "name": "QCVN"}, {"code": "TCVN", "name": "TCVN"}, ...]
     */
    @Override
    public List<Map<String, String>> getStandardTypes() {
        return java.util.Arrays.stream(StandardType.values())
                .map(type -> Map.of(
                    "code", type.name(),      // QCVN, TCVN, LUAT, NGHI_DINH, ...
                    "name", type.getLabel()   // QCVN, TCVN, Luật, Nghị định, ...
                ))
                .toList();
    }

    @Override
    @Transactional
    public RegulationTypeDto createRegulationType(RegulationTypeReq request, List<MultipartFile> files) {
        validate(request);

        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsBySymbol(request.getSymbol())))) {
            throw new ValidationException(
                    messageHelper.getMessage(MSG_SYMBOL_DUPLICATE, request.getSymbol()));
        }

        StandardType standardType;
        try {
            standardType = StandardType.fromString(request.getStandardType(), messageHelper);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }
        
        String docCode = request.getDocCode();
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsByCodeAndIdNot(docCode, -1L)))) {
            throw new ValidationException(
                    messageHelper.getMessage("regulationType.validation.docCode.duplicate", docCode));
        }

        RegulationType entity = RegulationType.builder()
                .docCode(docCode)
                .standardType(standardType)
                .standardTypeOther(request.getStandardTypeOther())
                .docName(request.getDocName())
                .symbol(request.getSymbol())
                .goodsCategoryId(quyVeCategoryId(request.getGoodClassName()))
                .issuerCode(quyVeIssuerCode(request.getIssuerCode()))
                .issuedDate(request.getIssuedDate())
                .effectiveDate(request.getEffectiveDate())
                .circularNo(cleanText(request.getCircularNo()))
                .circularEffectiveDate(request.getCircularEffectiveDate())
                .circularIssuerCode(quyVeCircularIssuerCode(request.getCircularIssuerCode()))
                .note(request.getNote())
                .status(request.getStatus() != null ? request.getStatus() : 1)
                .createdAt(LocalDateTime.now(ZONE_VN))
                .createdBy(CoreUtils.getUsername())
                .updatedAt(LocalDateTime.now(ZONE_VN))
                .updatedBy(CoreUtils.getUsername())
                .build();

        List<RegulationTypeAttachmentReq> safeReqLinks = Optional.ofNullable(request.getDocumentLinks()).orElse(Collections.emptyList());
        List<MultipartFile> safeFiles = Optional.ofNullable(files).orElse(Collections.emptyList());
        validateAttachmentRows(safeReqLinks, safeFiles);

        RegulationType saved = regulationTypeRepository.save(entity);

        // Xử lý lưu các link document đính kèm + upload files
        updateDocumentLinks(saved.getId(), safeReqLinks, safeFiles);

        RegulationTypeDto result = regulationTypeMapper.toRegulationTypeDto(saved);
        result.setDocumentLinks(documentLinkRepository
                .findAttachmentsByObjectTypeAndObjectIds(AppConstants.ObjectType.REGULATION_TYPES,
                        Collections.singletonList(saved.getId())));
        enrichIssuerNames(result);

        return result;
    }

    /**
     * Mỗi dòng apply chạy bằng một transaction hoàn toàn độc lập với Propagation.REQUIRES_NEW.
     * Tránh việc BaseServiceImpl mang @Transactional(readOnly = true) làm các lệnh save không flush xuống DB,
     * đồng thời lỗi của một dòng không làm rollback các dòng khác đã thành công.
     */
    private TransactionTemplate createRowTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    /**
     * Import danh sách loại văn bản từ file Excel/CSV
     *
     * @param file File Excel/CSV
     * @return Map {success: số bản ghi thành công, failed: số bản ghi thất bại, errors: [{row, message}]}
     */
    @Override
    public Map<String, Object> importFromExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.file.empty"));
        }

        byte[] fileBytes = readFileBytes(file);
        List<Map<String, Object>> errors = new ArrayList<>();
        Map<Integer, String> rowResults = new HashMap<>();
        int[] counts = new int[2]; // [0] = successCount, [1] = failedCount

        try (InputStream inputStream = new ByteArrayInputStream(fileBytes)) {
            // Build mapping name → code từ AP_DOMAIN TYPE='MINISTRY' (case-insensitive)
            Map<String, String> issuerMapping = buildIssuerMapping();
            
            Map<String, Object> parseResult = regulationTypeExcelUtil.parseImportFile(inputStream, issuerMapping);
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) parseResult.get("rows");
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> parseErrors = (List<Map<String, Object>>) parseResult.get("errors");

            collectParseErrors(parseErrors, errors, rowResults, counts);

            if ((rows == null || rows.isEmpty()) && counts[1] == 0) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.file.empty"));
            }

            processImportRows(rows, errors, rowResults, counts);

        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to import file: ", e);
            throw new RuntimeException("Failed to import file: " + e.getMessage(), e);
        }

        Map<String, Object> result = buildImportSummaryResult(counts[0], counts[1], errors);
        attachImportLogFileIfErrors(result, fileBytes, rowResults, counts[1]);
        return result;
    }

    private byte[] readFileBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read file bytes: " + e.getMessage(), e);
        }
    }

    private void collectParseErrors(List<Map<String, Object>> parseErrors, List<Map<String, Object>> errors,
                                    Map<Integer, String> rowResults, int[] counts) {
        if (parseErrors == null) {
            return;
        }
        errors.addAll(parseErrors);
        counts[1] += parseErrors.size();
        for (Map<String, Object> parseErr : parseErrors) {
            Integer rowNum = (Integer) parseErr.get("row");
            String msg = (String) parseErr.get("message");
            if (rowNum != null) {
                rowResults.put(rowNum, msg != null ? msg : "Lỗi định dạng dữ liệu");
            }
        }
    }

    private void processImportRows(List<Map<String, Object>> rows, List<Map<String, Object>> errors,
                                   Map<Integer, String> rowResults, int[] counts) {
        if (rows == null) {
            return;
        }
        TransactionTemplate rowTransaction = createRowTransaction();
        for (Map<String, Object> rowData : rows) {
            processSingleImportRow(rowData, rowTransaction, errors, rowResults, counts);
        }
    }

    private void processSingleImportRow(Map<String, Object> rowData, TransactionTemplate rowTransaction,
                                        List<Map<String, Object>> errors, Map<Integer, String> rowResults, int[] counts) {
        Integer rowNum = (Integer) rowData.get("rowNumber");
        try {
            rowTransaction.execute(status -> {
                saveImportRow(rowData);
                return null;
            });
            counts[0]++;
            if (rowNum != null) {
                rowResults.put(rowNum, "Thành công");
            }
        } catch (Exception e) {
            log.error("Lỗi khi lưu bản ghi dòng {}: ", rowNum, e);
            counts[1]++;
            String errorMsg = extractErrorMessage(e);
            Map<String, Object> error = new HashMap<>();
            error.put("row", rowNum);
            error.put("message", errorMsg);
            errors.add(error);
            if (rowNum != null) {
                rowResults.put(rowNum, errorMsg);
            }
        }
    }

    private String extractErrorMessage(Exception e) {
        if (e instanceof org.springframework.transaction.TransactionSystemException && e.getCause() != null) {
            return e.getCause().getMessage();
        }
        return e.getMessage();
    }

    private Map<String, Object> buildImportSummaryResult(int successCount, int failedCount, List<Map<String, Object>> errors) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", successCount);
        result.put("failed", failedCount);
        if (!errors.isEmpty()) {
            result.put("errors", errors);
        }
        return result;
    }

    private void attachImportLogFileIfErrors(Map<String, Object> result, byte[] fileBytes,
                                             Map<Integer, String> rowResults, int failedCount) {
        if (failedCount <= 0 || fileBytes == null || fileBytes.length == 0) {
            return;
        }
        try {
            byte[] logBytes = regulationTypeExcelUtil.generateImportLogExcel(fileBytes, rowResults);
            if (logBytes != null && logBytes.length > 0) {
                String base64Content = Base64.getEncoder().encodeToString(logBytes);
                String fileName = "log_import_QCVN_TCVN_" + LocalDateTime.now(ZONE_VN).format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".xlsx";
                result.put("fileContent", base64Content);
                result.put("fileName", fileName);
            }
        } catch (Exception e) {
            log.error("Error generating import log excel: ", e);
        }
    }

    /**
     * Lưu từng dòng import vào DB (chạy trong transaction riêng biệt).
     * Dùng saveAndFlush để đảm bảo dữ liệu được ghi tức thì vào DB.
     */
    private void saveImportRow(Map<String, Object> rowData) {
        String docCode = (String) rowData.get(DOC_CODE);
        if (ValidationUtils.isBlank(docCode)) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.required"));
        }
        String cleanDocCode = docCode.trim();
        if (cleanDocCode.length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.maxLength", 100));
        }
        if (!CODE_PATTERN.matcher(cleanDocCode).matches()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.pattern"));
        }

        RegulationType entity = DataScopeContext.runUnscoped(() -> 
            regulationTypeRepository.findByDocCode(cleanDocCode).orElse(null)
        );

        String symbol = (String) rowData.get("symbol");
        String docName = (String) rowData.get("docName");
        if (docName != null && docName.length() > 255) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docName.maxLength", 255));
        }

        if (entity != null) {
            updateImportedRegulationType(entity, rowData, symbol);
        } else {
            insertImportedRegulationType(rowData, cleanDocCode, symbol);
        }
    }

    private void updateImportedRegulationType(RegulationType entity, Map<String, Object> rowData, String symbol) {
        final Long currentEntityId = entity.getId();
        // UPDATE / GHI ĐÈ: Cập nhật các trường từ file Excel
        if (symbol != null && Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsBySymbolAndIdNot(symbol, currentEntityId)))) {
            throw new ValidationException(messageHelper.getMessage(MSG_SYMBOL_DUPLICATE, symbol));
        }

        try {
            entity.setStandardType(StandardType.fromString((String) rowData.get("standardType"), messageHelper));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }
        entity.setStandardTypeOther((String) rowData.get("standardTypeOther"));
        entity.setSymbol(symbol);
        entity.setDocName((String) rowData.get("docName"));
        entity.setGoodsCategoryId(quyVeCategoryId((String) rowData.get("goodClassName")));
        entity.setIssuerCode(quyVeIssuerCode((String) rowData.get("issuerCode")));
        entity.setIssuedDate((LocalDateTime) rowData.get("issuedDate"));
        entity.setEffectiveDate((LocalDateTime) rowData.get("effectiveDate"));
        entity.setCircularNo((String) rowData.get("circularNo"));
        entity.setCircularEffectiveDate((LocalDateTime) rowData.get("circularEffectiveDate"));
        entity.setCircularIssuerCode(quyVeCircularIssuerCode((String) rowData.get("circularIssuerCode")));
        entity.setNote((String) rowData.get("note"));
        entity.setStatus(1); // Bản ghi ghi đè qua import luôn giữ trạng thái Hiệu lực (1)
        entity.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        entity.setUpdatedBy(CoreUtils.getUsername());

        regulationTypeRepository.saveAndFlush(entity);
    }

    private void insertImportedRegulationType(Map<String, Object> rowData, String docCode, String symbol) {
        // INSERT: Tạo mới record
        if (symbol != null && Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> regulationTypeRepository.existsBySymbol(symbol)))) {
            throw new ValidationException(messageHelper.getMessage(MSG_SYMBOL_DUPLICATE, symbol));
        }

        StandardType standardTypeForInsert;
        try {
            standardTypeForInsert = StandardType.fromString((String) rowData.get("standardType"), messageHelper);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }

        RegulationType newEntity = RegulationType.builder()
                .docCode(docCode)
                .standardType(standardTypeForInsert)
                .standardTypeOther((String) rowData.get("standardTypeOther"))
                .symbol((String) rowData.get("symbol"))
                .docName((String) rowData.get("docName"))
                .goodsCategoryId(quyVeCategoryId((String) rowData.get("goodClassName")))
                .issuerCode(quyVeIssuerCode((String) rowData.get("issuerCode")))
                .issuedDate((LocalDateTime) rowData.get("issuedDate"))
                .effectiveDate((LocalDateTime) rowData.get("effectiveDate"))
                .circularNo((String) rowData.get("circularNo"))
                .circularEffectiveDate((LocalDateTime) rowData.get("circularEffectiveDate"))
                .circularIssuerCode(quyVeCircularIssuerCode((String) rowData.get("circularIssuerCode")))
                .note((String) rowData.get("note"))
                .status(1)
                .createdAt(LocalDateTime.now(ZONE_VN))
                .createdBy(CoreUtils.getUsername())
                .updatedAt(LocalDateTime.now(ZONE_VN))
                .updatedBy(CoreUtils.getUsername())
                .build();

        regulationTypeRepository.saveAndFlush(newEntity);
    }

    /**
     * Generate Excel template cho import
     * File template có header + 1 dòng mẫu (dùng loại hàng có thật trong DB để dòng mẫu luôn hợp lệ)
     * 
     * @return byte[] - File Excel template
     */
    @Override
    public byte[] generateImportTemplate() {
        try {
            return regulationTypeExcelUtil.generateTemplate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate template: " + e.getMessage(), e);
        }
    }

    /**
     * Export danh sách loại văn bản ra file Excel
     * 
     * @param request Tham số filter (giống search)
     * @return byte[] - File Excel
     */
    @Override
    public byte[] exportToExcel(SearchRequest<RegulationTypeFilterRequest> request) {
        try {
            RegulationTypeFilterRequest filterRequest = request.getFilter() != null ? request.getFilter()
                    : new RegulationTypeFilterRequest();

            Specification<RegulationType> specification = RegulationTypeSpecification.hasStandardType(filterRequest.getStandardType())
                    .and(RegulationTypeSpecification.hasIssuerCode(filterRequest.getIssuerCode()))
                    .and(RegulationTypeSpecification.hasStatus(filterRequest.getStatus()))
                    .and(RegulationTypeSpecification.hasKeyword(filterRequest.getKeyword()));

            // Lấy tất cả dữ liệu match filter
            Sort sort = Sort.by(Sort.Order.asc(DOC_CODE));
            if (!CollectionUtils.isEmpty(request.getSorts())) {
                sort = JpaOrderUtils.buildSort(request.getSorts());
            }

            List<RegulationType> data = regulationTypeRepository.findAll(specification, sort);
            
            // Build reverse mapping: code → name (BTC → Bộ Tài chính)
            Map<String, String> reverseMapping = buildReverseIssuerMapping();
            
            return regulationTypeExcelUtil.exportData(data, reverseMapping);
            
        } catch (Exception e) {
            throw new RuntimeException("Failed to export data: " + e.getMessage(), e);
        }
    }
    
    /**
     * Build mapping name → code từ AP_DOMAIN cho cả 2 loại ('MINISTRY' và 'ISSUINGBODY')
     * dùng cho file Excel parse import ban đầu (RegulationTypeExcelUtil.parseImportFile).
     * Dùng TreeMap không phân biệt hoa thường để tra cứu chính xác ("Bộ tài chính", "bộ tài chính" -> "BTC").
     */
    private Map<String, String> buildIssuerMapping() {
        Map<String, String> mapping = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        addDomainsToIssuerMapping(mapping, DOMAIN_MINISTRY);
        addDomainsToIssuerMapping(mapping, DOMAIN_ISSUINGBODY);
        return mapping;
    }

    private Map<String, String> buildDomainMapping(String type) {
        Map<String, String> mapping = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        addDomainsToIssuerMapping(mapping, type);
        return mapping;
    }

    private void addDomainsToIssuerMapping(Map<String, String> mapping, String type) {
        List<ApDomain> domains = null;
        try {
            domains = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(type));
        } catch (Exception e) {
            log.warn("findByTypeActive failed for type {}: {}", type, e.getMessage());
        }
        if (domains != null) {
            for (ApDomain domain : domains) {
                if (domain.getName() != null) {
                    mapping.put(domain.getName().replace('\u00A0', ' ').trim(), domain.getCode().trim());
                }
                if (domain.getCode() != null) {
                    mapping.put(domain.getCode().replace('\u00A0', ' ').trim(), domain.getCode().trim());
                }
            }
        }
    }
    
    /**
     * Build reverse mapping: code → name từ AP_DOMAIN (TYPE='MINISTRY', 'ISSUINGBODY', 'CIRCULAR_ISSUER_CODE')
     * Tra cứu không lọc trạng thái (cả hiệu lực và hết hiệu lực) để hiển thị đúng tên của dữ liệu lịch sử đã lưu.
     * VD: {"BTC" → "Bộ Tài chính", "BCT" → "Bộ Công Thương", "TEST_DVBH_01" → "Đơn vị test 01", ...}
     */
    private Map<String, String> buildReverseIssuerMapping() {
        Map<String, String> mapping = new HashMap<>();
        addDomainsToReverseMapping(mapping, DOMAIN_MINISTRY);
        addDomainsToReverseMapping(mapping, DOMAIN_ISSUINGBODY);
        addDomainsToReverseMapping(mapping, "CIRCULAR_ISSUER_CODE");
        return mapping;
    }

    private void addDomainsToReverseMapping(Map<String, String> mapping, String type) {
        List<ApDomain> domains = null;
        try {
            domains = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeOrderByCodeAsc(type));
        } catch (Exception e) {
            log.warn("findByTypeOrderByCodeAsc not available for type {}: {}", type, e.getMessage());
        }
        if (CollectionUtils.isEmpty(domains)) {
            try {
                domains = DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(type));
            } catch (Exception e) {
                log.warn("findByTypeActive failed for type {}: {}", type, e.getMessage());
            }
        }
        if (domains != null) {
            for (ApDomain domain : domains) {
                if (domain.getCode() != null && domain.getName() != null) {
                    mapping.put(domain.getCode().trim(), domain.getName().trim());
                }
            }
        }
    }

    private void enrichIssuerNames(List<RegulationTypeDto> dtos) {
        if (CollectionUtils.isEmpty(dtos)) {
            return;
        }
        Map<String, String> reverseMapping = buildReverseIssuerMapping();
        for (RegulationTypeDto dto : dtos) {
            enrichSingleDto(dto, reverseMapping);
        }
    }

    private void enrichIssuerNames(RegulationTypeDto dto) {
        if (dto == null) {
            return;
        }
        Map<String, String> reverseMapping = buildReverseIssuerMapping();
        enrichSingleDto(dto, reverseMapping);
    }

    private void enrichSingleDto(RegulationTypeDto dto, Map<String, String> reverseMapping) {
        if (dto.getIssuerCode() != null && !dto.getIssuerCode().isBlank()) {
            String name = reverseMapping.get(dto.getIssuerCode().trim());
            if (name != null) {
                dto.setIssuerName(name);
            }
        }
        if (dto.getCircularIssuerCode() != null && !dto.getCircularIssuerCode().isBlank()) {
            String name = reverseMapping.get(dto.getCircularIssuerCode().trim());
            if (name != null) {
                dto.setCircularIssuerName(name);
            }
        }
    }

    /**
     * Quy Cơ quan ban hành (Tên hoặc Mã) -> ISSUER_CODE chuẩn ("Bộ Y tế" / "BYT" -> "BYT").
     * Lấy từ danh mục AP_DOMAIN (TYPE = 'MINISTRY') ĐANG HIỆU LỰC.
     */
    private String quyVeIssuerCode(String issuerCodeOrName) {
        return quyVeDomainCode(issuerCodeOrName, DOMAIN_MINISTRY, "regulationType.validation.issuerCode.invalid");
    }

    /**
     * Quy Đơn vị ban hành thông tư (Tên hoặc Mã) -> CIRCULAR_ISSUER_CODE chuẩn.
     * Lấy từ danh mục AP_DOMAIN (TYPE = 'ISSUINGBODY') ĐANG HIỆU LỰC.
     * Nếu nhập giá trị nhưng không có trong danh mục đang hiệu lực -> ném ValidationException để chặn import/lưu.
     */
    private String quyVeCircularIssuerCode(String circularIssuerCodeOrName) {
        return quyVeDomainCode(circularIssuerCodeOrName, DOMAIN_ISSUINGBODY, "regulationType.validation.circularIssuerCode.invalid");
    }

    private String quyVeDomainCode(String codeOrName, String domainType, String errorMsgKey) {
        if (codeOrName == null || codeOrName.isBlank()) {
            return null;
        }
        String clean = codeOrName.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
        Map<String, String> mapping = buildDomainMapping(domainType);
        if (mapping.containsKey(clean)) {
            return mapping.get(clean);
        }

        // B1: So khớp Unicode NFC
        String targetNfc = Normalizer.normalize(clean, Normalizer.Form.NFC);
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            String keyNfc = Normalizer.normalize(entry.getKey(), Normalizer.Form.NFC);
            if (keyNfc.equalsIgnoreCase(targetNfc)) {
                return entry.getValue();
            }
        }

        // B2: So khớp không dấu tiếng Việt
        String targetNormalized = com.business.common.util.VietnameseText.chuanHoa(clean);
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            String keyNormalized = com.business.common.util.VietnameseText.chuanHoa(entry.getKey());
            if (keyNormalized != null && keyNormalized.equalsIgnoreCase(targetNormalized)) {
                return entry.getValue();
            }
        }

        throw new ValidationException(messageHelper.getMessage(errorMsgKey, clean));
    }

    /**
     * Quy TEN loai hang -> GOODS_CATEGORY_ID. Cot chuoi da bo khoi DB 2026-09-09 nhung
     * hop dong REST van nhan chuoi (FE chua doi), nen phai quy ve khoa truoc khi luu.
     * Ho tro tim kiem mem deo:
     * 1. Query truc tiep qua findIdsByTen (UPPER TRIM)
     * 2. So khop chuan hoa Unicode dung san (NFC) khong phan biet hoa thuong (xu ly lech NFC/NFD va ky tu co dau 'o'/'O')
     * 3. So khop theo ma loai hang categoryCode
     * 4. So khop khong dau tieng Viet (chuanHoa)
     */
    private Long quyVeCategoryId(String ten) {
        if (ten == null || ten.isBlank()) {
            return null;
        }
        String cleanTen = ten.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
        java.util.List<Long> ids = goodsCategoryRepository.findIdsByTen(cleanTen);
        if (!ids.isEmpty()) {
            return ids.get(0);
        }

        // Fallback: Tìm trong danh sách active categories để xử lý triệt để:
        // - Lệch Unicode tổ hợp (NFD) vs dựng sẵn (NFC) giữa bàn phím/Excel và DB
        // - Oracle UPPER không chuyển hoa được ký tự tiếng Việt có dấu trong chuẩn BINARY (như 'ố' vs 'Ố')
        // - Người dùng nhập mã categoryCode thay vì tên
        // - Lệch dấu tiếng Việt
        List<com.fis.category.entity.GoodsCategory> activeCategories = goodsCategoryRepository.findByStatus(1);
        Long matched = activeCategories == null || activeCategories.isEmpty() ? null
                : matchActiveCategoryId(cleanTen, activeCategories);
        if (matched != null) {
            return matched;
        }

        throw new ValidationException(messageHelper.getMessage("regulationType.validation.goodClassName.notFound", ten));
    }

    /** Các bước dự phòng B0..B3 của {@link #quyVeCategoryId}, theo đúng thứ tự; {@code null} nếu không bước nào khớp. */
    private Long matchActiveCategoryId(String cleanTen, List<com.fis.category.entity.GoodsCategory> activeCategories) {
        // B0: So khớp nếu chuỗi dạng "Mã – Tên" hoặc "Mã - Tên"
        if (cleanTen.contains("–") || cleanTen.contains("-")) {
            Long byCodeAndName = matchCodeDashName(cleanTen, activeCategories);
            if (byCodeAndName != null) {
                return byCodeAndName;
            }
        }

        String targetNfc = java.text.Normalizer.normalize(cleanTen, java.text.Normalizer.Form.NFC);
        String targetNormalized = com.business.common.util.VietnameseText.chuanHoa(cleanTen);

        // B1: So khớp chính xác sau khi chuẩn hóa NFC
        Long byNameNfc = firstCategoryId(activeCategories, cat -> categoryNameNfcEquals(cat, targetNfc));
        if (byNameNfc != null) {
            return byNameNfc;
        }

        // B2: So khớp theo mã categoryCode
        Long byCode = firstCategoryId(activeCategories, cat -> categoryCodeEquals(cat, cleanTen));
        if (byCode != null) {
            return byCode;
        }

        // B3: So khớp không dấu tiếng Việt
        return firstCategoryId(activeCategories, cat -> categoryNameNormalizedEquals(cat, targetNormalized));
    }

    private Long matchCodeDashName(String cleanTen, List<com.fis.category.entity.GoodsCategory> activeCategories) {
        String[] parts = cleanTen.split("[\u2013-]", 2);
        String codePart = parts[0].trim();
        String namePart = parts.length > 1 ? parts[1].trim() : "";
        if (!codePart.isEmpty()) {
            Long byCode = firstCategoryId(activeCategories, cat -> categoryCodeEquals(cat, codePart));
            if (byCode != null) {
                return byCode;
            }
        }
        if (!namePart.isEmpty()) {
            String nameNfc = java.text.Normalizer.normalize(namePart, java.text.Normalizer.Form.NFC);
            return firstCategoryId(activeCategories, cat -> categoryNameNfcEquals(cat, nameNfc));
        }
        return null;
    }

    private static Long firstCategoryId(List<com.fis.category.entity.GoodsCategory> categories,
                                        Predicate<com.fis.category.entity.GoodsCategory> matches) {
        for (com.fis.category.entity.GoodsCategory cat : categories) {
            if (matches.test(cat)) {
                return cat.getId();
            }
        }
        return null;
    }

    private static boolean categoryCodeEquals(com.fis.category.entity.GoodsCategory cat, String code) {
        return cat.getCategoryCode() != null && cat.getCategoryCode().trim().equalsIgnoreCase(code);
    }

    private static boolean categoryNameNfcEquals(com.fis.category.entity.GoodsCategory cat, String nameNfc) {
        if (cat.getCategoryName() == null) {
            return false;
        }
        String catNfc = java.text.Normalizer.normalize(cat.getCategoryName().replace('\u00A0', ' ').trim(), java.text.Normalizer.Form.NFC);
        return catNfc.equalsIgnoreCase(nameNfc);
    }

    private static boolean categoryNameNormalizedEquals(com.fis.category.entity.GoodsCategory cat, String targetNormalized) {
        if (cat.getCategoryName() == null) {
            return false;
        }
        String catNormalized = com.business.common.util.VietnameseText.chuanHoa(cat.getCategoryName().replace('\u00A0', ' ').trim());
        return catNormalized != null && catNormalized.equalsIgnoreCase(targetNormalized);
    }

    @Override
    public Optional<com.fis.category.model.response.FileDownloadDto> downloadAttachment(Long documentId) {
        return documentService.getFileContentByDocumentId(documentId);
    }

    @Override
    public List<RegulationTypeDto> getAllByGoodsCategoryId(Long categoryId) {
        List<RegulationType> result = regulationTypeRepository.findAllByGoodsCategoryId(categoryId);
        List<RegulationTypeDto> dtos = result.stream().map(regulationTypeMapper::toRegulationTypeDto).toList();
        enrichIssuerNames(dtos);
        return dtos;
    }
}

