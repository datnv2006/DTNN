package com.fis.category.service.impl;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.MenuItemProcessDto;
import com.fis.category.dto.MenuItemSummaryDto;
import com.fis.category.entity.DocType;
import com.fis.category.entity.MenuItem;
import com.fis.category.entity.MenuItemProcess;
import com.fis.category.model.mapper.MenuItemMapper;
import com.fis.category.model.request.MenuItemFilterRequest;
import com.fis.category.repository.DocTypeRepository;
import com.fis.category.repository.MenuItemProcessRepository;
import com.fis.category.repository.MenuItemRepository;
import com.fis.category.service.MenuItemService;
import com.fis.category.specification.MenuItemSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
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
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service triển khai quản lý danh mục Menu động (MENU_ITEM & MENU_ITEM_PROCESS).
 *
 * @author system
 * @since 2026-09-24
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class MenuItemServiceImpl
        extends BaseServiceImpl<MenuItem, Long, MenuItemRepository>
        implements MenuItemService {

    private static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Mã menu được ghép vào TYPE AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE` và vào query string mà core FE không encode. */
    private static final Pattern MENU_CODE_PATTERN = Pattern.compile("[A-Z0-9_-]+");
    private final MenuItemRepository menuItemRepository;
    private final MenuItemProcessRepository processRepository;
    private final DocTypeRepository docTypeRepository;
    private final MenuItemMapper mapper;
    private final MessageHelper messageHelper;

    /** Route FE của màn quy trình động — khớp `processMenuRoute()` ở fe-angular `process-menu.service.ts`. */
    static final String PROCESS_ROUTE_PREFIX = "/document-dynamic/menu/";

    @Override
    @Transactional(readOnly = true)
    public MenuItemDto getById(Long id) {
        return toDtoWithDetails(findOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public MenuItemDto getByCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.code.required"));
        }
        MenuItem entity = menuItemRepository.findByMenuCode(code.trim())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("menuItem.notFound", code)));
        return toDtoWithDetails(entity);
    }

    private MenuItemDto toDtoWithDetails(MenuItem entity) {
        MenuItemDto dto = mapper.toDto(entity);
        fillDetails(Collections.singletonList(dto));
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<MenuItemDto> search(SearchRequest<MenuItemFilterRequest> request) {
        MenuItemFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new MenuItemFilterRequest();

        Specification<MenuItem> spec = MenuItemSpecification.hasKeyword(filter.getKeyword())
                .and(MenuItemSpecification.hasCode(filter.getCode()))
                .and(MenuItemSpecification.hasLabel(filter.getLabel()))
                .and(MenuItemSpecification.hasModuleCode(filter.getModuleCode()))
                .and(MenuItemSpecification.hasParentCode(filter.getParentCode()))
                .and(MenuItemSpecification.hasStatus(filter.getStatus()))
                .and(MenuItemSpecification.isRootOnly(filter.getRootOnly()));

        int page = 0;
        int size = 10;
        if (request != null && request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }

        Pageable pageable;
        if (request != null && !CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        } else {
            // Mặc định sắp xếp: Nhóm cha trước, trong từng nhóm xếp theo sortOrder
            pageable = PageRequest.of(page, size, Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("menuCode")));
        }

        Page<MenuItem> result = menuItemRepository.findAll(spec, pageable);
        List<MenuItemDto> content = mapper.toDtos(result.getContent());
        fillDetails(content);

        return PageableResponse.<MenuItemDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public MenuItemDto create(MenuItemDto dto) {
        validateMenuItem(dto, null);

        MenuItem entity = mapper.toEntity(dto);
        normalizeEntity(entity);
        entity.setCreatedBy(getCurrentUsername());
        entity.setCreatedAt(LocalDateTime.now(ZONE_VN));
        entity.setUpdatedBy(getCurrentUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZONE_VN));

        entity = menuItemRepository.save(entity);

        // Lưu danh sách quy trình nếu là mục con mở quy trình
        saveProcesses(entity.getMenuCode(), dto.getProcs());

        return toDtoWithDetails(entity);
    }

    @Override
    public MenuItemDto update(MenuItemDto dto) {
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.id.required"));
        }
        MenuItem existing = findOrThrow(dto.getId());

        // Mã menu không được phép thay đổi
        if (!existing.getMenuCode().equalsIgnoreCase(dto.getCode().trim())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.code.immutable", existing.getMenuCode()));
        }

        validateMenuItem(dto, existing.getMenuItemId());

        // Kiểm tra nếu chuyển sang Hết hiệu lực (status = 0) mà vẫn còn mục con Hiệu lực
        if (Integer.valueOf(0).equals(dto.getStatus())) {
            List<String> childCodes = menuItemRepository.findActiveChildCodesByParentCode(existing.getMenuCode());
            if (!childCodes.isEmpty()) {
                String codeList = String.join(", ", childCodes);
                throw new ValidationException(messageHelper.getMessage("menuItem.delete.hasChildren", childCodes.size(), codeList));
            }
        }

        existing.setLabel(dto.getLabel().trim());
        existing.setParentCode(StringUtils.hasText(dto.getParentCode()) ? dto.getParentCode().trim() : null);
        existing.setIcon(StringUtils.hasText(dto.getIcon()) ? dto.getIcon().trim() : null);
        existing.setRoute(StringUtils.hasText(dto.getRoute()) ? dto.getRoute().trim() : null);
        existing.setDocTypeCode(StringUtils.hasText(dto.getDocTypeCode()) ? dto.getDocTypeCode().trim() : null);
        existing.setModuleCode(dto.getModuleCode().trim());
        existing.setSortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : 99);
        existing.setPermission(StringUtils.hasText(dto.getPermission()) ? dto.getPermission().trim() : null);
        existing.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        existing.setUpdatedBy(getCurrentUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZONE_VN));

        menuItemRepository.save(existing);

        // Cập nhật danh sách quy trình
        processRepository.deleteByMenuCode(existing.getMenuCode());
        saveProcesses(existing.getMenuCode(), dto.getProcs());

        return toDtoWithDetails(existing);
    }

    @Override
    public void delete(Long id) {
        MenuItem entity = findOrThrow(id);

        // Kiểm tra nếu là nhóm cha đang chứa mục con còn Hiệu lực thì không cho xoá
        List<String> childCodes = menuItemRepository.findActiveChildCodesByParentCode(entity.getMenuCode());
        if (!childCodes.isEmpty()) {
            String codeList = String.join(", ", childCodes);
            throw new ValidationException(messageHelper.getMessage("menuItem.delete.hasChildren", childCodes.size(), codeList));
        }

        // Xoá mềm: đặt status = 0 (Ẩn) thay vì xoá khỏi DB
        entity.setStatus(0);
        entity.setUpdatedBy(getCurrentUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZONE_VN));
        menuItemRepository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemDto> getRootGroups() {
        List<MenuItem> roots = menuItemRepository.findRootGroups();
        return mapper.toDtos(roots);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemDto> getParentOptions() {
        List<MenuItemDto> all = mapper.toDtos(menuItemRepository.findAll());
        fillDetails(all);
        return all.stream()
                .filter(m -> (m.getStatus() == null || m.getStatus() == 1)
                        && !StringUtils.hasText(m.getDocTypeCode()) && !StringUtils.hasText(m.getRoute())
                        && CollectionUtils.isEmpty(m.getProcs()))
                .sorted(Comparator.comparing(MenuItemDto::getCode, Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MenuItemSummaryDto getSummary() {
        long totalItems = menuItemRepository.count();
        long totalRoots = menuItemRepository.countRootGroups();
        long totalProcesses = processRepository.count();

        // Đếm số mục menu có quy trình
        List<MenuItem> all = menuItemRepository.findAll();
        long processItems = all.stream()
                .filter(m -> processRepository.countByMenuCode(m.getMenuCode()) > 0)
                .count();

        return MenuItemSummaryDto.builder()
                .totalItems(totalItems)
                .totalRoots(totalRoots)
                .totalProcessItems(processItems)
                .totalProcesses(totalProcesses)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MenuItemDto> getTree(String moduleCode) {
        String module = StringUtils.hasText(moduleCode) ? moduleCode.trim().toUpperCase() : null;
        Comparator<MenuItemDto> order = Comparator
                .comparing((MenuItemDto m) -> m.getSortOrder() == null ? Integer.MAX_VALUE : m.getSortOrder())
                .thenComparing(MenuItemDto::getCode, Comparator.nullsLast(String::compareTo));

        List<MenuItemDto> visible = mapper.toDtos(menuItemRepository.findAll()).stream()
                .filter(MenuItemServiceImpl::isVisible)
                .filter(m -> module == null || module.equalsIgnoreCase(m.getModuleCode()))
                .sorted(order)
                .toList();
        fillDetails(visible);

        Map<String, List<MenuItemDto>> childrenByParent = new HashMap<>();
        List<MenuItemDto> roots = new ArrayList<>();
        for (MenuItemDto item : visible) {
            // Người dùng cuối chỉ thấy tổ hợp còn hiệu lực; màn quản trị vẫn thấy đủ qua search/getById.
            item.setProcs(item.getProcs().stream().filter(p -> p.getStatus() == null || p.getStatus() != 0).toList());
            item.setProcCount(item.getProcs().size());
            if (StringUtils.hasText(item.getParentCode())) {
                childrenByParent.computeIfAbsent(item.getParentCode().toUpperCase(), k -> new ArrayList<>()).add(item);
            } else {
                roots.add(item);
            }
        }
        // Gắn con cho MỌI mục (cây nhiều cấp, vd Quản lý nhập hàng > Lưu kho > Thẻ kho) rồi chỉ trả từ gốc:
        // mục có cha bị ẩn / không tồn tại / nằm trong vòng lặp thì không tới được từ gốc ⇒ rơi khỏi cây.
        visible.forEach(m -> m.setChildren(childrenByParent.getOrDefault(m.getCode().toUpperCase(), new ArrayList<>())));
        return roots;
    }

    /** STATUS: 1 = hiện, 0 = ẩn; NULL coi như hiện (khớp findActive bên inout-service). */
    private static boolean isVisible(MenuItemDto item) {
        return item.getStatus() == null || item.getStatus() != 0;
    }
    private MenuItem findOrThrow(Long id) {
        return menuItemRepository.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("menuItem.notFound", id)));
    }

    private void validateMenuItem(MenuItemDto dto, Long excludeId) {
        validateBasicFields(dto);
        validateCodeUnique(dto.getCode(), excludeId);
        validateParent(dto, excludeId);
        validateProcesses(dto.getProcs());
    }

    private void validateBasicFields(MenuItemDto dto) {
        if (!StringUtils.hasText(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.code.required"));
        }
        dto.setCode(dto.getCode().trim().toUpperCase());
        if (!MENU_CODE_PATTERN.matcher(dto.getCode()).matches()) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.code.pattern"));
        }

        if (!StringUtils.hasText(dto.getLabel())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.label.required"));
        }

        if (!StringUtils.hasText(dto.getModuleCode())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.module.required"));
        }
    }

    private void validateCodeUnique(String code, Long excludeId) {
        boolean isDuplicate = (excludeId == null)
                ? menuItemRepository.existsByMenuCode(code)
                : menuItemRepository.existsByMenuCodeAndIdNot(code, excludeId);
        if (isDuplicate) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.code.duplicate", code));
        }
    }

    private void validateParent(MenuItemDto dto, Long excludeId) {
        String parentCode = StringUtils.hasText(dto.getParentCode()) ? dto.getParentCode().trim().toUpperCase() : null;
        dto.setParentCode(parentCode);

        if (parentCode == null) {
            validateRootGroup(dto);
        } else {
            validateChildItem(dto, parentCode, excludeId);
        }
    }

    private void validateRootGroup(MenuItemDto dto) {
        // Nhóm gốc cấp 1: chỉ dùng để gom mục con, không mở màn nào trực tiếp
        if (StringUtils.hasText(dto.getDocTypeCode()) || !CollectionUtils.isEmpty(dto.getProcs())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.rootGroupCannotOpen"));
        }
    }

    private void validateChildItem(MenuItemDto dto, String parentCode, Long excludeId) {
        if (parentCode.equalsIgnoreCase(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.parent.self"));
        }
        if (!menuItemRepository.existsByMenuCode(parentCode)) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.parent.notFound", parentCode));
        }
        validateParentIsGroup(parentCode);

        if (excludeId != null) {
            rejectCycle(dto.getCode(), parentCode);
        }

        validateChildTargets(dto);
    }

    private void validateParentIsGroup(String parentCode) {
        // Cây NHIỀU cấp (đổi 29/09 từ 2 cấp — Quản lý nhập hàng > Lưu kho > Thẻ kho). Cha phải là NHÓM:
        // mục đang mở một màn mà có con thì sidebar không biết bấm vào là mở màn hay bung nhóm.
        menuItemRepository.findByMenuCode(parentCode).ifPresent(parent -> {
            if (StringUtils.hasText(parent.getDocTypeCode()) || StringUtils.hasText(parent.getRoute())
                    || processRepository.countByMenuCode(parent.getMenuCode()) > 0) {
                throw new ValidationException(
                        messageHelper.getMessage("menuItem.validation.parent.notGroup", parent.getMenuCode()));
            }
        });
    }

    private void validateChildTargets(MenuItemDto dto) {
        // Quy tắc: Mục con chỉ mở MỘT trong hai: Chứng từ hoặc Quy trình
        boolean hasDocType = StringUtils.hasText(dto.getDocTypeCode());
        boolean hasProcs = !CollectionUtils.isEmpty(dto.getProcs());
        if (hasDocType && hasProcs) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.openBothForbidden"));
        }

        if (hasProcs) {
            validateProcessRoute(dto);
        }

        if (hasDocType) {
            validateDocTypeExists(dto.getDocTypeCode().trim());
        }
    }

    private void validateProcessRoute(MenuItemDto dto) {
        // Lá có quy trình: màn động đọc tổ hợp theo MENU_CODE trên URL ⇒ ROUTE trỏ sang mã khác là
        // mở ra tổ hợp của mục KIA, không có lỗi gì báo. Để trống thì FE tự dựng đúng đường dẫn này.
        String ownRoute = PROCESS_ROUTE_PREFIX + dto.getCode();
        if (StringUtils.hasText(dto.getRoute()) && !ownRoute.equalsIgnoreCase(dto.getRoute().trim())) {
            throw new ValidationException(
                    messageHelper.getMessage("menuItem.validation.route.processMismatch", ownRoute));
        }
        if (!StringUtils.hasText(dto.getRoute())) {
            dto.setRoute(ownRoute); // tự điền để bảng/màn quản trị luôn thấy mục mở vào đâu
        }
    }

    private void validateDocTypeExists(String docTypeCode) {
        // Nếu khai chứng từ thì chứng từ phải tồn tại trong hệ thống
        if (docTypeRepository.findByCode(docTypeCode).isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("menuItem.validation.docType.notFound", docTypeCode));
        }
    }

    private void validateProcesses(List<MenuItemProcessDto> procs) {
        // Kiểm tra tính hợp lệ của các dòng quy trình
        if (CollectionUtils.isEmpty(procs)) {
            return;
        }
        Set<String> combos = new HashSet<>();
        for (int i = 0; i < procs.size(); i++) {
            MenuItemProcessDto p = procs.get(i);
            if (!StringUtils.hasText(p.getProcessKey())) {
                throw new ValidationException(messageHelper.getMessage("menuItem.process.keyRequired", i + 1));
            }
            String comboKey = (p.getCategoryCode() != null ? p.getCategoryCode().trim().toUpperCase() : "") + "###"
                    + (p.getMethod() != null ? p.getMethod().trim().toUpperCase() : "");
            if (!combos.add(comboKey)) {
                throw new ValidationException(messageHelper.getMessage("menuItem.process.comboDuplicate",
                        p.getCategoryCode(), p.getMethod()));
            }
        }
    }

    /**
     * Chặn đặt 1 mục làm con của chính con cháu nó (A > B rồi sửa A thành con B) — cây nhiều cấp mới
     * có khả năng này. Đi ngược từ cha mới lên gốc; gặp lại {@code code} là vòng lặp. Đếm bước để dữ
     * liệu hỏng sẵn (vòng lặp cũ không chứa {@code code}) cũng không làm treo.
     */
    private void rejectCycle(String code, String parentCode) {
        String cursor = parentCode;
        for (int depth = 0; cursor != null && depth < 50; depth++) {
            if (cursor.equalsIgnoreCase(code)) {
                throw new ValidationException(messageHelper.getMessage("menuItem.validation.parent.cycle", code, parentCode));
            }
            cursor = menuItemRepository.findByMenuCode(cursor)
                    .map(MenuItem::getParentCode)
                    .filter(StringUtils::hasText)
                    .orElse(null);
        }
    }

    private void normalizeEntity(MenuItem entity) {
        if (entity.getMenuCode() != null) {
            entity.setMenuCode(entity.getMenuCode().trim().toUpperCase());
        }
        if (entity.getLabel() != null) {
            entity.setLabel(entity.getLabel().trim());
        }
        if (StringUtils.hasText(entity.getParentCode())) {
            entity.setParentCode(entity.getParentCode().trim().toUpperCase());
        } else {
            entity.setParentCode(null);
        }
        if (entity.getSortOrder() == null) {
            entity.setSortOrder(99);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
    }

    private void saveProcesses(String menuCode, List<MenuItemProcessDto> procs) {
        if (CollectionUtils.isEmpty(procs)) {
            return;
        }
        List<MenuItemProcess> entities = new ArrayList<>();
        int sort = 1;
        for (MenuItemProcessDto dto : procs) {
            MenuItemProcess p = MenuItemProcess.builder()
                    .menuCode(menuCode)
                    .categoryCode(StringUtils.hasText(dto.getCategoryCode()) ? dto.getCategoryCode().trim() : null)
                    .method(StringUtils.hasText(dto.getMethod()) ? dto.getMethod().trim() : null)
                    .processKey(dto.getProcessKey().trim())
                    .label(StringUtils.hasText(dto.getLabel()) ? dto.getLabel().trim() : null)
                    .sortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : sort++)
                    .status(dto.getStatus() != null ? dto.getStatus() : 1)
                    .createdBy(getCurrentUsername())
                    .createdAt(LocalDateTime.now(ZONE_VN))
                    .updatedBy(getCurrentUsername())
                    .updatedAt(LocalDateTime.now(ZONE_VN))
                    .build();
            entities.add(p);
        }
        processRepository.saveAll(entities);
    }

    private void fillDetails(List<MenuItemDto> items) {
        if (CollectionUtils.isEmpty(items)) {
            return;
        }
        List<String> codes = items.stream().map(MenuItemDto::getCode).filter(Objects::nonNull).toList();
        List<MenuItemProcess> allProcs = processRepository.findByMenuCodeIn(codes);

        Map<String, List<MenuItemProcessDto>> procMap = allProcs.stream()
                .map(mapper::toProcessDto)
                .collect(Collectors.groupingBy(MenuItemProcessDto::getMenuCode));

        // Tra cứu tên chứng từ nếu có docTypeCode
        Set<String> docTypeCodes = items.stream()
                .map(MenuItemDto::getDocTypeCode)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
        Map<String, String> docTypeNameMap = new HashMap<>();
        for (String dc : docTypeCodes) {
            docTypeRepository.findByCode(dc).ifPresent(d -> docTypeNameMap.put(dc, d.getName()));
        }

        for (MenuItemDto item : items) {
            List<MenuItemProcessDto> pList = procMap.getOrDefault(item.getCode(), Collections.emptyList());
            item.setProcs(pList);
            item.setProcCount(pList.size());
            if (StringUtils.hasText(item.getDocTypeCode())) {
                item.setDocTypeName(docTypeNameMap.get(item.getDocTypeCode()));
            }
        }
    }

    private String getCurrentUsername() {
        try {
            return CoreUtils.getUsername() != null ? CoreUtils.getUsername() : "SYSTEM";
        } catch (Exception e) {
            return "SYSTEM";
        }
    }
}
