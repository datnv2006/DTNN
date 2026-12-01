package com.fis.report.service.impl;

import com.fis.report.dto.ReportMenuNodeDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportGroup;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportGroupRepository;
import com.fis.report.service.ReportMenuService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dựng cây menu báo cáo trong bộ nhớ.
 *
 * <p>Nạp hết nhóm + báo cáo đang hiệu lực rồi ghép — dữ liệu 2 bảng này nhỏ (danh mục cấu hình),
 * không đáng đổi lấy một recursive CTE riêng cho Oracle.</p>
 *
 * <h2>Quy ước đã chốt</h2>
 * <ul>
 *   <li>Báo cáo không gán nhóm ⇒ <b>lá ở gốc</b>, ngang hàng các nhóm (hanx chốt 2026-09-16).</li>
 *   <li>Nhóm không còn lá nào sau khi lọc quyền ⇒ <b>cắt bỏ</b>; bấm vào nhóm trống là lỗi UX.</li>
 *   <li>{@code PARENT_ID} mồ côi hoặc tạo vòng ⇒ nhóm đó coi như <b>gốc</b>. Bỏ cả nhánh thì báo cáo
 *       bên dưới biến mất khỏi menu mà không có gì báo.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportMenuServiceImpl implements ReportMenuService {

    /** Chỉ lấy bản ghi đang hiệu lực (STATUS = 1) — khớp mọi bảng REPORT_*. */
    private static final int STATUS_ACTIVE = 1;

    private static final String TYPE_GROUP = "GROUP";
    private static final String TYPE_REPORT = "REPORT";

    private final ReportGroupRepository reportGroupRepository;
    private final ReportConfigRepository reportConfigRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ReportMenuNodeDto> build() {
        // Đăng nhập là đủ quyền (hanx 28/10): không còn lọc theo report_functions — trùng buildAll().
        return buildTree();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportMenuNodeDto> buildAll() {
        return buildTree();
    }

    private List<ReportMenuNodeDto> buildTree() {
        List<ReportGroup> groups = reportGroupRepository.findByStatusOrderByNameAsc(STATUS_ACTIVE);
        Map<Long, ReportGroup> groupById = new LinkedHashMap<>();
        for (ReportGroup group : groups) {
            groupById.put(group.getReportGroupId(), group);
        }

        Map<Long, List<ReportConfig>> reportsByGroup = groupReports(groupById);
        Map<Long, List<ReportGroup>> childGroups = new LinkedHashMap<>();
        List<ReportGroup> rootGroups = new ArrayList<>();
        for (ReportGroup group : groups) {
            Long parentId = effectiveParentId(group, groupById);
            if (parentId == null) {
                rootGroups.add(group);
            } else {
                childGroups.computeIfAbsent(parentId, key -> new ArrayList<>()).add(group);
            }
        }

        // Nhóm trước, báo cáo lẻ sau — cùng luật sắp xếp với mọi cấp bên dưới.
        List<ReportMenuNodeDto> result = new ArrayList<>();
        for (ReportGroup group : rootGroups) {
            ReportMenuNodeDto node = toGroupNode(group, childGroups, reportsByGroup);
            if (node != null) {
                result.add(node);
            }
        }
        for (ReportConfig report : reportsByGroup.getOrDefault(null, List.of())) {
            result.add(toReportNode(report));
        }
        return result;
    }

    /**
     * Báo cáo hiệu lực, gom theo nhóm. Khoá {@code null} = lá ở gốc: báo cáo không gán
     * nhóm, hoặc gán vào nhóm đã ngừng hiệu lực / không còn tồn tại.
     */
    private Map<Long, List<ReportConfig>> groupReports(Map<Long, ReportGroup> groupById) {
        Map<Long, List<ReportConfig>> byGroup = new LinkedHashMap<>();
        for (ReportConfig report : reportConfigRepository.findByStatusOrderByNameAsc(STATUS_ACTIVE)) {
            Long groupId = report.getReportGroupId();
            Long key = groupId != null && groupById.containsKey(groupId) ? groupId : null;
            byGroup.computeIfAbsent(key, k -> new ArrayList<>()).add(report);
        }
        return byGroup;
    }

    /**
     * Nhóm cha dùng được của {@code group}, hoặc {@code null} nếu nó phải nằm ở gốc.
     *
     * <p>Trả {@code null} khi: không khai cha; cha không còn hiệu lực; hoặc leo lên theo
     * {@code PARENT_ID} gặp lại một nhóm đã đi qua (vòng). Nhờ vậy cây dựng ra chắc chắn không có
     * chu trình — {@link #toGroupNode} đệ quy không cần tự phòng vòng nữa.</p>
     */
    private Long effectiveParentId(ReportGroup group, Map<Long, ReportGroup> groupById) {
        Long parentId = group.getParentId();
        if (parentId == null || !groupById.containsKey(parentId)) {
            return null;
        }
        Set<Long> seen = new HashSet<>();
        seen.add(group.getReportGroupId());
        Long cursor = parentId;
        while (cursor != null) {
            if (!seen.add(cursor)) {
                log.warn("REPORT_GROUP PARENT_ID tạo vòng tại nhóm id={}, coi như nhóm gốc", group.getReportGroupId());
                return null;
            }
            ReportGroup parent = groupById.get(cursor);
            if (parent == null) {
                break;
            }
            cursor = parent.getParentId();
        }
        return parentId;
    }

    /** Node nhóm, hoặc {@code null} nếu cả nhánh không còn báo cáo nào. */
    private ReportMenuNodeDto toGroupNode(ReportGroup group,
                                          Map<Long, List<ReportGroup>> childGroups,
                                          Map<Long, List<ReportConfig>> reportsByGroup) {
        List<ReportMenuNodeDto> children = new ArrayList<>();
        for (ReportGroup child : childGroups.getOrDefault(group.getReportGroupId(), List.of())) {
            ReportMenuNodeDto node = toGroupNode(child, childGroups, reportsByGroup);
            if (node != null) {
                children.add(node);
            }
        }
        for (ReportConfig report : reportsByGroup.getOrDefault(group.getReportGroupId(), List.of())) {
            children.add(toReportNode(report));
        }
        if (children.isEmpty()) {
            return null;
        }
        return ReportMenuNodeDto.builder()
                .type(TYPE_GROUP)
                .code(group.getCode())
                .name(group.getName())
                .children(children)
                .build();
    }

    private ReportMenuNodeDto toReportNode(ReportConfig report) {
        return ReportMenuNodeDto.builder()
                .type(TYPE_REPORT)
                .code(report.getCode())
                .name(report.getName())
                .build();
    }
}
