import { getBusinessObject } from 'bpmn-js/lib/util/ModelUtil';

import {
    WarehouseSignRoleRow,
    parseSignRoleByWarehouse,
    serializeSignRoleByWarehouse,
} from './sign-role-by-warehouse';

/**
 * Đọc/ghi CẤU HÌNH BƯỚC của một phần tử BPMN, lưu ngay trong XML dưới dạng
 * `<extensionElements><flowable:properties><flowable:property name value/>…`.
 *
 * Hai nhóm thông tin:
 * 1. **Ai thực hiện** — `signRole` × `scopeLevel` (+ `dueHours`).
 * 2. **Bước nghiệp vụ là gì** — `screenRef` / `docTable` / `docType` / `columnSet`… Nhóm này thay
 *    cấu hình khai cứng ở FE cũ (`services/workflow-config/flows/*.ts` + `list-columns.ts` bên bản
 *    React). BE đọc lại bằng `FlowDefinitionAssembler` (bpm-service) để dựng cây bước cho runner.
 *
 * Vì sao lưu trong XML chứ không phải bảng riêng: cấu hình đi theo ĐÚNG version quy trình đã deploy,
 * nên hồ sơ đang chạy dở không bị đổi luật khi ai đó sửa quy trình. Đã kiểm chứng Flowable 7.2 giữ
 * nguyên khối này qua deploy và `getExtensionElements()` đọc lại được.
 *
 * ⚠️ Khối này CHỈ tồn tại được khi `flowable-moddle.json` có khai type `Properties`/`Property` —
 * thiếu khai thì bpmn-moddle vứt lặng lẽ khi mở file (chỉ có 1 warning trong console).
 */

const PROPERTIES_TYPE = 'flowable:Properties';
const PROPERTY_TYPE = 'flowable:Property';

/**
 * Tên property — phải khớp TUYỆT ĐỐI với `FlowDefinitionAssembler` phía bpm-service.
 * Đổi tên ở đây mà không đổi bên kia thì designer ghi một đằng BE đọc một nẻo, **không bên nào
 * báo lỗi**: cây bước vẫn dựng được, chỉ là mất màn / mất docTable.
 */
export const STEP_PROP = {
    // ─── Ai thực hiện bước ───────────────────────────────────────────────────────────────────
    /**
     * Vai trò ký, mã theo `DOC_SIGNATURE.SIGN_ROLE` (database-design.md §5).
     * KHÔNG lưu id người / id chức danh — xem ghi chú {@link SIGN_ROLE_OPTIONS}.
     */
    SIGN_ROLE: 'signRole',
    /** Phạm vi đơn vị của vai trò, mã theo `WAREHOUSE.WH_LEVEL`. */
    SCOPE_LEVEL: 'scopeLevel',
    /** Vai/cấp riêng theo kho — JSON, xem `sign-role-by-warehouse.ts`. Tên khớp `SignRoleByWarehouseParser` (BE). */
    SIGN_ROLE_BY_WAREHOUSE: 'signRoleByWarehouse',
    /**
     * Hạn xử lý của bước, quy về GIỜ. Là đơn vị mà `WorkingHoursDueDateListener` hiểu — nó cộng số
     * giờ này theo giờ làm việc (nhảy trọn ngày nghỉ/lễ), nên 24 = 1 ngày làm việc.
     * Chỉ lưu số giờ; ô "Ngày/Giờ" trên UI là cách hiển thị lại, suy ra khi đọc (xem
     * {@link splitDuration}) — cố tình KHÔNG lưu đơn vị thành property thứ hai để không có 2 nguồn
     * sự thật lệch nhau.
     */
    DUE_HOURS: 'dueHours',

    // ─── Bước nghiệp vụ ──────────────────────────────────────────────────────────────────────
    /** Khoá tra màn ở registry phía runner. Rỗng = node gom nhóm, không mở màn nào. */
    SCREEN_REF: 'screenRef',
    /** Bảng chứng từ (di sản runner React; DTNN gộp mọi chứng từ vào DOC_HEADER) — không còn ô nhập, chỉ giữ giá trị cũ. */
    DOC_TABLE: 'docTable',
    /** Loại chứng từ trong bảng đó (`RECORD_TYPE` / `SHEET_TYPE` / `INSPECTION_TYPE`…). */
    DOC_TYPE: 'docType',
    /** Tên trường số hiệu hiển thị trên cây, vd `soKeHoach`. */
    CODE_FIELD: 'codeField',
    /** Nhãn rút gọn trên cây tiến trình; rỗng = dùng `name` của phần tử. */
    TREE_LABEL: 'treeLabel',
    /** Id tab con trong shell, vd `bang-ke`. */
    SUB_TAB_ID: 'subTabId',
    /** Tên icon hiển thị. */
    ICON: 'icon',
    /** Mã bộ cột danh sách — tra ở `WF_COLUMN_SET.SET_CODE` (category-service). */
    COLUMN_SET: 'columnSet',
    /** `true` = bước chưa dựng màn, cây hiện nhãn "chưa dựng". */
    PLACEHOLDER: 'placeholder',

    // ─── Nhóm (subProcess) ───────────────────────────────────────────────────────────────────
    /** Nguồn số lần lặp của nhóm, vd `soLanNhap`. Có giá trị = runner nhân bản nhóm theo từng lần. */
    REPEAT_SOURCE: 'repeatSource',
    /** Điều kiện áp dụng; rỗng = luôn áp dụng. */
    APPLIES_WHEN: 'appliesWhen',
} as const;

/**
 * Vai trò ký — DỰ PHÒNG. Danh mục thật nằm ở AP_DOMAIN `TYPE = SIGN_ROLE` (06/10, xem `sign-role-catalog.ts`);
 * mảng này chỉ dùng khi AP_DOMAIN chưa seed / lỗi API, và để giữ nhãn i18n cho 9 mã gốc.
 *
 * Mã lấy nguyên enum `DOC_SIGNATURE.SIGN_ROLE` đã chốt ở `database-design.md` §5,
 * KHÔNG sáng chế mã mới.
 *
 * **Vì sao là vai trò chứ không phải id người / id chức danh:** bản gốc BCA lưu `positionIds`
 * (`SEC_POSITION.POSITION_ID`) và tự ghi trong code rằng *"id chức danh gắn theo đơn vị — 'Giám đốc'
 * là 125000000000001 ở đơn vị 125 nhưng 476000000000002 ở đơn vị 476, quy trình dùng chung cho
 * nhiều đơn vị thì phải khai id của từng đơn vị, hoặc tách quy trình theo đơn vị"*. Với 18 luồng
 * xuất × N chi cục thì cách đó bùng nổ tổ hợp. Ở đây BPMN chỉ khai VAI TRÒ + CẤP; đơn vị cụ thể do
 * `bpm-service` suy lúc chạy từ cây kho của chính chứng từ.
 *
 * Hệ quả: **DTNN chưa có Keycloak và chưa có phân hệ người dùng, nhưng vẫn khai cấu hình bước được**
 * — vì không có id người nào phải điền. Việc phân giải vai trò → người cụ thể là của pha sau.
 */
export const SIGN_ROLE_OPTIONS = [
    { value: 'KEEPER', labelKey: 'workflow.signRole.KEEPER' },
    { value: 'PRESERV_TECH', labelKey: 'workflow.signRole.PRESERV_TECH' },
    { value: 'CHIEF_ACCOUNTANT', labelKey: 'workflow.signRole.CHIEF_ACCOUNTANT' },
    { value: 'BRANCH_LEADER', labelKey: 'workflow.signRole.BRANCH_LEADER' },
    { value: 'BUYER', labelKey: 'workflow.signRole.BUYER' },
    { value: 'TEST_ORG_REP', labelKey: 'workflow.signRole.TEST_ORG_REP' },
    { value: 'TEAM_LEAD', labelKey: 'workflow.signRole.TEAM_LEAD' },
    { value: 'DELIVERER', labelKey: 'workflow.signRole.DELIVERER' },
    { value: 'RECEIVER', labelKey: 'workflow.signRole.RECEIVER' },
] as const;

/** Cấp đơn vị — enum `WAREHOUSE.WH_LEVEL` (database-design.md §5). */
export const SCOPE_LEVEL_OPTIONS = [
    { value: 'DEPT', labelKey: 'workflow.scopeLevel.DEPT' },
    { value: 'BRANCH', labelKey: 'workflow.scopeLevel.BRANCH' },
    { value: 'SITE', labelKey: 'workflow.scopeLevel.SITE' },
    { value: 'BUILDING', labelKey: 'workflow.scopeLevel.BUILDING' },
    { value: 'LOT', labelKey: 'workflow.scopeLevel.LOT' },
] as const;

/** Cấu hình một bước. Chuỗi rỗng = không khai (KHÔNG phải "khai giá trị rỗng"). */
export interface StepConfig {
    signRole: string;
    scopeLevel: string;
    /** Vai/cấp riêng theo kho; rỗng = không khai (thuộc tính bị gỡ khỏi XML). */
    signRoleByWarehouse: WarehouseSignRoleRow[];
    dueHours: number | null;

    screenRef: string;
    docTable: string;
    docType: string;
    codeField: string;
    treeLabel: string;
    subTabId: string;
    icon: string;
    columnSet: string;
    placeholder: boolean;

    repeatSource: string;
    appliesWhen: string;

    /**
     * Property đọc được từ XML mà model này KHÔNG biết — giữ nguyên để ghi lại.
     *
     * Cần thiết vì {@link writeStepConfig} dựng LẠI toàn bộ khối `Properties` từ model: thiếu bước
     * này thì mở một file BPMN của hệ thống khác (vd bản BCA có `positionIds`/`candidateUsers`) rồi
     * bấm lưu là **xoá sạch** những property đó, không có gì báo.
     */
    unknown: Record<string, string>;
}

export const EMPTY_STEP_CONFIG: StepConfig = {
    signRole: '',
    scopeLevel: '',
    signRoleByWarehouse: [],
    dueHours: null,
    screenRef: '',
    docTable: '',
    docType: '',
    codeField: '',
    treeLabel: '',
    subTabId: '',
    icon: '',
    columnSet: '',
    placeholder: false,
    repeatSource: '',
    appliesWhen: '',
    unknown: {},
};

/** Đơn vị hiển thị của ô hạn xử lý. Giá trị lưu xuống XML luôn là giờ. */
export type DurationUnit = 'HOUR' | 'DAY';

const HOURS_PER_DAY = 24;

/**
 * Tách số giờ thành (số lượng, đơn vị) để hiển thị: chia hết cho 24 thì hiện theo NGÀY.
 * Hệ quả có chủ ý: gõ "24 giờ" mở lại sẽ thấy "1 ngày" — cùng một giá trị, chỉ khác cách đọc.
 */
export function splitDuration(dueHours?: number | null): { value: string; unit: DurationUnit } {
    if (!dueHours || dueHours <= 0) { return { value: '', unit: 'HOUR' }; }
    if (dueHours % HOURS_PER_DAY === 0) {
        return { value: String(dueHours / HOURS_PER_DAY), unit: 'DAY' };
    }
    return { value: String(dueHours), unit: 'HOUR' };
}

/** Ngược của {@link splitDuration}: (số lượng, đơn vị) → số giờ; rỗng/không hợp lệ → null. */
export function toDueHours(value: string | number | null | undefined, unit: DurationUnit): number | null {
    const n = typeof value === 'number' ? value : Number(String(value ?? '').trim());
    if (!Number.isFinite(n) || n <= 0) { return null; }
    return Math.round(n * (unit === 'DAY' ? HOURS_PER_DAY : 1));
}

// ─── Đọc ─────────────────────────────────────────────────────────────────────

/** Lấy khối `flowable:Properties` của element (undefined nếu chưa có). */
function findPropertiesElement(element: any) {
    const values = getBusinessObject(element)?.extensionElements?.values;
    return (values ?? []).find((v: any) => v.$type === PROPERTIES_TYPE);
}

/** Toàn bộ property của element thành map `name → value`. */
function readAll(element: any): Record<string, string> {
    const out: Record<string, string> = {};
    for (const p of findPropertiesElement(element)?.values ?? []) {
        if (p?.name) { out[String(p.name)] = p.value ?? ''; }
    }
    return out;
}

const KNOWN_NAMES: string[] = Object.values(STEP_PROP);

/** Đọc cấu hình của 1 phần tử từ BPMN. Không có gì → cấu hình rỗng. */
export function readStepConfig(element: any): StepConfig {
    if (!element) { return EMPTY_STEP_CONFIG; }
    const raw = readAll(element);
    const get = (name: string) => (raw[name] ?? '').trim();

    const dueHours = Number(get(STEP_PROP.DUE_HOURS));
    const unknown: Record<string, string> = {};
    for (const [name, value] of Object.entries(raw)) {
        if (!KNOWN_NAMES.includes(name)) { unknown[name] = value; }
    }

    return {
        signRole: get(STEP_PROP.SIGN_ROLE),
        scopeLevel: get(STEP_PROP.SCOPE_LEVEL),
        signRoleByWarehouse: parseSignRoleByWarehouse(raw[STEP_PROP.SIGN_ROLE_BY_WAREHOUSE]),
        dueHours: Number.isFinite(dueHours) && dueHours > 0 ? dueHours : null,
        screenRef: get(STEP_PROP.SCREEN_REF),
        docTable: get(STEP_PROP.DOC_TABLE),
        docType: get(STEP_PROP.DOC_TYPE),
        codeField: get(STEP_PROP.CODE_FIELD),
        treeLabel: get(STEP_PROP.TREE_LABEL),
        subTabId: get(STEP_PROP.SUB_TAB_ID),
        icon: get(STEP_PROP.ICON),
        columnSet: get(STEP_PROP.COLUMN_SET),
        placeholder: get(STEP_PROP.PLACEHOLDER).toLowerCase() === 'true',
        repeatSource: get(STEP_PROP.REPEAT_SOURCE),
        appliesWhen: get(STEP_PROP.APPLIES_WHEN),
        unknown,
    };
}

// ─── Ghi ─────────────────────────────────────────────────────────────────────

/**
 * Ghi cấu hình vào BPMN qua `modeling` (vào command stack → undo/redo + đánh dấu dirty đúng cách).
 *
 * Giữ nguyên mọi extensionElement khác — đặc biệt là `flowable:taskListener` tính hạn xử lý; ghi đè
 * cả mảng `values` sẽ xoá mất listener đó. Property lạ cũng được ghi lại (xem {@link StepConfig.unknown}).
 * Không còn property nào → gỡ luôn khối `flowable:Properties` cho XML sạch.
 */
export function writeStepConfig(modeler: any, element: any, config: StepConfig): void {
    if (!(modeler && element)) { return; }

    const bpmnFactory = modeler.get('bpmnFactory');
    const modeling = modeler.get('modeling');
    const bo = getBusinessObject(element);

    const entries: { name: string; value: string }[] = [];
    const push = (name: string, value: string) => {
        if (value) { entries.push({ name, value }); }
    };

    push(STEP_PROP.SIGN_ROLE, config.signRole);
    push(STEP_PROP.SCOPE_LEVEL, config.scopeLevel);
    push(STEP_PROP.SIGN_ROLE_BY_WAREHOUSE, serializeSignRoleByWarehouse(config.signRoleByWarehouse));
    push(STEP_PROP.DUE_HOURS, config.dueHours && config.dueHours > 0 ? String(config.dueHours) : '');

    push(STEP_PROP.SCREEN_REF, config.screenRef);
    push(STEP_PROP.DOC_TABLE, config.docTable);
    push(STEP_PROP.DOC_TYPE, config.docType);
    push(STEP_PROP.CODE_FIELD, config.codeField);
    push(STEP_PROP.TREE_LABEL, config.treeLabel);
    push(STEP_PROP.SUB_TAB_ID, config.subTabId);
    push(STEP_PROP.ICON, config.icon);
    push(STEP_PROP.COLUMN_SET, config.columnSet);
    push(STEP_PROP.PLACEHOLDER, config.placeholder ? 'true' : '');

    push(STEP_PROP.REPEAT_SOURCE, config.repeatSource);
    push(STEP_PROP.APPLIES_WHEN, config.appliesWhen);

    for (const [name, value] of Object.entries(config.unknown ?? {})) {
        push(name, value);
    }

    const extensionElements = bo.extensionElements;
    const others = (extensionElements?.values ?? []).filter((v: any) => v.$type !== PROPERTIES_TYPE);

    // Không còn property nào → bỏ hẳn khối Properties (và bỏ luôn extensionElements nếu rỗng trơn).
    if (entries.length === 0) {
        if (!extensionElements) { return; }
        if (others.length === (extensionElements.values ?? []).length) { return; // vốn đã không có
}
        if (others.length === 0) {
            modeling.updateModdleProperties(element, bo, { extensionElements: undefined });
        } else {
            modeling.updateModdleProperties(element, extensionElements, { values: others });
        }
        return;
    }

    const properties = bpmnFactory.create(PROPERTIES_TYPE, { values: [] });
    properties.values = entries.map((e) => {
        const prop = bpmnFactory.create(PROPERTY_TYPE, { name: e.name, value: e.value });
        prop.$parent = properties;
        return prop;
    });

    if (!extensionElements) {
        const created = bpmnFactory.create('bpmn:ExtensionElements', { values: [properties] });
        created.$parent = bo;
        properties.$parent = created;
        modeling.updateModdleProperties(element, bo, { extensionElements: created });
        return;
    }

    properties.$parent = extensionElements;
    modeling.updateModdleProperties(element, extensionElements, { values: [...others, properties] });
}
