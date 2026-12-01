import { is, getBusinessObject } from 'bpmn-js/lib/util/ModelUtil';
import { ListGroup, SelectEntry, TextFieldEntry, isSelectEntryEdited, isTextFieldEntryEdited } from '@bpmn-io/properties-panel';
import { useService } from 'bpmn-js-properties-panel';

/**
 * Listener groups cho Flowable (dùng chung cho Task listener + Execution listener):
 * - Task listener  (`flowable:taskListener`)      → UserTask, event create/assignment/complete/delete
 * - Execution listener (`flowable:executionListener`) → mọi Activity, event start/end
 * Mỗi listener: event + implementation (class/expression/delegateExpression).
 * Component entry định nghĩa ở module scope → identity ổn định (không remount mất focus).
 */

const IMPL_TYPES = ['class', 'expression', 'delegateExpression'] as const;
const IMPL_LABEL: Record<string, string> = {
    class: 'Java Class',
    expression: 'Expression',
    delegateExpression: 'Delegate Expression',
};

/** implementation type đang set trên listener (mặc định 'class'). */
function implTypeOf(listener: any): string {
    return IMPL_TYPES.find((t) => listener.get(t) !== undefined) ?? 'class';
}

/** Danh sách listener theo moddleType trong extensionElements của businessObject. */
function getListeners(bo: any, moddleType: string): any[] {
    const ext = bo.get('extensionElements');
    if (!ext) { return []; }
    return (ext.get('values') || []).filter((v: any) => is(v, moddleType));
}

// --- Entry components (module scope → identity ổn định) ---

function ListenerEvent({ element, id, listener, events }: any) {
    const modeling = useService('modeling');
    const getValue = () => listener.get('event') || events[0];
    const setValue = (value: string) => modeling.updateModdleProperties(element, listener, { event: value });
    const getOptions = () => events.map((e: string) => ({ value: e, label: e }));
    return SelectEntry({ element, id, label: 'Event', getValue, setValue, getOptions });
}

function ListenerType({ element, id, listener }: any) {
    const modeling = useService('modeling');
    const getValue = () => implTypeOf(listener);
    const setValue = (value: string) => {
        const current = listener.get(implTypeOf(listener));
        // chuyển giá trị sang attr mới, xoá 2 attr còn lại (chỉ 1 implementation tại 1 thời điểm)
        modeling.updateModdleProperties(element, listener, {
            class: undefined,
            expression: undefined,
            delegateExpression: undefined,
            [value]: current || '',
        });
    };
    const getOptions = () => IMPL_TYPES.map((t) => ({ value: t, label: IMPL_LABEL[t] }));
    return SelectEntry({ element, id, label: 'Type', getValue, setValue, getOptions });
}

function ListenerValue({ element, id, listener }: any) {
    const modeling = useService('modeling');
    const debounce = useService('debounceInput');
    const type = implTypeOf(listener);
    const getValue = () => listener.get(type);
    // giữ '' (không undefined) để không tự nhảy type khi user xoá value
    const setValue = (value: string) => modeling.updateModdleProperties(element, listener, { [type]: value || '' });
    return TextFieldEntry({ element, id, label: IMPL_LABEL[type], getValue, setValue, debounce });
}

// --- add / remove (click handler — dùng service từ injector, không phải hook) ---

function addListener(element: any, bo: any, bpmnFactory: any, modeling: any, moddleType: string, defaultEvent: string) {
    let ext = bo.get('extensionElements');
    if (!ext) {
        ext = bpmnFactory.create('bpmn:ExtensionElements', { values: [] });
        ext.$parent = bo;
        modeling.updateModdleProperties(element, bo, { extensionElements: ext });
    }
    const listener = bpmnFactory.create(moddleType, { event: defaultEvent, class: '' });
    listener.$parent = ext;
    modeling.updateModdleProperties(element, ext, { values: [...ext.get('values'), listener] });
}

function removeListener(element: any, bo: any, listener: any, modeling: any) {
    const ext = bo.get('extensionElements');
    if (!ext) { return; }
    modeling.updateModdleProperties(element, ext, {
        values: ext.get('values').filter((v: any) => v !== listener),
    });
}

interface ListenerConfig {
    groupId: string;
    label: string;
    moddleType: string;
    events: string[];
    appliesTo: string;
}

/** Dựng ListGroup listener theo cấu hình. `injector` cấp modeling/bpmnFactory cho add/remove. */
function buildListenerGroup(element: any, injector: any, cfg: ListenerConfig) {
    if (!is(element, cfg.appliesTo)) { return null; }
    const bo = getBusinessObject(element);
    const modeling = injector.get('modeling');
    const bpmnFactory = injector.get('bpmnFactory');

    const items = getListeners(bo, cfg.moddleType).map((listener, index) => {
        const id = `${cfg.groupId}-${index}`;
        return {
            id,
            label: `${listener.get('event') || cfg.events[0]} — ${listener.get(implTypeOf(listener)) || ''}`,
            entries: [
                { id: `${id}-event`, component: ListenerEvent, listener, events: cfg.events, isEdited: isSelectEntryEdited },
                { id: `${id}-type`, component: ListenerType, listener, isEdited: isSelectEntryEdited },
                { id: `${id}-value`, component: ListenerValue, listener, isEdited: isTextFieldEntryEdited },
            ],
            autoFocusEntry: `${id}-event`,
            remove: () => removeListener(element, bo, listener, modeling),
        };
    });

    return {
        id: cfg.groupId,
        label: cfg.label,
        component: ListGroup,
        element,
        items,
        add: () => addListener(element, bo, bpmnFactory, modeling, cfg.moddleType, cfg.events[0]),
    };
}

/** Task listeners — UserTask (create/assignment/complete/delete). */
export function TaskListenerGroup(element: any, injector: any) {
    return buildListenerGroup(element, injector, {
        groupId: 'flowable-task-listeners',
        label: 'Task listeners',
        moddleType: 'flowable:TaskListener',
        events: ['create', 'assignment', 'complete', 'delete'],
        appliesTo: 'bpmn:UserTask',
    });
}

/** Execution listeners — mọi Activity (start/end). */
export function ExecutionListenerGroup(element: any, injector: any) {
    return buildListenerGroup(element, injector, {
        groupId: 'flowable-execution-listeners',
        label: 'Execution listeners',
        moddleType: 'flowable:ExecutionListener',
        events: ['start', 'end'],
        appliesTo: 'bpmn:Activity',
    });
}
