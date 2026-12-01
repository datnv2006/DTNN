package com.fis.notify.service.impl;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.notify.dto.NtfClientAppDto;
import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.entity.NtfClientAppModule;
import com.fis.notify.model.mapper.NtfClientAppMapper;
import com.fis.notify.model.request.NtfClientAppFilterRequest;
import com.fis.notify.repository.jpa.NtfClientAppModuleRepository;
import com.fis.notify.repository.jpa.NtfClientAppRepository;
import com.fis.notify.sender.FcmClient;
import com.fis.notify.service.ClientAppCredentialCipher;
import com.fis.notify.service.NotifyClientAppRouter;
import com.fis.notify.service.NtfClientAppService;
import com.fis.notify.specification.NtfClientAppSpecification;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * CRUD ứng dụng nhận thông báo.
 *
 * <p>Ba điều service này tự giữ vì DB không giữ được: (1) <b>appCode bất biến</b> — thiết bị đã đăng ký
 * tham chiếu nó trong Mongo; (2) <i>(bỏ 14/10/2026: một phân hệ được hiện ở nhiều web, mỗi
 * web một hộp thư — link ghép theo app lúc đọc)</i>; (3) <b>credential chỉ đi một chiều</b> — vào thì mã hoá, ra chỉ có
 * {@code hasCredential}.
 *
 * <p>Mọi thay đổi xoá cache định tuyến ({@link NotifyClientAppRouter}) và cache credential
 * ({@link FcmClient}) để lần gửi sau dùng cấu hình mới ngay, không đợi TTL.
 *
 * @since 2026-10-13
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class NtfClientAppServiceImpl
        extends BaseServiceImpl<NtfClientApp, Long, NtfClientAppRepository>
        implements NtfClientAppService {

    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_INACTIVE = 0;
    /** Truyền cho truy vấn "app KHÁC" khi tạo mới: id không bao giờ trùng. */
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "appCode", "appName", "channelCode", "status",
            "createdAt", "updatedAt");

    private final NtfClientAppMapper mapper;
    private final NtfClientAppModuleRepository moduleRepository;
    private final NotifyClientAppRouter router;
    private final FcmClient fcmClient;
    private final ClientAppCredentialCipher cipher;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<NtfClientAppDto> search(SearchRequest<NtfClientAppFilterRequest> request) {
        NtfClientAppFilterRequest f = request.getFilter() != null
                ? request.getFilter() : new NtfClientAppFilterRequest();

        Specification<NtfClientApp> spec = NtfClientAppSpecification.hasChannelCode(f.getChannelCode())
                .and(NtfClientAppSpecification.servesModule(f.getModuleCode()))
                .and(NtfClientAppSpecification.hasStatus(f.getStatus()))
                .and(NtfClientAppSpecification.hasKeyword(f.getKeyword()));

        // FE gửi pagination.page 1-based -> phải trừ 1 (CLAUDE.md §13).
        int page = request.getPagination() != null ? Math.max(0, request.getPagination().getPage() - 1) : 0;
        int size = request.getPagination() != null
                ? Math.clamp(request.getPagination().getSize(), 1, MAX_PAGE_SIZE) : 10;
        // Whitelist: tên trường sort đến từ client; ngoài danh sách thì bỏ, rơi về id giảm dần.
        Sort sort = ValidationUtils.isNullOrEmpty(request.getSorts())
                ? Sort.unsorted() : JpaOrderUtils.buildSort(request.getSorts(), null, SORTABLE_FIELDS);
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Order.desc("id"));
        }
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<NtfClientApp> p = repo.findAll(spec, pageable);

        // Nạp module một lượt cho cả trang, tránh N+1.
        Map<Long, List<String>> modules = p.isEmpty() ? Map.of() : modulesByApp(p.getContent().stream()
                .map(NtfClientApp::getId).toList());
        List<NtfClientAppDto> content = p.getContent().stream()
                .map(a -> toDto(a, modules.getOrDefault(a.getId(), List.of())))
                .toList();

        return PageableResponse.<NtfClientAppDto>builder()
                .content(content)
                .pageNumber(p.getNumber())
                .pageSize(p.getSize())
                .numberOfElements(p.getNumberOfElements())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public NtfClientAppDto getById(Long id) {
        NtfClientApp e = findOrThrow(id);
        return toDto(e, modulesByApp(List.of(id)).getOrDefault(id, List.of()));
    }

    @Override
    public NtfClientAppDto create(NtfClientAppDto dto) {
        String appCode = NtfClientAppInputRules.appCode(dto.getAppCode());
        String channel = NtfClientAppInputRules.channel(dto.getChannelCode());
        List<String> modules = NtfClientAppInputRules.moduleCodes(dto.getModuleCodes());
        int status = dto.getStatus() == null ? STATUS_ACTIVE : NtfClientAppInputRules.status(dto.getStatus());
        if (repo.existsByAppCode(appCode)) {
            throw new ValidationException("Mã ứng dụng '" + appCode + "' đã tồn tại");
        }

        NtfClientApp e = new NtfClientApp();
        e.setAppCode(appCode);
        applyCommon(e, dto, channel);
        e.setStatus(status);
        applyCredential(e, dto, channel);

        e.setCreatedBy(CoreUtils.getUsername());
        e.setCreatedAt(now());
        // Danh sách mặc định sort UPDATED_AT DESC; Oracle xếp NULL lên ĐẦU khi DESC ⇒ để NULL lúc tạo
        // là bản ghi vừa sửa/xoá bị đẩy xuống dưới mọi bản chưa sửa lần nào (defect 870).
        e.setUpdatedBy(e.getCreatedBy());
        e.setUpdatedAt(e.getCreatedAt());
        NtfClientApp saved;
        try {
            saved = repo.save(e);
            saveModules(saved.getId(), modules, List.of());
            // Flush trong try: INSERT chạy lười tới lúc commit, lỗi ràng buộc phải bắt được ở đây.
            repo.flush();
        } catch (DataIntegrityViolationException ex) {
            // Hai lượt tạo cùng appCode chạy song song, lọt qua existsByAppCode — unique index chặn.
            log.warn("Tạo ứng dụng {} vi phạm ràng buộc: {}", appCode, ex.getMostSpecificCause().getMessage());
            throw new ValidationException("Mã ứng dụng '" + appCode + "' đã tồn tại (hoặc phân hệ bị trùng)");
        }
        afterChange(saved.getAppCode());
        log.info("Tạo ứng dụng nhận thông báo id={} ({} / {})", saved.getId(), saved.getAppCode(), channel);
        return toDto(saved, sorted(modules));
    }

    @Override
    public NtfClientAppDto update(Long id, NtfClientAppDto dto) {
        NtfClientApp e = findActiveOrThrow(id);
        if (StringUtils.hasText(dto.getAppCode()) && !dto.getAppCode().trim().equals(e.getAppCode())) {
            throw new ValidationException("Không được đổi mã ứng dụng (appCode)");
        }
        String channel = NtfClientAppInputRules.channel(dto.getChannelCode());
        List<String> modules = NtfClientAppInputRules.moduleCodes(dto.getModuleCodes());
        NtfClientAppInputRules.status(dto.getStatus());
        int currentStatus = e.getStatus() != null ? e.getStatus() : STATUS_ACTIVE;
        int status = dto.getStatus() != null ? dto.getStatus() : currentStatus;

        // Load-then-copy từng field, KHÔNG map đè cả entity: giữ audit + credential client không gửi.
        applyCommon(e, dto, channel);
        e.setStatus(status);
        applyCredential(e, dto, channel);

        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(now());
        NtfClientApp saved;
        try {
            saved = repo.save(e);
            saveModules(id, modules, moduleRepository.findByClientAppId(id));
            repo.flush();
        } catch (DataIntegrityViolationException ex) {
            log.warn("Sửa ứng dụng id={} vi phạm ràng buộc: {}", id, ex.getMostSpecificCause().getMessage());
            throw new ValidationException("Phân hệ bị trùng trong app '" + e.getAppCode()
                    + "' hoặc dữ liệu vừa bị người khác sửa, vui lòng tải lại và thử lại");
        }
        afterChange(saved.getAppCode());
        log.info("Sửa ứng dụng nhận thông báo id={} ({})", id, saved.getAppCode());
        return toDto(saved, sorted(modules));
    }

    @Override
    public void softDelete(Long id) {
        NtfClientApp e = findActiveOrThrow(id);
        e.setStatus(STATUS_INACTIVE);
        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(now());
        repo.save(e);
        afterChange(e.getAppCode());
        log.info("Ngừng ứng dụng nhận thông báo id={} ({})", id, e.getAppCode());
    }

    // region Internals

    /** Chép tên, kênh, base URL — các trường dùng chung create/update. */
    private void applyCommon(NtfClientApp e, NtfClientAppDto dto, String channel) {
        e.setAppName(NtfClientAppInputRules.appName(dto.getAppName()));
        e.setChannelCode(channel);
        e.setBaseUrl(NtfClientAppInputRules.baseUrl(channel, dto.getBaseUrl()));
    }

    /**
     * Credential: có {@code credentialJson} ⇒ kiểm + mã hoá + lấy project; {@code clearCredential} ⇒ xoá;
     * không có gì ⇒ GIỮ (sửa tên app không được làm mất khoá). Kênh WEB không có credential.
     */
    private void applyCredential(NtfClientApp e, NtfClientAppDto dto, String channel) {
        boolean hasJson = StringUtils.hasText(dto.getCredentialJson());
        boolean clear = Boolean.TRUE.equals(dto.getClearCredential());
        if (hasJson && clear) {
            throw new ValidationException("Không thể vừa gửi credential mới vừa yêu cầu xoá credential");
        }
        if (NtfClientAppInputRules.CHANNEL_WEB.equals(channel)) {
            if (hasJson) {
                throw new ValidationException("Kênh WEB không dùng credential Firebase");
            }
            // Đổi MOBILE -> WEB: khoá cũ không còn chỗ dùng, đừng để lại trong DB.
            clear = true;
        }
        if (clear) {
            e.setFcmCredentialEnc(null);
            e.setFcmProjectId(null);
        } else if (hasJson) {
            NtfClientAppInputRules.Credential c = NtfClientAppInputRules.credential(dto.getCredentialJson());
            e.setFcmCredentialEnc(cipher.encrypt(c.json()));
            e.setFcmProjectId(c.projectId());
        }
    }

    /** Đồng bộ bảng con theo tập mới: xoá dòng thừa, thêm dòng thiếu, giữ nguyên dòng còn lại. */
    private void saveModules(Long appId, List<String> wanted, List<NtfClientAppModule> existing) {
        Set<String> want = new HashSet<>(wanted);
        List<NtfClientAppModule> remove = existing.stream().filter(m -> !want.contains(m.getModuleCode())).toList();
        Set<String> have = existing.stream().map(NtfClientAppModule::getModuleCode).collect(Collectors.toSet());
        String user = CoreUtils.getUsername();
        LocalDateTime now = now();
        List<NtfClientAppModule> add = new ArrayList<>();
        for (String code : wanted) {
            if (!have.contains(code)) {
                add.add(NtfClientAppModule.builder().clientAppId(appId).moduleCode(code)
                        .createdBy(user).createdAt(now).build());
            }
        }
        if (!remove.isEmpty()) {
            moduleRepository.deleteAll(remove);
        }
        if (!add.isEmpty()) {
            moduleRepository.saveAll(add);
        }
    }

    private Map<Long, List<String>> modulesByApp(List<Long> appIds) {
        Map<Long, List<String>> out = new HashMap<>();
        for (NtfClientAppModule m : moduleRepository.findByClientAppIdIn(appIds)) {
            out.computeIfAbsent(m.getClientAppId(), k -> new ArrayList<>()).add(m.getModuleCode());
        }
        out.values().forEach(l -> l.sort(Comparator.naturalOrder()));
        return out;
    }

    private NtfClientAppDto toDto(NtfClientApp e, List<String> modules) {
        NtfClientAppDto dto = mapper.toDto(e);
        dto.setModuleCodes(modules);
        return dto;
    }

    /**
     * Xoá cache SAU KHI COMMIT: xoá trong transaction thì luồng gửi khác nạp lại dữ liệu CŨ (chưa commit
     * chưa thấy) vào cache ngay sau đó và giữ tới hết TTL. Không có transaction thì chạy ngay.
     */
    private void afterChange(String appCode) {
        Runnable evict = () -> {
            router.evictAll();
            fcmClient.evict(appCode);
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict.run();
                }
            });
        } else {
            evict.run();
        }
    }

    private NtfClientApp findOrThrow(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ValidationException("Không tìm thấy ứng dụng nhận thông báo"));
    }

    /** Dòng Hết hiệu lực chỉ còn Xem (md §Danh sách) — chặn ở BE, FE ẩn nút chưa đủ (DTNN_2026_PM-691). */
    private NtfClientApp findActiveOrThrow(Long id) {
        NtfClientApp e = findOrThrow(id);
        if (e.getStatus() != null && e.getStatus() == STATUS_INACTIVE) {
            throw new ValidationException("Ứng dụng '" + e.getAppCode() + "' đã hết hiệu lực, chỉ được xem");
        }
        return e;
    }

    private static List<String> sorted(List<String> modules) {
        return modules.stream().sorted().toList();
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }

    // endregion
}
