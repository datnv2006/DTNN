package com.fis.category.service.impl;

import com.fis.category.constants.AppConstants.WfDraftStatus;
import com.fis.category.dto.WfDraftDto;
import com.fis.category.entity.WfDraft;
import com.fis.category.model.mapper.WfDraftMapper;
import com.fis.category.model.request.WfDraftFilterRequest;
import com.fis.category.model.response.WfDraftSummaryRes;
import com.fis.category.repository.WfDraftRepository;
import com.fis.category.service.WfDraftService;
import com.fis.category.specification.WfDraftSpecification;
import com.fis.bpm.client.service.WorkflowDeployService;
import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Nội dung BPMN XML lưu trên MinIO qua {@code fis-file}; bảng WF_DRAFT chỉ giữ object key.
 * Lý do giữ nguyên cách của bản gốc: XML một quy trình 15 bước cỡ vài trăm KB, nhồi vào CLOB thì
 * mọi câu SELECT danh sách đều kéo theo, mà 100% lượt đọc danh sách không cần tới nội dung.
 *
 * @author system
 * @since 2026-08-20
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class WfDraftServiceImpl extends BaseServiceImpl<WfDraft, Long, WfDraftRepository>
        implements WfDraftService {

    /** Thư mục logic trên MinIO chứa XML quy trình. */
    private static final String MINIO_GROUP = "workflow-drafts";
    private static final String BPMN_CONTENT_TYPE = "application/xml";
    private static final int PROCESS_KEY_MAX = 255;
    private static final int NAME_MAX = 255;
    private static final int DESCRIPTION_MAX = 1000;
    /** {@code WF_DRAFT.STATUS}: 1 = đang dùng, 0 = đã xoá (xoá mềm). */
    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_DELETED = 0;

    private final MessageHelper messageHelper;
    private final WfDraftMapper wfDraftMapper;
    private final FileStorageManager fileStorageManager;
    /** Lấy qua ObjectProvider như {@link WfDraftDeployServiceImpl}: thiếu cấu hình bpm-client thì chỉ thao tác xoá báo lỗi. */
    private final ObjectProvider<WorkflowDeployService> workflowDeployService;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<WfDraftSummaryRes> searchWfDrafts(SearchRequest<WfDraftFilterRequest> request) {
        WfDraftFilterRequest filter = request.getFilter() != null ? request.getFilter() : new WfDraftFilterRequest();

        Specification<WfDraft> specification = WfDraftSpecification.hasKeyword(filter.getKeyword())
                .and(WfDraftSpecification.hasProcessKey(filter.getCode()))
                .and(WfDraftSpecification.hasName(filter.getName()))
                .and(WfDraftSpecification.hasDraftStatus(filter.getDraftStatus()))
                // Không truyền status = chỉ bản đang dùng: bản đã xoá (mềm) không hiện lại trên danh sách.
                .and(WfDraftSpecification.hasStatus(filter.getStatus() != null ? filter.getStatus() : STATUS_ACTIVE));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // FE gửi page 1-based (CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        // Mặc định (FE gửi updatedAt DESC) = lần thay đổi gần nhất, bản chưa sửa lần nào tính theo ngày tạo —
        // xem orderByLastChange. Sắp theo cột khác (Mã, Tên…) thì dùng sort thường + khoá phụ id.
        Pageable pageable;
        if (isLastChangeSort(request.getSorts())) {
            specification = specification.and(WfDraftSpecification.orderByLastChange(!isAscending(request.getSorts())));
            pageable = PageRequest.of(page, size);
        } else {
            pageable = PageRequest.of(page, size,
                    JpaOrderUtils.buildSort(request.getSorts()).and(Sort.by(Sort.Direction.DESC, "id")));
        }

        Page<WfDraft> result = repo.findAll(specification, pageable);

        return PageableResponse.<WfDraftSummaryRes>builder()
                .content(wfDraftMapper.toWfDraftSummaryResList(result.getContent()))
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WfDraftSummaryRes> getAllActive() {
        Specification<WfDraft> specification = WfDraftSpecification.hasStatus(1)
                .and(WfDraftSpecification.orderByLastChange(true));
        List<WfDraft> all = repo.findAll(specification);
        return wfDraftMapper.toWfDraftSummaryResList(all);
    }

    @Override
    @Transactional(readOnly = true)
    public WfDraftDto getWfDraftById(Long id) {
        if (id == null) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.id.required"));
        }
        return toDtoWithXml(getOrThrowById(id));
    }

    @Override
    @Transactional(readOnly = true)
    public WfDraftDto getWfDraftByProcessKey(String processKey) {
        if (ValidationUtils.isNullOrEmpty(processKey)) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.processKey.required"));
        }
        // Bản đã xoá coi như không tồn tại: không mở lại được trên designer, không đồng bộ lại được.
        WfDraft entity = repo.findByProcessKey(processKey.trim())
                .filter(e -> !isDeleted(e))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("wfDraft.notFound")));
        return toDtoWithXml(entity);
    }

    @Override
    public WfDraftDto addNewWfDraft(WfDraftDto dto) {
        validateCommon(dto);
        String processKey = dto.getProcessKey().trim();
        // runUnscoped: check trùng phải thấy CẢ bản ghi của người khác (§16b). Không bọc thì bản trùng
        // ngoài phạm vi của user là vô hình -> exists=false -> INSERT -> vỡ UK_WF_DRAFT_PROCESS_KEY,
        // trả 500 kèm lỗi Oracle thô thay vì thông báo nghiệp vụ.
        boolean duplicated = DataScopeContext.runUnscoped(() -> repo.existsByProcessKey(processKey));
        if (duplicated) {
            throw new ValidationException(
                    messageHelper.getMessage("wfDraft.validation.processKey.duplicate", processKey));
        }
        log.info("Thêm mới quy trình BPMN processKey={}", processKey);
        return saveNew(dto, processKey);
    }

    @Override
    public WfDraftDto upsertWfDraft(WfDraftDto dto) {
        validateCommon(dto);
        String processKey = dto.getProcessKey().trim();
        // runUnscoped vì cùng lý do như addNewWfDraft: nhánh "chưa có -> tạo mới" bên dưới chính là
        // một lượt INSERT, nên phải nhìn thấy bản ghi trùng của MỌI người mới quyết định đúng.
        WfDraft existing = DataScopeContext.runUnscoped(() -> repo.findByProcessKey(processKey).orElse(null));
        if (existing == null) {
            log.info("Upsert quy trình BPMN: chưa có processKey={}, tạo mới", processKey);
            return saveNew(dto, processKey);
        }
        // Mã của quy trình đã xoá vẫn bị giữ (UK + engine còn bản đã dừng): không cho "hồi sinh" qua Lưu.
        if (isDeleted(existing)) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.processKey.deleted", processKey));
        }

        // Đẩy XML lên MinIO TRƯỚC khi ghi DB: upload lỗi thì @Transactional rollback, không để lại
        // dòng trỏ tới object không tồn tại.
        String objectKey = putBpmnXml(processKey, dto.getBpmnXml());

        existing.setName(dto.getName().trim());
        existing.setDescription(trimToNull(dto.getDescription()));
        existing.setBpmnObjectKey(objectKey);
        // Đã đồng bộ engine rồi mà sửa tiếp -> MODIFIED (cần đồng bộ lại). DRAFT/MODIFIED giữ nguyên.
        // PUBLISHED do WfDraftDeployServiceImpl đặt sau khi engine nhận XML.
        if (WfDraftStatus.PUBLISHED.equals(existing.getDraftStatus())) {
            existing.setDraftStatus(WfDraftStatus.MODIFIED);
        }
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        WfDraft saved = repo.save(existing);
        log.info("Cập nhật quy trình BPMN id={} processKey={}", saved.getId(), saved.getProcessKey());

        WfDraftDto result = wfDraftMapper.toWfDraftDto(saved);
        result.setBpmnXml(dto.getBpmnXml());
        return result;
    }

    /**
     * Xoá MỀM: {@code STATUS=0} rồi tạm dừng quy trình trong engine.
     *
     * <ul>
     *   <li>Không xoá dòng / file XML: {@code DOC_HEADER.PROCESS_KEY} và hồ sơ đang chạy dở vẫn trỏ tới
     *       khoá này; xoá cứng để lại một quy trình "ma" — engine vẫn chạy mà màn thiết kế không thấy.</li>
     *   <li>Dừng engine TRƯỚC khi ghi DB: engine lỗi thì ném ra, dòng giữ nguyên.</li>
     *   <li>Sau khi dừng: hồ sơ MỚI không gửi duyệt được theo khoá này; hồ sơ đang chạy dở vẫn đi tiếp.</li>
     * </ul>
     */
    @Override
    public void deleteWfDraft(Long id) {
        WfDraft entity = getOrThrowById(id);
        if (isDeleted(entity)) {
            return;                                    // xoá lần 2: không làm gì
        }

        WorkflowDeployService engine = workflowDeployService.getIfAvailable();
        if (engine != null) {
            int suspended = engine.suspendByKey(entity.getProcessKey());
            log.info("Đã dừng {} phiên bản trong engine của processKey={}", suspended, entity.getProcessKey());
        } else if (!WfDraftStatus.DRAFT.equals(entity.getDraftStatus())) {
            // Đã từng đồng bộ mà không dừng được engine thì không xoá: xoá xong engine vẫn chạy quy trình này.
            throw new ValidationException(messageHelper.getMessage("wfDraft.delete.engineUnavailable"));
        } else {
            log.warn("Không có bpm-client, xoá quy trình chưa đồng bộ processKey={} mà không gọi engine",
                    entity.getProcessKey());
        }

        entity.setStatus(STATUS_DELETED);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        log.info("Xoá mềm quy trình BPMN id={} processKey={}", entity.getId(), entity.getProcessKey());
    }

    // region Helpers

    private WfDraftDto saveNew(WfDraftDto dto, String processKey) {
        String objectKey = putBpmnXml(processKey, dto.getBpmnXml());

        WfDraft entity = WfDraft.builder()
                .processKey(processKey)
                .name(dto.getName().trim())
                .description(trimToNull(dto.getDescription()))
                .bpmnObjectKey(objectKey)
                .draftStatus(WfDraftStatus.DRAFT)
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(CoreUtils.getUsername())
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .build();
        entity.setId(null);

        WfDraft saved = repo.save(entity);
        log.info("Đã lưu quy trình BPMN id={} processKey={}", saved.getId(), saved.getProcessKey());

        WfDraftDto result = wfDraftMapper.toWfDraftDto(saved);
        result.setBpmnXml(dto.getBpmnXml());
        return result;
    }

    private WfDraft getOrThrowById(Long id) {
        if (id == null) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.id.required"));
        }
        return repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("wfDraft.notFound")));
    }

    /** Ghi XML lên MinIO, trả về fullKey để lưu DB. */
    private String putBpmnXml(String processKey, String bpmnXml) {
        FileStorageService storage = fileStorageManager.getDefault();
        byte[] data = bpmnXml.getBytes(StandardCharsets.UTF_8);
        try {
            StoredObject stored = storage.put(null, null, buildObjectKey(processKey), data, BPMN_CONTENT_TYPE);
            return stored.getFullKey();
        } catch (Exception ex) {
            log.error("Đẩy BPMN XML lên MinIO thất bại, processKey={}", processKey, ex);
            throw new ValidationException(messageHelper.getMessage("wfDraft.storage.putFailed", ex.getMessage()));
        }
    }

    /** Đọc XML từ MinIO. Không đọc được = coi như mất nội dung, báo lỗi rõ chứ không trả rỗng. */
    private String readBpmnXml(WfDraft entity) {
        FileStorageService storage = fileStorageManager.getDefault();
        byte[] data;
        try {
            data = storage.get(null, entity.getBpmnObjectKey(), null);
        } catch (Exception ex) {
            log.error("Đọc BPMN XML từ MinIO thất bại, objectKey={}", entity.getBpmnObjectKey(), ex);
            throw new ValidationException(
                    messageHelper.getMessage("wfDraft.storage.getFailed", entity.getBpmnObjectKey()));
        }
        if (data == null) {
            throw new ValidationException(
                    messageHelper.getMessage("wfDraft.storage.getFailed", entity.getBpmnObjectKey()));
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    private WfDraftDto toDtoWithXml(WfDraft entity) {
        WfDraftDto dto = wfDraftMapper.toWfDraftDto(entity);
        dto.setBpmnXml(readBpmnXml(entity));
        return dto;
    }

    /** 1 object / processKey — ghi đè bản cũ, không tích lũy version trên MinIO. */
    private String buildObjectKey(String processKey) {
        return MINIO_GROUP + "/" + processKey + ".bpmn20.xml";
    }

    /** Không gửi sort, hoặc sort đúng 1 cột ngày cập nhật/ngày tạo ⇒ sắp theo lần thay đổi gần nhất. */
    private static boolean isLastChangeSort(List<SortField> sorts) {
        if (CollectionUtils.isEmpty(sorts)) {
            return true;
        }
        String field = sorts.get(0).getField();
        return sorts.size() == 1 && ("updatedAt".equals(field) || "createdAt".equals(field));
    }

    private static boolean isAscending(List<SortField> sorts) {
        return !CollectionUtils.isEmpty(sorts) && sorts.get(0).getDirection() == SortDirection.ASC;
    }

    private static boolean isDeleted(WfDraft entity) {
        return entity.getStatus() != null && entity.getStatus() == STATUS_DELETED;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateCommon(WfDraftDto dto) {
        if (dto == null) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.payload.required"));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getProcessKey())) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.processKey.required"));
        }
        if (dto.getProcessKey().trim().length() > PROCESS_KEY_MAX) {
            throw new ValidationException(
                    messageHelper.getMessage("wfDraft.validation.processKey.maxLength", PROCESS_KEY_MAX));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.name.required"));
        }
        if (dto.getName().trim().length() > NAME_MAX) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.name.maxLength", NAME_MAX));
        }
        if (dto.getDescription() != null && dto.getDescription().trim().length() > DESCRIPTION_MAX) {
            throw new ValidationException(
                    messageHelper.getMessage("wfDraft.validation.description.maxLength", DESCRIPTION_MAX));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getBpmnXml())) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.bpmnXml.required"));
        }
        if (dto.getStatus() != null && dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new ValidationException(messageHelper.getMessage("wfDraft.validation.status.invalid"));
        }
    }

    // endregion
}
