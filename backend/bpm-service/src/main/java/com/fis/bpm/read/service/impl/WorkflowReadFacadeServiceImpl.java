package com.fis.bpm.read.service.impl;

import com.fis.bpm.read.model.ApprovalSource;
import com.fis.bpm.read.model.ApprovalStepDef;
import com.fis.bpm.read.model.HistoricTaskView;
import com.fis.bpm.read.model.InstanceState;
import com.fis.bpm.read.model.InstanceSummary;
import com.fis.bpm.read.model.WfDefinition;
import com.fis.bpm.read.service.BpmnXmlCache;
import com.fis.bpm.read.service.WorkflowReadFacadeService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.bpmn.model.BaseElement;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExtensionElement;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.FlowElementsContainer;
import org.flowable.bpmn.model.ParallelGateway;
import org.flowable.bpmn.model.Process;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.SubProcess;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.variable.api.history.HistoricVariableInstance;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * {@link WorkflowReadFacadeService} implementation backed directly by Flowable's embedded
 * Java API ({@link RepositoryService}/{@link RuntimeService}/{@link HistoryService}) — no REST
 * hop, no business-domain knowledge (entity-agnostic, engine-focused only).
 *
 * <p>Per phase-07 risk: a failing sub-query must not blow up the whole aggregated response —
 * each optional enrichment step is wrapped so failures degrade to partial data + a warning flag
 * instead of propagating an exception.</p>
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowReadFacadeServiceImpl implements WorkflowReadFacadeService {

    private final RepositoryService repositoryService;
    private final RuntimeService runtimeService;
    private final HistoryService historyService;
    private final BpmnXmlCache bpmnXmlCache;

    private static final int STEP_CACHE_MAX = 64;
    /** LRU theo id definition (bất biến) — truy cập qua {@code synchronized (stepCache)}. */
    private final Map<String, List<ApprovalStepDef>> stepCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<ApprovalStepDef>> eldest) {
            return size() > STEP_CACHE_MAX;
        }
    };

    @NonNull
    @Override
    public List<InstanceSummary> listInstances(@Nullable String procDefKey, @Nullable Boolean active) {
        List<InstanceSummary> result = new ArrayList<>();

        if (active == null || Boolean.TRUE.equals(active)) {
            result.addAll(listRunningInstances(procDefKey));
        }
        if (active == null || Boolean.FALSE.equals(active)) {
            result.addAll(listFinishedInstances(procDefKey));
        }
        return result;
    }

    @Nullable
    @Override
    public InstanceState instanceState(@NonNull String instanceId) {
        List<String> warnings = new ArrayList<>();

        ResolvedInstance resolved = resolveInstance(instanceId);
        if (resolved == null) {
            return null;
        }

        List<String> activeActivityIds = safeActiveActivityIds(instanceId, resolved.ended, warnings);
        List<String> completedActivityIds = safeCompletedActivityIds(instanceId, warnings);
        String processName = safeProcessName(resolved.procDefId, warnings);
        String bpmnXml = safeBpmnXml(resolved.procDefId, warnings);

        return InstanceState.builder()
                .procDefId(resolved.procDefId)
                .processName(processName)
                .bpmnXml(bpmnXml)
                .activeActivityIds(activeActivityIds)
                .completedActivityIds(completedActivityIds)
                .ended(resolved.ended)
                .startTime(resolved.startTime)
                .businessKey(resolved.businessKey)
                .degraded(!warnings.isEmpty())
                .warnings(warnings)
                .build();
    }

    @NonNull
    @Override
    public ApprovalSource approvalSource(@NonNull String businessKey) {
        List<String> warnings = new ArrayList<>();

        ResolvedInstance resolved = resolveInstanceByBusinessKey(businessKey);
        if (resolved == null) {
            // Business record has not started a process yet — not an error, empty steps.
            return ApprovalSource.builder()
                    .instanceFound(false)
                    .build();
        }

        List<String> activeActivityIds = safeActiveActivityIds(resolved.instanceId, resolved.ended, warnings);
        List<String> completedActivityIds = safeCompletedActivityIds(resolved.instanceId, warnings);
        String processName = safeProcessName(resolved.procDefId, warnings);
        String bpmnXml = safeBpmnXml(resolved.procDefId, warnings);
        List<HistoricTaskView> historicTasks = safeHistoricTasks(resolved.instanceId, warnings);
        Map<String, Object> decisionVars = safeDecisionVars(resolved.instanceId, warnings);
        // Bước quy trình theo ĐÚNG version của instance (không dùng latest) → tab Lịch sử hồ sơ cũ
        // không lòi các bước của version mới đã deploy.
        List<ApprovalStepDef> steps = safeStepDefs(resolved.procDefId, warnings);

        return ApprovalSource.builder()
                .instanceFound(true)
                .processName(processName)
                .bpmnXml(bpmnXml)
                .activeActivityIds(activeActivityIds)
                .completedActivityIds(completedActivityIds)
                .historicTasks(historicTasks)
                .decisionVars(decisionVars)
                .steps(steps)
                .degraded(!warnings.isEmpty())
                .warnings(warnings)
                .build();
    }

    @NonNull
    @Override
    public List<ApprovalStepDef> definitionSteps(@NonNull String procDefKey) {
        return definitionSteps(procDefKey, null);
    }

    @NonNull
    @Override
    public List<ApprovalStepDef> definitionSteps(@NonNull String procDefKey, @Nullable String businessKey) {
        try {
            String defId = pinnedDefinitionId(procDefKey, businessKey);
            if (defId == null) {
                ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                        .processDefinitionKey(procDefKey)
                        .latestVersion()
                        .singleResult();
                defId = def == null ? null : def.getId();
            }
            return defId == null ? List.of() : stepDefsOfDefinition(defId, procDefKey);
        } catch (RuntimeException ex) {
            log.warn("definitionSteps failed (procDefKey={}): {}", procDefKey, ex.getMessage());
            return List.of();
        }
    }

    /**
     * Id definition mà instance ĐANG CHẠY của {@code businessKey} đã start (version lúc start, không phải latest) —
     * để người ký bước chưa tới không đổi khi quy trình được deploy lại. null = chưa có instance đang chạy
     * (trước Gửi duyệt, hoặc lần duyệt trước đã kết thúc) ⇒ dùng latest, chính là version instance mới sẽ start.
     */
    private String pinnedDefinitionId(String procDefKey, String businessKey) {
        if (businessKey == null || businessKey.isBlank()) {
            return null;
        }
        List<ProcessInstance> running = runtimeService.createProcessInstanceQuery()
                .processInstanceBusinessKey(businessKey, procDefKey)
                .active()
                .list();
        return running.isEmpty() ? null : running.get(0).getProcessDefinitionId();
    }

    /**
     * Bước của 1 definition cụ thể. Definition đã deploy là bất biến theo id nên cache theo id là an toàn (giới hạn
     * {@value #STEP_CACHE_MAX} bản, bỏ bản dùng lâu nhất) — mỗi lượt Gửi duyệt/giao bước gọi nhiều lần.
     */
    private List<ApprovalStepDef> stepDefsOfDefinition(String defId, String procDefKey) {
        synchronized (stepCache) {
            List<ApprovalStepDef> hit = stepCache.get(defId);
            if (hit != null) {
                return hit;
            }
        }
        BpmnModel model = repositoryService.getBpmnModel(defId);
        Process process = model != null ? model.getProcessById(procDefKey) : null;
        if (process == null && model != null) {
            process = model.getMainProcess();
        }
        List<ApprovalStepDef> steps = List.copyOf(buildStepDefs(process));
        synchronized (stepCache) {
            stepCache.put(defId, steps);
        }
        return steps;
    }

    @Nullable
    @Override
    public WfDefinition flowDefinition(@NonNull String flowId) {
        ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(flowId)
                .latestVersion()
                .singleResult();
        if (def == null) {
            log.warn("[flow-definition] chưa deploy definition nào có key='{}'", flowId);
            return null;
        }

        BpmnModel model = repositoryService.getBpmnModel(def.getId());
        Process process = model != null ? model.getProcessById(flowId) : null;
        if (process == null && model != null) {
            process = model.getMainProcess();
        }
        if (process == null) {
            log.warn("[flow-definition] definition '{}' không đọc được BpmnModel", def.getId());
            return null;
        }

        /*
         * KHÔNG nuốt lỗi ở đây (khác definitionSteps ngay bên trên, nơi lỗi degrade thành list rỗng).
         * definitionSteps chỉ cấp dữ liệu phụ cho 1 badge — thiếu thì màn vẫn dùng được. Còn cây bước
         * là TOÀN BỘ điều hướng của runner: trả về cây rỗng khi BPMN sai sẽ hiện ra như "luồng này
         * không có bước nào", người dùng tưởng mất chức năng và đi báo lỗi nghiệp vụ. Ném ra để lỗi
         * cấu hình lộ đúng bản chất.
         */
        return FlowDefinitionAssembler.assemble(def, process);
    }

    /**
     * Bước duyệt (userTask) theo ĐÚNG version của instance — dựng từ {@code procDefId} (id definition
     * của chính process instance, KHÔNG phải latest). Dùng cho tab Lịch sử của hồ sơ CŨ khi quy trình
     * đã được deploy version mới: bước "chưa tới" phải theo version hồ sơ đang chạy, không lấy bản mới.
     */
    private List<ApprovalStepDef> safeStepDefs(String procDefId, List<String> warnings) {
        try {
            BpmnModel model = repositoryService.getBpmnModel(procDefId);
            return buildStepDefs(model != null ? model.getMainProcess() : null);
        } catch (RuntimeException ex) {
            warn(warnings, "stepDefs", ex);
            return List.of();
        }
    }

    /** Dựng danh sách bước duyệt từ 1 {@link Process} (thứ tự luồng + assignType + nhóm song song). */
    static List<ApprovalStepDef> buildStepDefs(Process process) {
        if (process == null) {
            return List.of();
        }
        List<UserTask> orderedTasks = orderUserTasks(process);
        Map<String, String> parallelGroupByTask = parallelGroups(process);
        List<ApprovalStepDef> steps = new ArrayList<>();
        int order = 1;
        for (UserTask task : orderedTasks) {
            Map<String, String> props = readStepProperties(task);
            steps.add(ApprovalStepDef.builder()
                    .stepKey(task.getId())
                    .name(resolveStepName(task))
                    .order(order++)
                    .assignType(resolveAssignType(task))
                    .parallelGroup(parallelGroupByTask.get(task.getId()))
                    .candidateUserIds(userIds(props.get(PROP_CANDIDATE_USERS)))
                    .positionIds(csv(props.get(PROP_POSITION_IDS)))
                    .departmentIds(csv(props.get(PROP_DEPARTMENT_IDS)))
                    .dueHours(positiveInt(props.get(PROP_DUE_HOURS)))
                    .signRole(trimToNull(props.get(PROP_SIGN_ROLE)))
                    .scopeLevel(trimToNull(props.get(PROP_SCOPE_LEVEL)))
                    .orgField(trimToNull(props.get(PROP_ORG_FIELD)))
                    .docType(enclosingDocType(task))
                    .appliesWhen(enclosingAppliesWhen(task))
                    .signRoleByWarehouse(SignRoleByWarehouseParser.parse(task.getId(),
                            props.get(PROP_SIGN_ROLE_BY_WAREHOUSE)))
                    .build());
        }
        return steps;
    }

    // ─── Điều kiện người thực hiện khai ở màn Thiết kế quy trình ─────────────────────────────────
    //
    // Lưu trong BPMN XML chứ không phải bảng riêng, để cấu hình đi theo ĐÚNG version đã deploy:
    //   <userTask id="..."><extensionElements>
    //     <flowable:properties>
    //       <flowable:property name="candidateUsers"  value="{uuid}|{userName},{uuid}|{userName}"/>
    //       <flowable:property name="positionIds"     value="125000000000007,125000000000052"/>
    //       <flowable:property name="departmentIds"   value="125000000006297"/>
    //       <flowable:property name="dueHours"        value="16"/>
    //     </flowable:properties>
    //   </extensionElements></userTask>
    //
    // Flowable giữ nguyên khối lạ này qua deploy và đọc lại được bằng getExtensionElements()
    // (đã kiểm trên Flowable 7.2). Mọi property dạng danh sách đều phân tách DẤU PHẨY — id không bao
    // giờ chứa dấu phẩy nên không cần escape, và BE chỉ phải nhớ MỘT kiểu parse.

    /** Tên khối/thẻ con của {@code flowable:properties} — khớp `STEP_PROP` phía FE. */
    private static final Pattern LIST_BRACKETS = Pattern.compile("[\\[\\]\"]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s");
    private static final String PROPERTIES_ELEMENT = "properties";
    private static final String PROPERTY_ELEMENT = "property";
    private static final String PROP_CANDIDATE_USERS = "candidateUsers";
    private static final String PROP_POSITION_IDS = "positionIds";
    private static final String PROP_DEPARTMENT_IDS = "departmentIds";
    private static final String PROP_DUE_HOURS = "dueHours";
    /** Ai ký bước — khớp `STEP_PROP.SIGN_ROLE` / `SCOPE_LEVEL` của màn Thiết kế quy trình. */
    private static final String PROP_SIGN_ROLE = "signRole";
    private static final String PROP_SCOPE_LEVEL = "scopeLevel";
    private static final String PROP_SIGN_ROLE_BY_WAREHOUSE = "signRoleByWarehouse";
    /** Trường trên hồ sơ mang kho xuất phát riêng của bước (vd bên giao / bên nhận của BB giao nhận ở 2 điểm kho). */
    private static final String PROP_ORG_FIELD = "orgField";
    /** Thuộc tính của subProcess (BPMN cây, sinh bởi gen-bpmn-cay-*.py): loại chứng từ của nhánh + điều kiện áp dụng. */
    private static final String PROP_DOC_TYPE = "docType";
    private static final String PROP_APPLIES_WHEN = "appliesWhen";

    private static String trimToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    /** {@code docType} của subProcess gần nhất bao bước (BPMN cây nhiều loại chứng từ); {@code null} nếu không có. */
    private static String enclosingDocType(UserTask task) {
        for (SubProcess sp = task.getSubProcess(); sp != null; sp = sp.getSubProcess()) {
            String docType = trimToNull(readStepProperties(sp).get(PROP_DOC_TYPE));
            if (docType != null) {
                return docType;
            }
        }
        return null;
    }

    /** {@code appliesWhen} của mọi subProcess bao bước, ngoài vào trong (rỗng nếu không có). */
    private static List<String> enclosingAppliesWhen(UserTask task) {
        List<String> result = new ArrayList<>();
        for (SubProcess sp = task.getSubProcess(); sp != null; sp = sp.getSubProcess()) {
            String cond = trimToNull(readStepProperties(sp).get(PROP_APPLIES_WHEN));
            if (cond != null) {
                result.add(0, cond);
            }
        }
        return result;
    }

    /** Đọc `flowable:properties` của 1 phần tử BPMN (userTask/subProcess) thành map name→value (rỗng nếu không khai). */
    private static Map<String, String> readStepProperties(BaseElement task) {
        Map<String, String> result = new LinkedHashMap<>();
        Map<String, List<ExtensionElement>> extensions = task.getExtensionElements();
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
                if (name != null && !name.isBlank()) {
                    result.put(name.trim(), entry.getAttributeValue(null, "value"));
                }
            }
        }
        return result;
    }

    /**
     * Chuỗi phân tách dấu phẩy → list (bỏ phần tử rỗng). Null/rỗng → list rỗng, KHÔNG null.
     *
     * <p>Vẫn nhận dạng **mảng JSON** {@code ["a","b"]}: bản nháp lưu bằng FE bản trước (hoặc file BPMN
     * import từ chỗ khác) còn dùng format đó. Thiếu tolerance này thì cả chuỗi JSON bị coi là MỘT id
     * → điều kiện không khớp ai mà không có lỗi nào, trong khi FE vẫn hiện đúng vì `readIdList` phía
     * FE đã tolerant — sai lệch giữa hai đầu là kiểu lỗi khó tìm nhất. Id không chứa {@code [ ] "}
     * nên gỡ 3 ký tự đó là an toàn.</p>
     */
    private static List<String> csv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("[")) {
            cleaned = LIST_BRACKETS.matcher(cleaned).replaceAll("");
        }
        return java.util.Arrays.stream(cleaned.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /**
     * Whitelist người thực hiện: mỗi phần tử là {@code "{userId}|{userName}"} — chỉ lấy phần userId.
     * userName lưu kèm để người khai còn dò lại được khi UUID lệch giữa các môi trường, không dùng để khớp.
     */
    private static List<String> userIds(String raw) {
        return csv(raw).stream()
                .map(token -> {
                    int sep = token.indexOf('|');
                    return sep >= 0 ? token.substring(0, sep).trim() : token;
                })
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /** Số nguyên dương, hoặc null nếu trống/không hợp lệ (không để giá trị rác thành hạn xử lý). */
    private static Integer positiveInt(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return value > 0 ? value : null;
        } catch (NumberFormatException ex) {
            log.warn("Bỏ qua giá trị không phải số của property '{}': {}", PROP_DUE_HOURS, raw);
            return null;
        }
    }

    // region Approval-step derivation

    /**
     * Order userTasks by flow: BFS from the StartEvent(s) following outgoing SequenceFlows,
     * collecting each userTask the first time it is reached. Falls back to declaration order
     * when the traversal reaches no userTask (edge case, e.g. no reachable StartEvent).
     */
    private static List<UserTask> orderUserTasks(Process process) {
        List<UserTask> declared = process.findFlowElementsOfType(UserTask.class);
        if (declared.isEmpty()) {
            return List.of();
        }

        List<UserTask> ordered = new ArrayList<>();
        collectOrderedUserTasks(process, ordered);

        /*
         * An toàn: userTask không nằm trên đường đi từ startEvent (mồ côi / nhánh chưa nối) vẫn phải
         * xuất hiện — thiếu một bước ở đây là dialog "Người duyệt" không có ô để gán người, hồ sơ sẽ
         * kẹt giữa quy trình khi token tới bước đó (biến ${stepKey} không tồn tại).
         */
        Set<String> collected = ordered.stream().map(UserTask::getId).collect(Collectors.toSet());
        for (UserTask task : declared) {
            if (!collected.contains(task.getId())) {
                ordered.add(task);
            }
        }
        return ordered;
    }

    /**
     * Duyệt THEO TẦNG và đệ quy vào {@link SubProcess} ĐÚNG VỊ TRÍ của nó trên luồng.
     *
     * <p><b>Vì sao không BFS phẳng như bản trước:</b> {@code process.findFlowElementsOfType(...)} đi
     * xuyên cả subprocess, nên hàng đợi khởi đầu gồm CẢ startEvent bên trong từng subprocess
     * ({@code sp2Start}, {@code sp4Start}…). Hệ quả: mọi userTask trong các cụm song song được duyệt
     * ngay từ đầu, còn userTask tuần tự nằm SAU cụm (vd "Trưởng phòng" sau cụm phó phòng) bị đẩy
     * xuống cuối → thứ tự bước ở dialog "Người duyệt" và tab Lịch sử sai so với sơ đồ.</p>
     *
     * <p>Ở đây chỉ lấy {@code container.getFlowElements()} (KHÔNG xuyên tầng): BFS trong tầng hiện
     * tại, gặp {@code SubProcess} thì đệ quy xuống ngay chỗ đó rồi tiếp tục — cho ra đúng
     * lapToTrinh → [cụm 1] → truongPhong → [cụm 2].</p>
     */
    private static void collectOrderedUserTasks(FlowElementsContainer container, List<UserTask> out) {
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

        Deque<String> queue = new ArrayDeque<>(startIds);
        Set<String> visited = new HashSet<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            if (id == null || !visited.add(id)) {
                continue;
            }
            FlowElement el = byId.get(id);
            if (el instanceof UserTask task) {
                out.add(task);
            } else if (el instanceof SubProcess sub) {
                collectOrderedUserTasks(sub, out);
            }
            adjacency.getOrDefault(id, List.of()).stream()
                    .filter(next -> !visited.contains(next))
                    .forEach(queue::add);
        }
    }

    /**
     * Map {@code userTaskId -> id nhóm SONG SONG}. Nhóm = 1 SubProcess CÓ chứa parallelGateway
     * (mẫu fork/join + boundary any-reject): mọi userTask bên trong subprocess đó cùng 1 nhóm.
     * userTask tuần tự (ngoài nhóm) → không có key. FE dùng để gom hiển thị "Thực hiện song song".
     */
    private static Map<String, String> parallelGroups(Process process) {
        Map<String, String> result = new HashMap<>();
        for (SubProcess sp : process.findFlowElementsOfType(SubProcess.class)) {
            boolean hasParallel = sp.getFlowElements().stream().anyMatch(ParallelGateway.class::isInstance);
            if (!hasParallel) {
                continue;
            }
            for (FlowElement fe : sp.getFlowElements()) {
                if (fe instanceof UserTask) {
                    result.put(fe.getId(), sp.getId());
                }
            }
        }
        return result;
    }

    private static String resolveStepName(UserTask task) {
        String name = task.getName();
        return (name != null && !name.isBlank()) ? name : task.getId();
    }

    /**
     * Derive the FE {@code assignType} from the userTask config:
     * multi-instance loop -> {@code all}; else non-blank assignee -> {@code single};
     * else candidateGroups/candidateUsers -> {@code any}; else {@code single} (safe fallback).
     */
    private static String resolveAssignType(UserTask task) {
        var loop = task.getLoopCharacteristics();
        if (loop != null) {
            // Phân biệt AND/OR qua completionCondition: OR = hoàn tất khi 1 người DUYỆT (approved==true)
            // -> 'any' (một người là đủ). Còn lại (AND / MI mặc định) -> 'all' (tất cả phải duyệt).
            String cc = loop.getCompletionCondition();
            if (cc != null && WHITESPACE.matcher(cc).replaceAll("").contains("approved==true")) {
                return "any";
            }
            return "all";
        }
        String assignee = task.getAssignee();
        if (assignee != null && !assignee.isBlank()) {
            return "single";
        }
        boolean hasCandidates = !isEmpty(task.getCandidateGroups()) || !isEmpty(task.getCandidateUsers());
        return hasCandidates ? "any" : "single";
    }

    private static boolean isEmpty(@Nullable List<String> values) {
        return values == null || values.isEmpty();
    }

    // endregion

    // region Listing

    private List<InstanceSummary> listRunningInstances(@Nullable String procDefKey) {
        try {
            var query = runtimeService.createProcessInstanceQuery();
            if (procDefKey != null && !procDefKey.isBlank()) {
                query.processDefinitionKey(procDefKey);
            }
            List<ProcessInstance> instances = query.list();
            return instances.stream()
                    .map(pi -> InstanceSummary.builder()
                            .instanceId(pi.getId())
                            .procDefKey(pi.getProcessDefinitionKey())
                            .procDefId(pi.getProcessDefinitionId())
                            .businessKey(pi.getBusinessKey())
                            .startTime(toOffsetDateTime(pi.getStartTime()))
                            .ended(false)
                            .build())
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("listRunningInstances failed (procDefKey={}): {}", procDefKey, ex.getMessage());
            return List.of();
        }
    }

    private List<InstanceSummary> listFinishedInstances(@Nullable String procDefKey) {
        try {
            var query = historyService.createHistoricProcessInstanceQuery().finished();
            if (procDefKey != null && !procDefKey.isBlank()) {
                query.processDefinitionKey(procDefKey);
            }
            List<HistoricProcessInstance> instances = query.list();
            return instances.stream()
                    .map(hpi -> InstanceSummary.builder()
                            .instanceId(hpi.getId())
                            .procDefKey(hpi.getProcessDefinitionKey())
                            .procDefId(hpi.getProcessDefinitionId())
                            .businessKey(hpi.getBusinessKey())
                            .startTime(toOffsetDateTime(hpi.getStartTime()))
                            .ended(true)
                            .build())
                    .toList();
        } catch (RuntimeException ex) {
            log.warn("listFinishedInstances failed (procDefKey={}): {}", procDefKey, ex.getMessage());
            return List.of();
        }
    }

    // endregion

    // region Instance resolution (runtime -> historic fallback)

    /**
     * Resolve by instance id: try runtime first (cheap, still running), then historic.
     */
    @Nullable
    private ResolvedInstance resolveInstance(String instanceId) {
        try {
            ProcessInstance runtime = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(instanceId)
                    .singleResult();
            if (runtime != null) {
                return new ResolvedInstance(runtime.getId(), runtime.getProcessDefinitionId(),
                        runtime.getBusinessKey(), toOffsetDateTime(runtime.getStartTime()), false);
            }
        } catch (RuntimeException ex) {
            log.warn("Runtime instance lookup failed for instanceId='{}': {}", instanceId, ex.getMessage());
        }

        try {
            HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                    .processInstanceId(instanceId)
                    .singleResult();
            if (historic != null) {
                return new ResolvedInstance(historic.getId(), historic.getProcessDefinitionId(),
                        historic.getBusinessKey(), toOffsetDateTime(historic.getStartTime()), true);
            }
        } catch (RuntimeException ex) {
            log.warn("Historic instance lookup failed for instanceId='{}': {}", instanceId, ex.getMessage());
        }

        return null;
    }

    /**
     * Resolve by businessKey: try runtime first (active instance), then historic fallback.
     * Per flowable-mapping §"Quyết định đã chốt": 1 business record has at most 1 active instance.
     */
    @Nullable
    private ResolvedInstance resolveInstanceByBusinessKey(String businessKey) {
        try {
            ProcessInstance runtime = runtimeService.createProcessInstanceQuery()
                    .processInstanceBusinessKey(businessKey)
                    .singleResult();
            if (runtime != null) {
                return new ResolvedInstance(runtime.getId(), runtime.getProcessDefinitionId(),
                        runtime.getBusinessKey(), toOffsetDateTime(runtime.getStartTime()), false);
            }
        } catch (RuntimeException ex) {
            log.warn("Runtime instance lookup failed for businessKey='{}': {}", businessKey, ex.getMessage());
        }

        try {
            HistoricProcessInstance historic = historyService.createHistoricProcessInstanceQuery()
                    .processInstanceBusinessKey(businessKey)
                    .singleResult();
            if (historic != null) {
                return new ResolvedInstance(historic.getId(), historic.getProcessDefinitionId(),
                        historic.getBusinessKey(), toOffsetDateTime(historic.getStartTime()), true);
            }
        } catch (RuntimeException ex) {
            log.warn("Historic instance lookup failed for businessKey='{}': {}", businessKey, ex.getMessage());
        }

        return null;
    }

    private record ResolvedInstance(String instanceId, String procDefId, String businessKey,
                                     OffsetDateTime startTime, boolean ended) {
    }

    // endregion

    // region Degrade-safe sub-queries

    private List<String> safeActiveActivityIds(String instanceId, boolean ended, List<String> warnings) {
        if (ended) {
            return List.of();
        }
        try {
            List<String> ids = runtimeService.getActiveActivityIds(instanceId);
            return ids != null ? ids : List.of();
        } catch (RuntimeException ex) {
            warn(warnings, "activeActivityIds", ex);
            return List.of();
        }
    }

    private List<String> safeCompletedActivityIds(String instanceId, List<String> warnings) {
        try {
            List<HistoricActivityInstance> finished = historyService.createHistoricActivityInstanceQuery()
                    .processInstanceId(instanceId)
                    .finished()
                    .list();
            return finished.stream()
                    .map(HistoricActivityInstance::getActivityId)
                    .toList();
        } catch (RuntimeException ex) {
            warn(warnings, "completedActivityIds (history level below 'audit'?)", ex);
            return List.of();
        }
    }

    @Nullable
    private String safeProcessName(String procDefId, List<String> warnings) {
        try {
            ProcessDefinition def = repositoryService.getProcessDefinition(procDefId);
            return def != null ? def.getName() : null;
        } catch (RuntimeException ex) {
            warn(warnings, "processName", ex);
            return null;
        }
    }

    @Nullable
    private String safeBpmnXml(String procDefId, List<String> warnings) {
        try {
            return bpmnXmlCache.getXml(procDefId);
        } catch (RuntimeException ex) {
            warn(warnings, "bpmnXml", ex);
            return null;
        }
    }

    private List<HistoricTaskView> safeHistoricTasks(String instanceId, List<String> warnings) {
        try {
            // includeTaskLocalVariables(): lấy decision/comment ghi theo TỪNG task (local scope) để
            // suy trạng thái đúng cho mỗi bước, thay vì biến process toàn cục (bị ghi đè mỗi lần complete).
            List<HistoricTaskInstance> tasks = historyService.createHistoricTaskInstanceQuery()
                    .processInstanceId(instanceId)
                    .includeTaskLocalVariables()
                    .orderByHistoricTaskInstanceStartTime()
                    .asc()
                    .list();
            return tasks.stream()
                    .map(t -> {
                        Map<String, Object> local = t.getTaskLocalVariables() != null
                                ? t.getTaskLocalVariables() : Map.of();
                        return HistoricTaskView.builder()
                                .taskId(t.getId())
                                .taskDefinitionKey(t.getTaskDefinitionKey())
                                .assignee(t.getAssignee())
                                // getCreateTime() (TaskInfo) is the non-deprecated replacement for
                                // HistoricTaskInstance#getStartTime()
                                .startTime(toOffsetDateTime(t.getCreateTime()))
                                .endTime(toOffsetDateTime(t.getEndTime()))
                                .dueDate(toOffsetDateTime(t.getDueDate()))
                                .decision(asString(local.get("decision")))
                                .comment(asString(local.get("comment")))
                                .attachments(asString(local.get("attachments")))
                                .build();
                    })
                    .toList();
        } catch (RuntimeException ex) {
            warn(warnings, "historicTasks (history level below 'audit'?)", ex);
            return List.of();
        }
    }

    @Nullable
    private static String asString(@Nullable Object value) {
        return value != null ? value.toString() : null;
    }

    private Map<String, Object> safeDecisionVars(String instanceId, List<String> warnings) {
        try {
            List<HistoricVariableInstance> vars = historyService.createHistoricVariableInstanceQuery()
                    .processInstanceId(instanceId)
                    .list();
            Map<String, Object> map = new LinkedHashMap<>();
            for (HistoricVariableInstance v : vars) {
                map.put(v.getVariableName(), v.getValue());
            }
            return map;
        } catch (RuntimeException ex) {
            warn(warnings, "decisionVars (history level below 'audit'?)", ex);
            return Map.of();
        }
    }

    // endregion

    // region Helpers

    private static void warn(List<String> warnings, String field, RuntimeException ex) {
        String msg = field + ": " + ex.getMessage();
        log.warn("Read-facade sub-query degraded — {}", msg);
        warnings.add(msg);
    }

    @Nullable
    private static OffsetDateTime toOffsetDateTime(@Nullable java.util.Date date) {
        if (date == null) {
            return null;
        }
        return date.toInstant().atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    // endregion
}
