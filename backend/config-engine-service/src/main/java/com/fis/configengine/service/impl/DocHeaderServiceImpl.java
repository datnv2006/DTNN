package com.fis.configengine.service.impl;

import com.fis.bpm.client.dto.EndResultDto;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.*;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.MenuItemProcess;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.model.request.DocSaveAndSubmitRequest;
import com.fis.configengine.model.request.DocSubmitRequestDto;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.MenuItemProcessRepository;
import com.fis.configengine.service.DocHeaderService;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.StockPostingService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocumentService;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocGridAttrService;
import com.fis.configengine.service.approval.DocApprovalEngineAdapter;
import com.fis.configengine.service.approval.DocApprovalMethodService;
import com.fis.configengine.service.approval.DocCancelledPublisher;
import com.fis.configengine.service.approval.DocExtSignService;
import com.fis.configengine.service.approval.DocChosenSigners;
import com.fis.configengine.service.approval.DocSignPermission;
import com.fis.configengine.specification.DocHeaderSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.configengine.service.DocNoGenerator;
import com.fis.configengine.service.validation.DocFieldPolicyService;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.configengine.service.validation.DocSourceMembershipValidator;
import com.fis.configengine.service.validation.StockKeyRequirementValidator;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import jakarta.persistence.EntityManager;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Nghiệp vụ Biên bản nhập/xuất hàng. Với luồng nhập: DIRECTION mặc định IMPORT, trạng thái đầu = DuThao.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocHeaderServiceImpl extends BaseServiceImpl<DocHeader, Long, DocHeaderRepository> implements DocHeaderService {

    private static final String STATUS_DRAFT = AppConstants.ApprovalStatus.DRAFT;
    private static final String FIELD_APPROVAL_STATUS = "APPROVAL_STATUS";
    private static final String MSG = "businessMinutes";
    /** Độ dài cột DOC_HEADER.CANCEL_REASON. */
    private static final int CANCEL_REASON_MAX = 1000;
    private static final String MSG_DOC_TYPE_REQUIRED = "businessMinutes.validation.docTypeCode.required";

    private static final String DOC_HEADER_ID = "docHeaderId";

    /** Khoá lưu Ngày ban hành của văn bản ở DOC_ATTR (dạng ISO yyyy-MM-dd nên so chuỗi cũng đúng thứ tự ngày). */
    private static final String ISSUE_DATE_ATTR = "DOC_DATE";
    /** Vai liên kết chứng từ chất lượng → phiếu nhập (DOC_CROSS_REF.LINK_TYPE). */
    private static final String QUALITY_IMPORT_LINK = "QUALITY_IMPORT";
    private static final String DECISION_LINK = AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

    /**
     * Sắp theo giá trị DOC_ATTR {@code fieldKey} giảm dần (bản chưa có ngày xuống cuối), cùng ngày thì bản mới lập trước.
     * Không lọc dòng nào — chỉ đặt thứ tự; truy vấn đếm của phân trang tự bỏ ORDER BY.
     */
    static Specification<DocHeader> orderByAttrDesc(String fieldKey) {
        return (root, query, cb) -> {
            var sub = query.subquery(String.class);
            var attr = sub.from(com.fis.configengine.entity.DocAttr.class);
            sub.select(cb.greatest(attr.<String>get("value")))
                    .where(cb.equal(attr.get(DOC_HEADER_ID), root.get(DOC_HEADER_ID)),
                            cb.equal(attr.get("fieldKey"), fieldKey));
            // Oracle xếp NULL lên đầu khi DESC — bản chưa có ngày quy về mốc nhỏ nhất để xuống cuối. DOC_ATTR.VALUE là NVARCHAR2,
            // mốc bind là VARCHAR2 ⇒ COALESCE trộn 2 bộ ký tự lỗi ORA-12704 (danh sách QĐ xuất 500): TO_CHAR đưa về VARCHAR2
            query.orderBy(cb.desc(cb.coalesce(cb.function("TO_CHAR", String.class, sub), "0000-00-00")),
                    cb.desc(root.get(DOC_HEADER_ID)));
            return null;
        };
    }

    private final MessageHelper messageHelper;

    private final DocNoGenerator docNoGenerator;
    private final DocTypeNumbering numbering;
    private final DocAggregateDefaults aggregateDefaults;
    private final DocAutoFieldVerifier autoFieldVerifier;
    private final DocHeaderMapper docHeaderMapper;
    private final DocWorkflowSupport workflow;
    private final DocTypeConfigService docTypeConfigService;
    private final DocFieldValidationService docFieldValidationService;
    private final DocSourceMembershipValidator sourceMembershipValidator;
    private final DocFieldPolicyService docFieldPolicyService;
    private final StockKeyRequirementValidator stockKeyRequirementValidator;
    private final DocTemplateRenderService docTemplateRenderService;
    private final DocumentService documentService;
    private final WorkflowStartService workflowStartService;
    private final ApprovalEngine approvalEngine;
    private final DocApprovalEngineAdapter approvalAdapter;
    /** DOC_TYPE.STOCK_EFFECT khác NONE ⇒ mỗi lần đổi trạng thái duyệt phải ghi sổ kho (hanx chốt 14/10). */
    private final StockPostingService stockPostingService;
    private final DocCancelledPublisher docCancelledPublisher;
    private final DocExtSignService extSignService;
    private final DocApprovalMethodService approvalMethods;
    private final DocSignPermission signPermission;
    private final DocTypePolicyService docTypePolicyService;
    private final MenuItemProcessRepository menuItemProcessRepository;
    private final DocTypeRepository docTypeRepository;
    private final DocCloneFieldCleaner cloneFieldCleaner;
    private final DocProcessCarrierResolver processCarrierResolver;
    private final DocHeaderExportService exportService;
    private final DocHeaderListFilter listFilter;
    private final DocHeaderDocumentView documentView;
    private final DocHeaderExecutionFlow executionFlow;
    private final DocHeaderGuards guards;
    private final DocHeaderAttrSync headerAttrSync;
    private final DocFieldLinkSync fieldLinkSync;
    private final DocExecutionStatusService executionStatus;
    private final DocAttrService docAttrService;
    private final DocGridAttrService docGridAttrService;
    private final DocCrossRefRepository docCrossRefRepository;
    private final EntityManager entityManager;
    private final DocConfiguredAccessService access;
    private final com.fis.configengine.service.quality.QualityDocumentService qualityDocuments;
    private final com.fis.configengine.service.quality.QualityNumberReservation qualityNumbers;
    private final DocSamplingRefResolver samplingRef;
    private final DocImportSerialRules importSerialRules;
    /** Mã nhánh lưu riêng + luật một bản / nhánh (nhập hàng vòng 8–10); null khi dựng tay trong test. */
    private DocBranchKeyService branchKeys;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBranchKeys(DocBranchKeyService branchKeys) {
        this.branchKeys = branchKeys;
    }

    /** Năm kế hoạch suy theo văn bản cấp Cục gốc (D-11, vòng 13); null khi dựng tay trong test. */
    private DocPlanYearResolver planYears;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPlanYears(DocPlanYearResolver planYears) {
        this.planYears = planYears;
    }

    /** Kiểu số + sức chứa cột lưu của giá trị client gửi (D-1, D-7); null khi dựng tay trong test. */
    private com.fis.configengine.service.validation.DocValueShapeGuard valueShapeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setValueShapeGuard(com.fis.configengine.service.validation.DocValueShapeGuard valueShapeGuard) {
        this.valueShapeGuard = valueShapeGuard;
    }

    /** Gửi duyệt: mọi bước ký phải xác định được người ký (D-4); null khi dựng tay trong test. */
    private com.fis.configengine.service.approval.DocSignerPlanService signerPlans;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSignerPlans(com.fis.configengine.service.approval.DocSignerPlanService signerPlans) {
        this.signerPlans = signerPlans;
    }

    /** Đệm đọc theo lượt cho thao tác chỉ đọc (cây, danh sách, xuất, đối chiếu); null khi dựng tay trong test. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Thao tác CHỈ ĐỌC chạy trong một lượt đệm đọc ({@link DocReadCache}); không có đệm thì chạy thẳng. */
    private <T> T inReadPass(java.util.function.Supplier<T> action) {
        return readCache == null ? action.get() : readCache.within(action);
    }
    /**
     * Tạo biên bản, chứng từ nhập/xuất hàng.
     * 
     * @param dto DTO chứng từ nhập/xuất hàng.
     * @return DTO chi tiết chứng từ nhập/xuất hàng.
     */
    @Override
    public DocHeaderDto createMinutes(DocHeaderDto dto) {
        requireRecordEditingAllowed(dto.getDocTypeCode());
        DocTypeConfigDto qualityConfig = docTypeConfigService.fetch(dto.getDocTypeCode());
        // Số / độ dài kiểm trước mọi bước tính toán và ghi: "abc" ở ô số, chuỗi vượt sức chứa cột ⇒ 400 nêu ô (D-1, D-7)
        checkValueShape(qualityConfig, dto, null);
        var quality = qualityDocuments == null ? null : qualityDocuments.policy(qualityConfig);
        if (quality != null) {
            qualityDocuments.normalize(qualityConfig, dto);
            requireClientProcessKey(dto, quality.processKey());
            // Approval uses the form's three roles, regardless of where the form was opened.
            return create(dto, quality.processKey());
        }
        // Biên bản QLCL lập từ tab màn QLCL không có menu: mượn luồng của chứng từ nhập hàng nó tham chiếu
        if (ValidationUtils.isBlank(dto.getMenuCode())) {
            DocHeader carrier = processCarrierResolver.find(dto).orElseThrow(() -> new ValidationException(
                    messageHelper.getMessage("businessMinutes.validation.process.carrierNotFound")));
            requireProcessOfCarrier(dto, carrier.getProcessKey());
            return create(dto, carrier.getProcessKey(), null, carrier.getProcessInstanceId());
        }
        String processKey = resolveProcessKey(dto);
        requireClientProcessKey(dto, processKey);
        return create(dto, processKey);
    }

    /**
     * Quy trình do SERVER quyết định (menu × loại hàng × hình thức, hoặc luồng của chứng từ căn cứ); client gửi kèm
     * {@code processKey} khác thì chặn thay vì lặng lẽ bỏ qua — tránh tạo chứng từ "theo" luồng khác (D-3, T-107).
     * Màn form động không gửi {@code processKey} khi tạo nên không bị ảnh hưởng.
     */
    private void requireClientProcessKey(DocHeaderDto dto, String processKey) {
        String requested = ValidationUtils.isBlank(dto.getRequestedProcessKey()) ? null : dto.getRequestedProcessKey().trim();
        if (requested != null && !requested.equalsIgnoreCase(processKey)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.process.mismatch",
                    requested, processKey));
        }
    }

    /**
     * Mượn luồng của chứng từ căn cứ (không có menu): hình thức / loại hàng client gửi phải thuộc một tổ hợp
     * {@code MENU_ITEM_PROCESS} còn hiệu lực dẫn tới đúng quy trình đó — vd QĐ lương thực đấu thầu không nhận hình thức
     * Mua trực tiếp, không nhận loại hàng Vật tư. Quy trình không khai ở MENU_ITEM_PROCESS (vd QLCL) thì không xét. Đọc
     * cấu hình, không viết cứng mã hình thức / loại hàng (D-3, T-107).
     */
    private void requireProcessOfCarrier(DocHeaderDto dto, String processKey) {
        requireClientProcessKey(dto, processKey);
        if (ValidationUtils.isBlank(processKey)) {
            return;
        }
        List<MenuItemProcess> combos = menuItemProcessRepository.findByProcessKeyOrderByMenuItemProcessIdAsc(processKey)
                .stream().filter(p -> p.getStatus() == null || p.getStatus() != 0).toList();
        if (combos.isEmpty()) {
            return;
        }
        requireAmong("businessMinutes.validation.method.notInProcess", dto.getMethod(), processKey,
                combos.stream().map(MenuItemProcess::getMethod).toList());
        requireAmong("businessMinutes.validation.category.notInProcess", dto.getCategoryCode(), processKey,
                combos.stream().map(MenuItemProcess::getCategoryCode).toList());
    }

    private void requireAmong(String msgKey, String value, String processKey, List<String> allowed) {
        List<String> valid = allowed.stream().filter(v -> !ValidationUtils.isBlank(v)).map(String::trim).distinct().toList();
        if (ValidationUtils.isBlank(value) || valid.isEmpty()
                || valid.stream().anyMatch(v -> v.equalsIgnoreCase(value.trim()))) {
            return;
        }
        throw new ValidationException(messageHelper.getMessage(msgKey, value.trim(), processKey, String.join(", ", valid)));
    }

    /** Kiểu số + sức chứa cột lưu; {@code existing} null = tạo mới (kiểm mọi giá trị), có = chỉ kiểm giá trị đổi. */
    private void checkValueShape(DocTypeConfigDto config, DocHeaderDto dto, DocHeader existing) {
        if (valueShapeGuard == null || config == null) {
            return;
        }
        valueShapeGuard.check(config, dto.getAttrs(), dto.getGridAttrs(),
                existing == null ? Map.of() : workflow.getAttrs(existing),
                existing == null ? Map.of() : workflow.getGridAttrs(existing.getDocHeaderId()));
    }

    @Override
    public DocHeaderDto createStandalone(DocHeaderDto dto) {
        requireRecordEditingAllowed(dto.getDocTypeCode());
        if (ValidationUtils.isBlank(dto.getDocTypeCode())) {
            throw new ValidationException(messageHelper.getMessage(MSG_DOC_TYPE_REQUIRED));
        }
        DocTypeConfigDto config = docTypeConfigService.fetch(dto.getDocTypeCode());
        checkValueShape(config, dto, null);
        // Không có quy trình Flowable để ghim thì chỉ có một đường duyệt: gửi sang hệ thống thứ 3 ký.
        if (ValidationUtils.isBlank(config.getExtSignEndpoint())) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.validation.standalone.extSignRequired", config.displayName()));
        }
        return create(dto, (String) null);
    }

    /**
     * Quy trình duyệt ghim lúc tạo, tra theo menu × loại hàng × hình thức (MENU_ITEM_PROCESS) — không
     * nhận từ client, kẻo chọn được quy trình ít cấp duyệt hơn. Chưa có quy trình (không gửi menu,
     * hoặc tổ hợp menu × loại hàng × hình thức chưa khai) thì chặn tạo mới.
     */
    private String resolveProcessKey(DocHeaderDto dto) {
        if (ValidationUtils.isBlank(dto.getMenuCode())) {
            throw processNotFound();
        }
        return menuItemProcessRepository.findActive(dto.getMenuCode().trim(),
                        ValidationUtils.isBlank(dto.getCategoryCode()) ? null : dto.getCategoryCode().trim(),
                        ValidationUtils.isBlank(dto.getMethod()) ? null : dto.getMethod().trim())
                .map(MenuItemProcess::getProcessKey)
                .filter(key -> !ValidationUtils.isBlank(key))
                .orElseThrow(this::processNotFound);
    }

    /**
     * Thêm {@link AppConstants#GOODS_CATEGORY_ATTR_KEY} vào attrs khi có mã loại hàng. Giá trị client đã gửi (vd nhân bản
     * từ bản gốc) được giữ; không có mã loại hàng thì trả nguyên attrs.
     */
    static Map<String, String> withCategoryAttr(Map<String, String> attrs, String categoryCode) {
        if (ValidationUtils.isBlank(categoryCode)) {
            return attrs;
        }
        Map<String, String> merged = attrs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(attrs);
        String existing = merged.get(AppConstants.GOODS_CATEGORY_ATTR_KEY);
        if (existing == null || existing.isBlank()) {
            merged.put(AppConstants.GOODS_CATEGORY_ATTR_KEY, categoryCode.trim());
        }
        return merged;
    }

    private ValidationException processNotFound() {
        return new ValidationException(messageHelper.getMessage("businessMinutes.validation.process.notFound"));
    }

    private DocHeaderDto create(DocHeaderDto dto, String processKey) {
        return create(dto, processKey, null);
    }

    /** @param linkBaseline giá trị trường liên kết coi như đã hợp lệ (nhân bản: của bản gốc); null = kiểm hết */
    private DocHeaderDto create(DocHeaderDto dto, String processKey, Map<String, String> linkBaseline) {
        return create(dto, processKey, linkBaseline, null);
    }

    /** @param processInstanceId luồng đang chạy mà chứng từ gắn vào (biên bản QLCL mượn luồng nhập hàng); null = chưa có */
    private DocHeaderDto create(DocHeaderDto dto, String processKey, Map<String, String> linkBaseline,
                                String processInstanceId) {
        log.info("Bắt đầu tạo biên bản nhập hàng: docNo={}", dto.getDocNo());
        try {
            listFilter.requireDirection(dto.getDirection());
            // Loại chứng từ quyết định luật kiểm tra, mẫu in, luồng duyệt — bắt buộc và phải có cấu hình.
            if (ValidationUtils.isBlank(dto.getDocTypeCode())) {
                throw new ValidationException(messageHelper.getMessage(MSG_DOC_TYPE_REQUIRED));
            }
            docTypeConfigService.fetch(dto.getDocTypeCode());
            // Khoá hệ thống (Kết thúc nhập hàng) không nhận từ client — bản mới / bản nhân bản luôn Chưa thực hiện
            dto.setAttrs(executionStatus.stripSystemAttrs(dto.getAttrs()));
            // Ô Số chứng từ khoá (Tự sinh): bỏ số client gửi — nhân bản cũng nhận số mới thay vì trùng bản gốc
            applyCreateNumbering(dto);
            // Cột công thức theo dòng rồi trường tổng từ lưới (ô khoá/ẩn) do BE tính lại — trước khi ghi cột DOC_HEADER và kiểm tra
            dto.setGridAttrs(aggregateDefaults.applyRowFormulas(dto.getDocTypeCode(), dto.getGridAttrs()));
            dto.setAttrs(aggregateDefaults.apply(dto.getDocTypeCode(), dto.getAttrs(), dto.getGridAttrs()));
            // Loại hàng chỉ nhận lúc tạo (tra quy trình) — ghi lại vào DOC_ATTR để chứng từ còn biết mình thuộc loại hàng nào
            dto.setAttrs(withCategoryAttr(dto.getAttrs(), dto.getCategoryCode()));
            // Form động gửi mọi trường trong attrs: khoá STORAGE=HEADER (DOC_NO, ABSTRACT…) ghi sang cột DOC_HEADER
            headerAttrSync.applyToHeader(dto.getAttrs(), dto);
            // Số hiệu là trường tự sinh theo tài liệu nghiệp vụ: theo Nguyên tắc sinh số của danh mục chứng từ qua bộ
            fillMissingDocNo(dto);
            dto.setAttrs(headerAttrSync.syncFromHeader(dto.getAttrs(), dto, false));
            // Thứ tự kiểm (P5): quyền kho (ACCESS_SCOPE) TRƯỚC — chưa có quyền thì không chạy luật nào có thể lộ dữ liệu kho
            // ngoài phạm vi; rồi luật nghiệp vụ (lỗi trả ngay); cuối cùng các kiểm chạy NGUỒN SQL (thuộc nguồn, ô tự động,
            // liên kết). Mỗi kiểm vẫn nhận đúng dữ liệu như trước (kiểm nguồn dùng bản chụp lúc kiểm luật).
            access.validateCreate(dto.getDocTypeCode(), DocConfiguredAccessService.context(dto, dto.getAttrs()), dto.getGridAttrs());
            validateMinutes(dto, true);
            Runnable sourceMembership = validateDynamicFields(dto, null);
            // Văn bản thay thế: đã có bản Đã duyệt cùng khoá ghép nhánh thì phải chọn Văn bản bị thay thế
            guards.validateReplacementOnSave(dto.getDocTypeCode(), dto.getDirection(), null, dto.getAttrs());
            // Nhập hàng vào kho theo serial: serial không trùng toàn hệ thống + ghi số đã nhập / trạng thái (md NHVK)
            if (importSerialRules != null) {
                dto.setAttrs(importSerialRules.onSave(dto.getDocTypeCode(), null, dto.getVoucherNo(), dto.getAttrs(),
                        dto.getGridAttrs(), dto.getAttrs()));
            }
            validateCrossRefs(dto.getCrossRefs());
            guards.validateDecisionBranch(dto.getDocTypeCode(), dto.getDirection(), dto.getAttrs(), dto.getGridAttrs(),
                    dto.getDocNo(), null);
            guards.requireOneStocktakePerWarehouse(dto.getDocTypeCode(), dto.getDirection(), dto.getAttrs(), null);
            // Kiểm theo nguồn SQL sau cùng
            sourceMembership.run();
            // Ô tự động (LABEL) phải khớp nguồn theo ô cha gửi lên — lệch thì chặn lưu
            Map<String, String> saveContext = DocAutoFieldVerifier.context(dto.getDirection(),
                    dto.getMethod(), dto.getMenuCode(), dto.getCategoryCode(), false);
            autoFieldVerifier.verify(dto.getDocTypeCode(), saveContext, dto.getAttrs(), dto.getGridAttrs());
            fieldLinkSync.validate(dto.getDocTypeCode(), dto.getDirection(), dto.getAttrs(), linkBaseline, saveContext);

            DocHeader docHeader = docHeaderMapper.toEntity(dto);
            DocWorkflowSupport.applyHeaderAttrs(docHeader, dto.getAttrs());
            headerAttrSync.mirrorAttrsToColumns(dto.getAttrs(), docHeader);
            // Chứng từ mới luôn là Dự thảo; trạng thái và thông tin duyệt chỉ ghi qua luồng gửi duyệt / phê duyệt.
            docHeader.setApprovalStatus(STATUS_DRAFT);
            docHeader.setApprovedDate(null);
            docHeader.setExtApprovalNo(null);
            docHeader.setExtApprovalDate(null);
            docHeader.setExtSendRef(null);
            docHeader.setExtSentAt(null);
            docHeader.setProcessInstanceId(processInstanceId);
            docHeader.setProcessKey(processKey);
            docHeader.setStatus(AppConstants.Status.ACTIVE_CODE);
            docHeader.setDocHeaderId(null);
            docHeader.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            docHeader.setCreatedBy(CoreUtils.getUsername());
            DocHeader saved = repo.save(docHeader);

            workflow.saveChildren(saved.getDocHeaderId(), dto.getSignatures(), dto.getCrossRefs());
            Map<String, String> savedAttrs = headerAttrSync.syncFromHeader(dto.getAttrs(), saved, true);
            workflow.saveDynamicFields(saved.getDocTypeCode(), saved.getDocHeaderId(), savedAttrs, dto.getGridAttrs());
            // Sau saveChildren: crossRefs client gửi (nếu có) không xoá được liên kết suy từ trường
            fieldLinkSync.syncLinks(saved.getDocTypeCode(), saved.getDocHeaderId(), saved.getDirection(), savedAttrs);
            syncQualityImportLink(saved, dto);
            // Mã nhánh: BE gán sau khi đã có liên kết Quyết định (không nhận từ client) + một bản / nhánh
            if (branchKeys != null) {
                branchKeys.assign(saved);
                branchKeys.requireOnePerBranch(saved);
            }
            saved = withDerivedPlanYear(saved, savedAttrs);
            // STOCK_POST_ON=CREATED ("Khi lập"): ghi sổ kho ngay lúc lưu — sau khi lưới đã ghi xong.
            stockPostingService.onSave(saved);

            log.info("Tạo biên bản nhập hàng thành công: id={}, docNo={}", saved.getDocHeaderId(), saved.getDocNo());
            return toDetailDto(saved);
        } catch (Exception e) {
            log.error("Lỗi khi tạo biên bản nhập hàng: {}", e.getMessage(), e);
            throw e;
        }
    }

    /** Phiếu cấp số (lab) thì nhận số đã giữ; loại tự sinh số thì bỏ số client gửi để cấp lại. */
    private void applyCreateNumbering(DocHeaderDto dto) {
        if (dto.getNumberingTicket() != null && qualityDocuments != null) {
            var policy = qualityDocuments.policy(docTypeConfigService.fetch(dto.getDocTypeCode()));
            if (policy == null || !policy.lab()) {
                throw new ValidationException("Biểu mẫu không hỗ trợ phiếu cấp số.");
            }
            String reservedNumber = qualityNumbers.claim(dto.getNumberingTicket(), dto.getDocTypeCode(), dto.getDirection());
            dto.setDocNo(reservedNumber);
            dto.setAttrs(DocTypeNumbering.withDocNo(dto.getAttrs(), reservedNumber));
            if (reservedNumber != null) {
                return;
            }
        }
        if (numbering.isAutoNumbered(dto.getDocTypeCode())) {
            dto.setDocNo(null);
            dto.setAttrs(DocTypeNumbering.withoutDocNo(dto.getAttrs()));
        }
    }

    /**
     * Số hiệu là trường tự sinh theo tài liệu nghiệp vụ: theo Nguyên tắc sinh số của danh mục chứng từ qua bộ
     * cấp số dùng chung (anh Hà 06/10); không cấp được số thì theo mẫu cũ <mã loại>-<năm>/<NNN> (thiếu mã: BB)
     */
    private void fillMissingDocNo(DocHeaderDto dto) {
        if (dto.getDocNo() != null && !dto.getDocNo().isBlank()) {
            return;
        }
        String docNo = numbering.next(dto.getDocTypeCode(), dto.getDirection(), dto.getAttrs());
        String fallbackPrefix = ValidationUtils.isBlank(dto.getDocTypeCode()) ? "BB" : dto.getDocTypeCode().trim();
        dto.setDocNo(docNo != null ? docNo
                : docNoGenerator.next(fallbackPrefix, "BUSINESS_MINUTES", dto.getDirection(), dto.getPlanYear()));
        dto.setAttrs(DocTypeNumbering.withDocNo(dto.getAttrs(), dto.getDocNo()));
    }

    /**
     * Cập nhật biên bản, chứng từ nhập/xuất hàng.
     */
    @Override
    public DocHeaderDto updateMinutes(DocHeaderDto dto) {
        log.info("Bắt đầu cập nhật biên bản nhập hàng: id={}", dto.getDocHeaderId());
        if (dto.getDocHeaderId() == null) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.id.required"));
        }

        DocHeader existing = loadForUpdateOrThrow(dto.getDocHeaderId());
        // Biến PROCESS_KEY của mọi ngữ cảnh dựng từ DTO phải là của chứng từ ĐÃ LƯU, không phải giá trị client gửi
        dto.setProcessKey(existing.getProcessKey());
        requireRecordEditingAllowed(existing.getDocTypeCode());
        access.requireRecord(existing.getDocTypeCode(), DocConfiguredAccessService.context(existing, workflow.getAttrs(existing)),
                workflow.getGridAttrs(existing.getDocHeaderId()), true);
        // Chỉ Dự thảo/Từ chối được sửa.
        // DocWorkflowSupport#requireStatusIn.
        requireApprovalStatusForChange(existing, STATUS_DRAFT, AppConstants.ApprovalStatus.REJECTED);
        requireEditableIfRejected(existing);
        // Quyết định đã Đang thực hiện / Hoàn thành: chứng từ phía sau đã phát sinh theo chỉ tiêu, sửa là lệch dữ liệu
        executionStatus.requireNotStarted(existing);
        checkValueShape(docTypeConfigService.fetch(existing.getDocTypeCode()), dto, existing);
        Map<String, String> locationContext = overlaid(workflow.getAttrs(existing), dto.getAttrs());
        access.validateHeader(existing.getDocTypeCode(), DocConfiguredAccessService.context(existing, locationContext));
        dto.setAttrs(executionStatus.stripSystemAttrs(dto.getAttrs()));
        // Số tự sinh không đổi khi sửa: bỏ số client gửi, giữ số đã cấp
        if (numbering.isAutoNumbered(existing.getDocTypeCode())) {
            dto.setDocNo(null);
            dto.setAttrs(DocTypeNumbering.withoutDocNo(dto.getAttrs()));
        }
        dto.setGridAttrs(aggregateDefaults.applyRowFormulas(existing.getDocTypeCode(), dto.getGridAttrs()));
        // Chỉ tính lại công thức phần client gửi; ghép dòng ngoài quyền SAU đó để giữ nguyên dữ liệu gốc.
        dto.setGridAttrs(access.mergeForUpdate(existing.getDocTypeCode(), DocConfiguredAccessService.context(existing, locationContext),
                workflow.getGridAttrs(existing.getDocHeaderId()), dto.getGridAttrs()));
        dto.setAttrs(aggregateDefaults.apply(existing.getDocTypeCode(), dto.getAttrs(), dto.getGridAttrs()));
        // Thứ tự kiểm (P5): quyền kho đã kiểm ở trên; luật nghiệp vụ trước, kiểm theo NGUỒN SQL sau cùng (cùng dữ liệu)
        Runnable sourceMembership = validateDynamicFields(dto, existing);
        validateCrossRefs(dto.getCrossRefs());
        // attrs là upsert theo khoá: khoá không gửi giữ giá trị cũ ⇒ kiểm và ghi liên kết trên bản đã gộp
        Map<String, String> previousAttrs = workflow.getAttrs(existing);
        Map<String, String> mergedAttrs = overlaid(previousAttrs, dto.getAttrs());
        Map<String, String> linkAttrs = new LinkedHashMap<>(mergedAttrs);
        Map<String, String> linkContext = DocAutoFieldVerifier.context(existing.getDirection(), dto.getMethod(),
                dto.getMenuCode(), DocFieldExpressionEvaluator.categoryGroupOf(dto.getCategoryCode(), mergedAttrs), true);
        guards.validateDecisionBranch(existing, dto, mergedAttrs);
        guards.requireOneStocktakePerWarehouse(existing.getDocTypeCode(), existing.getDirection(), mergedAttrs,
                existing.getDocHeaderId());
        guards.validateReplacementOnSave(existing.getDocTypeCode(), existing.getDirection(), existing.getDocHeaderId(),
                mergedAttrs);
        applyImportSerialRulesOnUpdate(existing, dto, mergedAttrs);
        sourceMembership.run();
        fieldLinkSync.validate(existing.getDocTypeCode(), existing.getDirection(), linkAttrs, previousAttrs, linkContext);
        autoFieldVerifier.verify(existing.getDocTypeCode(), DocAutoFieldVerifier.context(existing.getDirection(),
                dto.getMethod(), dto.getMenuCode(), DocFieldExpressionEvaluator.categoryGroupOf(dto.getCategoryCode(), mergedAttrs),
                true), mergedAttrs,
                access.visibleGrids(existing.getDocTypeCode(), DocConfiguredAccessService.context(existing, mergedAttrs), dto.getGridAttrs()));
        String previousDocNo = existing.getDocNo();

        applyBusinessFields(existing, dto);
        // Loại kiểm tra (STORAGE=HEADER) đi trong attrs — khoá vắng mặt là giữ nguyên.
        DocWorkflowSupport.applyHeaderAttrs(existing, dto.getAttrs());
        headerAttrSync.mirrorAttrsToColumns(dto.getAttrs(), existing);
        // Không đổi loại chứng từ khi sửa: đổi hoặc xoá trống là né được luật kiểm tra lúc gửi duyệt.
        // Trạng thái duyệt, ngày duyệt, số/ngày duyệt ngoài chỉ đổi qua submit/approve/reject/cancel —
        // nhận từ payload sửa là mở đường đặt thẳng Đã duyệt mà không qua ai ký.
        headerAttrSync.applyToHeader(dto.getAttrs(), existing);
        requireUniqueDocNo(existing, previousDocNo);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        applyQualityProcessKey(existing);
        DocHeader saved = repo.save(existing);

        saveUpdatedChildren(saved, existing, dto, mergedAttrs);
        // STOCK_POST_ON=CREATED: sửa chứng từ thì ghi lại sổ kho (xuat-hang-theo-serial.md BR6).
        stockPostingService.onSave(saved);

        log.info("Cập nhật biên bản nhập hàng thành công: id={}", saved.getDocHeaderId());
        return toDetailDto(saved);
    }

    /** Bản sao của {@code base} đè thêm {@code over} (nếu có) — nền để kiểm / ghi trên dữ liệu đã gộp. */
    private static <V> Map<String, V> overlaid(Map<String, V> base, Map<String, V> over) {
        Map<String, V> merged = new LinkedHashMap<>(base);
        if (over != null) {
            merged.putAll(over);
        }
        return merged;
    }

    private void applyImportSerialRulesOnUpdate(DocHeader existing, DocHeaderDto dto, Map<String, String> mergedAttrs) {
        if (importSerialRules != null) {
            Map<String, List<Map<String, String>>> mergedGrids =
                    overlaid(workflow.getGridAttrs(existing.getDocHeaderId()), dto.getGridAttrs());
            String voucherNo = ValidationUtils.isBlank(mergedAttrs.get("VOUCHER_NO")) ? existing.getVoucherNo()
                    : mergedAttrs.get("VOUCHER_NO");
            dto.setAttrs(importSerialRules.onSave(existing.getDocTypeCode(), existing.getDocHeaderId(), voucherNo,
                    mergedAttrs, mergedGrids, dto.getAttrs()));
        }
    }

    private void applyBusinessFields(DocHeader existing, DocHeaderDto dto) {
        // Cập nhật các trường nghiệp vụ
        // CHỈ update docNo nếu client gửi lên giá trị mới (không null/blank)
        if (dto.getDocNo() != null && !dto.getDocNo().isBlank()) {
            existing.setDocNo(dto.getDocNo());
        }
        existing.setPlanYear(dto.getPlanYear());
        // Payload sửa không mang đơn vị (form không khai ô ORG_UNIT_ID) thì giữ đơn vị đã lưu; xoá ô đã khai đi
        // qua attrs (applyToHeader bên dưới)
        if (dto.getOrgUnitId() != null) {
            existing.setOrgUnitId(dto.getOrgUnitId());
        }

        if (existing.getSignSubmitMode() != null && !existing.getSignSubmitMode().isBlank()
                && dto.getSignSubmitMode() != null
                && !dto.getSignSubmitMode().equals(existing.getSignSubmitMode())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.signSubmitMode.locked"));
        }
        if (existing.getSignSubmitMode() == null || existing.getSignSubmitMode().isBlank()) {
            existing.setSignSubmitMode(dto.getSignSubmitMode());
        }
        existing.setDispatchNo(dto.getDispatchNo());
        // Hình thức ghim cùng quy trình lúc tạo: payload sửa không gửi thì giữ giá trị đã lưu, không xoá trắng
        if (dto.getMethod() != null) {
            existing.setMethod(dto.getMethod());
        }
        existing.setContractNo(dto.getContractNo());
        existing.setContractSignDate(dto.getContractSignDate());
        existing.setStartDate(dto.getStartDate());
        existing.setEndDate(dto.getEndDate());
        existing.setDeadlineDate(dto.getDeadlineDate());
        existing.setStorageDuration(dto.getStorageDuration());
        existing.setAbstractText(dto.getAbstractText());
        existing.setNote(dto.getNote());
        existing.setConclusion(dto.getConclusion());
    }

    private void applyQualityProcessKey(DocHeader existing) {
        if(qualityDocuments!=null) {
            var policy=qualityDocuments.policy(docTypeConfigService.fetch(existing.getDocTypeCode()));
            if(policy!=null && !policy.processKey().equals(existing.getProcessKey())) {
                existing.setProcessKey(policy.processKey());
                // A draft may still point to the shared import execution; it must not submit into that execution.
                existing.setProcessInstanceId(null);
            }
        }
    }

    private void saveUpdatedChildren(DocHeader saved, DocHeader existing, DocHeaderDto dto, Map<String, String> mergedAttrs) {
        // Chứng từ đã từng trình ký trong hệ thống thì khối ký do luồng duyệt ghi (ai ký, lý do từ
        // chối) — không cho payload sửa thay thế, kẻo mất vết ký của vòng trước.
        List<DocSignatureDto> signatures = ValidationUtils.isNullOrEmpty(existing.getProcessInstanceId())
                ? dto.getSignatures() : null;
        workflow.saveChildren(saved.getDocHeaderId(), signatures, dto.getCrossRefs());
        Map<String, String> savedAttrs = headerAttrSync.syncFromHeader(dto.getAttrs(), saved, true);
        workflow.saveDynamicFields(saved.getDocTypeCode(), saved.getDocHeaderId(), savedAttrs, dto.getGridAttrs());
        if (savedAttrs != null) {
            mergedAttrs.putAll(savedAttrs);
        }
        fieldLinkSync.syncLinks(saved.getDocTypeCode(), saved.getDocHeaderId(), saved.getDirection(), mergedAttrs);
        syncQualityImportLink(saved, dto);
        if (importSerialRules != null && AppConstants.Direction.IMPORT.equals(saved.getDirection())) {
            // Phiếu nhập đổi Số lượng thực nhập ⇒ serial đã nhập theo phiếu xoá theo (vòng 8 Q18)
            importSerialRules.onVoucherSaved(saved, workflow.getGridAttrs(saved.getDocHeaderId()));
        }
        if (branchKeys != null) {
            // Đã có mã nhánh: Quyết định căn cứ mới phải cùng nhánh (vòng 8 Q3); chưa có thì gán
            branchKeys.requireSameBranch(saved);
            branchKeys.assign(saved);
            branchKeys.requireOnePerBranch(saved);
        }
        withDerivedPlanYear(saved, mergedAttrs);
    }

    /**
     * Năm kế hoạch của loại khai {@code DOC_EXECUTION_CONFIG.plan-year.doc-types} (Quyết định / Công văn nhập) = năm văn bản
     * cấp Cục gốc cây — BE thắng giá trị client gửi (D-11); gọi sau khi liên kết Quyết định đã ghi.
     */
    private DocHeader withDerivedPlanYear(DocHeader saved, Map<String, String> attrs) {
        return planYears != null && planYears.apply(saved, attrs) ? repo.save(saved) : saved;
    }

    private void syncQualityImportLink(DocHeader entity, DocHeaderDto dto) {
        if(qualityDocuments==null) return;
        var config=docTypeConfigService.fetch(entity.getDocTypeCode());
        var policy=qualityDocuments.policy(config);
        if(policy==null || !policy.lab() || dto.getAttrs()==null) return;
        if(!"1".equals(dto.getAttrs().get("INSPECTION_KIND"))) {
            if(!docCrossRefRepository.findByDocHeaderIdAndLinkType(entity.getDocHeaderId(),QUALITY_IMPORT_LINK).isEmpty()) {
                docCrossRefRepository.deleteByDocHeaderIdAndLinkType(entity.getDocHeaderId(),QUALITY_IMPORT_LINK);
                if(!"4".equals(dto.getAttrs().get("INSPECTION_KIND")))
                    docCrossRefRepository.deleteByDocHeaderIdAndLinkType(entity.getDocHeaderId(),DECISION_LINK);
            }
            return;
        }
        // Do not carry an old intake association when the user changes the lot or intake date.
        docCrossRefRepository.deleteByDocHeaderIdAndLinkType(entity.getDocHeaderId(),QUALITY_IMPORT_LINK);
        docCrossRefRepository.deleteByDocHeaderIdAndLinkType(entity.getDocHeaderId(),DECISION_LINK);
        docCrossRefRepository.flush();
        qualityDocuments.carrierId(config,dto).ifPresent(carrierId->{
            docCrossRefRepository.save(DocCrossRef.builder().docHeaderId(entity.getDocHeaderId()).linkDocHeaderId(carrierId)
                    .linkType(QUALITY_IMPORT_LINK).seqNo(1).createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZoneId.systemDefault())).build());
            int seq=0;
            for(var parent:docCrossRefRepository.findByDocHeaderIdAndLinkType(carrierId,DECISION_LINK)) {
                docCrossRefRepository.save(DocCrossRef.builder().docHeaderId(entity.getDocHeaderId())
                        .linkDocHeaderId(parent.getLinkDocHeaderId()).linkDocNo(parent.getLinkDocNo())
                        .linkType(DECISION_LINK).seqNo(++seq).createdBy(CoreUtils.getUsername())
                        .createdAt(LocalDateTime.now(ZoneId.systemDefault())).build());
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public DocHeaderDto getMinutesById(Long id) {
        return loadMinutes(id, false);
    }

    @Override
    @Transactional(readOnly = true)
    public DocHeaderDto getMinutesById(Long id, boolean includeDocument) {
        return loadMinutes(id, includeDocument);
    }

    private DocHeaderDto loadMinutes(Long id, boolean includeDocument) {
        log.info("Lấy chi tiết biên bản nhập hàng: id={}, includeDocument={}", id, includeDocument);
        DocHeader entity = loadOrThrow(id);
        DocHeaderDto dto = toDetailDto(entity);
        if (qualityDocuments != null) {
            qualityDocuments.fillLocationNode(docTypeConfigService.fetch(entity.getDocTypeCode()), dto);
        }
        if (samplingRef != null) {
            samplingRef.fill(docTypeConfigService.fetch(entity.getDocTypeCode()), entity.getProcessInstanceId(), dto);
        }
        // Chỉ tính ở đường đọc — sau Phê duyệt/Từ chối FE tải lại chi tiết, không dùng cờ của response ghi.
        dto.setCanSign(signPermission.canSign(entity));
        dto.setSignedByCurrentUser(signPermission.signedByCurrentUser(entity.getDocHeaderId()));
        dto.setCancelLocked(guards.cancelLocked(entity));
        dto.setCancelUser(guards.cancelUser(entity));
        dto.setCloneLocked(branchKeys != null && branchKeys.cloneLocked(entity));
        if (includeDocument) {
            documentView.attach(dto);
        }
        return dto;
    }

    /**
     * Xóa biên bản, chứng từ nhập/xuất hàng.
     */
    @Override
    public void deleteMinutes(Long id) {
        log.info("Bắt đầu xóa biên bản nhập hàng: id={}", id);
        DocHeader existing = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(existing.getDocTypeCode());
        access.validateDelete(existing.getDocTypeCode(), DocConfiguredAccessService.context(existing, workflow.getAttrs(existing)),
                workflow.getGridAttrs(existing.getDocHeaderId()));
        requireApprovalStatusForChange(existing, STATUS_DRAFT);
        guards.requireBranchActionAllowed(existing);
        executionFlow.requireNotOverdueOnDelete(existing);

        // Còn chứng từ con hiệu lực trỏ về qua DECISION thì chặn — đếm cả con thuộc đơn vị người xoá không thấy
        List<Long> activeChildIds = DataScopeContext.runUnscoped(() -> activeDecisionChildIds(id));
        if (!activeChildIds.isEmpty()) {
            String docTypeCode = existing.getDocTypeCode();
            String docTypeName = docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .map(DocType::getName)
                .orElse(docTypeCode);
            
            String msg = messageHelper.getMessage("docHeader.delete.hasActiveChildren", 
                docTypeName, existing.getDocNo(), activeChildIds.size());
            log.warn("Xóa chứng từ bị chặn: loại={}, số={}, còn {} biên bản con active", 
                docTypeCode, existing.getDocNo(), activeChildIds.size());
            throw new ValidationException(msg);
        }
        
        // Hoàn phần đã ghi vào kho lúc lưu (serial nhập/xuất) — serial đã đi tiếp thì chặn xoá.
        stockPostingService.onDelete(existing);
        // Phiếu nhập xoá ⇒ chứng từ serial của nó xoá theo (nhap-hang-vao-kho.md, vòng 8 Q18)
        if (importSerialRules != null && AppConstants.Direction.IMPORT.equals(existing.getDirection())) {
            importSerialRules.onVoucherDeleted(existing, CoreUtils.getUsername());
        }

        // Xoá mềm: STATUS=0. Dòng con giữ nguyên, chỉ stamp UPDATED_* để còn tra cứu / khôi phục.
        existing.setStatus(AppConstants.Status.INACTIVE_CODE);
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        existing.setUpdatedBy(username);
        existing.setUpdatedAt(now);
        docAttrService.touchByDocHeaderId(id, username, now);
        docGridAttrService.touchByDocHeaderId(id, username, now);
        docCrossRefRepository.touchByDocHeaderId(id, username, now);
        repo.save(existing);
        log.info("Xóa biên bản nhập hàng thành công: id={}", id);
    }

    /** Id chứng từ con còn hiệu lực trỏ tới {@code id} qua liên kết DECISION. */
    private List<Long> activeDecisionChildIds(Long id) {
        return docCrossRefRepository.findByLinkDocHeaderIdAndLinkType(id, AppConstants.ExecutionStatus.DECISION_LINK_TYPE).stream()
                .map(DocCrossRef::getDocHeaderId)
                .filter(childId -> childId != null && !childId.equals(id))
                .distinct()
                .filter(repo::existsActiveById)
                .toList();
    }

    /**
     * Gửi duyệt chứng từ (cả INTERNAL và EXTERNAL).
     */
    @Override
    public DocHeaderDto submit(Long id, DocSubmitRequestDto request) {
        log.info("Gửi duyệt biên bản: id={}, signSubmitMode={}",
                id, request == null ? null : request.getSignSubmitMode());
        DocHeader entity = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(entity.getDocTypeCode());
        executionFlow.requireWritable(entity);
        workflow.requireStatusIn(MSG, entity.getApprovalStatus(), STATUS_DRAFT,
                AppConstants.ApprovalStatus.REJECTED);
        requireEditableIfRejected(entity);
        guards.requireBranchActionAllowed(entity);
        validateStoredForSubmit(entity);
        try {
            return dispatchSubmit(entity, request);
        } catch (RuntimeException e) {
            throw noMatchingBranchOrOriginal(entity, e);
        }
    }

    /**
     * Quy trình không có nhánh cho loại chứng từ (cổng Flowable báo "No outgoing sequence flow") ⇒ 400 nêu loại chứng từ và
     * quy trình thay vì lỗi thô. Chỉ đổi thông báo lúc Flowable ĐÃ báo lỗi này — không chặn trước, nên hành vi lúc Flowable
     * chạy được giữ nguyên (T-107 L3: BBKTKT gắn quy trình lương thực, nhánh bỏ từ NHAP_LTM_DTHAU v15).
     */
    private RuntimeException noMatchingBranchOrOriginal(DocHeader entity, RuntimeException error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            String text = t.getMessage();
            if (text != null && text.contains(NO_OUTGOING_FLOW)) {
                java.util.regex.Matcher gateway = GATEWAY_ID.matcher(text);
                return new ValidationException(messageHelper.getMessage("businessMinutes.submit.noMatchingBranch",
                        entity.getDocTypeCode(), entity.getProcessKey(), gateway.find() ? gateway.group(1) : "?"), error);
            }
        }
        return error;
    }

    private static final String NO_OUTGOING_FLOW = "No outgoing sequence flow";
    private static final java.util.regex.Pattern GATEWAY_ID =
            java.util.regex.Pattern.compile("exclusive gateway '([^']+)'");

    private DocHeaderDto dispatchSubmit(DocHeader entity, DocSubmitRequestDto request) {
        String signSubmitMode = request == null ? null : request.getSignSubmitMode();
        // Loại chứng từ khai ký qua hệ thống thứ 3 . Trình ký ngoài (tự tải văn bản đã ký) vẫn dùng được làm đường dự phòng.
        if (!AppConstants.SignSubmitMode.EXTERNAL.equals(signSubmitMode) && extSignService.endpointOf(entity) != null) {
            // Dựng văn bản khi CÒN Dự thảo (renderAndStore từ chối khi đã Chờ duyệt), rồi mới giữ hàng / kiểm dòng hàng
            // TRƯỚC khi gửi đi: thiếu hàng thì chặn ở đây, đừng để QLVB ký xong mới báo "vượt tồn" ở callback.
            // send() lỗi thì transaction rollback luôn phần giữ.
            String fileKey = extSignService.prepare(entity);
            entity.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
            stockPostingService.sync(entity);
            extSignService.send(entity, fileKey);
            DocHeader saved = touchAndSave(entity);
            log.info("Gửi duyệt (gửi hệ thống thứ 3 ký) thành công: id={}, extSendRef={}",
                    saved.getDocHeaderId(), saved.getExtSendRef());
            return toDetailDto(saved);
        }
        // Trình ký ngoài hệ thống — loại khai ACTION_POLICY.externalStaysPending (biên bản QLCL vật tư) vẫn qua các bước ký
        // trong hệ thống sau khi ghi nhận văn bản ngoài; loại khác (vd Biên bản đối chiếu chỉ tiêu CL) chuyển THẲNG Đã duyệt
        if (AppConstants.SignSubmitMode.EXTERNAL.equals(signSubmitMode)) {
            // Nạp cấu hình hình thức ký đúng 1 lần cho cả lượt (cấu hình + trường động; DocApprovalMethodService#resolve).
            DocApprovalMethodService.Methods methods = approvalMethods.resolve(entity);
            approvalMethods.requireSubmit(methods, signSubmitMode, null);
            return docTypePolicyService.externalStaysPending(entity)
                    ? submitExternalThenInternal(entity, request, methods)
                    : submitExternal(entity, request);
        }
        // Trình ký trong hệ thống
        if (AppConstants.SignSubmitMode.INTERNAL.equals(signSubmitMode)) {
            return submitInternal(entity, approvalMethods.requireSubmit(
                    approvalMethods.resolve(entity), signSubmitMode, request.getSignMethod()));
        }
        throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.signSubmitMode.required"));
    }

    /**
     * "Lưu và gửi duyệt":
     * Cả lưu lẫn gửi nằm trong transaction của lớp: gửi duyệt bị chặn thì phần vừa lưu rollback theo,
     * người dùng không bị để lại bản nửa vời mà tưởng đã gửi.
     */
    @Override
    public DocHeaderDto saveAndSubmit(DocSaveAndSubmitRequest request) {
        if (request == null || request.getMinutes() == null) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.saveAndSubmit.minutes.required"));
        }
        DocHeaderDto saved = request.getMinutes().getDocHeaderId() == null
                ? createMinutes(request.getMinutes())
                : updateMinutes(request.getMinutes());
        return submit(saved.getDocHeaderId(), request.getSubmit());
    }

    /**
     * Gửi duyệt kiểm lại TOÀN BỘ trường động đã lưu — lúc lưu chỉ kiểm khi request có gửi trường động,
     * nên chứng từ lưu không kèm trường động (hoặc lưu trước khi cấu hình luật đổi) vẫn có thể thiếu
     * trường bắt buộc. Chứng từ chưa gắn loại thì bỏ qua.
     */
    private void validateStoredForSubmit(DocHeader entity) {
        if (ValidationUtils.isNullOrEmpty(entity.getDocTypeCode())) {
            return;
        }
        DocHeaderDto stored = new DocHeaderDto();
        stored.setDocHeaderId(entity.getDocHeaderId());
        stored.setDirection(entity.getDirection());
        stored.setMethod(entity.getMethod());
        stored.setDocTypeCode(entity.getDocTypeCode());
        stored.setAttrs(workflow.getAttrs(entity));
        stored.setGridAttrs(workflow.getGridAttrs(entity.getDocHeaderId()));
        // Dự thảo không tính là "đã có BB" nên lúc gửi duyệt phải kiểm lại (2 bản nháp cùng ngăn/lô)
        guards.requireOneStocktakePerWarehouse(entity.getDocTypeCode(), entity.getDirection(), stored.getAttrs(),
                entity.getDocHeaderId());
        DocTypeConfigDto config = docTypeConfigService.fetch(entity.getDocTypeCode());
        // Bước gửi duyệt: thêm luật khai APPLY_WHEN theo STEP = 'SUBMIT' (Lưu nháp không chạy các luật này)
        if (qualityDocuments != null) {
            qualityDocuments.normalize(config, stored);
            qualityDocuments.validateForSubmit(config, stored);
            if (qualityDocuments.policy(config) != null) {
                // A saved quality document keeps its issue date when submitted on a later day (PM-902).
                config.setRules(config.getRules().stream().filter(r -> !(ISSUE_DATE_ATTR.equals(r.getFieldKey())
                        && "MIN".equals(r.getRuleKind()))).toList());
            }
        }
        docFieldValidationService.validateForSubmit(config, stored);
        sourceMembershipValidator.validate(config, stored);
        // Một văn bản còn hiệu lực cho mỗi nhánh: chưa chọn Văn bản bị thay thế / còn bản Chờ duyệt cùng khoá ⇒ chặn
        guards.validateReplacementOnSubmit(entity, stored.getAttrs());
        // Chứng từ có tác động kho mà thiếu khoá hệ thống trong lưới thì duyệt xong tồn kho không đổi — chặn từ lúc gửi duyệt.
        // Chứng từ chốt serial cho một phiếu xuất (VOUCHER_NO) ghi sổ trên dòng giữ của phiếu đó, không đọc lưới của nó.
        if (!stockPostingService.postsThroughVoucher(entity)) {
            stockKeyRequirementValidator.validate(config);
        }
    }

    /**
     * Ký ngoài hệ thống: ghi nhận thủ công số/ngày phê duyệt +
     * liên kết văn bản người dùng tự ký đã tải lên, duyệt thẳng — KHÔNG đi qua các bước ký trên
     * Flowable, nhưng Flowable vẫn được KẾT THÚC theo (hanx chốt 2026-10-01, xem
     * {@link #endWorkflowForExternalApproval}).
     */
    private DocHeaderDto submitExternal(DocHeader entity, DocSubmitRequestDto request) {
        requireExternalApproval(entity, request);
        // G-06 mở rộng (phase L): duyệt ngoài = Đã duyệt ngay ⇒ cùng luật chặn như Phê duyệt (serial Đang nhập / chưa có)
        if (importSerialRules != null) {
            importSerialRules.requireSerialCompleteForApproval(entity);
        }

        // Từng trình trong hệ thống rồi bị Từ chối: văn bản của vòng đó không còn hiệu lực — duyệt
        // bên ngoài thì "Xem văn bản" phải sinh từ mẫu, không trả bản cũ dở dang chữ ký.
        // EXTERNAL tự dọn ở đây vì ApprovalEngine (fis-approval) chỉ phục vụ INTERNAL, chưa có hook discard.
        docTemplateRenderService.discardGenerated(entity.getDocHeaderId());

        entity.setSignSubmitMode(AppConstants.SignSubmitMode.EXTERNAL);
        entity.setExtApprovalNo(request.getExtApprovalNo().trim());
        entity.setExtApprovalDate(request.getExtApprovalDate());
        approvalAdapter.apply(entity, new ApprovalOutcome(ApprovalOutcome.State.APPROVED,
                null, null, List.of()));
        stockPostingService.sync(entity);
        DocHeader saved = touchAndSave(entity);
        // Chiều nhập: người cập nhật kết quả duyệt ngoài — người duy nhất được Hủy chứng từ này (quy-uoc-ql-nk.md:87)
        String externalApprover = CoreUtils.getUsername();
        if (AppConstants.Direction.IMPORT.equals(saved.getDirection()) && !ValidationUtils.isBlank(externalApprover)) {
            docAttrService.upsertAttrs(saved.getDocHeaderId(), new java.util.HashMap<>(
                    Map.of(AppConstants.ExecutionStatus.EXT_APPROVED_BY_ATTR, externalApprover)));
        }

        for (Long documentId : request.getDocumentIds()) {
            documentService.linkDocumentToObject(documentId, AppConstants.DocOwnerTable.DOC_HEADER,
                    saved.getDocHeaderId(), AppConstants.DocLinkRole.EXTERNAL_APPROVAL);
        }

        // Gọi Flowable SAU CÙNG: mọi kiểm tra + ghi cục bộ ở trên đã qua; bpm-service lỗi thì
        // exception làm rollback transaction của lớp ⇒ chứng từ KHÔNG thành "Đã duyệt" trong khi
        // Flowable vẫn còn task mở.
        endWorkflowForExternalApproval(saved);

        log.info("Gửi duyệt (ký ngoài hệ thống) thành công: id={}, extApprovalNo={}, processInstanceId={}",
                saved.getDocHeaderId(), request.getExtApprovalNo(), saved.getProcessInstanceId());
        return toDetailDto(saved);
    }

    /** Số / ngày phê duyệt bên ngoài và file đã ký là bắt buộc; file phải dùng được cho chứng từ này. */
    private void requireExternalApproval(DocHeader entity, DocSubmitRequestDto request) {
        if (ValidationUtils.isNullOrEmpty(request.getExtApprovalNo()) || request.getExtApprovalNo().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.extApprovalNo.required"));
        }
        if (request.getExtApprovalDate() == null) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.extApprovalDate.required"));
        }
        if (CollectionUtils.isEmpty(request.getDocumentIds())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.submit.externalFile.required"));
        }
        documentService.requireUsableForExternalApproval(entity.getDocHeaderId(), request.getDocumentIds());
    }

    /**
     * Biên bản QLCL vật tư gửi duyệt bên ngoài: ghi nhận số / ngày / file phê duyệt bên ngoài (nhà cung cấp ký giấy) rồi
     * VẪN chạy các bước ký trong hệ thống ⇒ Chờ duyệt, nội bộ ký đủ chân mới Đã duyệt (chốt chị Sa 14/10; QLCL
     * 0-Tong-quan.md "Gửi duyệt — Vật tư - thiết bị"). Liên kết file trước khi start Flowable: lỗi ghi cục bộ thì rollback,
     * không để lại instance đang chạy.
     */
    private DocHeaderDto submitExternalThenInternal(DocHeader entity, DocSubmitRequestDto request,
                                                    DocApprovalMethodService.Methods methods) {
        // Không có hình thức ký nội bộ khả dụng ⇒ 400 NGAY, không rơi về công tắc toàn hệ thống (sẽ kẹt Chờ duyệt).
        String signMethod = approvalMethods.requireInternalDefault(methods);
        requireExternalApproval(entity, request);
        entity.setExtApprovalNo(request.getExtApprovalNo().trim());
        entity.setExtApprovalDate(request.getExtApprovalDate());
        for (Long documentId : request.getDocumentIds()) {
            documentService.linkDocumentToObject(documentId, AppConstants.DocOwnerTable.DOC_HEADER,
                    entity.getDocHeaderId(), AppConstants.DocLinkRole.EXTERNAL_APPROVAL);
        }
        log.info("Gửi duyệt bên ngoài, vẫn ký trong hệ thống: id={}, extApprovalNo={}", entity.getDocHeaderId(),
                entity.getExtApprovalNo());
        return submitInternal(entity, signMethod);
    }

    /**
     * Duyệt ngoài thì Flowable cũng phải ghi nhận là xong, không chỉ {@code APPROVAL_STATUS}:
     *
     * Lý do kết thúc ({@code EXTERNAL_APPROVED|<số văn bản>}) nằm ở
     * {@code ACT_HI_PROCINST.DELETE_REASON_} — tra lịch sử phân biệt được với duyệt trong hệ thống.
     *
     * <p>Chứng từ chưa gắn {@code PROCESS_KEY} (loại không cấu hình luồng duyệt) thì chỉ dọn instance
     * đang chạy nếu có, không start gì. Khoá/mở bước tiếp theo của LUỒNG vẫn suy từ
     * {@code APPROVAL_STATUS} như trước — không phụ thuộc kết quả ở đây.</p>
     *
     * <p>API bên bpm-service không idempotent khi có processKey (gọi lại sẽ ghi thêm 1 instance);
     * an toàn vì {@link #submit} đã chặn theo trạng thái Dự thảo/Từ chối trước khi tới đây.</p>
     */
    private void endWorkflowForExternalApproval(DocHeader entity) {
        EndResultDto ended = workflowStartService.endByBusinessKey(
                businessKey(entity.getDocHeaderId()),
                "EXTERNAL_APPROVED|" + entity.getExtApprovalNo(),
                entity.getProcessKey(),
                approvalAdapter.processVariables(entity));
        if (!ended.getProcessInstanceIds().isEmpty()) {
            // entity đang được quản lý trong transaction ⇒ dirty checking tự flush lúc commit.
            entity.setProcessInstanceId(ended.getProcessInstanceIds().get(0));
        }
    }

    /**
     * Ký trong hệ thống: đi qua {@link ApprovalEngine} (library/fis-approval, dùng chung với
     * {@code report-service}). ĐÓNG BĂNG bản trình trước khi start, để {@code CURRENT_FILE_KEY}
     * có đối tượng cho các bước ký PDF chồng lên.
     *
     * @param signMethod hình thức ký trong hệ thống đã chọn theo cấu hình chứng từ ({@code SIM}: không tự ký bước người
     *                   gửi; {@code REMOTE}: tự ký qua SIGN_PDF); null = công tắc toàn hệ thống như trước 27/10
     */
    private DocHeaderDto submitInternal(DocHeader entity, String signMethod) {
        if (ValidationUtils.isNullOrEmpty(entity.getDocTypeCode())) {
            throw new ValidationException(messageHelper.getMessage(MSG_DOC_TYPE_REQUIRED));
        }
        DocTypeConfigDto config = docTypeConfigService.fetch(entity.getDocTypeCode());
        // Kiểm tra cấu hình flowable
        if (config.getRequireApproval() == null || config.getRequireApproval() != 1) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.submit.approvalNotRequired", config.displayName()));
        }
        if (ValidationUtils.isNullOrEmpty(entity.getProcessKey())) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.submit.noProcessKey", config.displayName()));
        }

        // Bước ký nào chưa xác định được người ký thì chặn ngay, chứng từ giữ Dự thảo — không để kẹt Chờ duyệt (D-4)
        if (signerPlans != null) {
            signerPlans.requireResolvedForSubmit(entity);
        }
        // Chốt bản đưa đi duyệt vào quản lý văn bản — cũng là fileKey đầu vào cho ApprovalEngine.
        docTemplateRenderService.renderAndStore(entity.getDocHeaderId());
        String fileKey = docTemplateRenderService.currentFileKey(entity.getDocHeaderId(),
                AppConstants.GENERATED_DOCUMENT_LINK_ROLE);
        entity.setSignSubmitMode(AppConstants.SignSubmitMode.INTERNAL);
        entity.setCurrentFileKey(fileKey);

        ApprovalOutcome outcome = approvalEngine.submit(
                approvalAdapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.STRICT),
                approvalAdapter.processVariables(entity), approvalMethods.submitPolicy(signMethod));
        approvalAdapter.apply(entity, outcome);
        stockPostingService.sync(entity);
        DocHeader saved = touchAndSave(entity);

        log.info("Gửi duyệt (ký trong hệ thống) thành công: id={}, processKey={}, processInstanceId={}",
                saved.getDocHeaderId(), entity.getProcessKey(), saved.getProcessInstanceId());
        DocHeaderDto dto = toDetailDto(saved);
        dto.setSimSignRequired((signMethod == null || DocApprovalMethodService.SIM.equals(signMethod))
                && approvalEngine.simSignRequired(
                approvalAdapter.target(saved, saved.getProcessKey(), DocChosenSigners.Mode.LENIENT)));
        return dto;
    }

    /**
     * Phê duyệt không cần mã PIN ký số: luật ACTION_POLICY {@code pinExempt} của loại chứng từ (khai {@code applyWhen}
     * theo chiều, vd Báo cáo kết quả chỉ chiều xuất — chiều nhập vẫn ký số như mọi chứng từ khác).
     */
    private boolean isPinExempt(Long id) {
        return repo.findById(id).map(docTypePolicyService::pinExempt).orElse(false);
    }

    @Override
    public DocHeaderDto approve(Long id, String pin, String signMethod) {
        log.info("Phê duyệt biên bản: id={}", id);
        // Mỗi cấp duyệt bắt buộc mã PIN ký số; chỉ kiểm không rỗng, không lưu .
        // Ngoại lệ: Báo cáo kết quả xuất hàng phê duyệt bằng hộp xác nhận, không ký số (bao-cao-ket-qua.md §5).
        if (ValidationUtils.isBlank(pin) && !isPinExempt(id)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.approve.pin.required"));
        }
        DocHeader entity = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(entity.getDocTypeCode());
        workflow.requireStatus(MSG, entity.getApprovalStatus(), AppConstants.ApprovalStatus.PENDING);

        if (!AppConstants.SignSubmitMode.INTERNAL.equals(entity.getSignSubmitMode())) {
            // Chỉ ký trong hệ thống mới có bước duyệt; duyệt thẳng ở đây là bỏ qua kiểm quyền.
            throw new ValidationException(messageHelper.getMessage("businessMinutes.approve.notInternal"));
        }
        // Nhánh quá hạn / đã Kết thúc: duyệt từ danh sách, Việc của tôi cũng bị chặn (QĐ xuất §6.3, §6.4)
        guards.requireBranchActionAllowed(entity);
        requireRecordAccessBeforeEngine(entity);
        // G-06: phiếu có chứng từ serial còn Đang nhập ⇒ chưa Phê duyệt được (luật APPROVE_BLOCK_SERIAL_IN_PROGRESS)
        if (importSerialRules != null) {
            importSerialRules.requireSerialCompleteForApproval(entity);
        }
        if (qualityDocuments != null) {
            var quality = qualityDocuments.policy(docTypeConfigService.fetch(entity.getDocTypeCode()));
            if (quality != null && !quality.lab() && !quality.processKey().equals(entity.getProcessKey())) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.approve.qualityLegacyWorkflow"));
            }
        }
        // RỦI RO ĐÃ CHẤP NHẬN : đường REMOTE ("Hệ thống ký số") KHÔNG xác minh PIN — máy chủ ký thay
        // người duyệt qua SIGN_PDF, PIN ở trên chỉ kiểm không rỗng và không đi tiếp. Đừng "vá" mà không hỏi lại hanx.
        ApprovalOutcome outcome = approvalEngine.approve(
                approvalAdapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.LENIENT),
                approvalMethods.approvePolicy(entity, signMethod));
        approvalAdapter.apply(entity, outcome);
        stockPostingService.sync(entity);
        // Bản ký số các cấp do ApprovalEngine ghi vào CURRENT_FILE_KEY — "Xem văn bản" trả bản đó, không sinh lại từ mẫu.
        DocHeaderDto dto = toDetailDto(touchAndSave(entity));
        dto.setWarning(outcome.warning());
        return dto;
    }

    /**
     * Từ chối chứng từ
     *
     * <p>Người duyệt bắt buộc nhập lý do; lý do + thời điểm lưu vào dòng ký của bước bị từ chối để
     * người soạn thảo tra cứu (quy-uoc-ql-nk.md §3).</p>
     */
    @Override
    public DocHeaderDto reject(Long id, String reason) {
        log.info("Từ chối biên bản: id={}", id);
        if (ValidationUtils.isNullOrEmpty(reason) || reason.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.rejectReason.required"));
        }
        String rejectReason = reason.trim();
        DocHeader entity = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(entity.getDocTypeCode());
        workflow.requireStatus(MSG, entity.getApprovalStatus(), AppConstants.ApprovalStatus.PENDING);
        guards.requireBranchActionAllowed(entity);
        requireRecordAccessBeforeEngine(entity);

        if (AppConstants.SignSubmitMode.INTERNAL.equals(entity.getSignSubmitMode())) {
            ApprovalOutcome outcome = approvalEngine.reject(
                    approvalAdapter.target(entity, entity.getProcessKey()), rejectReason);
            approvalAdapter.apply(entity, outcome);
        } else {
            // Không có bước Flowable (Chờ duyệt từ dữ liệu cũ): vẫn lưu lý do + người từ chối vào DOC_SIGNATURE.
            approvalAdapter.apply(entity, approvalEngine.recordRejection(
                    approvalAdapter.target(entity, entity.getProcessKey()), AppConstants.SIGN_ROLE_APPROVER,
                    rejectReason));
        }
        stockPostingService.sync(entity);
        return toDetailDto(touchAndSave(entity));
    }

    /**
     * Trạng thái duyệt cho phép sửa/xoá. Quyết định chiều nhập không trình ký, quyền sửa theo Trạng thái thực hiện
     * (qd-nhap-hang.md § Điều kiện được sửa) ⇒ chỉ chặn bản đang Chờ duyệt; loại khác giữ {@code expected}.
     */
    private void requireApprovalStatusForChange(DocHeader entity, String... expected) {
        if (AppConstants.Direction.IMPORT.equals(entity.getDirection())
                && executionStatus.appliesTo(entity.getDocTypeCode())) {
            workflow.requireStatusIn(MSG, entity.getApprovalStatus(), STATUS_DRAFT,
                    AppConstants.ApprovalStatus.REJECTED, AppConstants.ApprovalStatus.APPROVED);
            return;
        }
        workflow.requireStatusIn(MSG, entity.getApprovalStatus(), expected);
    }

    /**
     * Chứng từ Từ chối thuộc loại không cho sửa thì không được sửa cũng không gửi duyệt lại — người
     * soạn thảo phải nhân bản thành bản Dự thảo mới.
     */
    private void requireEditableIfRejected(DocHeader entity) {
        if (AppConstants.ApprovalStatus.REJECTED.equals(entity.getApprovalStatus())
                && !docTypePolicyService.allowEditOnReject(entity)) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.validation.rejected.notEditable",
                    docTypeConfigService.displayName(entity.getDocTypeCode())));
        }
    }

    /** Khoá nghiệp vụ Flowable của 1 chứng từ. Quy ước dùng chung toàn hệ thống: {@code <BẢNG>:<id>}. */
    private static String businessKey(Long docHeaderId) {
        return AppConstants.DocOwnerTable.DOC_HEADER + ":" + docHeaderId;
    }

    /**
     * Hủy chứng từ đã PHÊ DUYỆT (sau khi phát hiện sai sót).
     */
    @Override
    public DocHeaderDto cancel(Long id, String reason) {
        log.info("Hủy biên bản: id={}", id);
        workflow.requireCancelReason(MSG, reason);
        if (reason.trim().length() > CANCEL_REASON_MAX) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.cancelReason.tooLong",
                    String.valueOf(CANCEL_REASON_MAX)));
        }
        DocHeader entity = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(entity.getDocTypeCode());
        // Hủy văn bản được cả khi đang Chờ duyệt (người lập rút lại) lẫn khi đã Đã duyệt.
        workflow.requireStatusIn(MSG, entity.getApprovalStatus(), AppConstants.ApprovalStatus.PENDING,
                AppConstants.ApprovalStatus.APPROVED);
        // Gửi hệ thống thứ 3 ký (QLVB): duyệt / từ chối / hủy đều làm ở hệ thống đó, hệ này chỉ nhận kết quả (quan-ly-van-ban.md)
        if (DocHeaderGuards.signedByExtSystem(entity)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.cancel.extSystem",
                    docTypeConfigService.displayName(entity.getDocTypeCode())));
        }
        if (AppConstants.ApprovalStatus.PENDING.equals(entity.getApprovalStatus())
                && !docTypePolicyService.allowCancelWhilePending(entity.getDocTypeCode())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.cancel.pendingNotAllowed",
                    docTypeConfigService.displayName(entity.getDocTypeCode())));
        }
        // Nhánh Chi cục đã Kết thúc nhập hàng: không hủy được chứng từ nào của nhánh (quy-uoc-ql-nk.md §4)
        guards.requireNotLocked(entity);
        if (AppConstants.ApprovalStatus.APPROVED.equals(entity.getApprovalStatus())
                && AppConstants.Direction.IMPORT.equals(entity.getDirection())) {
            workflow.requireLastSigner(MSG, id);
            guards.requireExternalApprover(entity);
        }
        if (AppConstants.ApprovalStatus.PENDING.equals(entity.getApprovalStatus())) {
            requireRecordAccessBeforeEngine(entity);
            // Đang chờ duyệt trong hệ thống.
            workflowStartService.endByBusinessKey(businessKey(id), "CANCELLED|" + reason.trim(), null, null);
        }
        entity.setApprovalStatus(AppConstants.ApprovalStatus.CANCELLED);
        // Quy ước QLNK §4: lưu lý do và thời điểm hủy (cột có sẵn trên DOC_HEADER)
        entity.setCancelReason(reason.trim());
        entity.setCancelledBy(CoreUtils.getUsername());
        entity.setCancelledAt(LocalDateTime.now(ZoneId.systemDefault()));
        stockPostingService.sync(entity);
        // Điểm duy nhất đặt Đã hủy: báo bên khác sau commit — vd Thẻ kho của phiếu tự chuyển Đã hủy (the-kho.md)
        docCancelledPublisher.publish(entity);
        // Phiếu nhập hủy ⇒ Nhập hàng vào kho theo serial của nó: Hủy theo phiếu (md NHVK)
        if (importSerialRules != null) {
            importSerialRules.onVoucherCancelled(entity);
        }
        return toDetailDto(touchAndSave(entity));
    }

    @Override
    public DocHeaderDto clone(Long id) {
        log.info("Nhân bản biên bản: id={}", id);
        DocHeader source = loadOrThrow(id);
        requireRecordEditingAllowed(source.getDocTypeCode());
        if (branchKeys != null) {
            // Loại một bản / nhánh (vd Báo cáo kết quả nhập): chỉ nhân bản bản Từ chối / Đã hủy (vòng 9 Q12)
            branchKeys.requireCloneAllowed(source);
        }
        DocHeaderDto copy = docHeaderMapper.toDto(source);
        copy.setDocHeaderId(null);
        copy.setDocNo(null);
        copy.setApprovalStatus(STATUS_DRAFT);
        copy.setApprovedDate(null);
        copy.setSignSubmitMode(null);
        copy.setExtApprovalNo(null);
        copy.setExtApprovalDate(null);
        copy.setExtSendRef(null);
        copy.setExtSentAt(null);
        copy.setCreatedBy(null);
        copy.setCreatedAt(null);
        copy.setUpdatedBy(null);
        copy.setUpdatedAt(null);
        copy.setAttrs(workflow.getAttrs(source));
        copy.setGridAttrs(workflow.getGridAttrs(id));
        // Trường cấu hình DOC_TYPE_FIELD.CLEAR_ON_CLONE=1 xoá trắng; số chứng từ cấp mới ở create()
        cloneFieldCleaner.clear(source.getDocTypeCode(), copy);
        Map<String, String> sourceAttrs = copy.getAttrs();
        // Ô tự động theo nguồn tính lại như FE mở form, không chép giá trị cũ rồi tự chặn "không khớp nguồn" (T-107 C-G13)
        autoFieldVerifier.refreshForClone(source.getDocTypeCode(), DocAutoFieldVerifier.context(copy.getDirection(),
                copy.getMethod(), copy.getMenuCode(), copy.getCategoryCode(), false), copy);
        // Bản sao đi cùng quy trình của bản gốc — nhân bản không có menu/loại hàng để tra lại.
        // Liên kết của bản gốc coi như hợp lệ: nguồn đổi về sau không chặn được nhân bản
        return create(copy, source.getProcessKey(), sourceAttrs);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocCrossRefDto> getLinks(Long id) {
        loadOrThrow(id);
        return workflow.getCrossRefs(id);
    }

    @Override
    public void replaceLinks(Long id, List<DocCrossRefDto> links) {
        log.info("Lưu liên kết chứng từ: id={}, số liên kết={}", id, links == null ? 0 : links.size());
        DocHeader entity = loadForUpdateOrThrow(id);
        requireRecordEditingAllowed(entity.getDocTypeCode());
        executionFlow.requireWritable(entity);
        requireApprovalStatusForChange(entity, STATUS_DRAFT, AppConstants.ApprovalStatus.REJECTED);
        requireEditableIfRejected(entity);
        executionStatus.requireNotStarted(entity);
        List<DocCrossRefDto> safeLinks = links == null ? List.of() : links;
        validateCrossRefs(safeLinks);
        workflow.saveChildren(id, null, safeLinks);
        // saveChildren xoá hết liên kết ⇒ ghi lại các vai suy từ trường (giá trị trường là nguồn đúng)
        fieldLinkSync.syncLinks(entity.getDocTypeCode(), id, entity.getDirection(), workflow.getAttrs(entity));
        touchAndSave(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public com.fis.configengine.dto.DocDecisionTreeDto getDecisionTree(Long id) {
        DocHeader entity = loadOrThrow(id);
        return inReadPass(() -> executionFlow.tree(entity));
    }

    @Override
    public DocHeaderDto finishExecution(Long id, String reason, Long branchUnitId) {
        log.info("Kết thúc nhập hàng: id={}, branchUnitId={}", id, branchUnitId);
        DocHeader entity = loadForUpdateOrThrow(id);
        executionFlow.finish(entity, reason, branchUnitId);
        return toDetailDto(touchAndSave(entity));
    }

    @Override
    public DocHeaderDto reopenExecution(Long id) {
        log.info("Mở lại hồ sơ: id={}", id);
        DocHeader entity = loadForUpdateOrThrow(id);
        executionFlow.reopen(entity);
        return toDetailDto(touchAndSave(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public DocFinishCheckDto checkFinishExecution(Long id, Long branchUnitId) {
        DocHeader entity = loadOrThrow(id);
        return inReadPass(() -> executionFlow.check(entity, branchUnitId));
    }

    /**
     * Quyền đọc bản ghi (ACCESS_SCOPE) kiểm TRƯỚC khi gọi Flowable. Trước đây chỉ kiểm ở {@link #toDetailDto} SAU engine:
     * bước Flowable đã hoàn thành (bpm-service commit riêng) rồi mới 400 "không có quyền" ⇒ DB rollback, chứng từ kẹt Chờ duyệt
     * mà instance đã đi tiếp / kết thúc (phase XC 30/10: BBTK 4095, người ký đích danh không có phạm vi kho).
     */
    private void requireRecordAccessBeforeEngine(DocHeader entity) {
        access.requireRecord(entity.getDocTypeCode(), DocConfiguredAccessService.context(entity, workflow.getAttrs(entity)),
                workflow.getGridAttrs(entity.getDocHeaderId()), false);
    }

    /**
     * Dòng danh sách có nút Hủy văn bản (cùng luật FE {@code getRowActionSet}): loại có trình ký, không chỉ xem, Đã duyệt —
     * hoặc Chờ duyệt khi loại cho Hủy lúc chờ duyệt. Chi tiết ({@code GET /{id}}) vẫn tính cờ đầy đủ.
     */
    private Set<Long> cancelOfferedIds(List<DocHeaderDto> rows) {
        Map<String, Boolean> requireApproval = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (DocHeaderDto row : rows) {
            boolean status = AppConstants.ApprovalStatus.APPROVED.equals(row.getApprovalStatus())
                    || (AppConstants.ApprovalStatus.PENDING.equals(row.getApprovalStatus())
                    && Boolean.TRUE.equals(row.getAllowCancelWhilePending()));
            if (!status || Boolean.TRUE.equals(row.getReadOnlyRecord()) || row.getDocTypeCode() == null) {
                continue;
            }
            boolean signs = requireApproval.computeIfAbsent(row.getDocTypeCode().trim().toUpperCase(Locale.ROOT),
                    code -> docTypeRepository.findByCodeIgnoreCase(code)
                            .map(t -> !Integer.valueOf(0).equals(t.getRequireApproval())).orElse(true));
            if (signs) {
                ids.add(row.getDocHeaderId());
            }
        }
        return ids;
    }

    @Override
    public DocDecisionTreeDto startBranchExecution(Long id, Long branchUnitId) {
        log.info("Bắt đầu thực hiện: id={}, branchUnitId={}", id, branchUnitId);
        DocHeader anchor = loadForUpdateOrThrow(id);
        executionFlow.startBranch(anchor, branchUnitId);
        touchAndSave(anchor);
        return executionFlow.tree(anchor);
    }

    /** Liên kết trỏ bằng ID thì chứng từ đích phải tồn tại — kiểm toàn vẹn nên bỏ phân quyền dữ liệu. */
    private void validateCrossRefs(List<DocCrossRefDto> crossRefs) {
        if (crossRefs == null) {
            return;
        }
        for (DocCrossRefDto ref : crossRefs) {
            Long targetId = ref.getLinkDocHeaderId();
            if (targetId != null && !DataScopeContext.runUnscoped(() -> repo.existsActiveById(targetId))) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.link.target.notFound"));
            }
        }
    }

    private DocHeader loadOrThrow(Long id) {
        return repo.findActiveById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.notFound")));
    }

    /**
     * Như {@link #loadOrThrow} nhưng KHÓA DÒNG tới hết transaction — dùng cho mọi thao tác ghi dựa
     * trên trạng thái hiện tại (sửa, xóa, gửi duyệt, phê duyệt, từ chối, hủy). Hai người thao tác
     * cùng một biên bản cùng lúc sẽ chạy lần lượt: người sau đọc đúng trạng thái người trước vừa
     * lưu, không ghi đè lẫn nhau (vd hai người ký hai bước song song, hoặc vừa sửa vừa gửi duyệt).
     * Chờ quá lâu thì báo người dùng thử lại, không trả lỗi hệ thống.
     */
    private DocHeader loadForUpdateOrThrow(Long id) {
        try {
            return repo.findByIdForUpdate(id)
                    .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.notFound")));
        } catch (PessimisticLockingFailureException e) {
            log.warn("Biên bản {} đang bị khóa bởi thao tác khác quá lâu", id, e);
            throw new ValidationException(messageHelper.getMessage("businessMinutes.locked"));
        }
    }

    private DocHeader touchAndSave(DocHeader entity) {
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setUpdatedBy(CoreUtils.getUsername());
        return repo.save(entity);
    }

    /** DTO chi tiết = header + lưới con + trường động + field enrich. */
    private DocHeaderDto toDetailDto(DocHeader entity) {
        DocHeaderDto dto = docHeaderMapper.toDto(entity);
        dto.setReadOnlyRecord(docTypePolicyService.readOnlyRecord(entity.getDocTypeCode()));
        dto.setSignatures(workflow.getSignatures(entity.getDocHeaderId()));
        dto.setCrossRefs(workflow.getCrossRefs(entity.getDocHeaderId()));
        dto.setAttrs(workflow.getAttrs(entity));
        var rawGrids = workflow.getGridAttrs(entity.getDocHeaderId());
        var accessContext = DocConfiguredAccessService.context(entity, dto.getAttrs());
        access.requireRecord(entity.getDocTypeCode(), accessContext, rawGrids, false);
        dto.setGridAttrs(access.visibleGrids(entity.getDocTypeCode(), accessContext, rawGrids));
        dto.setExecutionStatus(executionStatus.recordStatusOf(entity));
        return dto;
    }

    /**
     * Áp chính sách trường + kiểm luật cấu hình; trả về kiểm "giá trị thuộc nguồn SQL" (trên đúng bản chụp dùng kiểm luật)
     * để người gọi chạy SAU các luật nghiệp vụ khác.
     */
    private Runnable validateDynamicFields(DocHeaderDto dto, DocHeader existing) {
        String docTypeCode = existing != null ? existing.getDocTypeCode() : dto.getDocTypeCode();
        DocTypeConfigDto config = docTypeConfigService.fetch(docTypeCode);
        if (dto.getAttrs() == null && dto.getGridAttrs() == null
                && (config.getFields() == null || config.getFields().stream().noneMatch(f ->
                DocFieldExpressionEvaluator.isSourceDefault(f.getDefaultExpr())))) {
            return () -> { };
        }
        Map<String, String> storedAttrs = existing != null ? workflow.getAttrs(existing) : Map.of();
        // READONLY_WHEN / DEFAULT_EXPR của cấu hình trường: áp lên attrs TRƯỚC khi kiểm tra và ghi.
        String direction = ValidationUtils.isNullOrEmpty(dto.getDirection()) && existing != null
                ? existing.getDirection() : dto.getDirection();
        boolean clearHidden = existing != null && docTypePolicyService.clearHiddenOnSave(docTypeCode);
        Map<String, String> policyStored = storedAttrs;
        if (clearHidden && ValidationUtils.isBlank(dto.getMethod()) && !ValidationUtils.isBlank(existing.getMethod())
                && !storedAttrs.containsKey("METHOD")) {
            // Ô ẩn theo Hình thức (vd Lý do nhập): payload sửa không gửi METHOD thì xét theo Hình thức đã lưu, không xoá nhầm
            policyStored = new HashMap<>(storedAttrs);
            policyStored.put("METHOD", existing.getMethod());
        }
        docFieldPolicyService.apply(config, dto, policyStored, direction, existing != null, clearHidden);
        if (existing == null) {
            headerAttrSync.applyToHeader(dto.getAttrs(), dto);
        }
        DocHeaderDto forValidation = new DocHeaderDto();
        org.springframework.beans.BeanUtils.copyProperties(dto, forValidation);
        forValidation.setDocTypeCode(docTypeCode);
        if (existing == null) {
            // Tạo mới: chưa có bản ghi nào là "chính nó" để loại khỏi so trùng.
            forValidation.setDocHeaderId(null);
        } else {
            mergeStoredForValidation(forValidation, dto, existing, storedAttrs);
        }
        applyQualityDocuments(config, dto, forValidation, existing, storedAttrs);
        docFieldValidationService.validate(config, forValidation);
        return () -> sourceMembershipValidator.validate(config, forValidation);
    }

    /** Chứng từ chất lượng: chuẩn hoá + kiểm theo policy rồi chép kết quả về dto. */
    private void applyQualityDocuments(DocTypeConfigDto config, DocHeaderDto dto, DocHeaderDto forValidation,
                                       DocHeader existing, Map<String, String> storedAttrs) {
        if (qualityDocuments == null || qualityDocuments.policy(config) == null) {
            return;
        }
        qualityDocuments.normalize(config, forValidation);
        qualityDocuments.validate(config, forValidation);
        dto.setAttrs(forValidation.getAttrs());
        dto.setGridAttrs(forValidation.getGridAttrs());
        if (existing == null) {
            headerAttrSync.applyToHeader(dto.getAttrs(), dto);
            return;
        }
        // Existing quality drafts may keep their original issue date outside today's input window (PM-902).
        if (org.springframework.util.StringUtils.hasText(storedAttrs.get(ISSUE_DATE_ATTR))
                && java.util.Objects.equals(storedAttrs.get(ISSUE_DATE_ATTR), forValidation.getAttrs().get(ISSUE_DATE_ATTR))) {
            config.setRules(config.getRules().stream().filter(r -> !(ISSUE_DATE_ATTR.equals(r.getFieldKey())
                    && "MIN".equals(r.getRuleKind()))).toList());
        }
    }

    /** Sửa: kiểm tra trên bản gộp giá trị đã lưu + giá trị gửi lên. */
    private void mergeStoredForValidation(DocHeaderDto forValidation, DocHeaderDto dto, DocHeader existing,
                                          Map<String, String> storedAttrs) {
        Long existingDocHeaderId = existing.getDocHeaderId();
        forValidation.setDocHeaderId(existingDocHeaderId);
        if (ValidationUtils.isNullOrEmpty(forValidation.getDirection())) {
            forValidation.setDirection(existing.getDirection());
        }

        Map<String, String> mergedAttrs = new LinkedHashMap<>(storedAttrs);
        if (dto.getAttrs() != null) {
            mergedAttrs.putAll(dto.getAttrs());
        }
        forValidation.setAttrs(mergedAttrs);

        Map<String, List<Map<String, String>>> mergedGridAttrs =
                new LinkedHashMap<>(workflow.getGridAttrs(existingDocHeaderId));
        if (dto.getGridAttrs() != null) {
            mergedGridAttrs.putAll(dto.getGridAttrs());
        }
        forValidation.setGridAttrs(mergedGridAttrs);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> countByApprovalStatus(DocHeaderFilterRequest filter) {
        DocHeaderFilterRequest base = filter != null ? filter : new DocHeaderFilterRequest();
        // Tab trạng thái thay cho ô trạng thái: bỏ cả ô trạng thái thường lẫn ô lọc nâng cao Trạng thái
        DocHeaderFilterRequest withoutStatus = new DocHeaderFilterRequest();
        org.springframework.beans.BeanUtils.copyProperties(base, withoutStatus);
        withoutStatus.setApprovalStatus(null);
        withoutStatus.setFieldFilters(base.getFieldFilters() == null ? null : base.getFieldFilters().stream()
                .filter(f -> !FIELD_APPROVAL_STATUS.equals(f.getFieldKey())).toList());
        Specification<DocHeader> specification = inReadPass(() -> listFilter.build(withoutStatus));
        // MỘT câu GROUP BY trạng thái thay 5 câu COUNT (mỗi câu chịu luật phân quyền chạm DOC_HEADER): ALL = tổng mọi nhóm
        // (kể cả Đã hủy / NULL), từng tab = nhóm đúng mã — như count(spec) và count(spec AND APPROVAL_STATUS = mã) cũ
        Map<String, Long> byStatus = countByStatusGroup(specification);
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        counts.put("ALL", byStatus.values().stream().mapToLong(Long::longValue).sum());
        for (String status : List.of(AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.PENDING,
                AppConstants.ApprovalStatus.APPROVED, AppConstants.ApprovalStatus.REJECTED)) {
            counts.put(status, byStatus.getOrDefault(status, 0L));
        }
        return counts;
    }

    /** Số chứng từ theo APPROVAL_STATUS (khoá NULL = trạng thái rỗng) trong một câu; đếm như {@code repo.count(spec)}. */
    private Map<String, Long> countByStatusGroup(Specification<DocHeader> specification) {
        jakarta.persistence.criteria.CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        jakarta.persistence.criteria.CriteriaQuery<jakarta.persistence.Tuple> query = cb.createTupleQuery();
        jakarta.persistence.criteria.Root<DocHeader> root = query.from(DocHeader.class);
        jakarta.persistence.criteria.Predicate predicate = specification.toPredicate(root, query, cb);
        if (predicate != null) {
            query.where(predicate);
        }
        jakarta.persistence.criteria.Expression<Long> count = query.isDistinct() ? cb.countDistinct(root) : cb.count(root);
        jakarta.persistence.criteria.Path<String> status = root.get("approvalStatus");
        query.multiselect(status, count).groupBy(status);
        query.orderBy(List.of());
        query.distinct(false);
        Map<String, Long> result = new HashMap<>();
        for (jakarta.persistence.Tuple row : entityManager.createQuery(query).getResultList()) {
            result.merge(row.get(0, String.class), row.get(1, Long.class), Long::sum);
        }
        return result;
    }

    /**
     * Tìm kiếm, lọc danh sách chứng từ theo điều kiện.
     */
    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DocHeaderDto> searchMinutes(SearchRequest<DocHeaderFilterRequest> request) {
        return inReadPass(() -> searchMinutesInPass(request));
    }

    private PageableResponse<DocHeaderDto> searchMinutesInPass(SearchRequest<DocHeaderFilterRequest> request) {
        DocHeaderFilterRequest filter = request.getFilter() != null ? request.getFilter() : new DocHeaderFilterRequest();
        log.info("Tìm kiếm biên bản nhập hàng với filter: {}", filter);
        try {
            Specification<DocHeader> specification = listFilter.build(filter);

            int page = 0;
            int size = 10;
            if (request.getPagination() != null) {
                page = request.getPagination().getPage() - 1;
                if (page < 0) {
                    page = 0;
                }
                size = request.getPagination().getSize();
            }

            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, DOC_HEADER_ID));
            if (!CollectionUtils.isEmpty(request.getSorts())) {
                Sort sort = JpaOrderUtils.buildSort(request.getSorts());
                pageable = PageRequest.of(page, size, sort);
            } else if (AppConstants.Direction.EXPORT.equals(filter.getDirection())
                    && executionStatus.appliesTo(filter.getDocTypeCode())) {
                // Danh sách Quyết định xuất: ngày ban hành giảm dần (quyet-dinh-xuat-giao-nhiem-vu.md §4.1); ngày lưu ở DOC_ATTR
                // nên sắp bằng truy vấn con trong Specification, Pageable không kèm Sort để khỏi ghi đè
                specification = specification.and(orderByAttrDesc(ISSUE_DATE_ATTR));
                pageable = PageRequest.of(page, size);
            }

            Page<DocHeader> businessMinutesPage = repo.findAll(specification, pageable);
            List<DocHeaderDto> content = businessMinutesPage.getContent().stream().map(docHeaderMapper::toDto).toList();
            // Cột danh sách cấu hình ở DOC_TYPE_LIST_COL nhận cả khoá lưu ở DOC_ATTR — trả kèm để lưới hiện được.
            Map<Long, Map<String, String>> attrsByDoc = workflow.getAttrsByDocHeaderIds(
                    content.stream().map(DocHeaderDto::getDocHeaderId).toList());
            content.forEach(dto -> dto.setAttrs(DocWorkflowSupport.withHeaderAttrs(
                    attrsByDoc.getOrDefault(dto.getDocHeaderId(), Map.of()), dto.getInspectionKind())));
            // Cột Ngày xử lý (khoá ảo PROCESSED_AT) — tính lúc đọc, chứng từ nào hiện cột do DOC_TYPE_LIST_COL quyết định
            exportService.withProcessedDates(content, businessMinutesPage.getContent());
            // Trong lượt đệm: liên kết / chứng từ cha của cả trang nạp theo lô (khoá Hủy, nhân bản, trạng thái đọc theo từng dòng)
            if (readCache != null) {
                readCache.preloadPage(businessMinutesPage.getContent().stream().map(DocHeader::getDocHeaderId).toList());
            }
            // Trạng thái thực hiện (chỉ loại chứng từ có theo dõi) — cột danh sách + quyền Sửa trên dòng
            Map<Long, DocHeader> pageEntities = businessMinutesPage.getContent().stream()
                    .collect(java.util.stream.Collectors.toMap(DocHeader::getDocHeaderId, h -> h, (a, b) -> a));
            // Cả trang tính trong một lượt đệm: dữ liệu cây của mọi Quyết định trên trang nạp theo tầng một lần
            Map<Long, String> statuses = executionStatus.statusesOf(businessMinutesPage.getContent());
            content.forEach(dto -> dto.setExecutionStatus(statuses.get(dto.getDocHeaderId())));
            Set<Long> signable = signPermission.signableIds(businessMinutesPage.getContent());
            content.forEach(dto -> dto.setCanSign(signPermission.canSign(pageEntities.get(dto.getDocHeaderId()), signable)));
            content.forEach(dto -> dto.setAllowCancelWhilePending(
                    docTypePolicyService.allowCancelWhilePending(dto.getDocTypeCode())));
            content.forEach(dto -> dto.setReadOnlyRecord(docTypePolicyService.readOnlyRecord(dto.getDocTypeCode())));
            // Cờ khoá Hủy theo lô: dùng lại Trạng thái thực hiện vừa tính, mỗi QĐ cha đọc một lần cho cả trang
            Map<Long, String> pageStatuses = new HashMap<>();
            content.forEach(dto -> pageStatuses.put(dto.getDocHeaderId(), dto.getExecutionStatus()));
            // Chỉ dòng mà nút Hủy văn bản hiện trên danh sách (FE getRowActionSet): có trình ký, không chỉ xem, Đã duyệt hoặc
            // Chờ duyệt khi loại cho Hủy lúc chờ duyệt — dòng khác không có nút nên cờ không đổi gì, khỏi tra cây
            Set<Long> cancelOffered = cancelOfferedIds(content);
            Set<Long> cancelLockedIds = guards.lockedIds(businessMinutesPage.getContent().stream()
                    .filter(h -> cancelOffered.contains(h.getDocHeaderId())).toList(), pageStatuses);
            content.forEach(dto -> dto.setCancelLocked(cancelLockedIds.contains(dto.getDocHeaderId())
                    || cancelOffered.contains(dto.getDocHeaderId())
                    && AppConstants.SignSubmitMode.EXT_SYSTEM.equals(dto.getSignSubmitMode())));
            // Người duy nhất được Hủy bản Đã duyệt chiều nhập (vòng 8 Q8) — chỉ dòng có nút Hủy, FE ẩn Hủy với người khác
            content.stream().filter(dto -> cancelOffered.contains(dto.getDocHeaderId()) && !dto.isCancelLocked())
                    .forEach(dto -> dto.setCancelUser(guards.cancelUser(pageEntities.get(dto.getDocHeaderId()))));
            if (branchKeys != null) {
                content.forEach(dto -> dto.setCloneLocked(branchKeys.cloneLocked(pageEntities.get(dto.getDocHeaderId()))));
            }
            if (Boolean.TRUE.equals(filter.getWithLabels())) {
                exportService.applyListLabels(content, filter.getDocTypeCode());
            }

            log.info("Tìm kiếm biên bản nhập hàng thành công - tổng: {}", businessMinutesPage.getTotalElements());
            return PageableResponse.<DocHeaderDto>builder()
                    .content(content)
                    .pageNumber(businessMinutesPage.getNumber())
                    .pageSize(businessMinutesPage.getSize())
                    .totalPages(businessMinutesPage.getTotalPages())
                    .totalElements(businessMinutesPage.getTotalElements())
                    .numberOfElements(businessMinutesPage.getNumberOfElements())
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm biên bản nhập hàng: {}", e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Xuất danh sách ra Excel: toàn bộ danh sách đang lọc (không phân trang), mới nhất trước — {@code sorts}
     * của client bị bỏ qua vì duyệt theo khoá {@code docHeaderId} giảm dần. Đọc từng lô
     * {@code EXPORT_BATCH_SIZE} dòng rồi ghi dần vào file nên bộ nhớ không phình theo số dòng; chỉ chặn khi
     * vượt giới hạn một trang tính Excel. Cột bám lưới danh sách — xem {@link DocHeaderExportService}.
     */
    @Override
    @Transactional(readOnly = true)
    public byte[] exportMinutes(SearchRequest<DocHeaderFilterRequest> request) {
        return inReadPass(() -> exportMinutesInPass(request));
    }

    private byte[] exportMinutesInPass(SearchRequest<DocHeaderFilterRequest> request) {
        DocHeaderFilterRequest filter = request != null && request.getFilter() != null ? request.getFilter() : new DocHeaderFilterRequest();
        log.info("Xuất danh sách biên bản với filter: {}", filter);
        return exportService.export(filter, listFilter.build(filter));
    }

    private void requireRecordEditingAllowed(String code) {
        if (docTypePolicyService.readOnlyRecord(code)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.policy.readOnly"));
        }
    }

    /** Kiểm tra hợp lệ + trùng số hiệu (theo DIRECTION + DOC_NO). */
    private void validateMinutes(DocHeaderDto dto, boolean isCreate) {
        if (ValidationUtils.isNullOrEmpty(dto.getDocNo())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docNo.required"));
        }
        if (isCreate && Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                () -> repo.existsByDirectionAndDocNo(dto.getDirection(), dto.getDocNo())))) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.validation.duplicate",
                            directionLabel(dto.getDirection()), dto.getDocNo()));
        }
    }

    /** Sửa đổi số hiệu ⇒ không được trùng chứng từ khác cùng chiều (so cả bản ngoài phạm vi quyền dữ liệu). */
    private void requireUniqueDocNo(DocHeader entity, String previousDocNo) {
        if (entity.getDocNo() == null || entity.getDocNo().equals(previousDocNo)) {
            return;
        }
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByDirectionAndDocNoAndDocHeaderIdNot(
                entity.getDirection(), entity.getDocNo(), entity.getDocHeaderId())))) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.duplicate",
                    directionLabel(entity.getDirection()), entity.getDocNo()));
        }
    }

    /** "Nhập"/"Xuất" thay cho mã IMPORT/EXPORT khi đưa vào thông báo cho người dùng. */
    private String directionLabel(String direction) {
        String key = "direction." + direction;
        String label = messageHelper.getMessage(key);
        return label == null || label.equals(key) ? direction : label;
    }


}
