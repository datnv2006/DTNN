package com.fis.bpm.start.service.impl;

import com.fis.bpm.start.model.EndResult;
import com.fis.core.exception.BadRequestException;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kết thúc instance theo businessKey — dùng khi chứng từ được duyệt NGOÀI hệ thống, để task của
 * vòng duyệt trong hệ thống trước đó (vd bị Từ chối mà BPMN quay về người lập) không treo trong
 * hộp việc, và lịch sử Flowable vẫn có dấu vết.
 *
 * <p><b>Không dùng mock framework</b> — cùng lý do với {@code WorkflowDeployKeyGuardTest}
 * (Mockito inline không attach được agent trên máy DEV). {@link RuntimeService} giả bằng
 * {@link Proxy}: chỉ trả lời đúng các method mà luật này gọi, method khác ném lỗi để lộ ngay nếu
 * code gọi thêm thứ chưa được tính tới.
 *
 * @author system
 * @since 2026-10-01
 */
class WorkflowStartEndByBusinessKeyTest {

    private static final String BIZ = "DOC_HEADER:42";
    private static final String REASON = "EXTERNAL_APPROVED|12/QĐ-CDTNN";

    /** Engine giả: danh sách instance đang chạy + ghi lại mọi lần start/delete. */
    private static final class FakeEngine {
        final List<String> running = new ArrayList<>();
        final List<String> deleted = new ArrayList<>();
        final List<String> deleteReasons = new ArrayList<>();
        final List<String> startedKeys = new ArrayList<>();
        String failDeleteId;
        String alreadyEndedId;
        boolean excludedSubprocesses;

        RuntimeService runtimeService() {
            return proxy(RuntimeService.class, (name, args) -> switch (name) {
                case "createProcessInstanceQuery" -> query();
                case "startProcessInstanceByKey" -> {
                    startedKeys.add((String) args[0]);
                    yield instance("new-1", (String) args[1]);
                }
                case "deleteProcessInstance" -> {
                    if (args[0].equals(failDeleteId)) {
                        throw new FlowableException("boom");
                    }
                    if (args[0].equals(alreadyEndedId)) {
                        throw new FlowableObjectNotFoundException("no instance " + args[0]);
                    }
                    deleted.add((String) args[0]);
                    deleteReasons.add((String) args[1]);
                    yield null;
                }
                default -> throw new UnsupportedOperationException(name);
            });
        }

        private ProcessInstanceQuery query() {
            return proxy(ProcessInstanceQuery.class, (name, args) -> switch (name) {
                case "processInstanceBusinessKey" -> {
                    assertThat(args[0]).isEqualTo(BIZ);
                    yield query();
                }
                case "excludeSubprocesses" -> {
                    excludedSubprocesses = (Boolean) args[0];
                    yield query();
                }
                case "list" -> running.stream().map(id -> instance(id, BIZ)).toList();
                default -> throw new UnsupportedOperationException(name);
            });
        }
    }

    private static ProcessInstance instance(String id, String businessKey) {
        return proxy(ProcessInstance.class, (name, args) -> switch (name) {
            case "getId" -> id;
            case "getBusinessKey" -> businessKey;
            case "getProcessDefinitionId" -> "def:1";
            default -> throw new UnsupportedOperationException(name);
        });
    }

    @FunctionalInterface
    private interface Handler {
        Object handle(String method, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            if (m.getDeclaringClass() == Object.class) {
                return m.getName().equals("toString") ? type.getSimpleName() : m.invoke(handler, a);
            }
            return handler.handle(m.getName(), a);
        });
    }

    @Test
    @DisplayName("Còn instance đang chạy (vòng trong hệ thống) → xoá hết, KHÔNG start thêm")
    void endsRunningInstances() {
        FakeEngine engine = new FakeEngine();
        engine.running.addAll(List.of("pi-1", "pi-2"));

        EndResult result = new WorkflowStartServiceImpl(engine.runtimeService())
                .endByBusinessKey(BIZ, REASON, "nhap.lenh-nhap-kho", Map.of());

        assertThat(result.getProcessInstanceIds()).containsExactly("pi-1", "pi-2");
        assertThat(result.isStartedForRecord()).isFalse();
        assertThat(engine.deleted).containsExactly("pi-1", "pi-2");
        assertThat(engine.deleteReasons).containsOnly(REASON);
        assertThat(engine.startedKeys).isEmpty();
        assertThat(engine.excludedSubprocesses).as("chỉ xoá instance gốc, con đi theo cha").isTrue();
    }

    @Test
    @DisplayName("Instance đã tự kết thúc giữa chừng (not found) → bỏ qua, không lỗi")
    void toleratesAlreadyEnded() {
        FakeEngine engine = new FakeEngine();
        engine.alreadyEndedId = "new-1";

        EndResult result = new WorkflowStartServiceImpl(engine.runtimeService())
                .endByBusinessKey(BIZ, REASON, "nhap.khong-co-buoc-cho", null);

        assertThat(result.getProcessInstanceIds()).containsExactly("new-1");
        assertThat(result.isStartedForRecord()).isTrue();
    }

    @Test
    @DisplayName("reason dài quá cột DELETE_REASON_ (2000) → 400 trước khi chạm engine")
    void rejectsTooLongReason() {
        FakeEngine engine = new FakeEngine();
        engine.running.add("pi-1");

        WorkflowStartServiceImpl service = new WorkflowStartServiceImpl(engine.runtimeService());
        String tooLongReason = "x".repeat(2001);
        assertThatThrownBy(() -> service.endByBusinessKey(BIZ, tooLongReason, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThat(engine.deleted).isEmpty();
    }

    @Test
    @DisplayName("Chưa có instance + có processKey → start rồi kết thúc ngay để lịch sử ghi nhận")
    void startsThenEndsWhenNoneRunning() {
        FakeEngine engine = new FakeEngine();

        EndResult result = new WorkflowStartServiceImpl(engine.runtimeService())
                .endByBusinessKey(BIZ, REASON, "nhap.lenh-nhap-kho", Map.of("docHeaderId", 42L));

        assertThat(engine.startedKeys).containsExactly("nhap.lenh-nhap-kho");
        assertThat(engine.deleted).containsExactly("new-1");
        assertThat(result.getProcessInstanceIds()).containsExactly("new-1");
        assertThat(result.isStartedForRecord()).isTrue();
    }

    @Test
    @DisplayName("Chưa có instance + không processKey → không làm gì, không lỗi")
    void noopWhenNoneRunningAndNoProcessKey() {
        FakeEngine engine = new FakeEngine();

        EndResult result = new WorkflowStartServiceImpl(engine.runtimeService())
                .endByBusinessKey(BIZ, REASON, null, null);

        assertThat(result.getProcessInstanceIds()).isEmpty();
        assertThat(result.isStartedForRecord()).isFalse();
        assertThat(engine.startedKeys).isEmpty();
        assertThat(engine.deleted).isEmpty();
    }

    @Test
    @DisplayName("Thiếu businessKey / reason → 400, không phải NPE")
    void rejectsMissingParams() {
        WorkflowStartServiceImpl service = new WorkflowStartServiceImpl(new FakeEngine().runtimeService());

        assertThatThrownBy(() -> service.endByBusinessKey(null, REASON, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.endByBusinessKey(" ", REASON, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.endByBusinessKey(BIZ, null, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.endByBusinessKey(BIZ, "", null, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Engine từ chối xoá → BadRequest (để transaction rollback cả phần start)")
    void mapsEngineFailure() {
        FakeEngine engine = new FakeEngine();
        engine.running.add("pi-1");
        engine.failDeleteId = "pi-1";

        WorkflowStartServiceImpl service = new WorkflowStartServiceImpl(engine.runtimeService());
        assertThatThrownBy(() -> service.endByBusinessKey(BIZ, REASON, null, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("boom");
    }
}
