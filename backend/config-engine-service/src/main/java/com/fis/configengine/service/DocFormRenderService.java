package com.fis.configengine.service;

import com.fis.core.helper.MessageHelper;
import com.fis.configengine.service.validation.DocConditionalLabels;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.configengine.dto.*;
import com.fis.configengine.entity.*;
import com.fis.configengine.repository.*;
import com.fis.configengine.service.approval.DocSignPermission;
import com.fis.configengine.service.impl.DocExecutionStatusService;
import com.fis.configengine.service.impl.DocHeaderAttrSync;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.configengine.service.quality.QualityDocumentValues;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service phục vụ gen form chứng từ động lên màn hình FE (inout-service).
 * - Luồng 1 (Không có ID): Lấy khung form rỗng theo mã biểu mẫu (DocType).
 * - Luồng 2 (Có ID hoặc Key): Lấy khung form + query dữ liệu DocHeader và DocAttr để điền sẵn vào value.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocFormRenderService {

    private static final String STORAGE_HEADER = "HEADER";
    private static final String QUALITY_LOCATION_ID = "QUALITY_LOCATION_ID";

    private final DocTypeRepository docTypeRepository;
    private final DocExecutionStatusService executionStatus;
    private final DocSignPermission signPermission;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocTypeSectionRepository docTypeSectionRepository;
    private final DocTypeGridRepository docTypeGridRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocFieldRuleRepository docFieldRuleRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final DocWorkflowSupport workflow;
    private final MessageHelper messageHelper;
    private final DocTypePolicyService docTypePolicyService;
    private final DocTypeLookupRepository docTypeLookupRepository;
    private final DocTypeLookupMapRepository docTypeLookupMapRepository;
    private final DocConfiguredAccessService access;
    /** Khoá chứng từ serial khi phiếu nhập Đã duyệt (vòng 9 Q10); null khi dựng tay trong test = không khoá. */
    private com.fis.configengine.service.impl.DocImportSerialRules importSerialRules;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setImportSerialRules(com.fis.configengine.service.impl.DocImportSerialRules importSerialRules) {
        this.importSerialRules = importSerialRules;
    }
    /** Khoá ô Số QĐ theo mã nhánh (vòng 8 Q3); null khi dựng tay trong test = không khoá. */
    private com.fis.configengine.service.impl.DocBranchFieldLock branchFieldLock;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBranchFieldLock(com.fis.configengine.service.impl.DocBranchFieldLock branchFieldLock) {
        this.branchFieldLock = branchFieldLock;
    }
    /** Tra văn bản đã lưu của bản ghi (cờ {@code printable}); null khi dựng tay trong test = chỉ xét mẫu in. */
    private DocumentLinkRepository documentLinkRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setDocumentLinkRepository(DocumentLinkRepository documentLinkRepository) {
        this.documentLinkRepository = documentLinkRepository;
    }
    /** Chính sách chất lượng (QUALITY_POLICY) + loại hàng; null khi dựng tay trong test = không có luật bàn giao hồ sơ. */
    private com.fis.configengine.service.quality.QualityDocumentService qualityDocuments;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setQualityDocuments(com.fis.configengine.service.quality.QualityDocumentService qualityDocuments) {
        this.qualityDocuments = qualityDocuments;
    }
    private com.fis.configengine.service.quality.QualityGoodsKinds goodsKinds;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setGoodsKinds(com.fis.configengine.service.quality.QualityGoodsKinds goodsKinds) {
        this.goodsKinds = goodsKinds;
    }

    @Transactional(readOnly = true)
    public DocFormRenderDto renderForm(String docTypeCode, Long docHeaderId, String key) {
        return doRenderForm(docTypeCode, docHeaderId, key, Map.of());
    }

    /**
     * Như {@link #renderForm(String, Long, String)}, kèm ngữ cảnh mở form ({@code METHOD}, {@code DIRECTION}… — form chưa
     * có bản ghi thì FE gửi) để phân giải nhãn ô theo điều kiện (luật {@code LABEL}). Bản ghi đã có thì giá trị trên bản
     * ghi thắng ngữ cảnh gửi lên.
     */
    @Transactional(readOnly = true)
    public DocFormRenderDto renderForm(String docTypeCode, Long docHeaderId, String key, Map<String, String> context) {
        return doRenderForm(docTypeCode, docHeaderId, key, context);
    }

    /** Thân của {@code renderForm} — tách riêng để bản 3 tham số gọi được mà không đi vòng qua {@code this} có @Transactional. */
    private DocFormRenderDto doRenderForm(String docTypeCode, Long docHeaderId, String key, Map<String, String> context) {
        if (docTypeCode == null || docTypeCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }

        // 1. Luồng lấy khung cấu hình (Schema)
        DocType docType = docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("businessMinutes.docType.notFound", docTypeCode)));

        List<DocTypeField> allFields = docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(f -> isActive(f.getStatus()))
                .sorted(Comparator.comparing(f -> f.getSortOrder() != null ? f.getSortOrder() : 0))
                .toList();

        // Theo ID (= thứ tự khai ở tab Lưới): nhiều lưới cùng vị trí trong một khối thì xếp ổn định theo thứ tự đó
        List<DocTypeGrid> grids = docTypeGridRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(g -> isActive(g.getStatus()))
                .sorted(Comparator.comparing(DocTypeGrid::getDocTypeGridId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        Set<String> fieldKeys = allFields.stream().map(DocTypeField::getFieldKey).collect(Collectors.toSet());
        Map<String, DocFieldKey> fieldKeyDict = docFieldKeyRepository.findByFieldKeyIn(fieldKeys).stream()
                .collect(Collectors.toMap(DocFieldKey::getFieldKey, f -> f, (a, b) -> a));

        // 1.1. Lấy danh sách luật kiểm tra áp dụng cho các trường thuộc DocType này
        List<Long> fieldIds = allFields.stream().map(DocTypeField::getDocTypeFieldId).filter(Objects::nonNull).toList();
        List<DocFieldRule> rules = fieldIds.isEmpty() ? List.of() : docFieldRuleRepository.findByDocTypeFieldIdIn(fieldIds);

        // Luật có APPLY_WHEN (vd chỉ bắt buộc khi DECISION_KIND = 'X') KHÔNG được đánh dấu bắt buộc vô điều kiện ở đây:
        // BE không biết giá trị form lúc người dùng đang nhập, nên để FE tự xét APPLY_WHEN qua `rules` trong response.
        Set<Long> requiredFieldIds = rules.stream()
                .filter(r -> isActive(r.getStatus()) && "REQUIRED".equalsIgnoreCase(r.getRuleKind())
                        && (r.getApplyWhen() == null || r.getApplyWhen().isBlank()))
                .map(DocFieldRule::getDocTypeFieldId)
                .collect(Collectors.toSet());
        // Cột LƯỚI thì khác: validate (BE `applyWhenMatches` và FE `validateDocRules`) bỏ qua APPLY_WHEN của cột lưới và
        // LUÔN áp luật, nên cột có luật REQUIRED (kể cả có điều kiện) vẫn phải hiện dấu * như trước.
        Set<Long> gridRequiredFieldIds = rules.stream()
                .filter(r -> isActive(r.getStatus()) && "REQUIRED".equalsIgnoreCase(r.getRuleKind()))
                .map(DocFieldRule::getDocTypeFieldId)
                .collect(Collectors.toSet());

        Map<Long, String> fieldKeyById = allFields.stream()
                .filter(f -> f.getDocTypeFieldId() != null)
                .collect(Collectors.toMap(DocTypeField::getDocTypeFieldId, DocTypeField::getFieldKey, (a, b) -> a));

        // Lưới chứa cột bị áp luật — FE dùng để áp luật đúng lưới khi hai lưới có cột trùng khoá
        Map<Long, String> gridKeyById = allFields.stream()
                .filter(f -> f.getDocTypeFieldId() != null && f.getGridKey() != null)
                .collect(Collectors.toMap(DocTypeField::getDocTypeFieldId, DocTypeField::getGridKey, (a, b) -> a));

        List<DocFieldRuleConfigDto> ruleDtos = rules.stream()
                .filter(r -> isActive(r.getStatus()))
                .map(r -> toRuleDto(r, fieldKeyById, gridKeyById))
                .toList();

        // 2. Luồng lấy giá trị bản ghi (nếu có id hoặc key)
        DocHeader docHeader = findDocHeader(docHeaderId, key);
        Map<String, Object> recordValues = buildRecordValues(docHeader, fieldKeyDict);
        // Chứng từ khai QUALITY_POLICY kind HANDOVER (Biên bản bàn giao hồ sơ) — theo cấu hình, không theo mã
        var qualityPolicy = qualityPolicyOf(ruleDtos, docType.getCode());
        boolean handover = qualityPolicy != null && !qualityPolicy.lab();
        applyQualityDefaults(docHeader, handover, fieldKeys, recordValues);
        boolean provisionalDocNo = hideProvisionalDocNo(docHeader, recordValues);
        if (docHeader != null) access.requireRecord(docTypeCode,
                DocConfiguredAccessService.context(docHeader, workflow.getAttrs(docHeader)),
                workflow.getGridAttrs(docHeader.getDocHeaderId()), false);

        // Nhãn ô theo hình thức (luật LABEL, 0-thiet-ke-tong-quan.md §4.4.1): ngữ cảnh gửi lên, bản ghi đã có thì bản ghi thắng
        Map<String, String> labelOverrides = DocConditionalLabels.resolve(ruleDtos, labelContext(context, docHeader));

        // 3. Map danh sách trường vùng đầu form
        List<DocFormFieldRenderDto> fieldDtos = allFields.stream()
                .filter(f -> f.getGridKey() == null) // Chỉ lấy trường đầu form
                .map(f -> withLabel(toFieldRenderDto(f, fieldKeyDict.get(f.getFieldKey()), recordValues,
                        requiredFieldIds.contains(f.getDocTypeFieldId())), null, labelOverrides))
                .toList();

        // 4. Map sections từ DOC_TYPE_SECTION (kèm tên thân thiện và số cột colCount)
        Map<String, DocTypeSection> sectionEntityMap = docTypeSectionRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(s -> isActive(s.getStatus()))
                .collect(Collectors.toMap(
                        s -> s.getSectionCode() != null ? s.getSectionCode().trim().toUpperCase() : "",
                        s -> s,
                        (a, b) -> a));

        Set<String> sectionCodes = fieldDtos.stream()
                .map(DocFormFieldRenderDto::getSectionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // Khối chỉ chứa lưới cũng phải có mặt để FE vẽ tiêu đề khối (một khối trộn trường + nhiều lưới, 29/10)
        Map<String, DocTypeSection> sectionByGrid = GridSectionResolver.sectionByGridKey(grids, sectionEntityMap.values());
        Set<String> fieldSectionCodes = sectionCodes.stream().map(GridSectionResolver::upper).collect(Collectors.toSet());
        Set<String> seenSections = new HashSet<>(fieldSectionCodes);
        sectionByGrid.values().stream()
                .map(DocTypeSection::getSectionCode)
                .filter(code -> seenSections.add(GridSectionResolver.upper(code)))
                .forEach(sectionCodes::add);

        List<DocFormSectionRenderDto> sectionDtos = sectionCodes.stream()
                .map(sec -> toSectionDto(sec, sectionEntityMap))
                .sorted(Comparator.comparing(DocFormSectionRenderDto::getSortOrder))
                .toList();

        // colCount mặc định của toàn phiếu: lấy từ khối field duy nhất nếu chỉ có 1, không thì
        // khối đầu tiên đã cấu hình — KHÔNG liên quan tới việc gán section cho field mồ côi ở trên.
        int defaultColCount = defaultSectionColCount(sectionEntityMap, fieldSectionCodes);

        // 5. Map grids kèm danh sách cột của từng lưới và dữ liệu dòng đã lưu
        Map<String, List<Map<String, String>>> gridAttrs = docHeader != null
                ? access.visibleGrids(docTypeCode, DocConfiguredAccessService.context(docHeader, workflow.getAttrs(docHeader)),
                        workflow.getGridAttrs(docHeader.getDocHeaderId()))
                : Collections.emptyMap();

        // Thứ tự + điều kiện hiện của lưới lấy từ khối chứa lưới đó
        List<DocFormGridRenderDto> gridDtos = grids.stream()
                .map(g -> toGridDto(g, allFields, fieldKeyDict, gridRequiredFieldIds, gridAttrs,
                        sectionByGrid.get(GridSectionResolver.upper(g.getGridKey()))))
                .map(g -> withColumnLabels(g, labelOverrides))
                .toList();

        return DocFormRenderDto.builder()
                .code(docType.getCode())
                .name(docType.getName())
                .description(docType.getSymbol())
                .status(docType.getStatus())
                .colCount(defaultColCount)
                .requireApproval(docType.getRequireApproval())
                .extSignEndpoint(docType.getExtSignEndpoint())
                .allowEditOnReject(policyFlagAsInt(() -> docTypePolicyService.allowEditOnReject(docType.getCode()), false, docType.getCode()))
                .allowCancelWhilePending(policyFlagAsInt(() -> docTypePolicyService.allowCancelWhilePending(docType.getCode()), true, docType.getCode()))
                .readOnlyRecord(readOnlyRecord(docType, docHeader))
                .previewFields(docTypePolicyService.previewFields(docType.getCode()))
                .docHeaderId(fromHeader(docHeader, DocHeader::getDocHeaderId))
                .docNo(provisionalDocNo ? null : fromHeader(docHeader, DocHeader::getDocNo))
                .direction(fromHeader(docHeader, DocHeader::getDirection))
                .categoryCode(categoryCodeOf(docHeader))
                .approvalStatus(fromHeader(docHeader, DocHeader::getApprovalStatus))
                .executionStatus(executionStatus.recordStatusOf(docHeader))
                .canSign(canSign(docHeader))
                .signedByCurrentUser(signedByCurrentUser(docHeader))
                .approvalWarning(approvalWarningOf(docHeader, handover))
                .branchLockedFields(branchLockedFields(docHeader))
                .printable(printable(docType, docHeader))
                .fields(fieldDtos)
                .sections(sectionDtos)
                .grids(gridDtos)
                .rules(ruleDtos)
                .lookups(buildLookups(docType.getDocTypeId(), fieldKeys))
                .build();
    }

    /**
     * Có văn bản để "Xem văn bản" không: loại chứng từ khai mẫu in ({@code DOC_TYPE.TEMPLATE_PATH}), hoặc bản ghi đã có văn
     * bản lưu (bản ký số hiện hành / bản ký / bản đóng băng lúc trình) — đúng các nguồn {@code DocTemplateRenderService} đọc.
     * Không có nguồn nào thì xem văn bản chắc chắn lỗi "chưa có mẫu in" ⇒ FE ẩn nút (vd Nhập hàng vào kho: md không có bản in).
     */
    private boolean printable(DocType docType, DocHeader docHeader) {
        if (StringUtils.hasText(docType.getTemplatePath())) {
            return true;
        }
        if (docHeader == null || docHeader.getDocHeaderId() == null) {
            return false;
        }
        if (StringUtils.hasText(docHeader.getCurrentFileKey())) {
            return true;
        }
        // Trình duyệt bên ngoài: "Xem văn bản" trả tệp phê duyệt đã ký (DocTemplateRenderServiceImpl#findFrozen)
        if (documentLinkRepository != null
                && com.fis.configengine.constants.AppConstants.SignSubmitMode.EXTERNAL.equals(docHeader.getSignSubmitMode())
                && !documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                        com.fis.configengine.constants.AppConstants.DOC_HEADER_OBJECT_TYPE, docHeader.getDocHeaderId(),
                        com.fis.configengine.constants.AppConstants.DocLinkRole.EXTERNAL_APPROVAL).isEmpty()) {
            return true;
        }
        return documentLinkRepository != null && java.util.stream.Stream.of(
                        com.fis.configengine.constants.AppConstants.GENERATED_SIGNED_DOCUMENT_LINK_ROLE,
                        com.fis.configengine.constants.AppConstants.GENERATED_DOCUMENT_LINK_ROLE)
                .anyMatch(role -> !documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                        com.fis.configengine.constants.AppConstants.DOC_HEADER_OBJECT_TYPE, docHeader.getDocHeaderId(), role)
                        .isEmpty());
    }

    private List<String> branchLockedFields(DocHeader docHeader) {
        return docHeader == null || branchFieldLock == null ? List.of()
                : branchFieldLock.lockedFields(docHeader, workflow.getAttrs(docHeader));
    }

    /** Chứng từ serial (vd Nhập hàng vào kho) mà phiếu nhập của nó đã Đã duyệt ⇒ chỉ xem (vòng 9 Q10). */
    private boolean lockedByVoucher(DocHeader docHeader) {
        return docHeader != null && importSerialRules != null
                && importSerialRules.lockedByVoucher(docHeader.getDocTypeCode(), docHeader.getVoucherNo());
    }

    /** Ngữ cảnh xét nhãn theo điều kiện: tham số mở form, đè bởi giá trị trên bản ghi (cột DOC_HEADER rồi DOC_ATTR). */
    private Map<String, String> labelContext(Map<String, String> context, DocHeader docHeader) {
        Map<String, String> ctx = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        putTrimmedTexts(ctx, context);
        if (docHeader != null) {
            DocHeaderAttrSync.headerValues(docHeader).forEach((k, v) -> {
                if (k != null && v != null) {
                    ctx.put(k, String.valueOf(v));
                }
            });
            Map<String, String> attrs = workflow.getAttrs(docHeader);
            if (attrs != null) {
                attrs.forEach((k, v) -> {
                    if (k != null && StringUtils.hasText(v)) {
                        ctx.put(k, v);
                    }
                });
            }
        }
        return ctx;
    }

    private static void putTrimmedTexts(Map<String, String> target, Map<String, String> source) {
        if (source == null) {
            return;
        }
        source.forEach((k, v) -> {
            if (k != null && StringUtils.hasText(v)) {
                target.put(k, v.trim());
            }
        });
    }

    private static DocFormFieldRenderDto withLabel(DocFormFieldRenderDto dto, String gridKey, Map<String, String> labels) {
        String label = labels.get(DocConditionalLabels.keyOf(gridKey, dto.getFieldKey()));
        if (label != null) {
            dto.setLabel(label);
        }
        return dto;
    }

    private static DocFormGridRenderDto withColumnLabels(DocFormGridRenderDto grid, Map<String, String> labels) {
        if (!labels.isEmpty() && grid.getCols() != null) {
            grid.getCols().forEach(c -> withLabel(c, grid.getGridKey(), labels));
        }
        return grid;
    }

    private int policyFlagAsInt(java.util.function.BooleanSupplier flag, boolean fallback, String docTypeCode) {
        return policyFlag(flag, fallback, docTypeCode) ? 1 : 0;
    }

    private boolean readOnlyRecord(DocType docType, DocHeader docHeader) {
        return policyFlag(() -> docTypePolicyService.readOnlyRecord(docType.getCode()), false, docType.getCode())
                || lockedByVoucher(docHeader);
    }

    private String categoryCodeOf(DocHeader docHeader) {
        return docHeader == null ? null
                : DocFieldExpressionEvaluator.categoryGroupOf(null, workflow.getAttrs(docHeader));
    }

    private boolean canSign(DocHeader docHeader) {
        return docHeader != null && signPermission.canSign(docHeader);
    }

    private boolean signedByCurrentUser(DocHeader docHeader) {
        return docHeader != null && signPermission.signedByCurrentUser(docHeader.getDocHeaderId());
    }

    /**
     * Dựng form là đường chỉ đọc: ACTION_POLICY hỏng không làm hỏng cả form — dùng mặc định của khoá đó + WARN (đường lưu /
     * duyệt vẫn báo lỗi cấu hình ở nơi gọi riêng).
     */
    private boolean policyFlag(java.util.function.BooleanSupplier flag, boolean fallback, String docTypeCode) {
        try {
            return flag.getAsBoolean();
        } catch (RuntimeException e) {
            log.warn("Bỏ qua ACTION_POLICY hỏng của loại chứng từ {} khi dựng form: {}", docTypeCode, e.getMessage());
            return fallback;
        }
    }

    private com.fis.configengine.service.quality.QualityDocumentPolicy qualityPolicyOf(List<DocFieldRuleConfigDto> rules,
                                                                                       String docTypeCode) {
        try {
            return qualityDocuments == null ? null : qualityDocuments.policy(rules);
        } catch (RuntimeException e) {
            log.warn("Bỏ qua QUALITY_POLICY hỏng của loại chứng từ {} khi dựng form: {}", docTypeCode, e.getMessage());
            return null;
        }
    }

    private void applyQualityDefaults(DocHeader docHeader, boolean handover, Set<String> fieldKeys,
                                      Map<String, Object> recordValues) {
        if (docHeader != null && fieldKeys.contains(QUALITY_LOCATION_ID)
                && !StringUtils.hasText(Objects.toString(recordValues.get(QUALITY_LOCATION_ID), ""))) {
            QualityDocumentValues.locationNode(recordValues).ifPresent(value -> recordValues.put(QUALITY_LOCATION_ID, value));
        }
        if (docHeader != null && handover && goodsKinds != null) {
            String kind = goodsKinds.handoverGoodsKind(recordValues);
            if (!kind.isBlank()) recordValues.put("GOODS_CATEGORY", kind);
        }
    }

    private String approvalWarningOf(DocHeader docHeader, boolean handover) {
        boolean missing = docHeader != null && handover
                && "DaDuyet".equals(docHeader.getApprovalStatus()) && "INTERNAL".equals(docHeader.getSignSubmitMode())
                && !QualityDocumentValues.hasThreeHandoverSignatures(DataScopeContext.runUnscoped(
                        () -> workflow.getSignatures(docHeader.getDocHeaderId())));
        return missing ? messageHelper.getMessage("businessMinutes.approve.qualityMissingSignatures") : null;
    }

    /**
     * Cấu hình "Lấy dữ liệu ngoài" (DOC_TYPE_LOOKUP) đang hiệu lực của chứng từ. Bỏ cấu hình có trường kích
     * hoạt không còn trên form (FE không có ô để gắn) và bỏ ô điền không còn trên form; cấu hình hết ô điền
     * thì bỏ luôn. Không lộ mã điểm kết nối / JSON_PATH.
     */
    private List<DocFormLookupRenderDto> buildLookups(Long docTypeId, Set<String> formFieldKeys) {
        List<DocTypeLookup> lookups = docTypeLookupRepository.findByDocTypeId(docTypeId).stream()
                .filter(l -> isActive(l.getStatus()) && formFieldKeys.contains(l.getTriggerField()))
                .toList();
        if (lookups.isEmpty()) {
            return List.of();
        }
        List<Long> lookupIds = lookups.stream().map(DocTypeLookup::getDocTypeLookupId).filter(Objects::nonNull).toList();
        List<DocTypeLookupMap> activeMaps = docTypeLookupMapRepository.findByDocTypeLookupIdIn(lookupIds).stream()
                .filter(m -> isActive(m.getStatus()))
                .toList();
        // Dòng FIELD_KEY đặc biệt mang điều kiện áp dụng của lookup (không điền ô nào)
        Map<Long, String> applyWhenByLookup = activeMaps.stream()
                .filter(m -> DocTypeLookupMap.APPLY_WHEN_KEY.equals(m.getFieldKey()) && StringUtils.hasText(m.getJsonPath()))
                .collect(Collectors.toMap(DocTypeLookupMap::getDocTypeLookupId, m -> m.getJsonPath().trim(), (a, b) -> a));
        Map<Long, List<DocTypeLookupMap>> mapsByLookup = activeMaps.stream()
                .filter(m -> formFieldKeys.contains(m.getFieldKey()))
                .sorted(Comparator.comparing(m -> m.getSortOrder() != null ? m.getSortOrder() : 0))
                .collect(Collectors.groupingBy(DocTypeLookupMap::getDocTypeLookupId));

        List<DocFormLookupRenderDto> result = new ArrayList<>();
        for (DocTypeLookup l : lookups) {
            List<String> fillFields = mapsByLookup.getOrDefault(l.getDocTypeLookupId(), List.of()).stream()
                    .map(DocTypeLookupMap::getFieldKey)
                    .distinct()
                    .toList();
            if (fillFields.isEmpty()) {
                continue;
            }
            result.add(DocFormLookupRenderDto.builder()
                    .triggerField(l.getTriggerField())
                    .onEditMode(l.getOnEditMode())
                    .fillMode(l.getFillMode())
                    .applyWhen(applyWhenByLookup.get(l.getDocTypeLookupId()))
                    .fillFields(fillFields)
                    .build());
        }
        return result;
    }

    private static boolean isActive(Integer status) {
        return status == null || status == 1;
    }

    private static <T> T fromHeader(DocHeader docHeader, java.util.function.Function<DocHeader, T> getter) {
        return docHeader != null ? getter.apply(docHeader) : null;
    }

    private DocFieldRuleConfigDto toRuleDto(DocFieldRule r, Map<Long, String> fieldKeyById,
                                            Map<Long, String> gridKeyById) {
        DocFieldRuleConfigDto dto = new DocFieldRuleConfigDto();
        dto.setFieldKey(fieldKeyById.get(r.getDocTypeFieldId()));
        dto.setGridKey(gridKeyById.get(r.getDocTypeFieldId()));
        dto.setRuleKind(r.getRuleKind());
        dto.setRuleParam(r.getRuleParam());
        dto.setCompareField(r.getCompareField());
        dto.setCompareOp(r.getCompareOp());
        dto.setApplyWhen(r.getApplyWhen());
        dto.setMsgKey(r.getMsgKey());
        dto.setSeverity(r.getSeverity());
        dto.setSortOrder(r.getSortOrder());
        return dto;
    }

    private DocHeader findDocHeader(Long docHeaderId, String key) {
        if (docHeaderId != null) {
            return docHeaderRepository.findById(docHeaderId).orElse(null);
        }
        if (key != null && !key.isBlank()) {
            // Tìm theo docNo / orderNo / decisionNo (không phân biệt hoa thường) bằng một câu truy vấn — trước đây nạp CẢ
            // bảng DOC_HEADER vào bộ nhớ rồi lọc (1,75 s / lần, tăng theo số chứng từ). Cùng phạm vi quyền dữ liệu.
            return docHeaderRepository.findByAnyNumberIgnoreCase(key, org.springframework.data.domain.PageRequest.of(0, 1))
                    .stream()
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    private Map<String, Object> buildRecordValues(DocHeader docHeader, Map<String, DocFieldKey> fieldKeyDict) {
        Map<String, Object> recordValues = new HashMap<>();
        if (docHeader == null) {
            return recordValues;
        }
        // Map các trường header cố định
        mapHeaderValues(docHeader, recordValues);

        // Map các trường động EAV từ DOC_ATTR
        Map<String, String> attrs = workflow.getAttrs(docHeader);
        if (attrs != null) {
            for (Map.Entry<String, String> entry : attrs.entrySet()) {
                recordValues.put(entry.getKey(), entry.getValue());
                recordValues.put(entry.getKey().toLowerCase(), entry.getValue());
                recordValues.put(entry.getKey().toUpperCase(), entry.getValue());
            }
        }

        // Khoá STORAGE=HEADER: DOC_HEADER là nguồn đúng — bản ghi lập ngoài form động có thể chưa có DOC_ATTR
        Map<String, Object> headerByColumn = DocHeaderAttrSync.headerValues(docHeader);
        for (DocFieldKey keyInfo : fieldKeyDict.values()) {
            Object headerValue = headerByColumn.get(keyInfo.getFieldKey().toUpperCase(Locale.ROOT));
            if (STORAGE_HEADER.equalsIgnoreCase(keyInfo.getStorage()) && headerValue != null) {
                recordValues.put(keyInfo.getFieldKey(), headerValue);
            }
        }
        return recordValues;
    }

    private DocFormSectionRenderDto toSectionDto(String sec, Map<String, DocTypeSection> sectionEntityMap) {
        String norm = sec != null ? sec.trim().toUpperCase() : "";
        // Không khớp khối nào đã cấu hình ⇒ entity=null, KHÔNG mượn khối khác (tránh
        // hiển thị nhầm field sang tên 1 khối không liên quan). Tên hiển thị khi đó rơi
        // về sectionCode thô qua resolveSectionName, để lộ rõ chỗ thiếu cấu hình.
        DocTypeSection entity = sectionEntityMap.get(norm);
        String displayName = resolveSectionName(sec, entity != null ? entity.getName() : null);
        int sort = entity != null && entity.getSortOrder() != null ? entity.getSortOrder() : 0;
        int colCount = entity != null && entity.getColCount() != null ? entity.getColCount() : 2;
        return DocFormSectionRenderDto.builder()
                .sectionCode(sec)
                .sectionName(displayName)
                .sortOrder(sort)
                .colCount(colCount)
                .visibleWhen(entity != null ? entity.getVisibleWhen() : null)
                .build();
    }

    private DocFormGridRenderDto toGridDto(DocTypeGrid g,
                                           List<DocTypeField> allFields,
                                           Map<String, DocFieldKey> fieldKeyDict,
                                           Set<Long> requiredFieldIds,
                                           Map<String, List<Map<String, String>>> gridAttrs,
                                           DocTypeSection section) {
        List<DocFormFieldRenderDto> cols = allFields.stream()
                .filter(f -> g.getGridKey().equalsIgnoreCase(f.getGridKey()))
                .map(f -> toFieldRenderDto(f, fieldKeyDict.get(f.getFieldKey()), Collections.emptyMap(), requiredFieldIds.contains(f.getDocTypeFieldId())))
                .toList();

        List<Map<String, String>> rows = gridAttrs != null ? gridAttrs.get(g.getGridKey()) : null;

        return DocFormGridRenderDto.builder()
                .gridKey(g.getGridKey())
                .name(g.getName())
                .sortOrder(section != null ? section.getSortOrder() : null)
                .visibleWhen(GridSectionResolver.visibleWhen(section, g))
                .sectionCode(section != null ? section.getSectionCode() : null)
                .orderInSection(g.getSortOrder())
                .groupByField(g.getGroupByField())
                .leadRowLabel(g.getLeadRowLabel())
                .groupBadgeLabel(g.getGroupBadgeLabel())
                .allowAddRow(g.getAllowAddRow())
                .allowDelRow(g.getAllowDelRow())
                .minRows(g.getMinRows())
                .maxRows(g.getMaxRows())
                .hasTotalRow(g.getHasTotalRow())
                .allowImportXls(g.getAllowImportXls())
                .status(g.getStatus())
                .sourceKind(resolveGridSourceKind(g))
                .sourceParams(DocGridRowSourceService.sourceParams(g))
                .cols(cols)
                .rows(rows != null ? rows : Collections.emptyList())
                .build();
    }

    private static String resolveGridSourceKind(DocTypeGrid g) {
        if (DocGridRowSourceService.isSqlSource(g)) {
            return DocGridRowSourceService.SOURCE_KIND_SQL;
        }
        if (DocGridRowSourceService.isStockSource(g)) {
            return DocGridRowSourceService.SOURCE_KIND_STOCK;
        }
        return null;
    }

    private DocFormFieldRenderDto toFieldRenderDto(DocTypeField f, DocFieldKey keyInfo, Map<String, Object> values, boolean isRequired) {
        Object val = null;
        if (!values.isEmpty()) {
            val = resolveFieldValue(f.getFieldKey(), values);
        }

        return DocFormFieldRenderDto.builder()
                .docTypeFieldId(f.getDocTypeFieldId())
                .fieldKey(f.getFieldKey())
                .sectionCode(f.getSectionCode() != null ? f.getSectionCode() : "default")
                .sortOrder(f.getSortOrder() != null ? f.getSortOrder() : 0)
                .colSpan(f.getColSpan() != null ? f.getColSpan() : 1)
                .label(resolveLabel(f, keyInfo))
                .placeholder(f.getPlaceholder())
                .widget(f.getWidget() != null ? f.getWidget().toUpperCase() : "TEXT")
                .sourceKind(resolveSourceKind(f, keyInfo))
                // Nguồn SQL: KHÔNG trả câu truy vấn ra client (lộ tên bảng/cột); FE chỉ cần sourceKind rồi
                // gọi GET /business-minutes/field-options để lấy danh sách chọn.
                .sourceRef(resolveSourceRef(f, keyInfo))
                .dependsOn(f.getDependsOn())
                .clearOnParentChange(f.getClearOnParentChange())
                .visibleWhen(f.getVisibleWhen())
                .readonlyWhen(f.getReadonlyWhen())
                .leadRowFrom(f.getLeadRowFrom())
                .defaultExpr(f.getDefaultExpr())
                .status(f.getStatus() != null ? f.getStatus() : 1)
                .dataType(keyInfo != null ? keyInfo.getDataType() : "STRING")
                .linkType(com.fis.configengine.service.impl.DocFieldLinkSync.effectiveLinkType(f, keyInfo))
                .isRequired(isRequired)
                .value(val)
                .build();
    }

    /** colCount mặc định của toàn phiếu — chỉ dùng cho layout chung, không gán identity cho field nào. */
    private int defaultSectionColCount(Map<String, DocTypeSection> sectionEntityMap, Set<String> fieldSectionCodes) {
        // Khối CÓ trường đầu form (khối chỉ chứa lưới không quyết số cột) — 29/10 mọi khối đều FIELDS nên không lọc theo KIND
        Comparator<DocTypeSection> bySort = Comparator.comparing(DocTypeSection::getSortOrder,
                Comparator.nullsLast(Comparator.naturalOrder()));
        List<DocTypeSection> fieldSections = sectionEntityMap.values().stream()
                .filter(s -> fieldSectionCodes.contains(GridSectionResolver.upper(s.getSectionCode())))
                .sorted(bySort)
                .toList();
        DocTypeSection chosen = fieldSections.size() == 1
                ? fieldSections.get(0)
                : sectionEntityMap.values().stream().sorted(bySort).findFirst().orElse(null);
        return chosen != null && chosen.getColCount() != null ? chosen.getColCount() : 2;
    }

    private static String resolveLabel(DocTypeField f, DocFieldKey keyInfo) {
        if (f.getLabel() != null && !f.getLabel().isBlank()) {
            return f.getLabel();
        }
        return keyInfo != null ? keyInfo.getLabelVi() : f.getFieldKey();
    }

    private static String resolveSourceKind(DocTypeField f, DocFieldKey keyInfo) {
        if (f.getSourceKind() != null && !f.getSourceKind().isBlank()) {
            return f.getSourceKind();
        }
        return keyInfo != null ? keyInfo.getSourceKind() : null;
    }

    private static String resolveSourceRef(DocTypeField f, DocFieldKey keyInfo) {
        if (isSqlSource(f, keyInfo)) {
            return null;
        }
        if (f.getSourceRef() != null && !f.getSourceRef().isBlank()) {
            return f.getSourceRef();
        }
        return keyInfo != null ? keyInfo.getSourceRef() : null;
    }

    private static boolean isSqlSource(DocTypeField f, DocFieldKey keyInfo) {
        return DocFieldOptionService.SOURCE_KIND_SQL.equalsIgnoreCase(resolveSourceKind(f, keyInfo));
    }

    /** Trạng thái chưa ban hành: số văn bản do hệ thống ngoài cấp khi duyệt nên chưa có. */
    private static final java.util.Set<String> UNISSUED_STATUSES = java.util.Set.of(
            com.fis.configengine.constants.AppConstants.ApprovalStatus.DRAFT,
            com.fis.configengine.constants.AppConstants.ApprovalStatus.PENDING,
            com.fis.configengine.constants.AppConstants.ApprovalStatus.REJECTED,
            com.fis.configengine.constants.AppConstants.ApprovalStatus.CANCELLED);

    /**
     * ACTION_POLICY {@code externalDocNo} (QDNH — quan-ly-van-ban.md: số văn bản do QLVB cấp khi duyệt): bản chưa ban hành
     * đang mang số tạm cấp lúc lưu ⇒ ô Số văn bản để trống (hiện gợi ý "Tự sinh khi duyệt"). Chỉ đổi giá trị hiển thị; sửa
     * chứng từ không đổi số đã cấp (số tự sinh không nhận từ client).
     *
     * @return {@code true} khi đã ẩn — {@code docNo} của form cũng để trống (FE ghi số này vào thông báo Xóa / Gửi duyệt)
     */
    private boolean hideProvisionalDocNo(DocHeader docHeader, Map<String, Object> values) {
        if (docHeader == null || values.isEmpty() || !UNISSUED_STATUSES.contains(docHeader.getApprovalStatus())) {
            return false;
        }
        if (!policyFlag(() -> docTypePolicyService.externalDocNo(docHeader.getDocTypeCode()), false,
                docHeader.getDocTypeCode())) {
            return false;
        }
        values.keySet().removeIf("DOC_NO"::equalsIgnoreCase);
        return true;
    }

    private Object resolveFieldValue(String fieldKey, Map<String, Object> values) {
        if (values.containsKey(fieldKey)) {
            return values.get(fieldKey);
        }
        if (values.containsKey(fieldKey.toLowerCase())) {
            return values.get(fieldKey.toLowerCase());
        }
        if (values.containsKey(fieldKey.toUpperCase())) {
            return values.get(fieldKey.toUpperCase());
        }
        return null;
    }

    private void mapHeaderValues(DocHeader h, Map<String, Object> target) {
        putIfNotNull(target, "docNo", h.getDocNo());
        putAsString(target, "approvedDate", h.getApprovedDate());
        putIfNotNull(target, "planYear", h.getPlanYear());
        putIfNotNull(target, "orgUnitId", h.getOrgUnitId());
        putIfNotNull(target, "dispatchNo", h.getDispatchNo());
        putIfNotNull(target, "method", h.getMethod());
        putIfNotNull(target, "orderNo", h.getOrderNo());
        putIfNotNull(target, "contractNo", h.getContractNo());
        putAsString(target, "contractSignDate", h.getContractSignDate());
        putAsString(target, "startDate", h.getStartDate());
        putAsString(target, "endDate", h.getEndDate());
        putAsString(target, "deadlineDate", h.getDeadlineDate());
        putIfNotNull(target, "storageDuration", h.getStorageDuration());
        putIfNotNull(target, "abstractText", h.getAbstractText());
        putIfNotNull(target, "note", h.getNote());
        putIfNotNull(target, "conclusion", h.getConclusion());
        putIfNotNull(target, "planNo", h.getPlanNo());
        putIfNotNull(target, "decisionNo", h.getDecisionNo());
        putIfNotNull(target, "voucherNo", h.getVoucherNo());
        putIfNotNull(target, "direction", h.getDirection());
    }

    private static void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    private static void putAsString(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value.toString());
        }
    }

    /**
     * Tên hiển thị của khối: ưu tiên tên đã cấu hình ở DOC_TYPE_SECTION; "Thông tin chung" cho khối
     * mặc định/rỗng; còn lại trả nguyên sectionCode — KHÔNG đoán theo từ khóa trong mã (số thứ tự
     * S0N chỉ là vị trí hiển thị tùy chứng từ, không phải mã nghiệp vụ cố định toàn hệ thống).
     */
    private String resolveSectionName(String sectionCode, String entityName) {
        if (entityName != null && !entityName.isBlank()) {
            return entityName;
        }
        if (sectionCode == null || sectionCode.isBlank() || "default".equalsIgnoreCase(sectionCode)) {
            return "Thông tin chung";
        }
        return sectionCode;
    }
}
