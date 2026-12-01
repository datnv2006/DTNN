/** Hàm dùng chung của cây tiến trình: dựng node, trạng thái → badge/màu, mã tạm, đọc form, sessionStorage, đọc BPMN. */
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import type { WfNode } from '@features/document-dynamic/dto/document-dynamic.dto';
import { inspectionKindOf } from '@features/document-dynamic/utils/menu-process-context.util';
import { evaluateVisibleWhen, validateConditionExpression } from '@features/document-dynamic/utils/document-field-dependency.util';
import { APPROVED_STATUS_CODES, DOC_STATUS_BADGE, EXEC_STATUS_BADGE, SERIAL_PROGRESS_BADGE } from './constants/process-tree.const';
import type {
  DecisionTree,
  DecisionTreeBranch,
  DecisionTreeDoc,
  DecisionTreeNode,
  DocStatus,
  ExecStatus,
  ImportBlockItem,
  ImportFlow,
  ImportStepItem,
  ProcessTreeBadge,
  ProcessTreeCircle,
  ProcessTreeDirection,
  ProcessTreeNode,
} from './dto/process-tree.dto';

type NodeInit = Partial<ProcessTreeNode> &
  Pick<ProcessTreeNode, 'id' | 'kind' | 'level' | 'circleText' | 'label'>;

/** Node với giá trị mặc định: không badge, không điều hướng, không nút "+". */
export function makeNode(init: NodeInit): ProcessTreeNode {
  return {
    circle: 'active',
    code: null,
    badge: null,
    navigable: false,
    inactive: false,
    docGroup: false,
    canAdd: false,
    addTarget: null,
    collapsed: false,
    stepKey: null,
    children: [],
    ...init,
  };
}

export function findTreeNode(nodes: ProcessTreeNode[], id: string): ProcessTreeNode | null {
  for (const node of nodes) {
    if (node.id === id) {
      return node;
    }
    const found = findTreeNode(node.children, id);
    if (found) {
      return found;
    }
  }
  return null;
}

/** Bước chứng từ kế tiếp trong cùng nhánh; không đi sang hồ sơ khác hoặc nhánh Chi cục khác. */
export function nextDocumentStep(nodes: ProcessTreeNode[], currentId: string): ProcessTreeNode | null {
  const path: ProcessTreeNode[] = [];
  const locate = (list: ProcessTreeNode[]): boolean => list.some((node) => {
    path.push(node);
    if (node.id === currentId || locate(node.children)) { return true; }
    path.pop();
    return false;
  });
  if (!locate(nodes)) { return null; }
  const branch = [...path].reverse().find((node) => node.kind === 'branch');
  if (!branch) { return null; }
  // Bước cấp ngoài cùng chứa node (bước theo nhà kho có node con cũng là `doc`)
  const current = path.find((node) => node.kind === 'doc');
  if (!current) { return null; }
  const steps: ProcessTreeNode[] = [];
  const collect = (list: ProcessTreeNode[]): void => {
    for (const node of list) {
      if (node.kind === 'doc') { steps.push(node); }
      else if (node.kind !== 'branch') { collect(node.children); }
    }
  };
  collect(branch.children);
  const index = steps.findIndex((node) => node.id === current.id);
  return index < 0 ? null : steps[index + 1] ?? null;
}

/** Quy mã trạng thái nhiều cấp (ChoDuyetKTV, BanHanh, Huy…) về 5 mã hiển thị trên cây. */
export function normalizeDocStatus(raw: string | null | undefined): DocStatus | null {
  if (!raw) {
    return null;
  }
  if (raw.startsWith('ChoDuyet')) {
    return 'ChoDuyet';
  }
  if (APPROVED_STATUS_CODES.includes(raw)) {
    return 'DaDuyet';
  }
  if (raw === 'Huy' || raw === 'DaHuy') {
    return 'DaHuy';
  }
  if (raw === 'DuThao' || raw === 'TuChoi') {
    return raw;
  }
  return null;
}

export function docBadge(status: DocStatus | null | undefined): ProcessTreeBadge | null {
  return status ? DOC_STATUS_BADGE[status] : null;
}

export function execBadge(direction: ProcessTreeDirection, status: ExecStatus): ProcessTreeBadge {
  return EXEC_STATUS_BADGE[direction][status];
}

/** Badge Quyết định Hết hiệu lực: tên trạng thái BE đọc từ AP_DOMAIN, thiếu tên thì hiện mã. */
export function expiredBadge(decision: Pick<DecisionTreeNode, 'approvalStatus' | 'approvalStatusName'>): ProcessTreeBadge {
  return { labelKey: '', label: decision.approvalStatusName || decision.approvalStatus || '', tone: 'canceled' };
}

/**
 * Badge node không vòng đời văn bản (Nhập hàng vào kho): theo `progressStatus` BE suy từ serial; chứng từ thường ⇒ null.
 * Mã đã biết dùng nhãn tiếng Việt của FE — `progressStatusName` BE dịch theo Accept-Language của trình duyệt (trình duyệt
 * tiếng Anh nhận "Cancelled with receipt", đo DEV 29/10); mã lạ mới dùng tên BE.
 */
export function progressBadge(doc: Pick<DecisionTreeDoc, 'progressStatus' | 'progressStatusName'>): ProcessTreeBadge | null {
  const code = doc.progressStatus?.trim();
  if (!code) {
    return null;
  }
  const known = SERIAL_PROGRESS_BADGE[code];
  if (known) {
    return { ...known };
  }
  return { labelKey: '', label: doc.progressStatusName?.trim() || code, tone: 'draft' };
}

/** Một gốc của cây: QĐ sinh nhánh + bộ nhánh của nó. `node = null` khi chuỗi rỗng (QĐ Chi cục tự phát sinh đứng gốc). */
export interface TreeRoot {
  node: DecisionTreeNode | null;
  branches: DecisionTreeBranch[];
}

/**
 * Các gốc ngang cấp: `chain[last]` + `peerRoots` (thay QĐ Cục — QĐ cũ và QĐ thay thế cùng là gốc, mỗi gốc nhánh riêng,
 * 0-thiet-ke-tong-quan.md §4.3.2), sắp theo `docHeaderId`. Không có peer ⇒ đúng một gốc như trước.
 */
export function treeRoots(tree: DecisionTree | null | undefined): TreeRoot[] {
  if (!tree) {
    return [];
  }
  const main: TreeRoot = { node: tree.chain?.at(-1) ?? null, branches: tree.branches ?? [] };
  const peers: TreeRoot[] = (tree.peerRoots ?? [])
    .filter((p) => p?.node && p.node.docHeaderId !== main.node?.docHeaderId)
    .map((p) => ({ node: p.node, branches: p.branches ?? [] }));
  if (!(peers.length && main.node)) {
    return [main];
  }
  return [main, ...peers].sort((a, b) => (a.node?.docHeaderId ?? 0) - (b.node?.docHeaderId ?? 0));
}

/** Màu vòng tròn theo badge (quy tắc runner nhập): duyệt/hoàn thành → đỏ; chưa TH/hủy → xám; còn lại → trắng. */
export function circleFromBadge(badge: ProcessTreeBadge | null): ProcessTreeCircle | null {
  if (!badge) {
    return null;
  }
  if (badge.tone === 'approved' || badge.tone === 'exec-done') {
    return 'completed';
  }
  if (badge.tone === 'canceled' || badge.tone === 'exec-todo') {
    return 'pending';
  }
  return 'active';
}

export function pad2(n: number): string {
  return n < 10 ? `0${n}` : String(n);
}

/** Số kế tiếp = số LỚN NHẤT ở cuối mã đang có + 1 (đếm số lượng sẽ trùng khi có bản bị xóa). */
export function nextNumber(codes: (string | null | undefined)[]): number {
  let max = 0;
  for (const code of codes) {
    const n = trailingNumber(code ?? '');
    if (n !== null) {
      max = Math.max(max, n);
    }
  }
  return max + 1;
}

/** Số ở cuối chuỗi (bỏ khoảng trắng cuối); quét tay thay regex để không backtracking với chuỗi dài. */
function trailingNumber(code: string): number | null {
  const text = code.trimEnd();
  let start = text.length;
  while (start > 0 && text[start - 1] >= '0' && text[start - 1] <= '9') {
    start--;
  }
  return start < text.length ? Number(text.slice(start)) : null;
}

/** Bỏ dấu, viết thường, gộp khoảng trắng — để so tên bước với tên DocType. */
export function normalizeText(value: string | null | undefined): string {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/đ/gi, 'd')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim();
}

/** DocType của một bước chưa có mã (cây xuất): dò DocType trùng tên bước. */
export function stepDocType(label: string, docTypes: DocType[]): DocType | null {
  const key = normalizeText(label);
  return docTypes.find((d) => normalizeText(d.name) === key) ?? null;
}

/**
 * `repeatSource` của GROUP nhánh: `GRID:<mã>.<lưới>.<cột>` (mỗi dòng lưới của Quyết định cha là một nhánh — chiều nhập)
 * hoặc `SELF` (chính Quyết định cấp Chi cục là một nhánh, không cần lưới — Quyết định xuất hàng).
 */
export const BRANCH_REPEAT_SELF = 'SELF';

const isGridGroup = (n: WfNode): boolean => {
  const source = n.repeatSource?.trim().toUpperCase() ?? '';
  return n.nodeType === 'GROUP' && (source.startsWith('GRID:') || source === BRANCH_REPEAT_SELF);
};

function findGridGroup(nodes: WfNode[]): WfNode | null {
  for (const n of nodes) {
    const hit = isGridGroup(n) ? n : findGridGroup(n.children ?? []);
    if (hit) {
      return hit;
    }
  }
  return null;
}

/** Mã DOC_TYPE → nhãn trên cây (`treeLabel`, không có thì `label`) — lần xuất hiện đầu theo thứ tự luồng. */
function labelsByDocType(nodes: WfNode[], out: Record<string, string> = {}): Record<string, string> {
  for (const n of nodes) {
    const code = n.docType?.trim();
    if (code && !out[code]) {
      out[code] = n.treeLabel || n.label;
    }
    labelsByDocType(n.children ?? [], out);
  }
  return out;
}

function stepItem(n: WfNode, parentKind: string | null): ImportStepItem {
  return {
    label: n.treeLabel || n.label,
    stepKey: n.stepKey,
    docTypeCode: (n.docType ?? '').trim(),
    inspectionKind: inspectionKindOf(n.appliesWhen) ?? parentKind,
    treeWhen: n.treeWhen,
    ...(/^BRANCH_FINISHED\s*=\s*true$/i.test(n.appliesWhen?.trim() ?? '') ? { afterFinish: true } : {}),
    ...(n.noSignChain ? { noSignChain: true } : {}),
  };
}

/**
 * Con của GROUP nhánh theo thứ tự BPMN: node có `docType` = bước chứng từ (GROUP có `docType` là chứng từ ký nhiều
 * cấp — không đi vào trong); GROUP không `docType` = nhóm; `userTask` không `docType` = bước ký, không hiện.
 */
function blockOf(children: WfNode[]): ImportBlockItem[] {
  const items: ImportBlockItem[] = [];
  for (const n of children) {
    if (n.docType?.trim()) {
      items.push({ type: 'doc', ...stepItem(n, null) });
      continue;
    }
    if (n.nodeType !== 'GROUP') {
      continue;
    }
    const kind = inspectionKindOf(n.appliesWhen);
    const steps = (n.children ?? []).filter((c) => c.docType?.trim()).map((c) => stepItem(c, kind));
    if (steps.length) {
      items.push({ type: 'qlcl', label: n.treeLabel || n.label, stepKey: n.stepKey, children: steps,
        treeWhen: n.treeWhen,
        ...(/^BRANCH_FINISHED\s*=\s*true$/i.test(n.appliesWhen?.trim() ?? '') ? { afterFinish: true } : {}),
      });
    }
  }
  return items;
}

/** Cây từ BPMN: GROUP `repeatSource=GRID:…` hoặc `SELF` là nhánh, con của nó là khối bước. null = chưa khai nhóm nhánh. */
export function importFlowOf(rootNodes: WfNode[] | null | undefined): ImportFlow | null {
  const grid = findGridGroup(rootNodes ?? []);
  const branchDocType = grid?.docType?.trim();
  if (!(grid && branchDocType)) {
    return null;
  }
  return {
    labelByDocType: labelsByDocType(rootNodes ?? []),
    branchDocType,
    branchStepKey: grid.stepKey,
    branchHeadOptional: !!grid.branchHeadOptional,
    finishWhen: grid.finishWhen,
    block: blockOf(grid.children ?? []),
  };
}

/** Unknown branch facts and malformed tree conditions cannot open a dependent document block. */
export function branchConditionMatches(expr: string | null | undefined, context: Record<string, string>): boolean {
  return !validateConditionExpression(expr) && evaluateVisibleWhen(expr, context);
}

/**
 * Bước lập sau mốc Kết thúc: BPMN khai `appliesWhen=BRANCH_FINISHED=true`, hoặc loại chứng từ thuộc `docTypes` (BE cấu
 * hình — BPMN đang deploy bỏ thuộc tính đó vì bước ký cũng đọc `appliesWhen`). Nhóm: mọi bước con đều lập sau Kết thúc.
 */
export function markAfterFinish(item: ImportBlockItem, docTypes: ReadonlySet<string>): ImportBlockItem {
  if (item.afterFinish || !docTypes.size) {
    return item;
  }
  const after =
    item.type === 'doc'
      ? docTypes.has(item.docTypeCode)
      : item.children.length > 0 && item.children.every((step) => docTypes.has(step.docTypeCode));
  return after ? { ...item, afterFinish: true } : item;
}

export function visibleBranchBlock(flow: ImportFlow, context: Record<string, string>): ImportBlockItem[] {
  return flow.block.filter((item) => branchConditionMatches(item.treeWhen, context)).flatMap<ImportBlockItem>((item) => {
    if (item.type === 'doc') {
      return [item];
    }
    const children = item.children.filter((step) => branchConditionMatches(step.treeWhen, context));
    return children.length ? [{ ...item, children }] : [];
  });
}

/** Chữ cái đầu mỗi từ (không dấu, viết hoa) — dựng mã tạm khi form chưa có số chứng từ. */
export function initials(label: string): string {
  return normalizeText(label)
    .split(' ')
    .filter(Boolean)
    .map((w) => w[0])
    .join('')
    .toUpperCase();
}

/** Giá trị chuỗi đầu tiên khác rỗng trong các field của form. */
export function pickValue(values: Record<string, unknown> | null, keys: string[]): string | null {
  if (!values) {
    return null;
  }
  for (const key of keys) {
    const text = scalarText(values[key]);
    if (text) {
      return text;
    }
  }
  return null;
}

/** Chuỗi đã cắt khoảng trắng của giá trị đơn (chuỗi/số/boolean); object không có dạng chuỗi dùng được ⇒ ''. */
function scalarText(v: unknown): string {
  if (typeof v === 'string') {
    return v.trim();
  }
  if (typeof v === 'number' || typeof v === 'boolean' || typeof v === 'bigint') {
    return String(v);
  }
  return '';
}

/** `sessionStorage` có thể bị chặn — mọi lần đọc/ghi đều bọc try/catch. */
export function readSession<T>(key: string, fallback: T): T {
  try {
    const raw = sessionStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

export function writeSession(key: string, value: unknown): void {
  try {
    sessionStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Không lưu được thì chỉ mất trạng thái thu/mở khi tải lại trang.
  }
}
