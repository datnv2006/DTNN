package com.fis.notify.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.notify.dto.NtfTemplateDto;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.mapper.NtfTemplateMapper;
import com.fis.integration.template.TemplateService;
import com.fis.notify.model.request.NtfTemplateFilterRequest;
import com.fis.notify.model.request.TemplatePreviewRequest;
import com.fis.notify.model.response.TemplatePreviewResponse;
import com.fis.notify.repository.jpa.NtfTemplateRepository;
import com.fis.notify.service.NotifyLinkResolver;
import com.fis.notify.service.NotifyTemplateResolver;
import com.fis.notify.service.NtfTemplateService;
import com.fis.notify.specification.NtfTemplateSpecification;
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
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class NtfTemplateServiceImpl
        extends BaseServiceImpl<NtfTemplate, Long, NtfTemplateRepository>
        implements NtfTemplateService {

    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_INACTIVE = 0;
    private static final int DEFAULT_RETRY = 3;
    private static final int DEFAULT_RETRY_INTERVAL_SEC = 60;
    private static final int MAX_RETRY = 10;
    private static final int MIN_RETRY_INTERVAL_SEC = 10;
    private static final int MAX_RETRY_INTERVAL_SEC = 86_400;
    private static final String CHANNEL_SMS = "SMS";
    private static final String CONTENT_TYPE_HTML = "HTML";
    private static final Set<String> CONTENT_TYPES = Set.of("HTML", "TEXT");

    private final NtfTemplateMapper mapper;
    private final MessageHelper messageHelper;
    /**
     * DÙNG LẠI engine FreeMarker của fis-integration thay vì tự dựng engine thứ hai — cùng một
     * cú pháp template cho cả SMS (ITG_ENDPOINT) và thông báo (NTF_TEMPLATE), và cùng chịu
     * SAFER_RESOLVER đặt ở FreeMarkerSecurityConfig.
     */
    private final TemplateService templateService;
    /**
     * Xoá cache resolve sau mỗi lần đổi template.
     *
     * <p>Thiếu bước này thì {@code notify.template.cache.ttl} (5 phút) trở thành ĐỘ TRỄ của mọi
     * lần sửa: người cấu hình sửa nội dung, bấm lưu, thấy màn xem trước đúng — mà thông báo gửi
     * ra vẫn là bản cũ tới 5 phút, không có gì trên màn hình nói ra điều đó.
     */
    private final NotifyTemplateResolver templateResolver;
    private final NotifyLinkResolver linkResolver;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<NtfTemplateDto> search(SearchRequest<NtfTemplateFilterRequest> request) {
        NtfTemplateFilterRequest f = request.getFilter() != null
                ? request.getFilter() : new NtfTemplateFilterRequest();

        Specification<NtfTemplate> spec = NtfTemplateSpecification.hasOrgUnitCode(f.getOrgUnitCode())
                .and(NtfTemplateSpecification.hasModuleCode(f.getModuleCode()))
                .and(NtfTemplateSpecification.hasChannelCode(f.getChannelCode()))
                .and(NtfTemplateSpecification.hasEventCode(f.getEventCode()))
                .and(NtfTemplateSpecification.hasStatus(f.getStatus()))
                .and(NtfTemplateSpecification.hasKeyword(f.getKeyword()));

        // FE gui pagination.page 1-based -> phai tru 1 (CLAUDE.md §13, bay da ghi).
        int page = request.getPagination() != null ? Math.max(0, request.getPagination().getPage() - 1) : 0;
        int size = request.getPagination() != null ? request.getPagination().getSize() : 10;

        // Tie-break bang id: Oracle DATE chi toi giay nen nhieu dong cung UPDATED_AT; thieu
        // tie-break la thu tu nhay giua cac lan goi -> phan trang lap dong / bo dong.
        Sort sort = ValidationUtils.isNullOrEmpty(request.getSorts())
                ? Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"))
                : JpaOrderUtils.buildSort(request.getSorts());

        Pageable pageable = PageRequest.of(page, size, sort);
        Page<NtfTemplate> p = repo.findAll(spec, pageable);

        return PageableResponse.<NtfTemplateDto>builder()
                .content(mapper.toDtos(p.getContent()))
                .pageNumber(p.getNumber())
                .pageSize(p.getSize())
                .numberOfElements(p.getNumberOfElements())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public NtfTemplateDto getById(Long id) {
        return mapper.toDto(findOrThrow(id));
    }

    @Override
    public NtfTemplateDto create(NtfTemplateDto dto) {
        normalize(dto);
        validate(dto);
        assertNotDuplicated(dto, null);

        NtfTemplate e = mapper.toEntity(dto);
        e.setId(null);
        if (e.getStatus() == null) {
            e.setStatus(STATUS_ACTIVE);
        }
        if (e.getRetryNumber() == null) {
            e.setRetryNumber(DEFAULT_RETRY);
        }
        if (e.getRetryIntervalSec() == null) {
            e.setRetryIntervalSec(DEFAULT_RETRY_INTERVAL_SEC);
        }
        e.setCreatedBy(CoreUtils.getUsername());
        e.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        // Danh sách sort UPDATED_AT DESC mà Oracle xếp NULL lên đầu ⇒ ghi luôn lúc tạo (cùng lỗi defect 870).
        e.setUpdatedBy(e.getCreatedBy());
        e.setUpdatedAt(e.getCreatedAt());

        NtfTemplate saved = repo.save(e);
        templateResolver.evict(saved.getOrgUnitCode(), saved.getModuleCode(), saved.getEventCode());
        log.info("Tao template thong bao id={} ({}/{}/{}/{})", saved.getId(), saved.getOrgUnitCode(),
                saved.getModuleCode(), saved.getChannelCode(), saved.getEventCode());
        return mapper.toDto(saved);
    }

    @Override
    public NtfTemplateDto update(Long id, NtfTemplateDto dto) {
        NtfTemplate e = findOrThrow(id);
        normalize(dto);
        validate(dto);
        assertNotDuplicated(dto, id);

        // Bộ khoá CŨ, đọc TRƯỚC khi ghi đè: sửa template có thể đổi cả đơn vị/phân hệ/sự kiện,
        // lúc đó phải xoá cache của cả bộ khoá cũ (không thì nó còn trả template này) VÀ bộ khoá
        // mới (không thì nó còn trả kết quả không-có-template đã cache).
        String oldOrg = e.getOrgUnitCode();
        String oldModule = e.getModuleCode();
        String oldEvent = e.getEventCode();

        // Load-then-copy tung field, KHONG map de ca entity: giu audit va khong xoa field
        // client khong gui (CLAUDE.md §4).
        e.setOrgUnitCode(dto.getOrgUnitCode());
        e.setModuleCode(dto.getModuleCode());
        e.setChannelCode(dto.getChannelCode());
        e.setEventCode(dto.getEventCode());
        e.setSenderCode(dto.getSenderCode());
        e.setTitleTemplate(dto.getTitleTemplate());
        e.setBodyTemplate(dto.getBodyTemplate());
        e.setLinkTemplate(dto.getLinkTemplate());
        e.setContentType(dto.getContentType());
        e.setSampleVariables(dto.getSampleVariables());
        if (dto.getRetryNumber() != null) {
            e.setRetryNumber(dto.getRetryNumber());
        }
        if (dto.getRetryIntervalSec() != null) {
            e.setRetryIntervalSec(dto.getRetryIntervalSec());
        }
        if (dto.getStatus() != null) {
            e.setStatus(dto.getStatus());
        }
        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        NtfTemplateDto result = mapper.toDto(repo.save(e));
        templateResolver.evict(oldOrg, oldModule, oldEvent);
        templateResolver.evict(e.getOrgUnitCode(), e.getModuleCode(), e.getEventCode());
        log.info("Sua template thong bao id={}", id);
        return result;
    }

    @Override
    public void softDelete(Long id) {
        NtfTemplate e = findOrThrow(id);
        e.setStatus(STATUS_INACTIVE);
        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(e);
        templateResolver.evict(e.getOrgUnitCode(), e.getModuleCode(), e.getEventCode());
        log.info("Ngung dung template thong bao id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public NtfTemplateDto resolve(String orgUnitCode, String moduleCode, String channelCode, String eventCode) {
        return repo.findFirstByOrgUnitCodeAndModuleCodeAndChannelCodeAndEventCodeAndStatus(
                        upper(orgUnitCode), upper(moduleCode), upper(channelCode), upper(eventCode), STATUS_ACTIVE)
                .map(mapper::toDto)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public TemplatePreviewResponse preview(TemplatePreviewRequest request) {
        String title = request.getTitleTemplate();
        String body = request.getBodyTemplate();
        String link = request.getLinkTemplate();
        String channel = request.getChannelCode();
        // Ưu tiên loại nội dung FE đang chọn trong dialog. Thiếu nó thì màn xem trước sẽ KHÔNG
        // escape trong khi engine gửi (mặc định HTML) thì escape -> xem trước khác lúc gửi thật.
        String contentType = request.getContentType();
        Map<String, Object> vars = request.getVariables();

        // Nội dung đang soạn trong dialog ưu tiên hơn bản đã lưu — màn hình gọi liên tục
        // (debounce) khi người dùng gõ, lúc đó templateId có thể còn null (đang thêm mới).
        if (title == null && body == null && link == null && request.getTemplateId() != null) {
            NtfTemplate e = findOrThrow(request.getTemplateId());
            title = e.getTitleTemplate();
            body = e.getBodyTemplate();
            link = e.getLinkTemplate();
            if (channel == null) {
                channel = e.getChannelCode();
            }
            if (contentType == null) {
                contentType = e.getContentType();
            }
            if (vars == null || vars.isEmpty()) {
                vars = parseSampleVariables(e.getSampleVariables());
            }
        }
        if (vars == null) {
            vars = Map.of();
        }

        // Model phẳng: template viết ${docNo}, KHÔNG phải ${input.docNo}. Khác quy ước của
        // ITG_ENDPOINT (bọc trong `input`) — cố ý, vì người soạn thông báo là nghiệp vụ, không
        // nên bắt họ nhớ thêm một tầng tên.
        Map<String, Object> model = new LinkedHashMap<>(vars);

        // Mặc định HTML — khớp NotifySendServiceImpl: template để trống CONTENT_TYPE được coi là
        // HTML. Mặc định khác nhau ở hai nơi là xem trước không escape mà gửi thật lại escape.
        if (contentType == null) {
            contentType = CONTENT_TYPE_HTML;
        }

        try {
            // renderSTRICT, KHÔNG phải render(): `render()` nuốt lỗi — nó ghi log ERROR rồi trả
            // lại CHÍNH chuỗi template gốc. Đo thật trên DEV 2026-09-09 với bản dùng `render()`:
            // gửi `<#if ten>chua dong if` nhận HTTP 200, body = nguyên văn template, error = null,
            // trong khi log service có hẳn dòng ERROR "You have an unclosed #if".
            // Người soạn gõ thiếu thẻ đóng sẽ thấy y nguyên thứ mình vừa gõ và tưởng là đã đúng,
            // còn khối `catch` dưới đây thành code chết.
            // PHẢI khớp cách render của engine gửi (NotifySendServiceImpl): tiêu đề dạng text,
            // nội dung HTML thì escape giá trị nội suy. Lệch hai bên là màn xem trước hết ý nghĩa
            // — người soạn thấy một thứ, người nhận nhận một thứ khác.
            boolean html = CONTENT_TYPE_HTML.equalsIgnoreCase(contentType);
            // Link render RIÊNG và không ném — khớp engine gửi: link vỡ thì vẫn gửi, chỉ không kèm link.
            NotifyLinkResolver.Result linkResult = linkResolver.resolve(channel, null, link, model);
            return TemplatePreviewResponse.builder()
                    .title(templateService.renderStrict(title, model))
                    .body(html ? templateService.renderHtmlStrict(body, model)
                               : templateService.renderStrict(body, model))
                    .contentType(contentType)
                    .renderedLink(linkResult.rendered())
                    .linkError(linkResult.error())
                    .build();
        } catch (RuntimeException ex) {
            // Sai cú pháp FreeMarker -> trả vào `error`, KHÔNG ném. Người dùng gõ dở là chuyện
            // thường, màn hình chỉ hiện dòng lỗi nhẹ chứ không đỏ toàn trang.
            log.debug("Preview template lỗi cú pháp: {}", ex.getMessage());
            return TemplatePreviewResponse.builder()
                    .contentType(contentType)
                    .error(ex.getMessage())
                    .build();
        }
    }

    // region Internals

    private Map<String, Object> parseSampleVariables(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            log.warn("SAMPLE_VARIABLES không phải JSON hợp lệ: {}", ex.getMessage());
            return Map.of();
        }
    }

    private NtfTemplate findOrThrow(Long id) {
        // CO Y khong boc runUnscoped: user khong duoc phep thay dong nay thi nhan 404, dung y (§16b).
        return repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("notifyTemplate.notFound")));
    }

    /** Ma danh muc luu chu HOA de so khop on dinh (engine gui tra theo MA, khong theo nhan). */
    private void normalize(NtfTemplateDto dto) {
        dto.setOrgUnitCode(upper(dto.getOrgUnitCode()));
        dto.setModuleCode(upper(dto.getModuleCode()));
        dto.setChannelCode(upper(dto.getChannelCode()));
        dto.setEventCode(upper(dto.getEventCode()));
        dto.setSenderCode(dto.getSenderCode() == null ? null : dto.getSenderCode().trim());
        if (dto.getContentType() != null) {
            dto.setContentType(dto.getContentType().trim().toUpperCase());
        }
    }

    private void validate(NtfTemplateDto dto) {
        requireText(dto.getOrgUnitCode(), "notifyTemplate.validation.orgUnitCode.required");
        requireText(dto.getModuleCode(), "notifyTemplate.validation.moduleCode.required");
        requireText(dto.getChannelCode(), "notifyTemplate.validation.channelCode.required");
        requireText(dto.getEventCode(), "notifyTemplate.validation.eventCode.required");
        requireText(dto.getBodyTemplate(), "notifyTemplate.validation.bodyTemplate.required");

        // Chan o service de tra message tieng Viet, thay vi de Oracle nem ORA-02290 tho.
        if (dto.getContentType() != null && !CONTENT_TYPES.contains(dto.getContentType())) {
            throw new ValidationException(messageHelper.getMessage("notifyTemplate.validation.contentType.invalid"));
        }
        // Kenh SMS khong co subject: cho nhap tieu de la sinh du lieu khong ai doc.
        if (CHANNEL_SMS.equals(dto.getChannelCode()) && StringUtils.hasText(dto.getTitleTemplate())) {
            throw new ValidationException(messageHelper.getMessage("notifyTemplate.validation.title.smsNotAllowed"));
        }
        // Chặn số vô lý: gửi lại quá dày là dội vào gateway đang sập (SMS tính tiền từng lượt).
        if (dto.getRetryNumber() != null && (dto.getRetryNumber() < 0 || dto.getRetryNumber() > MAX_RETRY)) {
            throw new ValidationException(messageHelper.getMessage("notifyTemplate.validation.retryNumber.range"));
        }
        if (dto.getRetryIntervalSec() != null && (dto.getRetryIntervalSec() < MIN_RETRY_INTERVAL_SEC
                || dto.getRetryIntervalSec() > MAX_RETRY_INTERVAL_SEC)) {
            throw new ValidationException(messageHelper.getMessage("notifyTemplate.validation.retryInterval.range"));
        }
    }

    /**
     * Check trung 4 khoa. BOC {@code runUnscoped}: day la query kiem tra TOAN VEN du lieu — khong
     * boc thi dong trung cua nguoi khac khong thay duoc, check tra false, INSERT xuong roi vo
     * {@code UK_NTF_TEMPLATE_1} va tra 500 kem loi Oracle tho (CLAUDE.md §16b).
     */
    private void assertNotDuplicated(NtfTemplateDto dto, Long excludeId) {
        // KHONG boc DataScopeContext.runUnscoped nhu 4 service nghiep vu (CLAUDE.md §16b):
        // notify-service khong khai library:fis-data-permission nen khong co
        // DataPermissionStatementInspector chen WHERE vao SQL — khong co gi de bo.
        // ⚠️ NEU sau nay them thu vien do vao module nay thi PHAI boc lai, khong thi dong trung
        // cua nguoi khac khong thay duoc -> check tra false -> INSERT xuong -> vo UK_NTF_TEMPLATE_1
        // va tra 500 kem loi Oracle tho.
        boolean dup = repo.findIdByBusinessKey(dto.getOrgUnitCode(), dto.getModuleCode(),
                dto.getChannelCode(), dto.getEventCode(), excludeId).isPresent();
        if (dup) {
            throw new ValidationException(messageHelper.getMessage("notifyTemplate.validation.duplicate",
                    dto.getOrgUnitCode(), dto.getModuleCode(), dto.getChannelCode(), dto.getEventCode()));
        }
    }

    private void requireText(String v, String key) {
        if (!StringUtils.hasText(v)) {
            throw new ValidationException(messageHelper.getMessage(key));
        }
    }

    private static String upper(String v) {
        return v == null ? null : v.trim().toUpperCase();
    }

    // endregion
}
