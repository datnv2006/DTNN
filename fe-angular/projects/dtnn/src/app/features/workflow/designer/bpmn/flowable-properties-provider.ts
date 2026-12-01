import { is, getBusinessObject } from 'bpmn-js/lib/util/ModelUtil';
import { Group } from '@bpmn-io/properties-panel';
import {
    ASSIGNEE_ENTRY,
    ASYNC_ENTRY,
    CANDIDATE_GROUPS_ENTRY,
    CANDIDATE_USERS_ENTRY,
    CONDITION_ENTRY,
    DELEGATE_EXPRESSION_ENTRY,
    EXCLUSIVE_ENTRY,
    FORM_KEY_ENTRY,
    JAVA_CLASS_ENTRY,
    MI_COLLECTION_ENTRY,
    MI_COMPLETION_ENTRY,
    MI_ELEMENT_VARIABLE_ENTRY,
    MI_ENABLED_ENTRY,
    MI_SEQUENTIAL_ENTRY,
    PROCESS_ID_LOCKED_ENTRY,
    STEP_COND_DUE_ENTRY,
    STEP_DOC_TYPE_ENTRY,
    STEP_SCOPE_LEVEL_ENTRY,
    STEP_SIGN_ROLE_ENTRY,
} from './flowable-property-entries';
import { dt } from './designer-i18n';
import { TaskListenerGroup, ExecutionListenerGroup } from './flowable-listeners';

/**
 * Custom Flowable properties provider (thay CamundaPlatformPropertiesProviderModule).
 * Xem plans/260629-workflow-bpmn-camunda/decisions/flowable-adaptation.md §C.
 * Group theo loại phần tử:
 * - ServiceTask  → Implementation (delegateExpression / class)
 * - UserTask     → User assignment (assignee / candidateUsers / candidateGroups),
 *                  Multi-instance (single/any/all cho approval-config), Form (formKey)
 * - Activity     → Async (async / exclusive)
 * - SequenceFlow → Condition (điều kiện rẽ nhánh Duyệt / Từ chối)
 */
const LOW_PRIORITY = 500;

/** Khoá mã quy trình — truyền qua `new BpmnModeler({ wfKeyLock })`, xem `bpmn-modeler.component.ts`. */
export interface WfKeyLock {
    isLocked(): boolean;
}

class FlowablePropertiesProvider {
    _injector: any;
    _keyLock: WfKeyLock | null;
    static readonly $inject = ['propertiesPanel', 'injector'];

    constructor(propertiesPanel: any, injector: any) {
        this._injector = injector;
        // strict=false: modeler dựng không kèm `wfKeyLock` (vd test) thì coi như không khoá.
        this._keyLock = injector.get('config.wfKeyLock', false) ?? null;
        propertiesPanel.registerProvider(LOW_PRIORITY, this);
    }

    getGroups(element: any) {
        return (groups: any[]) => [
            ...lockProcessId(element, groups, this._keyLock),
            ...getFlowableGroups(element, this._injector),
        ];
    }
}

/**
 * Mã quy trình (`id` của `bpmn:Process`) KHÔNG sửa được sau khi đã lưu (hanx + SA chốt 06/10): đổi mã
 * là ra quy trình khác — luồng cũ "đổi mã thì tạo bản ghi mới" làm người dùng tưởng đã sửa bản đang mở.
 * Thay ô ID gốc của bpmn-js bằng ô chỉ đọc; đang tạo mới (chưa lưu lần nào) thì vẫn sửa được.
 */
function lockProcessId(element: any, groups: any[], lock: WfKeyLock | null): any[] {
    if (!lock?.isLocked() || !is(element, 'bpmn:Process')) { return groups; }
    return groups.map((group) => group.id !== 'general' ? group : {
        ...group,
        entries: group.entries.map((entry: any) => entry.id === 'id' ? PROCESS_ID_LOCKED_ENTRY : entry),
    });
}

/**
 * Module didi (dependency-injection) — shape giống `BpmnPropertiesProviderModule`
 * để dùng trực tiếp trong `additionalModules`.
 */
export default {
    __init__: ['flowablePropertiesProvider'],
    flowablePropertiesProvider: ['type', FlowablePropertiesProvider],
};

function getFlowableGroups(element: any, injector: any) {
    return [
        ImplementationGroup(element),
        StepConditionGroup(element),
        StepBusinessGroup(element),
        UserAssignmentGroup(element),
        MultiInstanceGroup(element),
        FormGroup(element),
        TaskListenerGroup(element, injector),
        ExecutionListenerGroup(element, injector),
        AsyncGroup(element),
        ConditionGroup(element),
    ].filter((group): group is NonNullable<typeof group> => group !== null);
}

/** Group "Implementation" cho ServiceTask: delegateExpression + class. */
function ImplementationGroup(element: any) {
    if (!is(element, 'bpmn:ServiceTask')) { return null; }
    return {
        id: 'flowable-implementation',
        label: 'Implementation',
        component: Group,
        entries: [DELEGATE_EXPRESSION_ENTRY, JAVA_CLASS_ENTRY],
    };
}

/**
 * Group AI THỰC HIỆN BƯỚC cho UserTask — **chỉ xem**, phản chiếu những gì đã khai ở panel
 * "Cấu hình task" dưới đáy (nguồn: `flowable:properties` trong XML).
 *
 * Vì sao chỉ xem: panel bên phải là preact của properties-panel, nằm ngoài cây Angular nên không
 * dùng được component form của dự án. Ở đây đặt ngay trên "User assignment" để click 1 bước là thấy
 * luôn nó giới hạn cho vai trò nào, không phải cuộn xuống panel dưới.
 * Đặt mở sẵn (`shouldOpen`) vì đây là thông tin nghiệp vụ hay xem nhất của một bước duyệt.
 */
function StepConditionGroup(element: any) {
    if (!is(element, 'bpmn:UserTask')) { return null; }
    return {
        id: 'flowable-step-condition',
        label: dt('workflow.taskConfig.panelGroup'),
        component: Group,
        shouldOpen: true,
        entries: [
            STEP_SIGN_ROLE_ENTRY,
            STEP_SCOPE_LEVEL_ENTRY,
            STEP_COND_DUE_ENTRY,
        ],
    };
}

/**
 * Group BƯỚC NGHIỆP VỤ — **chỉ xem**. Đây là nhóm `bpm-service` đọc để dựng cây bước cho runner
 * (`FlowDefinitionAssembler`): sai một ô là runner mất màn, mất bộ cột, hoặc không tra được endpoint
 * — mà lỗi chỉ lộ lúc người dùng mở màn, không phải lúc khai. Hiện ở đây để soát nhanh bằng mắt.
 *
 * Chỉ hiện Loại chứng từ — field nghiệp vụ duy nhất (cùng Nhãn trên cây) mà runtime fe-angular đọc.
 * Áp cho cả `SubProcess`: `docType` của nhóm là đích của rẽ nhánh `${docTypeCode == '…'}`.
 */
function StepBusinessGroup(element: any) {
    const isTask = is(element, 'bpmn:UserTask');
    const isGroup = is(element, 'bpmn:SubProcess');
    if (!(isTask || isGroup)) { return null; }
    return {
        id: 'flowable-step-business',
        label: dt('workflow.taskConfig.businessGroup'),
        component: Group,
        entries: [STEP_DOC_TYPE_ENTRY],
    };
}

/** Group "User assignment" cho UserTask: assignee / candidateUsers / candidateGroups. */
function UserAssignmentGroup(element: any) {
    if (!is(element, 'bpmn:UserTask')) { return null; }
    return {
        id: 'flowable-user-assignment',
        label: 'User assignment',
        component: Group,
        entries: [ASSIGNEE_ENTRY, CANDIDATE_USERS_ENTRY, CANDIDATE_GROUPS_ENTRY],
    };
}

/**
 * Group "Multi-instance" cho UserTask — kiểu gán `all` (tất cả cùng duyệt) của approval-config.
 * Sub-entries chỉ hiện khi đã bật (có loopCharacteristics) để panel gọn.
 */
function MultiInstanceGroup(element: any) {
    if (!is(element, 'bpmn:UserTask')) { return null; }
    const enabled = !!getBusinessObject(element).loopCharacteristics;
    const entries = enabled
        ? [MI_ENABLED_ENTRY, MI_SEQUENTIAL_ENTRY, MI_COLLECTION_ENTRY, MI_ELEMENT_VARIABLE_ENTRY, MI_COMPLETION_ENTRY]
        : [MI_ENABLED_ENTRY];
    return { id: 'flowable-multi-instance', label: 'Multi-instance', component: Group, entries };
}

/** Group "Form" cho UserTask: formKey. */
function FormGroup(element: any) {
    if (!is(element, 'bpmn:UserTask')) { return null; }
    return { id: 'flowable-form', label: 'Form', component: Group, entries: [FORM_KEY_ENTRY] };
}

/** Group "Async" cho mọi Activity: async + exclusive (exclusive chỉ hiện khi async bật). */
function AsyncGroup(element: any) {
    if (!is(element, 'bpmn:Activity')) { return null; }
    const isAsync = !!getBusinessObject(element).get('flowable:async');
    const entries = isAsync ? [ASYNC_ENTRY, EXCLUSIVE_ENTRY] : [ASYNC_ENTRY];
    return { id: 'flowable-async', label: 'Async', component: Group, entries };
}

/** Group "Condition" cho SequenceFlow (trừ default flow — không được mang điều kiện). */
function ConditionGroup(element: any) {
    if (!is(element, 'bpmn:SequenceFlow')) { return null; }
    const bo = getBusinessObject(element);
    if (bo.sourceRef?.default === bo) { return null; }
    return { id: 'flowable-condition', label: 'Condition', component: Group, entries: [CONDITION_ENTRY] };
}
