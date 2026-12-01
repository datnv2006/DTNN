package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.model.WfDefinition;
import com.fis.bpm.read.model.WfNode;
import com.fis.core.exception.BadRequestException;
import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.UserTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Đối chiếu cây bước dựng từ BPMN với cấu hình khai cứng đang chạy ở FE
 * ({@code front-end/apps/business/src/services/workflow-config/flows/lt-dau-thau.ts}).
 *
 * <p><b>Đây là test quan trọng nhất của pha 02.</b> Cả kế hoạch chuyển sang Flowable dựa trên giả
 * thiết "BPMN biểu đạt được đúng cây bước hiện có". Test này chứng minh giả thiết đó trên luồng
 * duy nhất đã dựng đủ màn; sai ở đây thì phải sửa thiết kế, không phải sửa test.
 *
 * <p>Chạy hoàn toàn ngoài engine — {@link BpmnXMLConverter} đọc thẳng file XML, không cần DB,
 * không cần Spring context.
 *
 * @author system
 * @since 2026-08-21
 */
class FlowDefinitionAssemblerTest {

    private static final String FIXTURE = "/flows/lt-dau-thau.bpmn20.xml";

    @Test
    void businessTreeConditionsRemainSeparateFromApprovalApplicability() throws Exception {
        String xml = """
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="test">
                  <process id="test"><startEvent id="start"/>
                    <subProcess id="branch"><extensionElements><flowable:properties>
                      <flowable:property name="treeWhen" value="HAS_RESULT='true'"/>
                      <flowable:property name="finishWhen" value="CAN_FINISH='true'"/>
                      <flowable:property name="appliesWhen" value="INSPECTION_KIND=0"/>
                    </flowable:properties></extensionElements><startEvent id="childStart"/>
                    <endEvent id="childEnd"/><sequenceFlow id="childFlow" sourceRef="childStart" targetRef="childEnd"/>
                    </subProcess><endEvent id="end"/>
                    <sequenceFlow id="f1" sourceRef="start" targetRef="branch"/>
                    <sequenceFlow id="f2" sourceRef="branch" targetRef="end"/>
                  </process>
                </definitions>
                """;
        XMLStreamReader reader = XMLInputFactory.newInstance().createXMLStreamReader(new java.io.StringReader(xml));
        var model = new BpmnXMLConverter().convertToBpmnModel(reader);
        var branch = FlowDefinitionAssembler.assemble(null, model.getMainProcess()).getRootNodes().getFirst();
        assertThat(branch.getTreeWhen()).isEqualTo("HAS_RESULT='true'");
        assertThat(branch.getFinishWhen()).isEqualTo("CAN_FINISH='true'");
        assertThat(branch.getAppliesWhen()).isEqualTo("INSPECTION_KIND=0");
    }

    /** Node "Nhập hàng vào kho" (NHVK): subProcess không userTask ⇒ nhóm không có chuỗi ký, nhóm có userTask thì có. */
    @Test
    void subProcessWithoutUserTaskIsMarkedAsNoSignChain() throws Exception {
        String xml = """
                <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                  xmlns:flowable="http://flowable.org/bpmn" targetNamespace="test">
                  <process id="test"><startEvent id="start"/>
                    <subProcess id="pnk"><extensionElements><flowable:properties>
                      <flowable:property name="docType" value="PNK"/>
                    </flowable:properties></extensionElements><startEvent id="pStart"/>
                      <userTask id="pLap" name="Người lập"/><endEvent id="pEnd"/>
                      <sequenceFlow id="p1" sourceRef="pStart" targetRef="pLap"/>
                      <sequenceFlow id="p2" sourceRef="pLap" targetRef="pEnd"/>
                    </subProcess>
                    <subProcess id="nhvk" name="Nhập hàng vào kho"><extensionElements><flowable:properties>
                      <flowable:property name="docType" value="NHVK"/>
                    </flowable:properties></extensionElements><startEvent id="nStart"/><endEvent id="nEnd"/>
                      <sequenceFlow id="n1" sourceRef="nStart" targetRef="nEnd"/>
                    </subProcess><endEvent id="end"/>
                    <sequenceFlow id="f1" sourceRef="start" targetRef="pnk"/>
                    <sequenceFlow id="f2" sourceRef="pnk" targetRef="nhvk"/>
                    <sequenceFlow id="f3" sourceRef="nhvk" targetRef="end"/>
                  </process>
                </definitions>
                """;
        XMLStreamReader reader = XMLInputFactory.newInstance().createXMLStreamReader(new java.io.StringReader(xml));
        var model = new BpmnXMLConverter().convertToBpmnModel(reader);
        List<WfNode> roots = FlowDefinitionAssembler.assemble(null, model.getMainProcess()).getRootNodes();

        assertThat(roots).extracting(WfNode::getStepKey).containsExactly("pnk", "nhvk");
        assertThat(roots.get(0).isNoSignChain()).isFalse();
        WfNode nhvk = roots.get(1);
        assertThat(nhvk.isNoSignChain()).isTrue();
        assertThat(nhvk.getNodeType()).isEqualTo("GROUP");
        assertThat(nhvk.getDocType()).isEqualTo("NHVK");
        assertThat(nhvk.getChildren()).isEmpty();
    }

    // ─── Kỳ vọng lấy từ flows/lt-dau-thau.ts ─────────────────────────────────────────────────────

    private static final List<String> EXPECTED_ROOT_KEYS = List.of(
            "lap-ke-hoach-nhap-hang",
            "lap-lenh-nhap-kho",
            "quan-ly-chat-luong",
            "quan-ly-nhap-hang",
            "tong-ket-nhap-hang");

    /** 5 chứng từ chất lượng, đúng thứ tự bản React khai trong nhóm. */
    private static final List<String> EXPECTED_QUALITY_CHILDREN = List.of(
            "bbnt-bao-quan-lan-dau",
            "hs-tl-lien-quan",
            "bb-lay-mau",
            "bb-ban-giao-mau",
            "phieu-ktcl");

    /** 2 chứng từ của nhóm lặp theo lần nhập. */
    private static final List<String> EXPECTED_IMPORT_CHILDREN = List.of(
            "lap-bang-ke-can-hang",
            "lap-phieu-nhap-kho");

    @Test
    @DisplayName("Thuộc tính cấp luồng đọc đúng từ flowable:properties trên thẻ process")
    void flowLevelProperties() {
        WfDefinition def = assembleFixture();

        assertThat(def.getFlowId()).isEqualTo("nhap.lt-dau-thau");
        assertThat(def.getFlowName()).isEqualTo("Nhập lương thực, muối - Đấu thầu");
        assertThat(def.getDirection()).isEqualTo("IMPORT");
        assertThat(def.getGoodsType()).isEqualTo("luong-thuc");
        assertThat(def.getMethod()).isEqualTo("dau-thau");
        assertThat(def.getRunnerMode()).isEqualTo("dual");
    }

    @Test
    @DisplayName("Cây gốc có đúng 5 bước, đúng thứ tự luồng — không phải thứ tự khai trong file")
    void rootNodesInFlowOrder() {
        WfDefinition def = assembleFixture();

        assertThat(keysOf(def.getRootNodes())).containsExactlyElementsOf(EXPECTED_ROOT_KEYS);
        // sortOrder đánh từ 1 trong cùng cấp
        assertThat(def.getRootNodes()).extracting(WfNode::getSortOrder).containsExactly(1, 2, 3, 4, 5);
        // node gốc thì parentId phải null
        assertThat(def.getRootNodes()).allSatisfy(n -> assertThat(n.getParentId()).isNull());
    }

    @Test
    @DisplayName("startEvent / endEvent / sequenceFlow KHÔNG thành node")
    void nonStepElementsAreSkipped() {
        WfDefinition def = assembleFixture();

        List<String> all = flatten(def.getRootNodes()).stream().map(WfNode::getStepKey).toList();
        assertThat(all)
                .doesNotContain("start", "end", "qcl-start", "qcl-end", "qlnh-start", "qlnh-end",
                        "tk-start", "tk-end")
                .doesNotContain("f1", "f2", "f3", "f4", "f5", "f6")
                // 5 gốc + 5 chất lượng + 2 nhập hàng + 1 tổng kết = 13, đúng bằng số node bản React khai
                .hasSize(13);
    }

    @Test
    @DisplayName("Nhóm chất lượng: 5 con đúng thứ tự, nodeType SUB, parentId trỏ về nhóm")
    void qualityGroupChildren() {
        WfDefinition def = assembleFixture();
        WfNode group = findByKey(def.getRootNodes(), "quan-ly-chat-luong");

        assertThat(group.getNodeType()).isEqualTo("GROUP");
        assertThat(group.getScreenType()).isEqualTo("NONE");
        assertThat(group.getScreenRef()).isNull();
        assertThat(keysOf(group.getChildren())).containsExactlyElementsOf(EXPECTED_QUALITY_CHILDREN);
        assertThat(group.getChildren())
                .allSatisfy(n -> {
                    assertThat(n.getNodeType()).isEqualTo("SUB");
                    assertThat(n.getParentId()).isEqualTo(group.getWfStepId());
                });
    }

    @Test
    @DisplayName("Nhóm lặp: multi-instance vẫn ra GROUP, tín hiệu lặp là repeatSource")
    void repeatGroupStaysGroup() {
        WfDefinition def = assembleFixture();
        WfNode group = findByKey(def.getRootNodes(), "quan-ly-nhap-hang");

        // KHÔNG phải REPEAT: node "Nhập hàng lần N" do runner nhân bản, không do BE sinh.
        assertThat(group.getNodeType()).isEqualTo("GROUP");
        assertThat(group.getRepeatSource()).isEqualTo("soLanNhap");
        assertThat(keysOf(group.getChildren())).containsExactlyElementsOf(EXPECTED_IMPORT_CHILDREN);
    }

    @Test
    @DisplayName("Mỗi bước mang đủ docTable/docType/screenRef/codeField/subTabId như bản React")
    void stepMetadataMatchesReactConfig() {
        WfDefinition def = assembleFixture();
        List<WfNode> all = flatten(def.getRootNodes());

        assertStep(all, "lap-ke-hoach-nhap-hang", "PLAN", null,
                "import-plan", "soKeHoach", null);
        assertStep(all, "lap-lenh-nhap-kho", "STOCK_ORDER", null,
                "stock-order", "soLenh", null);
        assertStep(all, "bbnt-bao-quan-lan-dau", "BUSINESS_MINUTES", "WAREHOUSE_ACCEPTANCE",
                "warehouse-acceptance-minutes", "soBBNT", "bbnt");
        assertStep(all, "hs-tl-lien-quan", "BUSINESS_MINUTES", "DOSSIER_HANDOVER",
                "dossier-handover-minutes", null, "ho-so");
        assertStep(all, "bb-lay-mau", "BUSINESS_MINUTES", "SAMPLING",
                "sampling-minutes", null, "bb-lay-mau");
        assertStep(all, "bb-ban-giao-mau", "BUSINESS_MINUTES", "SAMPLE_HANDOVER",
                "sample-handover-minutes", null, "bb-ban-giao-mau");
        assertStep(all, "phieu-ktcl", "QUALITY_INSPECTION", "INSPECTION",
                "quality-inspection", null, "phieu-ktcl");
        assertStep(all, "lap-bang-ke-can-hang", "TALLY_SHEET", "WEIGH",
                "tally-weigh", "soBangKe", "bang-ke");
        assertStep(all, "lap-phieu-nhap-kho", "STOCK_VOUCHER", null,
                "stock-voucher", "soPhieuNK", "phieu");
        assertStep(all, "lap-bien-ban-nhap-day-kho", "BUSINESS_MINUTES", "FULL_STORAGE",
                "full-storage-minutes", "soBBNhapDay", "bien-ban-day-kho");
    }

    @Test
    @DisplayName("Mọi bước có màn đều khai columnSet, và mã đó phải có trong seed WF_COLUMN_SET")
    void everyScreenStepDeclaresAKnownColumnSet() {
        // 8 mã seed ở category-service/src/main/resources/db/wf-column-set-seed.sql.
        // Khai lệch mã ở BPMN thì runner tra danh mục không thấy -> danh sách rơi về cột mặc định,
        // KHÔNG lỗi gì cả. Chốt danh sách ở đây để lệch lộ ra lúc test.
        Set<String> seeded = Set.of(
                "plan-import", "stock-order-import", "minutes-warehouse-acceptance",
                "tally-weigh-import", "stock-voucher-import", "minutes-full-storage",
                "quality-default", "doc-default");

        List<WfNode> withScreen = flatten(assembleFixture().getRootNodes()).stream()
                .filter(n -> "COMPONENT".equals(n.getScreenType()))
                .toList();

        assertThat(withScreen).hasSize(10).allSatisfy(n -> {
            assertThat(n.getColumnSet()).as("%s thiếu columnSet", n.getStepKey()).isNotBlank();
            assertThat(seeded).as("%s khai columnSet lạ: %s", n.getStepKey(), n.getColumnSet())
                    .contains(n.getColumnSet());
        });
    }

    @Test
    @DisplayName("wfStepId duy nhất và < 100 — runner nhân wfStepId*100+lanThu")
    void stepIdsUniqueAndUnderLimit() {
        WfDefinition def = assembleFixture();
        List<Integer> ids = flatten(def.getRootNodes()).stream().map(WfNode::getWfStepId).toList();

        assertThat(ids).doesNotHaveDuplicates().allSatisfy(id -> assertThat(id).isBetween(1, 99));
    }

    @Test
    @DisplayName("Quy trình quá 99 bước bị chặn ngay, không để đụng khoá âm thầm lúc chạy")
    void tooManyStepsIsRejected() {
        Process process = new Process();
        process.setId("qua-nhieu-buoc");
        StartEvent start = new StartEvent();
        start.setId("s");
        process.addFlowElement(start);

        String prev = "s";
        for (int i = 1; i <= 100; i++) {
            UserTask task = new UserTask();
            task.setId("t" + i);
            task.setName("Bước " + i);
            process.addFlowElement(task);
            process.addFlowElement(flow("f" + i, prev, task.getId()));
            prev = task.getId();
        }
        EndEvent end = new EndEvent();
        end.setId("e");
        process.addFlowElement(end);
        process.addFlowElement(flow("fend", prev, "e"));

        assertThatThrownBy(() -> FlowDefinitionAssembler.assemble(null, process))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("quá 99 bước");
    }

    @Test
    @DisplayName("Bước không nối từ startEvent vẫn xuất hiện — thiếu bước im lặng nguy hiểm hơn thừa")
    void orphanTaskStillAppears() {
        Process process = new Process();
        process.setId("co-buoc-mo-coi");
        StartEvent start = new StartEvent();
        start.setId("s");
        process.addFlowElement(start);

        UserTask connected = new UserTask();
        connected.setId("noi-day-du");
        process.addFlowElement(connected);
        process.addFlowElement(flow("f1", "s", "noi-day-du"));

        UserTask orphan = new UserTask();
        orphan.setId("mo-coi");
        process.addFlowElement(orphan);

        WfDefinition def = FlowDefinitionAssembler.assemble(null, process);
        assertThat(keysOf(def.getRootNodes())).containsExactly("noi-day-du", "mo-coi");
    }

    // ─── Tiện ích ────────────────────────────────────────────────────────────────────────────────

    private static WfDefinition assembleFixture() {
        return FlowDefinitionAssembler.assemble(null, readProcess());
    }

    private static Process readProcess() {
        try (InputStream in = FlowDefinitionAssemblerTest.class.getResourceAsStream(FIXTURE)) {
            assertThat(in).as("thiếu fixture %s", FIXTURE).isNotNull();
            XMLStreamReader reader = XMLInputFactory.newInstance()
                    .createXMLStreamReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            BpmnModel model = new BpmnXMLConverter().convertToBpmnModel(reader);
            return model.getMainProcess();
        } catch (Exception ex) {
            throw new IllegalStateException("Không đọc được fixture " + FIXTURE, ex);
        }
    }

    private static SequenceFlow flow(String id, String from, String to) {
        SequenceFlow f = new SequenceFlow(from, to);
        f.setId(id);
        return f;
    }

    private static List<String> keysOf(List<WfNode> nodes) {
        return nodes.stream().map(WfNode::getStepKey).toList();
    }

    private static List<WfNode> flatten(List<WfNode> nodes) {
        return nodes.stream()
                .flatMap(n -> java.util.stream.Stream.concat(java.util.stream.Stream.of(n),
                        flatten(n.getChildren()).stream()))
                .toList();
    }

    private static WfNode findByKey(List<WfNode> nodes, String key) {
        return flatten(nodes).stream()
                .filter(n -> key.equals(n.getStepKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("không thấy node " + key));
    }

    private static void assertStep(List<WfNode> all, String key, String docTable, String docType,
                                   String screenRef, String codeField, String subTabId) {
        WfNode node = all.stream()
                .filter(n -> key.equals(n.getStepKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("không thấy bước " + key));

        assertThat(node.getDocTable()).as("%s.docTable", key).isEqualTo(docTable);
        assertThat(node.getDocType()).as("%s.docType", key).isEqualTo(docType);
        assertThat(node.getScreenRef()).as("%s.screenRef", key).isEqualTo(screenRef);
        assertThat(node.getCodeField()).as("%s.codeField", key).isEqualTo(codeField);
        assertThat(node.getSubTabId()).as("%s.subTabId", key).isEqualTo(subTabId);
        assertThat(node.getScreenType()).as("%s.screenType", key).isEqualTo("COMPONENT");
    }
}
