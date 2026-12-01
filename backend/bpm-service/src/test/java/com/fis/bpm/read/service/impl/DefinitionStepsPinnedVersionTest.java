package com.fis.bpm.read.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.bpm.read.model.ApprovalStepDef;
import com.fis.bpm.read.model.ApprovalStepDef.WarehouseSignRole;
import com.fis.bpm.read.service.BpmnXmlCache;
import java.io.StringReader;
import java.util.List;
import javax.xml.stream.XMLInputFactory;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.junit.jupiter.api.Test;

/**
 * Giả lập deploy lại: v1 kho 12 → X, v2 kho 12 → Y. Instance đang chạy ghim v1 ⇒ vẫn X; chưa có instance (hồ sơ nộp mới)
 * ⇒ latest = Y. Flowable được mock ở mức truy vấn; BPMN dựng từ XML thật nên đi qua đúng {@code buildStepDefs}.
 */
class DefinitionStepsPinnedVersionTest {

    private static final String KEY = "test";
    private final RepositoryService repo = mock(RepositoryService.class);
    private final RuntimeService runtime = mock(RuntimeService.class);
    private final ProcessInstanceQuery instanceQuery = mock(ProcessInstanceQuery.class, RETURNS_SELF);
    private final WorkflowReadFacadeServiceImpl service = new WorkflowReadFacadeServiceImpl(
            repo, runtime, mock(HistoryService.class), mock(BpmnXmlCache.class));

    DefinitionStepsPinnedVersionTest() throws Exception {
        ProcessDefinitionQuery defQuery = mock(ProcessDefinitionQuery.class, RETURNS_SELF);
        ProcessDefinition latest = mock(ProcessDefinition.class);
        when(latest.getId()).thenReturn("test:2:id");
        when(defQuery.singleResult()).thenReturn(latest);
        when(repo.createProcessDefinitionQuery()).thenReturn(defQuery);
        when(repo.getBpmnModel("test:1:id")).thenReturn(model("X"));
        when(repo.getBpmnModel("test:2:id")).thenReturn(model("Y"));
        when(runtime.createProcessInstanceQuery()).thenReturn(instanceQuery);
    }

    private static BpmnModel model(String roleForWarehouse12) throws Exception {
        String xml = """
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="t">
                  <process id="test"><startEvent id="start"/>
                    <userTask id="a"><extensionElements><flowable:properties>
                      <flowable:property name="signRole" value="DIRECTOR"/>
                      <flowable:property name="signRoleByWarehouse"
                        value='[{"warehouseId":12,"signRole":"%s","scopeLevel":"BRANCH"}]'/>
                    </flowable:properties></extensionElements></userTask>
                    <endEvent id="end"/>
                    <sequenceFlow id="f1" sourceRef="start" targetRef="a"/>
                    <sequenceFlow id="f2" sourceRef="a" targetRef="end"/>
                  </process>
                </definitions>
                """.formatted(roleForWarehouse12);
        return new BpmnXMLConverter().convertToBpmnModel(
                XMLInputFactory.newInstance().createXMLStreamReader(new StringReader(xml)));
    }

    private static String roleOfWarehouse12(List<ApprovalStepDef> steps) {
        WarehouseSignRole row = steps.get(0).getSignRoleByWarehouse().get(0);
        assertThat(row.warehouseId()).isEqualTo(12L);
        return row.signRole();
    }

    private void runningInstanceOn(String definitionId) {
        ProcessInstance pi = mock(ProcessInstance.class);
        when(pi.getProcessDefinitionId()).thenReturn(definitionId);
        when(instanceQuery.list()).thenReturn(List.of(pi));
    }

    @Test
    void instanceDangChayTrenV1_docBuocTheoV1_duLatestLaV2() {
        runningInstanceOn("test:1:id");
        assertThat(roleOfWarehouse12(service.definitionSteps(KEY, "DOC_HEADER:1"))).isEqualTo("X");
    }

    @Test
    void chuaCoInstance_hoacKhongTruyenBusinessKey_docLatest() {
        when(instanceQuery.list()).thenReturn(List.of());
        assertThat(roleOfWarehouse12(service.definitionSteps(KEY, "DOC_HEADER:2"))).isEqualTo("Y");
        assertThat(roleOfWarehouse12(service.definitionSteps(KEY, null))).isEqualTo("Y");
        assertThat(roleOfWarehouse12(service.definitionSteps(KEY))).isEqualTo("Y");
    }

    @Test
    void goiLaiCungDefinition_khongDungLaiBpmnModel() {
        runningInstanceOn("test:1:id");
        service.definitionSteps(KEY, "DOC_HEADER:1");
        service.definitionSteps(KEY, "DOC_HEADER:1");
        verify(repo, times(1)).getBpmnModel("test:1:id");
        verify(repo, never()).getBpmnModel("test:2:id");
    }
}
