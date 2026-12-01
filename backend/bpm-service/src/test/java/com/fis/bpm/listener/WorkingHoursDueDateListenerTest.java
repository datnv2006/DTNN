package com.fis.bpm.listener;

import org.flowable.task.service.delegate.DelegateTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hạn xử lý theo giờ làm việc. {@link DelegateTask} giả bằng {@link Proxy} (không dùng Mockito —
 * cùng lý do với {@code WorkflowStartEndByBusinessKeyTest}).
 */
class WorkingHoursDueDateListenerTest {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    /** Thứ Sáu 2026-06-05 20:00. */
    private static final LocalDateTime FRIDAY_EVENING = LocalDateTime.of(2026, 6, 5, 20, 0);

    private final WorkingHoursDueDateListener listener = new WorkingHoursDueDateListener();

    private static final class FakeTask {
        final Map<String, Object> vars = new HashMap<>();
        Date createTime;
        Date dueDate;

        DelegateTask proxy() {
            return (DelegateTask) Proxy.newProxyInstance(
                    DelegateTask.class.getClassLoader(), new Class<?>[]{DelegateTask.class},
                    (p, method, args) -> switch (method.getName()) {
                        case "getVariable" -> vars.get((String) args[0]);
                        case "getCreateTime" -> createTime;
                        case "setDueDate" -> {
                            dueDate = (Date) args[0];
                            yield null;
                        }
                        case "getId" -> "task-1";
                        case "getTaskDefinitionKey" -> "step-1";
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    private static Date at(LocalDateTime time) {
        return Date.from(time.atZone(ZONE).toInstant());
    }

    @Test
    @DisplayName("skipWeekend mặc định bật -> nhảy qua trọn Thứ Bảy/Chủ nhật")
    void skipsWeekendByDefault() {
        FakeTask task = new FakeTask();
        task.createTime = at(FRIDAY_EVENING);
        task.vars.put(WorkingHoursDueDateListener.VAR_DUE_HOURS, 6);

        listener.notify(task.proxy());

        // 4 giờ còn lại của thứ Sáu (20,21,22,23) + 2 giờ đầu thứ Hai (00,01) -> 02:00 thứ Hai.
        assertThat(task.dueDate).isEqualTo(at(LocalDateTime.of(2026, 6, 8, 2, 0)));
    }

    @Test
    @DisplayName("skipWeekend=false -> giờ cuối tuần vẫn được tính")
    void weekendCountsWhenSkipDisabled() {
        FakeTask task = new FakeTask();
        task.createTime = at(FRIDAY_EVENING);
        task.vars.put(WorkingHoursDueDateListener.VAR_DUE_HOURS, "6");
        task.vars.put(WorkingHoursDueDateListener.VAR_SKIP_WEEKEND, false);

        listener.notify(task.proxy());

        assertThat(task.dueDate).isEqualTo(at(FRIDAY_EVENING.plusHours(6)));
    }

    @Test
    @DisplayName("Ngày lễ bị bỏ qua trọn vẹn như cuối tuần")
    void skipsHolidays() {
        FakeTask task = new FakeTask();
        task.createTime = at(FRIDAY_EVENING);
        task.vars.put(WorkingHoursDueDateListener.VAR_DUE_HOURS, 6);
        task.vars.put(WorkingHoursDueDateListener.VAR_HOLIDAYS, "2026-06-08");

        listener.notify(task.proxy());

        // Thứ Hai là ngày lễ -> 2 giờ còn lại rơi vào 00:00, 01:00 thứ Ba.
        assertThat(task.dueDate).isEqualTo(at(LocalDateTime.of(2026, 6, 9, 2, 0)));
    }

    @Test
    @DisplayName("dueHours thiếu hoặc <= 0 -> không đặt dueDate")
    void noDueDateWhenHoursInvalid() {
        FakeTask missing = new FakeTask();
        listener.notify(missing.proxy());
        FakeTask zero = new FakeTask();
        zero.vars.put(WorkingHoursDueDateListener.VAR_DUE_HOURS, 0);
        listener.notify(zero.proxy());

        assertThat(missing.dueDate).isNull();
        assertThat(zero.dueDate).isNull();
    }
}
