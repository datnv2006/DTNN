package com.fis.configengine.service.impl;

import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskSearchFilterDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.MyWorkDto;
import com.fis.configengine.dto.MyWorkItemDto;
import com.fis.configengine.repository.MyWorkJdbcRepository;
import com.fis.configengine.repository.MyWorkJdbcRepository.SignedPage;
import com.fis.configengine.repository.MyWorkJdbcRepository.SignedRow;
import com.fis.core.config.JacksonDateConfig;
import com.fis.configengine.service.MyWorkService;
import com.fis.configengine.service.UserDirectory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * "Việc của tôi" (prototype {@code nhap-hang-du-tru-quoc-gia/dashboard}, hanx chốt 12/10: theo prototype — 2 nhóm
 * Đang chờ duyệt / Đã thực hiện, gồm cả chứng từ lẫn báo cáo).
 *
 * <ul>
 *   <li><b>Chờ duyệt</b> = task Flowable đang mở giao cho mình; {@code businessKey} = {@code <BẢNG>:<id>} (quy ước
 *   {@code ApprovalTarget#businessKey}). Cùng nguồn với cờ {@code canSign} nên thẻ việc khớp nút Phê duyệt.</li>
 *   <li><b>Đã thực hiện</b> = dòng {@code DOC_SIGNATURE} mình ký / từ chối (gồm cả bước Gửi duyệt: người lập ký luôn
 *   bước giao cho mình).</li>
 * </ul>
 * Hồ sơ đã bị xoá khỏi DB nhưng còn task treo thì bỏ qua, không vẽ thẻ rỗng.
 *
 * <p>KHÔNG {@code @Transactional}: giữa chừng có lời gọi HTTP sang bpm-service — mở transaction là giữ 1 connection
 * Hikari suốt vòng gọi đó trên màn được mở nhiều nhất. JDBC template / {@code UserDirectory} tự lo connection.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MyWorkServiceImpl implements MyWorkService {

    /** Trần task đọc 1 lần (thẻ việc của 1 người, KHÔNG phải trần tổng như {@code ApprovalEngine#signableOwnerIds}). */
    static final int PENDING_LIMIT = 200;
    static final int DONE_LIMIT = 50;
    static final int DEFAULT_DONE_DAYS = 7;
    static final int MAX_DONE_DAYS = 90;
    static final int DUE_SOON_HOURS = 24;

    private final TaskFacadeService taskFacadeService;
    private final MyWorkJdbcRepository myWorkRepository;
    private final UserDirectory userDirectory;

    @Override
    public MyWorkDto summary(Integer doneDays) {
        int days = doneDays == null ? DEFAULT_DONE_DAYS : Math.clamp(doneDays, 1, MAX_DONE_DAYS);
        MyWorkDto.MyWorkDtoBuilder out = MyWorkDto.builder()
                .doneDays(days).dueSoonHours(DUE_SOON_HOURS).pending(List.of()).done(List.of());
        String username = userDirectory.currentUsername();
        if (ValidationUtils.isBlank(username)) {
            return out.build();
        }
        userDirectory.findByUsername(username).ifPresent(p -> out
                .fullName(p.fullName()).positionName(p.positionName()).orgUnitName(p.orgUnitName()));

        LocalDateTime now = LocalDateTime.now(JacksonDateConfig.ZONE);
        List<TaskViewDto> tasks = myTasks(username);
        List<MyWorkItemDto> pending = tasks == null ? List.of() : pending(tasks, now);
        SignedPage signed = myWorkRepository.findSignedBy(username, now.minusDays(days), DONE_LIMIT);
        List<MyWorkItemDto> done = done(signed.rows());
        log.info("Việc của tôi [{}]: {} chờ duyệt, {}/{} đã thực hiện trong {} ngày", username, pending.size(),
                done.size(), signed.total(), days);
        return out.pending(pending).done(done)
                .pendingUnavailable(tasks == null)
                .pendingCount(pending.size())
                .dueSoonCount((int) pending.stream().filter(MyWorkItemDto::isDueSoon).count())
                .doneCount(Math.max(signed.total(), done.size()))
                .build();
    }

    /**
     * Task đang giao cho mình; {@code null} = bpm-service không trả lời. Không ném tiếp: đây là trang chủ — bpm chết
     * thì nhóm "Đã thực hiện" (chỉ cần Oracle) vẫn phải hiện, FE báo riêng nhóm chờ duyệt không tải được.
     */
    @SuppressWarnings("java:S1168") // null = bpm-service không trả lời, khác "không có task" (List.of()) — summary() dựa vào đó
    private List<TaskViewDto> myTasks(String username) {
        try {
            var result = taskFacadeService.searchTasks(
                    TaskSearchFilterDto.builder().assignee(username).build(), 0, PENDING_LIMIT);
            return result.getContent() == null ? List.of() : result.getContent();
        } catch (RuntimeException e) {
            log.warn("Việc của tôi [{}]: không đọc được task từ bpm-service — {}", username, e.getMessage());
            return null;
        }
    }

    private List<MyWorkItemDto> pending(List<TaskViewDto> source, LocalDateTime now) {
        List<TaskViewDto> tasks = new ArrayList<>(source);
        tasks.sort(Comparator.comparing(TaskViewDto::getCreateTime,
                Comparator.nullsLast(Comparator.reverseOrder())));

        List<OwnerKey> keys = tasks.stream().map(t -> OwnerKey.parse(t.getBusinessKey())).toList();
        Lookup lookup = lookup(keys.stream().filter(Objects::nonNull).toList());
        LocalDateTime dueLimit = now.plusHours(DUE_SOON_HOURS);
        Set<OwnerKey> seen = new LinkedHashSet<>();
        List<MyWorkItemDto> items = new ArrayList<>();
        for (int i = 0; i < tasks.size(); i++) {
            OwnerKey key = keys.get(i);
            MyWorkItemDto base = lookup.get(key);
            // Bước song song có thể giao 2 task cùng hồ sơ cho 1 người — 1 thẻ là đủ (task mới nhất).
            if (base == null || !seen.add(key)) {
                continue;
            }
            TaskViewDto t = tasks.get(i);
            LocalDateTime due = toLocal(t.getDueDate());
            items.add(base.toBuilder()
                    .stepName(t.getName())
                    .actionAt(toLocal(t.getCreateTime()))
                    .dueDate(due)
                    .dueSoon(due != null && due.isBefore(dueLimit))
                    .build());
        }
        return items;
    }

    private List<MyWorkItemDto> done(List<SignedRow> rows) {
        Lookup lookup = lookup(rows.stream().map(r -> new OwnerKey(r.ownerTable(), r.ownerId())).toList());
        Set<OwnerKey> seen = new LinkedHashSet<>();
        List<MyWorkItemDto> items = new ArrayList<>();
        for (SignedRow r : rows) {
            OwnerKey key = new OwnerKey(r.ownerTable(), r.ownerId());
            MyWorkItemDto base = lookup.get(key);
            // SQL đã gộp mỗi hồ sơ 1 dòng; giữ chốt chặn trùng cho chắc.
            if (base == null || !seen.add(key)) {
                continue;
            }
            items.add(base.toBuilder().signResult(r.signResult()).actionAt(r.signedAt()).build());
        }
        return items;
    }

    private Lookup lookup(List<OwnerKey> keys) {
        return new Lookup(
                myWorkRepository.findDocs(idsOf(keys, AppConstants.DocOwnerTable.DOC_HEADER)),
                myWorkRepository.findReports(idsOf(keys, AppConstants.DocOwnerTable.REPORT_INSTANCE)));
    }

    private static Set<Long> idsOf(List<OwnerKey> keys, String table) {
        Set<Long> ids = new LinkedHashSet<>();
        keys.stream().filter(k -> table.equals(k.table())).forEach(k -> ids.add(k.id()));
        return ids;
    }

    private static LocalDateTime toLocal(OffsetDateTime t) {
        return t == null ? null : t.atZoneSameInstant(JacksonDateConfig.ZONE).toLocalDateTime();
    }

    /** Khoá hồ sơ {@code <BẢNG>:<id>}; chỉ nhận 2 bảng màn này hiển thị được. */
    record OwnerKey(String table, Long id) {
        static OwnerKey parse(String businessKey) {
            if (businessKey == null) {
                return null;
            }
            int sep = businessKey.indexOf(':');
            if (sep <= 0) {
                return null;
            }
            String table = businessKey.substring(0, sep);
            if (!AppConstants.DocOwnerTable.DOC_HEADER.equals(table)
                    && !AppConstants.DocOwnerTable.REPORT_INSTANCE.equals(table)) {
                return null;
            }
            try {
                return new OwnerKey(table, Long.valueOf(businessKey.substring(sep + 1)));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private record Lookup(Map<Long, MyWorkItemDto> docs, Map<Long, MyWorkItemDto> reports) {
        MyWorkItemDto get(OwnerKey key) {
            if (key == null) {
                return null;
            }
            return AppConstants.DocOwnerTable.DOC_HEADER.equals(key.table()) ? docs.get(key.id())
                    : reports.get(key.id());
        }
    }
}
