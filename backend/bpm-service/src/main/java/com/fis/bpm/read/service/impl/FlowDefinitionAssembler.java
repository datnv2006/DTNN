package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.model.WfDefinition;
import com.fis.bpm.read.model.WfNode;
import com.fis.core.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.FlowElementsContainer;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.lang.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * Dựng {@link WfDefinition} (cây bước nghiệp vụ) từ một {@link Process} đã deploy.
 *
 * <p><b>Thay cho cấu hình khai cứng ở FE.</b> Trước đây cây bước nằm trong
 * {@code services/workflow-config/flows/*.ts} + 3 hằng số rải rác
 * ({@code SUB_KEYS}, {@code TOP_LEVEL_STEP_KEYS}, {@code BY_STEP}); thêm một bước là phải sửa
 * code rồi build lại FE. Nay cấu trúc nằm trong BPMN, sửa trên màn Thiết kế quy trình rồi deploy.
 *
 * <h2>Ánh xạ BPMN → node</h2>
 * <table>
 *   <tr><th>Phần tử BPMN</th><th>{@code nodeType}</th></tr>
 *   <tr><td>{@code userTask} ở tầng gốc</td><td>{@code STEP}</td></tr>
 *   <tr><td>{@code userTask} trong {@code subProcess}</td><td>{@code SUB}</td></tr>
 *   <tr><td>{@code subProcess} (kể cả multi-instance)</td><td>{@code GROUP}</td></tr>
 *   <tr><td>{@code userTask} có property {@code placeholder=true}</td><td>{@code PLACEHOLDER}</td></tr>
 * </table>
 *
 * <p>{@code startEvent} / {@code endEvent} / gateway / {@code sequenceFlow} <b>không</b> thành
 * node — chúng chỉ định nghĩa thứ tự, không phải bước người dùng nhìn thấy.
 *
 * <p><b>Không có {@code nodeType=REPEAT} ở đây.</b> Node "Nhập hàng lần N" do runner nhân bản từ
 * một {@code GROUP} có property {@code repeatSource}; số lần lấy từ {@code IMPORT_EXPORT_BATCH}
 * của kế hoạch đang mở, không nằm trong BPMN.
 *
 * @author system
 * @since 2026-08-21
 */
@Slf4j
public final class FlowDefinitionAssembler {

    private FlowDefinitionAssembler() {
    }

    // ─── Tên property khai trên designer ─────────────────────────────────────────────────────────
    // Khớp `STEP_PROP` phía fe-angular (bpmn/step-config.ts). Đổi tên ở đây PHẢI đổi cả bên đó,
    // không thì designer ghi một đằng BE đọc một nẻo mà không bên nào báo lỗi.

    private static final String PROPERTIES_ELEMENT = "properties";
    private static final String PROPERTY_ELEMENT = "property";

    private static final String PROP_SCREEN_REF = "screenRef";
    private static final String PROP_DOC_TABLE = "docTable";
    private static final String PROP_DOC_TYPE = "docType";
    private static final String PROP_CODE_FIELD = "codeField";
    private static final String PROP_TREE_LABEL = "treeLabel";
    private static final String PROP_SUB_TAB_ID = "subTabId";
    private static final String PROP_REPEAT_SOURCE = "repeatSource";
    private static final String PROP_BRANCH_HEAD_OPTIONAL = "branchHeadOptional";
    private static final String PROP_APPLIES_WHEN = "appliesWhen";
    private static final String PROP_ICON = "icon";
    private static final String PROP_COLUMN_SET = "columnSet";
    private static final String PROP_PLACEHOLDER = "placeholder";

    // Property cấp process
    private static final String PROP_DIRECTION = "direction";
    private static final String PROP_GOODS_TYPE = "goodsType";
    private static final String PROP_METHOD = "method";
    private static final String PROP_RUNNER_MODE = "runnerMode";

    private static final String NODE_STEP = "STEP";
    private static final String NODE_GROUP = "GROUP";
    private static final String NODE_SUB = "SUB";
    private static final String NODE_PLACEHOLDER = "PLACEHOLDER";

    private static final String SCREEN_COMPONENT = "COMPONENT";
    private static final String SCREEN_NONE = "NONE";

    private static final String DEFAULT_RUNNER_MODE = "dual";

    /**
     * Trần của {@code wfStepId}. Runner nhân bản node theo lần nhập bằng
     * {@code wfStepId * 100 + lanThu} — id từ 100 trở lên là hai lần nhập khác nhau cho ra cùng
     * một khoá, cây mất node mà không báo gì. Chặn ở đây để lỗi lộ lúc deploy, không phải lúc
     * người dùng mở tiến trình.
     */
    private static final int MAX_STEP_ID = 99;

    /**
     * @param definition definition trong engine (lấy version + id)
     * @param process    {@link Process} tương ứng, đọc từ {@code repositoryService.getBpmnModel(...)}
     * @throws BadRequestException khi quy trình có quá {@value #MAX_STEP_ID} node
     */
    public static WfDefinition assemble(ProcessDefinition definition, Process process) {
        Map<String, String> processProps = readProperties(process.getExtensionElements());

        Counter counter = new Counter();
        List<WfNode> roots = collectNodes(process, null, counter);

        String name = hasText(process.getName()) ? process.getName() : process.getId();
        return WfDefinition.builder()
                .flowId(process.getId())
                .flowName(name)
                .direction(processProps.get(PROP_DIRECTION))
                .goodsType(processProps.get(PROP_GOODS_TYPE))
                .method(processProps.get(PROP_METHOD))
                .runnerMode(orDefault(processProps.get(PROP_RUNNER_MODE), DEFAULT_RUNNER_MODE))
                .version(definition != null ? definition.getVersion() : 0)
                .processDefinitionId(definition != null ? definition.getId() : null)
                .rootNodes(roots)
                .build();
    }

    // ─── Duyệt cây ───────────────────────────────────────────────────────────────────────────────

    /**
     * Duyệt THEO TẦNG và đệ quy vào {@link SubProcess} ĐÚNG VỊ TRÍ của nó trên luồng.
     *
     * <p>Chỉ lấy {@code container.getFlowElements()} — <b>không</b> dùng
     * {@code process.findFlowElementsOfType(...)}: hàm đó đi xuyên cả subprocess nên hàng đợi khởi
     * đầu gồm cả {@code startEvent} bên trong từng subprocess, làm mọi bước trong nhóm bị duyệt
     * ngay từ đầu còn bước tuần tự nằm SAU nhóm bị đẩy xuống cuối. Bản BCA đã trả giá đúng lỗi này
     * (xem {@code WorkflowReadFacadeServiceImpl#collectOrderedUserTasks}) — đừng viết lại thành
     * BFS phẳng.
     */
    private static List<WfNode> collectNodes(FlowElementsContainer container,
                                             @Nullable Integer parentId,
                                             Counter counter) {
        Map<String, List<String>> adjacency = new HashMap<>();
        Map<String, FlowElement> byId = new LinkedHashMap<>();
        List<String> startIds = new ArrayList<>();
        for (FlowElement el : container.getFlowElements()) {
            byId.put(el.getId(), el);
            if (el instanceof SequenceFlow flow) {
                adjacency.computeIfAbsent(flow.getSourceRef(), k -> new ArrayList<>()).add(flow.getTargetRef());
            } else if (el instanceof StartEvent) {
                startIds.add(el.getId());
            }
        }

        List<WfNode> out = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(startIds);
        Set<String> visited = new HashSet<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            if (id == null || !visited.add(id)) {
                continue;
            }
            FlowElement el = byId.get(id);
            appendNode(el, parentId, counter, out);
            for (String next : adjacency.getOrDefault(id, List.of())) {
                if (!visited.contains(next)) {
                    queue.add(next);
                }
            }
        }

        appendUnreachable(container, visited, parentId, counter, out);
        return out;
    }

    /*
     * An toàn: phần tử không nằm trên đường đi từ startEvent (nhánh chưa nối, node mồ côi do
     * người dùng vẽ dở) vẫn phải xuất hiện. Thiếu một bước ở đây là runner không có tab để mở,
     * người dùng tưởng mất chức năng — im lặng hơn nhiều so với việc hiện nó ở cuối cây.
     */
    private static void appendUnreachable(FlowElementsContainer container,
                                          Set<String> visited,
                                          @Nullable Integer parentId,
                                          Counter counter,
                                          List<WfNode> out) {
        for (FlowElement el : container.getFlowElements()) {
            if (!visited.contains(el.getId()) && (el instanceof UserTask || el instanceof SubProcess)) {
                log.warn("[flow-definition] '{}' không nối từ startEvent — vẫn đưa vào cuối cây", el.getId());
                appendNode(el, parentId, counter, out);
            }
        }
    }

    private static void appendNode(@Nullable FlowElement el,
                                   @Nullable Integer parentId,
                                   Counter counter,
                                   List<WfNode> out) {
        if (el instanceof UserTask task) {
            out.add(buildLeaf(task, parentId, counter, out.size() + 1));
        } else if (el instanceof SubProcess sub) {
            out.add(buildGroup(sub, parentId, counter, out.size() + 1));
        }
        // startEvent / endEvent / gateway / sequenceFlow: chỉ định thứ tự, không phải bước.
    }

    private static WfNode buildLeaf(UserTask task, @Nullable Integer parentId, Counter counter, int sortOrder) {
        Map<String, String> props = readProperties(task.getExtensionElements());
        String screenRef = props.get(PROP_SCREEN_REF);
        boolean placeholder = Boolean.parseBoolean(props.get(PROP_PLACEHOLDER));
        String stepNodeType = parentId == null ? NODE_STEP : NODE_SUB;
        String nodeType = placeholder ? NODE_PLACEHOLDER : stepNodeType;

        return WfNode.builder()
                .wfStepId(counter.next(task.getId()))
                .parentId(parentId)
                .stepKey(task.getId())
                .label(hasText(task.getName()) ? task.getName() : task.getId())
                .treeLabel(props.get(PROP_TREE_LABEL))
                .nodeType(nodeType)
                .screenType(hasText(screenRef) ? SCREEN_COMPONENT : SCREEN_NONE)
                .screenRef(screenRef)
                .docTable(props.get(PROP_DOC_TABLE))
                .docType(props.get(PROP_DOC_TYPE))
                .codeField(props.get(PROP_CODE_FIELD))
                .subTabId(props.get(PROP_SUB_TAB_ID))
                .repeatSource(null)
                .appliesWhen(props.get(PROP_APPLIES_WHEN))
                .treeWhen(props.get("treeWhen"))
                .finishWhen(props.get("finishWhen"))
                .icon(props.get(PROP_ICON))
                .columnSet(props.get(PROP_COLUMN_SET))
                .sortOrder(sortOrder)
                .children(new ArrayList<>())
                .build();
    }

    private static WfNode buildGroup(SubProcess sub, @Nullable Integer parentId, Counter counter, int sortOrder) {
        Map<String, String> props = readProperties(sub.getExtensionElements());
        int id = counter.next(sub.getId());

        /*
         * subProcess LUÔN ra nodeType=GROUP, kể cả khi multi-instance.
         *
         * Node REPEAT ("Nhập hàng lần N") KHÔNG do BE sinh — runner tự nhân bản GROUP này theo số
         * lần nhập đọc từ IMPORT_EXPORT_BATCH của kế hoạch đang mở. Giữ đúng ngữ nghĩa bản React
         * (`flows/lt-dau-thau.ts` khai GROUP + repeatSource; `process-tree.ts` mới dựng REPEAT),
         * nếu BE trả sẵn REPEAT thì runner phải xử lý hai đường sinh node khác nhau cho cùng một thứ.
         *
         * Tín hiệu "nhóm này lặp" là property `repeatSource`, KHÔNG phải multi-instance: BE cần biết
         * CÁI GÌ quyết định số lần, mà multi-instance của BPMN không nói được điều đó.
         */
        String repeatSource = props.get(PROP_REPEAT_SOURCE);
        if (sub.getLoopCharacteristics() != null && !hasText(repeatSource)) {
            log.warn("[flow-definition] subProcess '{}' khai multi-instance nhưng thiếu property "
                    + "'{}' — runner sẽ coi là nhóm thường, không lặp", sub.getId(), PROP_REPEAT_SOURCE);
        }

        List<WfNode> children = collectNodes(sub, id, counter);
        return WfNode.builder()
                .wfStepId(id)
                .parentId(parentId)
                .stepKey(sub.getId())
                .label(hasText(sub.getName()) ? sub.getName() : sub.getId())
                .treeLabel(props.get(PROP_TREE_LABEL))
                .nodeType(NODE_GROUP)
                .screenType(SCREEN_NONE)
                .screenRef(null)
                .docTable(props.get(PROP_DOC_TABLE))
                .docType(props.get(PROP_DOC_TYPE))
                .codeField(props.get(PROP_CODE_FIELD))
                .subTabId(props.get(PROP_SUB_TAB_ID))
                .repeatSource(repeatSource)
                .branchHeadOptional(Boolean.parseBoolean(props.get(PROP_BRANCH_HEAD_OPTIONAL)))
                .noSignChain(!hasUserTask(sub))
                .appliesWhen(props.get(PROP_APPLIES_WHEN))
                .treeWhen(props.get("treeWhen"))
                .finishWhen(props.get("finishWhen"))
                .icon(props.get(PROP_ICON))
                .columnSet(props.get(PROP_COLUMN_SET))
                .sortOrder(sortOrder)
                .children(children)
                .build();
    }

    /**
     * subProcess có ít nhất một {@code userTask} (kể cả trong subProcess lồng) — không có thì nhóm không có chuỗi ký,
     * trạng thái node do BE suy ra (vd Nhập hàng vào kho theo serial).
     */
    private static boolean hasUserTask(SubProcess sub) {
        for (FlowElement el : sub.getFlowElements()) {
            if (el instanceof UserTask || (el instanceof SubProcess inner && hasUserTask(inner))) {
                return true;
            }
        }
        return false;
    }

    // ─── Đọc flowable:properties ─────────────────────────────────────────────────────────────────

    /**
     * Đọc {@code <extensionElements><flowable:properties>} thành map {@code name → value}.
     *
     * <p>Khối này chỉ tồn tại được khi {@code flowable-moddle.json} phía designer có khai type
     * {@code Properties}/{@code Property} — thiếu khai thì bpmn-moddle vứt lặng lẽ lúc mở file,
     * chỉ để lại một warning trong console trình duyệt. Đã kiểm Flowable 7.2 giữ nguyên khối lạ
     * này qua deploy.
     */
    private static Map<String, String> readProperties(@Nullable Map<String, List<ExtensionElement>> extensions) {
        Map<String, String> result = new LinkedHashMap<>();
        if (extensions == null) {
            return result;
        }
        for (ExtensionElement holder : extensions.getOrDefault(PROPERTIES_ELEMENT, List.of())) {
            Map<String, List<ExtensionElement>> children = holder.getChildElements();
            if (children == null) {
                continue;
            }
            for (ExtensionElement entry : children.getOrDefault(PROPERTY_ELEMENT, List.of())) {
                // namespace null: `name`/`value` là attribute KHÔNG có prefix trong file BPMN.
                String name = entry.getAttributeValue(null, "name");
                if (hasText(name)) {
                    String value = entry.getAttributeValue(null, "value");
                    result.put(name.trim(), hasText(value) ? value.trim() : null);
                }
            }
        }
        return result;
    }

    // ─── Tiện ích ────────────────────────────────────────────────────────────────────────────────

    /** Bộ đếm sinh {@code wfStepId} chạy dần theo thứ tự duyệt, chặn trần {@value #MAX_STEP_ID}. */
    private static final class Counter {
        private int value;

        int next(String elementId) {
            if (++value > MAX_STEP_ID) {
                throw new BadRequestException(
                        "Quy trình có quá " + MAX_STEP_ID + " bước (chạm ở '" + elementId + "'). "
                                + "Runner nhân bản node theo lần nhập bằng wfStepId * 100 + lanThu nên id từ "
                                + (MAX_STEP_ID + 1) + " trở lên sẽ đụng khoá giữa các lần. "
                                + "Tách bớt bước sang quy trình con, hoặc đổi hệ số nhân ở cả BE lẫn FE.");
            }
            return value;
        }
    }

    private static boolean hasText(@Nullable String s) {
        return s != null && !s.isBlank();
    }

    private static String orDefault(@Nullable String s, String fallback) {
        return hasText(s) ? s : fallback;
    }
}
