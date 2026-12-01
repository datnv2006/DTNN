import { WF_DRAFT_MAX_LENGTH } from '../../process-list/constants/process-list.const';
import { readStepConfig } from './step-config';
import { validateWarehouseRows } from './sign-role-by-warehouse';
import { conditionVariables, unknownConditionVars } from './condition-variables';

/**
 * Kiểm tra sơ đồ trước khi Lưu / Đồng bộ. Hàm thuần trên business object của bpmn-moddle
 * (`modeler.getDefinitions()`), không cần modeler ⇒ test được bằng object tay.
 *
 * Vì sao cần: Lưu không kiểm gì cả, còn Đồng bộ chỉ có validator mặc định của Flowable — nó CHO QUA
 * rẽ nhánh 1 đường ra, 2 nhánh trùng điều kiện, nhóm khai sai loại chứng từ. Các lỗi đó không báo
 * lúc khai mà lộ lúc chạy: hồ sơ đi sai nhánh hoặc cây tiến trình gắn sai loại chứng từ.
 *
 * Mỗi lỗi là 1 key i18n `workflow.validate.*` + tham số, để màn hình tự dịch.
 */
export interface DiagramIssue {
  key: string;
  params: Record<string, string>;
}

const GATEWAY_TYPES = new Set(['bpmn:ExclusiveGateway', 'bpmn:InclusiveGateway']);
/** Phần tử luồng phải có cả đường vào lẫn đường ra (điểm bắt đầu / kết thúc xét riêng). */
const NEEDS_IN_AND_OUT = new Set([
  'bpmn:Task',
  'bpmn:UserTask',
  'bpmn:ServiceTask',
  'bpmn:ManualTask',
  'bpmn:ScriptTask',
  'bpmn:SendTask',
  'bpmn:ReceiveTask',
  'bpmn:BusinessRuleTask',
  'bpmn:CallActivity',
  'bpmn:SubProcess',
  'bpmn:ExclusiveGateway',
  'bpmn:InclusiveGateway',
  'bpmn:ParallelGateway',
  'bpmn:EventBasedGateway',
  'bpmn:IntermediateCatchEvent',
  'bpmn:IntermediateThrowEvent',
]);
/** `${docTypeCode == 'QDXH'}` → `QDXH`. */
const DOC_TYPE_CONDITION = /docTypeCode\s*==\s*['"]([^'"]+)['"]/;

const label = (el: any): string => (el?.name || el?.id || '').trim();
/** Tên dài hiện trong thông báo: cắt bớt, đủ để nhận ra phần tử nào. */
const PREVIEW = 40;

/**
 * Tên quy trình và tên mọi phần tử tối đa 255 ký tự: `WF_DRAFT.NAME` (BE chặn khi Lưu) và các cột tên
 * của Flowable (`ACT_RE_PROCDEF.NAME_`, `ACT_RU_TASK.NAME_`…) cùng cỡ đó. General → Name là ô của
 * bpmn-js, không đặt `maxlength` được ⇒ kiểm ở đây để lỗi hiện chung trong hộp thoại kiểm tra.
 */
function checkNameLength(el: any, issues: DiagramIssue[]): void {
  const name = String(el?.name ?? '');
  if (name.length > WF_DRAFT_MAX_LENGTH.NAME) {
    issues.push({
      key: 'workflow.validate.nameTooLong',
      params: { name: `${name.slice(0, PREVIEW)}…`, length: String(name.length), max: String(WF_DRAFT_MAX_LENGTH.NAME) },
    });
  }
}
const conditionOf = (flow: any): string => String(flow?.conditionExpression?.body ?? '').trim();
/** So điều kiện bỏ qua khoảng trắng: `${a == 1}` và `${a==1}` là một. */
const normalize = (expr: string): string => expr.replace(/\s+/g, '');

/** Mã quy trình: chữ IN HOA, số, `_`; bắt đầu bằng chữ cái (BPMN id không được bắt đầu bằng số); tối đa 100. */
export const PROCESS_KEY_MAX = 100;
const PROCESS_KEY_PATTERN = /^[A-Z][A-Z0-9_]*$/;

/** Kiểm mã quy trình mới (chưa lưu). Hợp lệ ⇒ null. */
export function validateProcessKey(value = ''): DiagramIssue | null {
  if (value.length > PROCESS_KEY_MAX) {
    return { key: 'workflow.validate.processKeyTooLong', params: { key: `${value.slice(0, PREVIEW)}…`, max: String(PROCESS_KEY_MAX) } };
  }
  if (!PROCESS_KEY_PATTERN.test(value)) {
    return { key: 'workflow.validate.processKeyFormat', params: { key: value } };
  }
  return null;
}

export function validateDiagram(definitions: any): DiagramIssue[] {
  const issues: DiagramIssue[] = [];
  const processes = (definitions?.rootElements ?? []).filter((e: any) => e?.$type === 'bpmn:Process');
  for (const process of processes) {
    checkNameLength(process, issues);
    validateContainer(process, issues);
  }
  return issues;
}

/** Kiểm 1 vùng chứa (process hoặc nhóm) rồi đệ quy vào các nhóm con. */
function validateContainer(container: any, issues: DiagramIssue[]): void {
  const elements: any[] = container?.flowElements ?? [];
  const flows = elements.filter((e) => e.$type === 'bpmn:SequenceFlow');
  const incoming = new Map<string, any[]>();
  const outgoing = new Map<string, any[]>();
  for (const flow of flows) {
    const from = flow.sourceRef?.id;
    const to = flow.targetRef?.id;
    if (from) { outgoing.set(from, [...(outgoing.get(from) ?? []), flow]); }
    if (to) { incoming.set(to, [...(incoming.get(to) ?? []), flow]); }
  }

  for (const el of elements) {
    checkNameLength(el, issues);
    if (el.$type === 'bpmn:SequenceFlow') {
      checkConditionSyntax(el, issues);
      continue;
    }
    const ins = incoming.get(el.id) ?? [];
    const outs = outgoing.get(el.id) ?? [];

    checkConnected(el, ins, outs, issues);
    if (GATEWAY_TYPES.has(el.$type)) { checkGateway(el, ins, outs, issues); }
    if (el.$type === 'bpmn:UserTask') { checkWarehouseSignRoles(el, issues); }
    if (el.$type === 'bpmn:SubProcess') {
      checkGroupDocType(el, ins, issues);
      validateContainer(el, issues);
    }
  }
}

function checkConnected(el: any, ins: any[], outs: any[], issues: DiagramIssue[]): void {
  const name = { name: label(el) };
  if (el.$type === 'bpmn:StartEvent' && outs.length === 0) {
    issues.push({ key: 'workflow.validate.startNoOutgoing', params: name });
  } else if (el.$type === 'bpmn:EndEvent' && ins.length === 0) {
    issues.push({ key: 'workflow.validate.endNoIncoming', params: name });
  } else if (NEEDS_IN_AND_OUT.has(el.$type) && (ins.length === 0 || outs.length === 0)) {
    issues.push({ key: 'workflow.validate.notConnected', params: name });
  }
}

/**
 * Rẽ nhánh: ≥ 2 đường ra (1 đường ra chỉ hợp lệ khi nó là điểm GỘP nhiều đường vào), TỐI ĐA 1 nhánh
 * để trống điều kiện, và không 2 nhánh nào trùng điều kiện. Không có đường ra nào thì
 * {@link checkConnected} đã báo.
 *
 * Vì sao cho 1 nhánh trống: Flowable coi nhánh không điều kiện là luôn đúng, và mọi quy trình mẫu đang
 * chạy đều theo quy ước "nhánh Từ chối có `${approved == false}`, nhánh đi tiếp để trống". Bắt mọi nhánh
 * phải có điều kiện là chặn Đồng bộ toàn bộ quy trình đang dùng. Từ 2 nhánh trống trở lên thì không xác
 * định được hồ sơ đi nhánh nào ⇒ lỗi. Nhánh mặc định (`default`) không tính là nhánh trống.
 */
function checkGateway(gw: any, ins: any[], outs: any[], issues: DiagramIssue[]): void {
  if (outs.length === 1 && ins.length <= 1) {
    issues.push({ key: 'workflow.validate.gatewayOneBranch', params: { name: label(gw) } });
    return;
  }
  if (outs.length < 2) { return; }

  const seen = new Map<string, any>();
  const unconditioned: any[] = [];
  for (const flow of outs) {
    if (gw.default && gw.default.id === flow.id) { continue; }
    const expr = conditionOf(flow);
    if (!expr) {
      unconditioned.push(flow);
      continue;
    }
    const norm = normalize(expr);
    const first = seen.get(norm);
    if (first) {
      issues.push({
        key: 'workflow.validate.duplicateCondition',
        params: { name: label(gw), condition: expr, a: label(first.targetRef), b: label(flow.targetRef) },
      });
    } else {
      seen.set(norm, flow);
    }
  }
  if (unconditioned.length > 1) {
    issues.push({
      key: 'workflow.validate.manyNoCondition',
      params: { name: label(gw), targets: unconditioned.map((f) => `"${label(f.targetRef)}"`).join(', ') },
    });
  }
}

/**
 * Cú pháp điều kiện của mũi tên (JUEL của Flowable): phải bọc trong `${ }` và so sánh bằng `==` / `!=`.
 *
 * Bắt các lỗi gõ hay gặp: `===` (thói quen JavaScript), `=` đơn (gán thay vì so sánh), quên `${ }`.
 * Trước đây gõ sai thì không luật nào bắt: luật Loại chứng từ của nhóm không đọc được mã nên im lặng
 * bỏ qua, sơ đồ vẫn Đồng bộ được, lỗi chỉ lộ khi hồ sơ chạy tới rẽ nhánh (tester báo 07/10).
 * Bỏ chuỗi trong nháy trước khi dò `=` để `${x == 'a=b'}` không bị báo nhầm.
 */
function checkConditionSyntax(flow: any, issues: DiagramIssue[]): void {
  const expr = conditionOf(flow);
  if (!expr) { return; }
  const wrapped = /^\$\{[\s\S]*\}$/.test(expr);
  const code = expr.replace(/'[^']*'|"[^"]*"/g, "''");
  const badOperator = /===|!==/.test(code) || /(^|[^=!<>])=(?!=)/.test(code);
  if (!wrapped || badOperator) {
    issues.push({
      key: 'workflow.validate.conditionSyntax',
      params: { target: label(flow.targetRef), condition: expr },
    });
    return;
  }
  // Đúng cú pháp nhưng gõ sai tên biến (`${ypeCode == 'QDNH'}`) thì engine chỉ nổ lúc hồ sơ chạy tới.
  for (const name of unknownConditionVars(expr.slice(2, -1))) {
    issues.push({
      key: 'workflow.validate.conditionUnknownVar',
      params: { target: label(flow.targetRef), name, allowed: conditionVariables().join(', ') },
    });
  }
}

/**
 * Nhóm được rẽ nhánh tới bằng `${docTypeCode == 'X'}` thì Loại chứng từ của nhóm phải là X —
 * runtime gắn loại chứng từ cho cây theo `docType` của nhóm, không theo điều kiện mũi tên.
 */
function checkGroupDocType(group: any, ins: any[], issues: DiagramIssue[]): void {
  const docType = readStepConfig(group).docType;
  for (const flow of ins) {
    const routed = DOC_TYPE_CONDITION.exec(conditionOf(flow))?.[1];
    if (!routed) { continue; }
    if (!docType) {
      issues.push({ key: 'workflow.validate.groupNoDocType', params: { name: label(group), code: routed } });
    } else if (docType !== routed) {
      issues.push({ key: 'workflow.validate.groupDocTypeMismatch', params: { name: label(group), docType, code: routed } });
    }
  }
}

/**
 * "Vai ký riêng theo kho" của bước: kho bắt buộc, không trùng kho, vai ký bắt buộc. Mỗi dòng sai là 1 lỗi
 * (key theo loại lỗi + tên bước + số dòng 1-based) — BE im lặng bỏ dòng sai nên không bắt ở đây thì
 * người khai tưởng đã có hiệu lực.
 */
const WAREHOUSE_ROW_ISSUE = {
  warehouseRequired: 'workflow.validate.warehouseSignRoleNoWarehouse',
  warehouseDuplicate: 'workflow.validate.warehouseSignRoleDuplicate',
  signRoleRequired: 'workflow.validate.warehouseSignRoleNoRole',
} as const;

function checkWarehouseSignRoles(task: any, issues: DiagramIssue[]): void {
  const errors = validateWarehouseRows(readStepConfig(task).signRoleByWarehouse);
  errors.forEach((error, i) => {
    if (error) { issues.push({ key: WAREHOUSE_ROW_ISSUE[error], params: { name: label(task), row: String(i + 1) } }); }
  });
}
