import { getBusinessObject } from 'bpmn-js/lib/util/ModelUtil';
import {
    CheckboxEntry,
    SelectEntry,
    TextAreaEntry,
    TextFieldEntry,
    isCheckboxEntryEdited,
    isSelectEntryEdited,
    isTextAreaEntryEdited,
    isTextFieldEntryEdited,
} from '@bpmn-io/properties-panel';
import { useService } from 'bpmn-js-properties-panel';
import { signRoleLabel } from './sign-role-catalog';
import { dt } from './designer-i18n';
import {
    SCOPE_LEVEL_OPTIONS,
    readStepConfig,
    splitDuration,
} from './step-config';

/**
 * Entry component cho custom Flowable properties provider.
 *
 * QUAN TRỌNG: mỗi entry component được tạo MỘT LẦN ở module scope (qua factory `make*`)
 * để giữ identity ổn định — nếu tạo lại trong lúc getGroups() chạy mỗi render, preact sẽ
 * remount input → mất focus khi đang gõ. Vì vậy provider chỉ tham chiếu các hằng export dưới đây.
 */

type EntryProps = { element: any };
type ModdleTarget = (element: any) => any;

/** Tạo 1 moddle element con + gán $parent (pattern chuẩn bpmn-js khi thêm phần tử lồng nhau). */
function createModdle(bpmnFactory: any, type: string, props: Record<string, unknown>, parent: any) {
    const el = bpmnFactory.create(type, props);
    el.$parent = parent;
    return el;
}

/**
 * TextField ghi 1 attribute (flowable:* / bpmn) lên 1 moddle target.
 * `getTarget` mặc định là businessObject của element; MI dùng loopCharacteristics.
 */
function makeTextEntry(id: string, attr: string, label: string, getTarget: ModdleTarget = getBusinessObject) {
    function Entry({ element }: EntryProps) {
        const modeling = useService('modeling');
        const debounce = useService('debounceInput');
        const target = getTarget(element);
        const getValue = () => target?.get(attr);
        const setValue = (value: string) =>
            modeling.updateModdleProperties(element, target, { [attr]: value || undefined });
        return TextFieldEntry({ element, id, label, getValue, setValue, debounce });
    }
    return { id, component: Entry, isEdited: isTextFieldEntryEdited };
}

/** Checkbox boolean attr đơn giản trên businessObject (vd flowable:async). */
function makeBoolEntry(id: string, attr: string, label: string) {
    function Entry({ element }: EntryProps) {
        const modeling = useService('modeling');
        const bo = getBusinessObject(element);
        const getValue = () => !!bo.get(attr);
        const setValue = (value: boolean) =>
            modeling.updateModdleProperties(element, bo, { [attr]: value || undefined });
        return CheckboxEntry({ element, id, label, getValue, setValue });
    }
    return { id, component: Entry, isEdited: isCheckboxEntryEdited };
}

/** Bật/tắt multi-instance: tạo/xoá bpmn:MultiInstanceLoopCharacteristics trên activity. */
function MultiInstanceEnabled({ element }: EntryProps) {
    const bpmnFactory = useService('bpmnFactory');
    const modeling = useService('modeling');
    const bo = getBusinessObject(element);
    const getValue = () => !!bo.loopCharacteristics;
    const setValue = (value: boolean) => {
        const loopCharacteristics = value
            ? createModdle(bpmnFactory, 'bpmn:MultiInstanceLoopCharacteristics', { isSequential: false }, bo)
            : undefined;
        modeling.updateProperties(element, { loopCharacteristics });
    };
    return CheckboxEntry({ element, id: 'flowable-mi-enabled', label: 'Enabled', getValue, setValue });
}

/** Chọn parallel (song song — tất cả cùng nhận) / sequential (tuần tự). */
function MultiInstanceSequential({ element }: EntryProps) {
    const modeling = useService('modeling');
    const loop = getBusinessObject(element).loopCharacteristics;
    const getValue = () => (loop?.isSequential ? 'sequential' : 'parallel');
    const setValue = (value: string) =>
        modeling.updateModdleProperties(element, loop, { isSequential: value === 'sequential' });
    const getOptions = () => [
        { value: 'parallel', label: 'Parallel' },
        { value: 'sequential', label: 'Sequential' },
    ];
    return SelectEntry({ element, id: 'flowable-mi-sequential', label: 'Type', getValue, setValue, getOptions });
}

/** completionCondition (bpmn:FormalExpression con của loopCharacteristics) — dừng sớm khi thoả. */
function MultiInstanceCompletion({ element }: EntryProps) {
    const bpmnFactory = useService('bpmnFactory');
    const modeling = useService('modeling');
    const debounce = useService('debounceInput');
    const loop = getBusinessObject(element).loopCharacteristics;
    const getValue = () => loop?.completionCondition?.body;
    const setValue = (value: string) => {
        if (!value) { return modeling.updateModdleProperties(element, loop, { completionCondition: undefined }); }
        if (loop.completionCondition) {
            return modeling.updateModdleProperties(element, loop.completionCondition, { body: value });
        }
        const completionCondition = createModdle(bpmnFactory, 'bpmn:FormalExpression', { body: value }, loop);
        modeling.updateModdleProperties(element, loop, { completionCondition });
    };
    return TextAreaEntry({ element, id: 'flowable-mi-completion', label: 'Completion Condition', getValue, setValue, debounce });
}

/** conditionExpression (bpmn:FormalExpression con của SequenceFlow) — điều kiện rẽ nhánh. */
function ConditionExpression({ element }: EntryProps) {
    const bpmnFactory = useService('bpmnFactory');
    const modeling = useService('modeling');
    const debounce = useService('debounceInput');
    const bo = getBusinessObject(element);
    const getValue = () => bo.conditionExpression?.body;
    const setValue = (value: string) => {
        if (!value) { return modeling.updateProperties(element, { conditionExpression: undefined }); }
        if (bo.conditionExpression) {
            return modeling.updateModdleProperties(element, bo.conditionExpression, { body: value });
        }
        const conditionExpression = createModdle(bpmnFactory, 'bpmn:FormalExpression', { body: value }, bo);
        modeling.updateProperties(element, { conditionExpression });
    };
    return TextAreaEntry({ element, id: 'flowable-condition', label: 'Condition (${approved == true})', getValue, setValue, debounce });
}

/** flowable:exclusive — mặc định true; chỉ ghi khi user set false (giữ XML sạch). */
function Exclusive({ element }: EntryProps) {
    const modeling = useService('modeling');
    const bo = getBusinessObject(element);
    const getValue = () => bo.get('flowable:exclusive') !== false;
    const setValue = (value: boolean) =>
        modeling.updateModdleProperties(element, bo, { 'flowable:exclusive': value ? undefined : false });
    return CheckboxEntry({ element, id: 'flowable-exclusive', label: 'Exclusive', getValue, setValue });
}

// --- Điều kiện người thực hiện: hiện CHỈ-ĐỌC ở panel bên phải ---------------------------------
//
// Nguồn dữ liệu là `flowable:properties` (xem `step-config.ts`) — thứ mà panel "Cấu hình task" ở đáy
// ghi vào. Ở đây chỉ HIỂN THỊ: sửa vẫn ở panel dưới, vì các trường này cần dropdown có tìm kiếm +
// gọi API danh mục, không làm được trong panel preact của properties-panel.
//
// `dt()` (không phải pipe `| translate`) vì đây là preact, nằm ngoài cây Angular — xem designer-i18n.ts.


/**
 * TextField chỉ-đọc, giá trị suy từ điều kiện đã khai của bước.
 * `setValue` không làm gì (đã `disabled`), giữ cho đúng chữ ký entry của properties-panel.
 */
function makeStepConditionEntry(id: string, labelKey: string, read: (element: any) => string) {
    function Entry({ element }: EntryProps) {
        // `debounce` là BẮT BUỘC: TextfieldEntry gọi thẳng debounceFn(callback), thiếu là crash render
        // (dù entry disabled không bao giờ nhận input).
        const debounce = useService('debounceInput');
        return TextFieldEntry({
            element,
            id,
            label: dt(labelKey),
            getValue: () => read(element),
            setValue: () => {},
            debounce,
            disabled: true,
        });
    }
    return { id, component: Entry };
}

/** Nhan hien thi cua 1 ma trong danh sach option; khong khop thi tra chinh ma (KHONG doan). */
function optionLabel(options: readonly { value: string; labelKey: string }[], code: string): string {
    if (!code) { return '—'; }
    const hit = options.find((o) => o.value === code);
    return hit ? dt(hit.labelKey) : code;
}

// ─── Ai thực hiện bước ───────────────────────────────────────────────────────────────────────

export const STEP_SIGN_ROLE_ENTRY = makeStepConditionEntry(
    'flowable-step-sign-role',
    'workflow.taskConfig.signRole',
    (element) => signRoleLabel(readStepConfig(element).signRole),
);
export const STEP_SCOPE_LEVEL_ENTRY = makeStepConditionEntry(
    'flowable-step-scope-level',
    'workflow.taskConfig.scopeLevel',
    (element) => optionLabel(SCOPE_LEVEL_OPTIONS, readStepConfig(element).scopeLevel),
);
export const STEP_COND_DUE_ENTRY = makeStepConditionEntry(
    'flowable-step-cond-due',
    'workflow.taskConfig.dueTime',
    (element) => {
        const { dueHours } = readStepConfig(element);
        if (!dueHours) { return '—'; }
        const { value, unit } = splitDuration(dueHours);
        return `${value} ${dt(unit === 'DAY' ? 'workflow.taskConfig.unitDay' : 'workflow.taskConfig.unitHour')}`;
    },
);

// ─── Bước nghiệp vụ ──────────────────────────────────────────────────────────────────────────
// Chỉ-đọc, đối chiếu nhanh với panel dưới. Nhóm này là thứ bpm-service đọc để dựng cây bước
// (FlowDefinitionAssembler) — sai một ô là runner mất màn hoặc mất bộ cột.

const dash = (v: string) => v || '—';

export const STEP_DOC_TYPE_ENTRY = makeStepConditionEntry(
    'flowable-step-doc-type', 'workflow.taskConfig.docType',
    (element) => dash(readStepConfig(element).docType));

/**
 * Ô ID chỉ-đọc của Process, thay ô ID gốc của bpmn-js khi mã đã lưu. Giữ entry id `id` để đứng đúng
 * chỗ trong nhóm General.
 */
export const PROCESS_ID_LOCKED_ENTRY = makeStepConditionEntry(
    'id', 'workflow.designer.processKeyLocked',
    (element) => getBusinessObject(element).id ?? '');

const loopTarget: ModdleTarget = (element) => getBusinessObject(element).loopCharacteristics;

// --- Entries export (tạo 1 lần → identity ổn định) ---
export const DELEGATE_EXPRESSION_ENTRY = makeTextEntry('flowable-delegateExpression', 'flowable:delegateExpression', 'Delegate Expression');
export const JAVA_CLASS_ENTRY = makeTextEntry('flowable-class', 'flowable:class', 'Java Class');
export const ASSIGNEE_ENTRY = makeTextEntry('flowable-assignee', 'flowable:assignee', 'Assignee');
export const CANDIDATE_USERS_ENTRY = makeTextEntry('flowable-candidateUsers', 'flowable:candidateUsers', 'Candidate Users');
export const CANDIDATE_GROUPS_ENTRY = makeTextEntry('flowable-candidateGroups', 'flowable:candidateGroups', 'Candidate Groups');
export const FORM_KEY_ENTRY = makeTextEntry('flowable-formKey', 'flowable:formKey', 'Form Key');
export const ASYNC_ENTRY = makeBoolEntry('flowable-async', 'flowable:async', 'Async');
export const EXCLUSIVE_ENTRY = { id: 'flowable-exclusive', component: Exclusive, isEdited: isCheckboxEntryEdited };
export const MI_ENABLED_ENTRY = { id: 'flowable-mi-enabled', component: MultiInstanceEnabled, isEdited: isCheckboxEntryEdited };
export const MI_SEQUENTIAL_ENTRY = { id: 'flowable-mi-sequential', component: MultiInstanceSequential, isEdited: isSelectEntryEdited };
export const MI_COLLECTION_ENTRY = makeTextEntry('flowable-mi-collection', 'flowable:collection', 'Collection (${list})', loopTarget);
export const MI_ELEMENT_VARIABLE_ENTRY = makeTextEntry('flowable-mi-elementVariable', 'flowable:elementVariable', 'Element Variable', loopTarget);
export const MI_COMPLETION_ENTRY = { id: 'flowable-mi-completion', component: MultiInstanceCompletion, isEdited: isTextAreaEntryEdited };
export const CONDITION_ENTRY = { id: 'flowable-condition', component: ConditionExpression, isEdited: isTextAreaEntryEdited };
