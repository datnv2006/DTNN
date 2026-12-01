package com.fis.bpm.listener;

import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.delegate.TaskListener;
import org.flowable.task.service.delegate.DelegateTask;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * {@code TaskListener} (event {@code create}) đặt hạn xử lý ({@code dueDate}) cho user task theo
 * <b>giờ làm việc</b>: cộng {@code dueHours} giờ đồng hồ kể từ thời điểm task được tạo, nhưng
 * <b>nhảy qua trọn ngày nghỉ</b> (thứ Bảy/Chủ nhật nếu {@code skipWeekend} và các ngày lễ trong
 * {@code holidays}). Mỗi ngày làm việc đóng góp đủ 24 giờ vào quỹ; ngày nghỉ đóng góp 0.
 *
 * <p>Engine-agnostic: listener KHÔNG đọc DB nghiệp vụ. Toàn bộ cấu hình được truyền vào dưới dạng
 * biến process (do {@code private-bid-service} bơm khi start từ {@code ap_domain} + bảng HOLIDAYS):
 * <ul>
 *   <li>{@code dueHours} — số giờ hạn xử lý (Integer/Long/String). Thiếu hoặc &le; 0 → không đặt dueDate.</li>
 *   <li>{@code holidays} — danh sách ngày lễ ISO {@code yyyy-MM-dd} (List hoặc chuỗi phân tách dấu phẩy). Tùy chọn.</li>
 *   <li>{@code skipWeekend} — Boolean, mặc định {@code true}.</li>
 * </ul>
 *
 * <p>Khai trong BPMN:
 * <pre>{@code
 * <userTask id="..." ...>
 *   <extensionElements>
 *     <flowable:taskListener event="create" delegateExpression="${workingHoursDueDateListener}"/>
 *   </extensionElements>
 * </userTask>
 * }</pre>
 *
 * @author system
 * @since 2026-07-21
 */
@Slf4j
@Component("workingHoursDueDateListener")
public class WorkingHoursDueDateListener implements TaskListener {

    public static final String VAR_DUE_HOURS = "dueHours";
    public static final String VAR_HOLIDAYS = "holidays";
    public static final String VAR_SKIP_WEEKEND = "skipWeekend";

    /** Múi giờ dùng để quy đổi giữa {@link java.util.Date} của engine và {@link LocalDateTime} khi tính ngày. */
    private static final ZoneId ZONE = ZoneId.systemDefault();

    private static final Set<DayOfWeek> WEEKEND = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    @Override
    public void notify(DelegateTask task) {
        int dueHours = parseHours(task.getVariable(VAR_DUE_HOURS));
        if (dueHours <= 0) {
            log.debug("[workingHoursDueDate] taskId={} bỏ qua — dueHours không hợp lệ ({})",
                    task.getId(), task.getVariable(VAR_DUE_HOURS));
            return;
        }

        boolean skipWeekend = parseSkipWeekend(task.getVariable(VAR_SKIP_WEEKEND));
        Set<LocalDate> holidays = parseHolidays(task.getVariable(VAR_HOLIDAYS));

        Instant created = task.getCreateTime() != null ? task.getCreateTime().toInstant() : Instant.now();
        LocalDateTime start = LocalDateTime.ofInstant(created, ZONE);
        LocalDateTime due = addWorkingHours(start, dueHours, skipWeekend, holidays);

        // Date chỉ xuất hiện ở biên Flowable (DelegateTask.setDueDate nhận java.util.Date).
        task.setDueDate(java.util.Date.from(due.atZone(ZONE).toInstant()));
        log.info("[workingHoursDueDate] taskId={} taskDefKey={} created={} +{}h (skipWeekend={}, holidays={}) -> dueDate={}",
                task.getId(), task.getTaskDefinitionKey(), start, dueHours, skipWeekend, holidays.size(), due);
    }

    /**
     * Cộng {@code hours} giờ đồng hồ vào {@code start}, chỉ tính những giờ nằm trong ngày làm việc.
     * Giờ được quy về ngày theo <b>mốc bắt đầu</b> của giờ đó (nên giờ 23:00→24:00 của ngày làm việc
     * vẫn được tính cho ngày đó). Ngày nghỉ bị bỏ qua trọn vẹn (không tiêu tốn quỹ giờ).
     */
    private LocalDateTime addWorkingHours(LocalDateTime start, int hours, boolean skipWeekend, Set<LocalDate> holidays) {
        LocalDateTime cur = start;
        int remaining = hours;
        while (remaining > 0) {
            if (isWorkingDay(cur.toLocalDate(), skipWeekend, holidays)) {
                remaining--;
            }
            cur = cur.plusHours(1);
        }
        return cur;
    }

    private boolean isWorkingDay(LocalDate date, boolean skipWeekend, Set<LocalDate> holidays) {
        if (skipWeekend && WEEKEND.contains(date.getDayOfWeek())) {
            return false;
        }
        return !holidays.contains(date);
    }

    private int parseHours(Object raw) {
        if (raw == null) {
            return 0;
        }
        if (raw instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(raw.toString().trim());
        } catch (NumberFormatException ex) {
            log.warn("[workingHoursDueDate] dueHours không parse được: '{}'", raw);
            return 0;
        }
    }

    private boolean parseSkipWeekend(Object raw) {
        if (raw == null) {
            return true; // mặc định trừ cuối tuần
        }
        if (raw instanceof Boolean bool) {
            return bool;
        }
        return Boolean.parseBoolean(raw.toString().trim());
    }

    private Set<LocalDate> parseHolidays(Object raw) {
        Set<LocalDate> result = new HashSet<>();
        if (raw == null) {
            return result;
        }
        if (raw instanceof Collection<?> collection) {
            for (Object item : collection) {
                addHoliday(result, item);
            }
        } else {
            // chuỗi phân tách dấu phẩy: "2026-06-10,2026-06-11"
            for (String token : raw.toString().split(",")) {
                addHoliday(result, token);
            }
        }
        return result;
    }

    private void addHoliday(Set<LocalDate> target, Object value) {
        if (value == null) {
            return;
        }
        String text = value.toString().trim();
        if (text.isEmpty()) {
            return;
        }
        try {
            target.add(LocalDate.parse(text));
        } catch (RuntimeException ex) {
            log.warn("[workingHoursDueDate] ngày lễ không parse được (mong đợi yyyy-MM-dd): '{}'", text);
        }
    }
}
