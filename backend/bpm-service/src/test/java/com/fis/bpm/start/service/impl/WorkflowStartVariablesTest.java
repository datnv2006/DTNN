package com.fis.bpm.start.service.impl;

import com.fis.core.exception.BadRequestException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.engine.RuntimeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Đọc/đặt biến instance đang chạy — dấu "chân người lập đã ký trước" của fis-approval. Không dùng mock framework (cùng lý
 * do {@code WorkflowStartEndByBusinessKeyTest}): {@link RuntimeService} giả bằng {@link Proxy}.
 */
class WorkflowStartVariablesTest {

    private final Map<String, Map<String, Object>> instances = new HashMap<>();

    private WorkflowStartServiceImpl service() {
        RuntimeService runtime = (RuntimeService) Proxy.newProxyInstance(RuntimeService.class.getClassLoader(),
                new Class<?>[]{RuntimeService.class}, (p, m, a) -> {
                    Map<String, Object> vars = instances.get((String) a[0]);
                    if (vars == null) {
                        throw new FlowableObjectNotFoundException("no instance " + a[0]);
                    }
                    return switch (m.getName()) {
                        case "getVariables" -> new HashMap<>(vars);
                        case "setVariables" -> {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> incoming = (Map<String, Object>) a[1];
                            vars.putAll(incoming);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(m.getName());
                    };
                });
        return new WorkflowStartServiceImpl(runtime);
    }

    @Test
    @DisplayName("Đọc theo tiền tố; instance đã kết thúc → rỗng")
    void readsByPrefix() {
        instances.put("pi-1", new HashMap<>(Map.of("docTypeCode", "BBKTDK", "presigned_tdk", "tdk.a")));

        assertThat(service().variables("pi-1", "presigned_")).containsExactly(Map.entry("presigned_tdk", "tdk.a"));
        assertThat(service().variables("pi-1", null)).hasSize(2);
        assertThat(service().variables("pi-ended", "presigned_")).isEmpty();
    }

    @Test
    @DisplayName("Đặt biến lên instance đang chạy; instance đã kết thúc / thiếu tham số → 400")
    void setsVariables() {
        instances.put("pi-1", new HashMap<>());
        WorkflowStartServiceImpl service = service();
        Map<String, Object> xy = Map.of("x", "y");
        Map<String, Object> empty = Map.of();

        service.setVariables("pi-1", Map.of("presigned_tdk", "tdk.a"));

        assertThat(instances.get("pi-1")).containsEntry("presigned_tdk", "tdk.a");
        assertThatThrownBy(() -> service.setVariables("pi-ended", xy)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.setVariables(" ", xy)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.setVariables("pi-1", empty)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.variables("", null)).isInstanceOf(BadRequestException.class);
    }
}
