package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.model.ApprovalStepDef;
import com.fis.bpm.read.model.ApprovalStepDef.WarehouseSignRole;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.junit.jupiter.api.Test;

import javax.xml.stream.XMLInputFactory;
import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** definition-steps đọc đúng thuộc tính signRoleByWarehouse từ BPMN XML thật (giá trị JSON đặt trong dấu nháy đơn). */
class StepDefsSignRoleByWarehouseTest {

    private static List<ApprovalStepDef> steps(String propsOfSecondTask) throws Exception {
        String xml = """
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="test">
                  <process id="test"><startEvent id="start"/>
                    <userTask id="a"><extensionElements><flowable:properties>
                      <flowable:property name="signRole" value="DIRECTOR"/>
                      <flowable:property name="scopeLevel" value="BRANCH"/>
                    </flowable:properties></extensionElements></userTask>
                    <userTask id="b"><extensionElements><flowable:properties>
                      <flowable:property name="signRole" value="DIRECTOR"/>
                      %s
                    </flowable:properties></extensionElements></userTask>
                    <endEvent id="end"/>
                    <sequenceFlow id="f1" sourceRef="start" targetRef="a"/>
                    <sequenceFlow id="f2" sourceRef="a" targetRef="b"/>
                    <sequenceFlow id="f3" sourceRef="b" targetRef="end"/>
                  </process>
                </definitions>
                """.formatted(propsOfSecondTask);
        var reader = XMLInputFactory.newInstance().createXMLStreamReader(new StringReader(xml));
        var model = new BpmnXMLConverter().convertToBpmnModel(reader);
        return WorkflowReadFacadeServiceImpl.buildStepDefs(model.getMainProcess());
    }

    @Test
    void readsRowsFromBpmnAndKeepsDefaultRole() throws Exception {
        var steps = steps("<flowable:property name=\"signRoleByWarehouse\" "
                + "value='[{\"warehouseId\":12,\"signRole\":\"DEPUTY\",\"scopeLevel\":\"BRANCH\"}]'/>");
        assertThat(steps.get(0).getSignRoleByWarehouse()).isEmpty();
        assertThat(steps.get(1).getSignRole()).isEqualTo("DIRECTOR");
        assertThat(steps.get(1).getSignRoleByWarehouse())
                .containsExactly(new WarehouseSignRole(12L, "DEPUTY", "BRANCH"));
    }

    @Test
    void malformedJsonDoesNotBreakTheWholeProcess() throws Exception {
        var steps = steps("<flowable:property name=\"signRoleByWarehouse\" value='[{oops'/>");
        assertThat(steps).hasSize(2);
        assertThat(steps.get(1).getSignRoleByWarehouse()).isEmpty();
        assertThat(steps.get(1).getSignRole()).isEqualTo("DIRECTOR");
    }
}
