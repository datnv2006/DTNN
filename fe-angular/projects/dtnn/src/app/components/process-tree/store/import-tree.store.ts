/**
 * State cây tiến trình (nhập và xuất dùng chung) — chuỗi Quyết định + nhánh từ API, khối bước dưới nhánh đọc từ BPMN.
 * Chiều chỉ đổi nhãn/khoá node "Kết thúc" và khoá lưu trạng thái thu/mở; cách dựng cây giống nhau.
 */
import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import {
  EXPORT_DECISION_GROUP_ID,
  EXPORT_DECISION_GROUP_LABEL,
  EXPORT_DECISION_NEW_ID,
  EXPORT_DECISION_NODE_PREFIX,
  EXPORT_DECISION_ORG_FIELD,
  EXPORT_OPEN_LABEL,
  EXPORT_END_LABEL,
  EXPORT_END_STEP_KEY,
  IMPORT_ASSIGN_DECISION_KIND,
  IMPORT_DECISION_FIELD,
  IMPORT_DECISION_KIND_FIELD,
  IMPORT_DEFAULT_INSPECTION_KIND,
  IMPORT_END_LABEL,
  IMPORT_END_STEP_KEY,
  IMPORT_START_LABEL,
  IMPORT_STOREHOUSE_FIELD,
  importContinuedLabel,
  QUALITY_DOC_GROUP,
} from '../constants/import-tree.const';
import { PROCESS_TREE_STORAGE_PREFIX } from '../constants/process-tree.const';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { qualityDecisionFieldOf } from '@features/document-dynamic/utils/kind-field-label.util';
import type {
  DecisionTree,
  DecisionTreeBranch,
  DecisionTreeNode,
  DocStatus,
  ExecStatus,
  ImportBlockItem,
  StocktakeStorehouse,
  ImportFlow,
  ImportStepItem,
  ProcessTreeBadge,
  ProcessTreeDirection,
  ProcessTreeNode,
  ProcessTreeStore,
  TreeAction,
  TreeOpenTarget,
} from '../dto/process-tree.dto';
import {
  circleFromBadge,
  branchConditionMatches,
  visibleBranchBlock,
  docBadge,
  execBadge,
  expiredBadge,
  findTreeNode,
  nextDocumentStep,
  initials,
  makeNode,
  markAfterFinish,
  normalizeDocStatus,
  pad2,
  pickValue,
  progressBadge,
  readSession,
  type TreeRoot,
  treeRoots,
  writeSession,
} from '../process-tree.util';

/** Một bản ghi con của bước chứng từ (node 1.1, 1.2…). */
interface DocRecord {
  /** Id node con. */
  id: string;
  /** null = vừa bấm "+", chưa lưu. */
  code: string | null;
  status: DocStatus | null;
  /** Bản ghi là Quyết định (vd QĐ nhập kho) — badge theo Trạng thái thực hiện. */
  exec: ExecStatus | null;
  recordId: string | null;
  /** Node không vòng đời văn bản (Nhập hàng vào kho): badge theo `progressStatus` BE suy từ serial. */
  progress?: ProcessTreeBadge | null;
}

/** Quyết định / chứng từ API trả về cho nhánh — gắn vào bước theo mã loại chứng từ + Loại kiểm tra. */
interface BranchRecord {
  docHeaderId: number;
  docNo: string | null;
  docTypeCode: string | null;
  inspectionKind: string | null;
  status: DocStatus | null;
  exec: ExecStatus | null;
  progress: ProcessTreeBadge | null;
  /** Nhà kho của BB / BC kiểm kê (BE `docs[].storehouseId`) — gắn BC vào dòng nhà kho của nó. */
  storehouseId?: string | null;
}

interface ImportTreeState {
  /** branchKey → số QĐ đầu nhánh vừa lập trong phiên (API chưa nạp lại). */
  giaoNv: Record<string, string>;
  /** id node bước → chứng từ lập trong phiên mà API chưa trả (vừa bấm "+", hoặc chưa khai liên kết DECISION). */
  docs: Record<string, DocRecord[]>;
  /** branchKey đã Kết thúc nhập hàng. */
  ended: Record<string, true>;
  /** Cây xuất: đang lập một QĐ mới từ "+" của node nhóm — hiện node QĐ chưa mã. */
  newDecision: boolean;
}

/** Thông tin nghiệp vụ đi kèm node — dùng khi xử lý thao tác, không hiển thị. */
interface ImportNodeMeta {
  parentId: string | null;
  branchKey: string | null;
  chiCuc: string | null;
  /** Số QĐ đầu nhánh (QĐ giao nhiệm vụ) — điền sẵn cho chứng từ trong nhánh. */
  giaoNvSo: string | null;
  stepKey: string;
  label: string;
  /** Mã DOC_TYPE mở khi bấm node: mã của QĐ (chuỗi), mã QĐ đầu nhánh (nhánh), mã khai trong BPMN (bước). */
  docTypeCode: string | null;
  /** Loại kiểm tra của bước thuộc nhóm `appliesWhen=INSPECTION_KIND=<mã>` — điền sẵn và khoá khi lập mới. */
  inspectionKind: string | null;
  hasRecord: boolean;
  /** DOC_HEADER_ID của bản ghi mà node đại diện (node "Kết thúc": QĐ đầu nhánh). */
  recordId: string | null;
  /** Id kho cấp Chi cục của nhánh — chỉ có ở node nhánh. */
  branchUnitId?: string | null;
  /** Node Chi cục chưa "Bắt đầu thực hiện nhập hàng" — "+" là nút Bắt đầu. */
  notStarted?: boolean;
  /** Nhánh chưa Bắt đầu được (BE: thiếu văn bản mở nhánh Đã duyệt) — "+" báo ngay, không mở popup xác nhận. */
  startBlocked?: string | null;
  /** Bước khai trong BPMN chỉ được lập sau mốc Kết thúc nhánh. */
  afterFinish?: boolean;
  /** Bước không có chuỗi ký (BPMN `noSignChain`, vd Nhập hàng vào kho) — không vòng đời văn bản, không Gửi duyệt. */
  noSignChain?: boolean;
  /** Node Chi cục chỉ đọc dưới QĐ Cục thay thế (Chi cục tiếp tục nhập trên nhánh QĐ cũ). */
  readOnlyBranch?: boolean;
  /**
   * Nhánh có mã nhánh lưu riêng (BE `branchKey`, chỉ chiều nhập — BA chốt vòng 8 Q3): ô Số QĐ của chứng từ trong nhánh tự
   * điền và KHOÁ; BE chặn đổi sang QĐ nhánh khác (`BRANCH_KEY_LOCK`).
   */
  decisionLocked?: boolean;
  /** Giá trị điền thêm khi lập mới từ node (vd nhà kho của dòng BC kiểm kê). */
  prefill?: Record<string, string>;
}

interface ImportModel {
  nodes: ProcessTreeNode[];
  meta: Map<string, ImportNodeMeta>;
  /** DOC_HEADER_ID của Quyết định → id node của nó (node chuỗi / node nhánh). */
  decisionNodes: Map<string, string>;
}

type BranchContext = Pick<ImportNodeMeta, 'parentId' | 'branchKey' | 'chiCuc' | 'giaoNvSo' | 'decisionLocked'>;

/** Vị trí node bước trên cây. */
interface DocSlot {
  id: string;
  level: number;
  circleText: string;
  /** Bước nằm trong nhóm (QLCL). */
  inGroup: boolean;
}

/** Dữ liệu chung của một nhánh khi dựng các node bước; `locked` = nhánh đã Kết thúc nhập hàng. */
interface BranchBuild {
  state: ImportTreeState;
  locked: boolean;
  records: BranchRecord[];
  ctx: BranchContext;
  meta: Map<string, ImportNodeMeta>;
  /** Loại chứng từ BE đang khoá ⊕ trong nhánh (`branches[].lockedDocTypes`, vd BB kiểm kê khi đã có BC kiểm kê). */
  lockedTypes: ReadonlySet<string>;
  /** Nhà kho của nhánh kiểm kê (`branches[].stocktakeStorehouses`) — bước theo nhà kho tách mỗi nhà kho một dòng. */
  storehouses: StocktakeStorehouse[];
  /** Giá trị điền thêm khi lập mới từ node của build này. */
  prefill?: Record<string, string>;
}

type PendingAdd =
  | { kind: 'giao-nv'; nodeId: string; branchKey: string }
  | { kind: 'doc'; stepId: string; nodeId: string }
  | { kind: 'qd-new' };

const DOC_NO_KEYS: string[] = ['DOC_NO', 'docNo', 'soChungTu', 'soPhieu', 'soBienBan', 'soLenh'];
const QD_NO_KEYS: string[] = ['DOC_NO', 'soQuyetDinh', 'soQdCapDonVi', 'docNo'];
const EMPTY_STATE: ImportTreeState = { giaoNv: {}, docs: {}, ended: {}, newDecision: false };
const NONE: TreeAction = { type: 'none' };

/** Trạng thái thực hiện của BE → mã badge của cây. */
const toExec = (status: string | null | undefined): ExecStatus => {
  if (status === 'HoanThanh') {
    return 'DaTH';
  }
  return status === 'DangThucHien' ? 'DangTH' : 'ChuaTH';
};

const recordBadge = (rec: Pick<DocRecord, 'status' | 'exec' | 'progress'>): ProcessTreeBadge | null =>
  rec.progress ?? (rec.exec ? execBadge('import', rec.exec) : docBadge(rec.status));

@Injectable()
export class ImportTreeStore extends StoreBase implements ProcessTreeStore {
  /** Chiều đang dựng — chỉ ảnh hưởng nhãn/khoá node "Kết thúc" và khoá lưu trạng thái thu/mở. */
  private readonly direction = signal<ProcessTreeDirection>('import');
  /** Quy trình đang dựng — khoá lưu trạng thái thu/mở. */
  private readonly processKey = signal<string | null>(null);
  /** Khối bước đọc từ BPMN; null = chưa nạp / quy trình chưa khai nhánh theo lưới. */
  private readonly flow = signal<ImportFlow | null>(null);
  private readonly tree = signal<DecisionTree | null>(null);
  private readonly state = signal<ImportTreeState>(EMPTY_STATE);
  /**
   * Node ĐANG BUNG (md xuất hàng §4.3 — chỉ bung đúng nhánh đang mở); mọi node có con khác thu gọn, trừ nhóm QĐ gốc (xuất).
   * `null` = chưa thao tác trong phiên ⇒ bung mặc định: cấp 1 của cây nhập + đường tới node đang chọn.
   */
  private readonly expandedIds = signal<ReadonlySet<string> | null>(null);
  private readonly selected = signal<string | null>(null);
  /** Cây xuất: Quyết định đang mở / vừa lưu (DOC_HEADER_ID) — node của nó được chọn khi chưa bấm node nào. */
  private readonly focusRecord = signal<string | null>(null);
  /** DocType của trang chứa — tên hiện trên nút "+" của node nhánh. */
  private readonly docTypes = signal<DocType[]>([]);
  /** Gốc ngang cấp (QĐ sinh nhánh + bản cũ / bản thay thế) và nhánh của từng gốc. */
  private readonly roots = computed(() => treeRoots(this.tree()));
  /** Nhánh → gốc chứa nó: khoá nhánh, QĐ Bắt đầu / Kết thúc theo đúng gốc. */
  private readonly rootByBranch = computed(() => {
    const map = new Map<DecisionTreeBranch, TreeRoot>();
    for (const root of this.roots()) {
      for (const branch of root.branches) {
        map.set(branch, root);
      }
    }
    return map;
  });
  /**
   * Số lần mỗi mã nhánh BE (`branchKey`, BA chốt vòng 9 Q1) xuất hiện trong cây — khoá nhánh chỉ dùng mã khi DUY NHẤT (QĐ Cục
   * thay thế chép mã bản cũ ⇒ cùng Chi cục ở 2 gốc mang cùng mã).
   */
  private readonly beBranchKeys = computed(() => {
    const seen = new Map<string, number>();
    for (const root of this.roots()) {
      for (const branch of root.branches) {
        const key = branch.branchKey?.trim();
        if (key) {
          seen.set(key, (seen.get(key) ?? 0) + 1);
        }
      }
    }
    return seen;
  });
  private readonly model = computed(() => this.build(this.tree(), this.flow(), this.state()));
  private pending: PendingAdd | null = null;
  private codeSeq = 0;
  private recordSeq = 0;

  readonly selectedId = computed(() => this.selected() ?? this.defaultSelection());
  readonly nodes = computed(() => this.applyExpanded(this.model().nodes, this.expandedIds() ?? this.defaultOpen()));

  setDirection(direction: ProcessTreeDirection): void {
    this.direction.set(direction);
  }

  /** Dựng lại cây cho quy trình mới (state cây cũ bỏ đi, chuỗi Quyết định giữ để nạp lại). */
  init(processKey: string | null): void {
    this.processKey.set(processKey);
    this.state.set(this.stateOf(this.tree()));
    const expanded = readSession<string[] | null>(this.expandedStorageKey(), null);
    this.expandedIds.set(expanded ? new Set(expanded) : null);
    this.selected.set(null);
    this.pending = null;
    this.codeSeq = 0;
    this.recordSeq = 0;
  }

  setFlow(flow: ImportFlow | null): void {
    this.flow.set(flow);
  }

  /** Chuỗi Quyết định + nhánh từ `GET /business-minutes/{id}/decision-tree`; null = chưa mở Quyết định nào. */
  applyTree(tree: DecisionTree | null): void {
    this.tree.set(tree);
    // Chứng từ lập trong phiên giữ lại — bản nào API đã trả thì recordsOf bỏ trùng theo DOC_HEADER_ID
    this.state.update((s) => ({ ...this.stateOf(tree), docs: s.docs, newDecision: s.newDecision }));
  }

  setDocTypes(docTypes: DocType[]): void {
    this.docTypes.set(docTypes);
  }

  /**
   * Bản ghi trang chứa đang mở (Quyết định hoặc chứng từ của nhánh) — cây chọn sẵn node của nó và bung đường tới đó.
   * Mở bản ghi khác (vd từ danh sách bên ngoài) ⇒ bỏ node đã bấm / trạng thái thu-mở cũ để bung theo bản ghi mới.
   */
  focus(recordId: number | null): void {
    const next = recordId ? String(recordId) : null;
    if (next === this.focusRecord()) {
      return;
    }
    this.focusRecord.set(next);
    this.selected.set(null);
    this.expandedIds.set(null);
    writeSession(this.expandedStorageKey(), null);
  }

  /**
   * Đích của "Kết thúc nhập hàng": QĐ đầu nhánh; nhánh nhập đã Bắt đầu mà chưa có QĐ Chi cục (QĐ lập ở Quản lý văn bản)
   * thì QĐ sinh nhánh + Chi cục (BE ghi Kết thúc của Chi cục trên QĐ sinh nhánh).
   */
  endTarget(nodeId: string): { id: number; branchUnitId: number | null } | null {
    const meta = this.model().meta.get(nodeId);
    const headId = Number(meta?.recordId);
    if (headId) {
      return { id: headId, branchUnitId: null };
    }
    const branch = this.branchByKey(meta?.branchKey);
    const anchorId = branch ? this.rootOf(branch)?.node?.docHeaderId : undefined;
    const importBranch = this.direction() === 'import' && branch?.started !== false;
    return importBranch && anchorId && branch?.branchUnitId ? { id: anchorId, branchUnitId: branch.branchUnitId } : null;
  }

  /** Nhánh xuất quá hạn thực hiện (BE tính theo hạn hiệu lực) — toàn nhánh chỉ xem. */
  private isOverdue(branchKey: string | undefined): boolean {
    if (!branchKey || this.direction() !== 'export') {
      return false;
    }
    const branch = this.branchByKey(branchKey);
    return !!branch?.overdue && !branch.ended;
  }

  /**
   * Thông báo đỏ của nhánh quá hạn chứa node `nodeId` (md §6.4): chỉ dòng thông báo, không nút đề nghị gia hạn.
   * `null` khi nhánh chưa quá hạn.
   */
  overdueNoticeOf(nodeId: string | null): { docNo: string; days: number; deadline: string } | null {
    const meta = nodeId ? this.model().meta.get(nodeId) : undefined;
    if (!(meta?.branchKey && this.isOverdue(meta.branchKey))) {
      return null;
    }
    const branch = this.branchByKey(meta.branchKey);
    const [year, month, day] = (branch?.deadline ?? '').split('-');
    return {
      docNo: meta.giaoNvSo ?? '',
      days: branch?.overdueDays ?? 0,
      deadline: year && month && day ? `${day}/${month}/${year}` : '',
    };
  }

  override reset(): void {
    this.direction.set('import');
    this.processKey.set(null);
    this.flow.set(null);
    this.tree.set(null);
    this.state.set(EMPTY_STATE);
    this.expandedIds.set(null);
    this.selected.set(null);
    this.focusRecord.set(null);
    this.pending = null;
    this.codeSeq = 0;
    this.recordSeq = 0;
  }

  activate(nodeId: string): TreeAction {
    const node = findTreeNode(this.model().nodes, nodeId);
    const meta = this.model().meta.get(nodeId);
    if (!(node && meta)) {
      return NONE;
    }
    if (nodeId === EXPORT_DECISION_GROUP_ID) {
      // Node nhóm QĐ của cây xuất không mở màn: bấm dòng để thu/mở, lập QĐ mới bằng "+"
      if (node.children.length) {
        this.toggle(nodeId);
      }
      return NONE;
    }
    if (node.kind === 'end') {
      return this.activateEnd(nodeId, meta);
    }
    if (meta.readOnlyBranch && !node.navigable) {
      // Chi cục chỉ đọc dưới QĐ Cục thay thế: báo đang nhập trên nhánh QĐ cũ (thông báo BE), không mở màn
      return meta.startBlocked ? { type: 'startBlocked', message: meta.startBlocked } : NONE;
    }
    if (node.kind === 'doc' && node.docGroup) {
      // Bước chứng từ cấp 1 không mở màn: bấm dòng để thu/mở các bản ghi con, lập mới bằng "+"
      if (node.children.length) {
        this.toggle(nodeId);
      }
      return NONE;
    }
    if (!node.navigable || nodeId === this.selected()) {
      return NONE;
    }
    return this.openNode(nodeId, node, meta);
  }

  nextStep(recordId: number): TreeAction {
    const model = this.model();
    const current = [...model.meta.entries()].find(([id, meta]) =>
      meta.recordId === String(recordId) && ['record', 'doc'].includes(findTreeNode(model.nodes, id)?.kind ?? ''));
    const next = current ? nextDocumentStep(model.nodes, current[0]) : null;
    if (!next || next.inactive) { return NONE; }
    const record = next.children.find((node) => node.kind === 'record' && node.navigable && !node.inactive);
    if (record) { return this.activate(record.id); }
    if (next.navigable && !next.docGroup) { return this.activate(next.id); }
    return next.canAdd ? this.add(next.id) : NONE;
  }

  private activateEnd(nodeId: string, meta: ImportNodeMeta): TreeAction {
    if (!meta.branchKey) {
      return NONE;
    }
    if (this.isOverdue(meta.branchKey)) {
      return NONE;
    }
    if (this.state().ended[meta.branchKey]) {
      // Xuất: nhánh đã kết thúc thì bấm node Kết thúc để Mở lại hồ sơ (BR8); nhập không có luồng này
      return this.direction() === 'export' && this.endTarget(nodeId)
        ? { type: 'reopen', nodeId, branchLabel: meta.chiCuc ?? '' }
        : NONE;
    }
    const pending = this.pendingDocs(meta.branchKey);
    // Chưa lập QĐ đầu nhánh thì không có gì để kết thúc; còn chứng từ chờ duyệt thì chưa chốt hồ sơ được
    return {
      type: 'end',
      nodeId,
      allowed: !!this.endTarget(nodeId) && pending.length === 0,
      branchLabel: meta.chiCuc ?? '',
      pending,
    };
  }

  /**
   * Số chứng từ Chờ duyệt của nhánh (cả nhập và xuất, trừ loại lập sau mốc kết thúc) — BE chặn kết thúc theo đúng quy tắc này
   * và tự gửi cờ `finishExempt` của từng chứng từ, FE không giữ danh sách loại miễn trừ riêng.
   */
  private pendingDocs(branchKey: string): string[] {
    const branch = this.branchByKey(branchKey);
    return (branch?.docs ?? [])
      .filter((d) => !d.finishExempt && normalizeDocStatus(d.approvalStatus) === 'ChoDuyet')
      .map((d) => d.docNo || `#${d.docHeaderId}`);
  }

  /** Mở chi tiết bản ghi đã có, hoặc màn lập mới của bước. */
  private openNode(nodeId: string, node: ProcessTreeNode, meta: ImportNodeMeta): TreeAction {
    const isDocOrRecord = node.kind === 'doc' || node.kind === 'record';
    // Nhập: nhánh đã bắt đầu thì lập chứng từ được cả khi chưa có QĐ — ô Số QĐ để trống cho người dùng chọn (§4.4.1)
    if (!meta.hasRecord && isDocOrRecord && !meta.giaoNvSo && this.direction() === 'export') {
      return { type: 'needGiaoNv', branchLabel: meta.chiCuc ?? '' };
    }
    this.dropUnsaved(nodeId);
    const stepId = this.stepIdOf(nodeId, node, meta);
    this.pending = !meta.hasRecord && stepId ? { kind: 'doc', stepId, nodeId } : null;
    this.select(nodeId);
    const mode = meta.hasRecord ? 'view' : 'add';
    return { type: 'open', target: { ...this.targetOf(nodeId, mode), addNodeId: mode === 'add' ? stepId : null } };
  }

  /** Id node bước chứa node: bản ghi con → bước cha, bước chứng từ → chính nó. */
  private stepIdOf(nodeId: string, node: ProcessTreeNode, meta: ImportNodeMeta): string | null {
    if (node.kind === 'record') {
      return meta.parentId;
    }
    return node.kind === 'doc' ? nodeId : null;
  }

  toggle(nodeId: string): void {
    const open = new Set(this.expandedIds() ?? this.defaultOpen());
    if (open.has(nodeId)) {
      open.delete(nodeId);
    } else {
      open.add(nodeId);
    }
    this.setExpanded(open);
  }

  add(nodeId: string): TreeAction {
    // Đang dở một bản ghi chưa lưu mà bấm "+" tiếp → bỏ node trống cũ, không xếp chồng
    this.dropUnsaved();
    const node = findTreeNode(this.model().nodes, nodeId);
    const meta = this.model().meta.get(nodeId);
    if (!(node?.canAdd && meta)) {
      return NONE;
    }
    if (meta.notStarted) {
      // Thiếu văn bản mở nhánh Đã duyệt: báo ngay, không mở popup xác nhận (0-thiet-ke-tong-quan.md §4.3.2)
      return meta.startBlocked
        ? { type: 'startBlocked', message: meta.startBlocked }
        : { type: 'start', nodeId, branchLabel: meta.chiCuc ?? '' };
    }
    const branchDecision = node.kind === 'branch';
    if (!(branchDecision || meta.giaoNvSo) && this.direction() === 'export') {
      // Xuất: chứng từ của nhánh lập sau QĐ đầu nhánh (ô Số QĐ tự điền từ QĐ đó)
      return { type: 'needGiaoNv', branchLabel: meta.chiCuc ?? '' };
    }
    this.select(nodeId);
    if (branchDecision && meta.branchKey) {
      return this.addBranchDecision(nodeId, node, meta, meta.branchKey);
    }
    if (!node.docGroup) {
      // Con của nhóm: lập mới ngay trên node, không sinh node con
      this.pending = { kind: 'doc', stepId: nodeId, nodeId };
      return { type: 'open', target: { ...this.targetOf(nodeId, 'add'), addNodeId: nodeId } };
    }
    // Bước chứng từ cấp 1: "+" thêm một bản ghi con (1.1, 1.2…) rồi mở form lập mới cho bản ghi đó
    this.recordSeq += 1;
    const recordNodeId = `${nodeId}-r-${this.recordSeq}`;
    const created: DocRecord = { id: recordNodeId, code: null, status: null, exec: null, recordId: null };
    this.state.update((s) => ({ ...s, docs: { ...s.docs, [nodeId]: [...(s.docs[nodeId] ?? []), created] } }));
    this.pending = { kind: 'doc', stepId: nodeId, nodeId: recordNodeId };
    this.select(recordNodeId);
    return { type: 'open', target: { ...this.targetOf(recordNodeId, 'add'), addNodeId: nodeId } };
  }

  /**
   * Node nhánh: "+" lập QĐ đầu nhánh theo BPMN (vd QĐ giao nhiệm vụ), cấp trên = QĐ sinh nhánh.
   * QĐ cấp trên + Chi cục của nhánh điền sẵn và khoá: Số quyết định lọc theo Chi cục, BE suy nhánh từ số đó
   */
  private addBranchDecision(
    nodeId: string,
    node: ProcessTreeNode,
    meta: ImportNodeMeta,
    branchKey: string,
  ): TreeAction {
    this.pending = { kind: 'giao-nv', nodeId, branchKey };
    const base = this.targetOf(nodeId, 'add');
    const branchUnitId = meta.branchUnitId;
    const branch = this.branchByKey(branchKey);
    const parentNo = (branch && this.rootOf(branch)?.node?.docNo) || '';
    return {
      type: 'open',
      target: {
        ...base,
        label: node.addTarget ?? meta.label,
        addNodeId: nodeId,
        prefill: {
          ...(parentNo ? { [IMPORT_DECISION_FIELD.parentDecisionNo]: parentNo } : {}),
          ...(branchUnitId ? { [IMPORT_DECISION_FIELD.branchUnitId]: branchUnitId } : {}),
        },
        lockedFields: [
          ...(base.lockedFields ?? []),
          ...(parentNo ? [IMPORT_DECISION_FIELD.parentDecisionNo] : []),
          ...(branchUnitId ? [IMPORT_DECISION_FIELD.branchUnitId] : []),
        ],
      },
    };
  }

  saved(values: Record<string, unknown> | null, recordId?: string | null): TreeOpenTarget | null {
    const pending = this.pending;
    if (!pending) {
      // Cây xuất ở màn lập mới QĐ (chưa có cây): cây nạp theo QĐ vừa lưu, chọn sẵn node của nó
      if (this.direction() === 'export' && !this.tree() && recordId) {
        this.focusRecord.set(recordId);
      }
      return null;
    }
    this.pending = null;
    if (pending.kind === 'qd-new') {
      // Node QĐ chưa mã nhường chỗ cho node thật khi trang chứa nạp lại cây
      this.state.update((s) => ({ ...s, newDecision: false }));
      this.selected.set(null);
      if (recordId) {
        this.focusRecord.set(recordId);
      }
      return null;
    }
    this.codeSeq += 1;

    if (pending.kind === 'doc') {
      const label = this.model().meta.get(pending.nodeId)?.label ?? '';
      const code = pickValue(values, DOC_NO_KEYS) ?? `${initials(label)}-${pad2(this.codeSeq)}`;
      // Bản ghi con lấy id theo DOC_HEADER_ID — trùng id node API trả về khi nạp lại cây, giữ được node đang chọn
      const inline = pending.nodeId === pending.stepId;
      const savedId = !inline && recordId ? this.apiRecordId(pending.stepId, recordId) : pending.nodeId;
      // Bước không chuỗi ký (Nhập hàng vào kho): không hiện "Dự thảo" — trạng thái thật theo serial khi cây nạp lại
      const noSign = !!this.model().meta.get(pending.nodeId)?.noSignChain;
      const saved: DocRecord = {
        id: savedId,
        code,
        status: noSign ? null : 'DuThao',
        exec: null,
        recordId: recordId ?? null,
      };
      this.state.update((s) => {
        const list = s.docs[pending.stepId] ?? [];
        const next = list.some((r) => r.id === pending.nodeId)
          ? list.map((r) => (r.id === pending.nodeId ? saved : r))
          : [...list, saved];
        return { ...s, docs: { ...s.docs, [pending.stepId]: next } };
      });
      if (savedId !== pending.nodeId) {
        this.select(savedId);
      }
      return this.targetOf(savedId, 'view');
    }

    // QĐ đầu nhánh: số thật lấy lại từ API khi trang chứa nạp lại cây; đây chỉ hiện ngay cho người dùng thấy
    const so = pickValue(values, QD_NO_KEYS) ?? '';
    this.state.update((s) => ({ ...s, giaoNv: { ...s.giaoNv, [pending.branchKey]: so } }));
    this.select(pending.nodeId);
    return this.targetOf(pending.nodeId, 'view');
  }

  /** Đánh dấu ngay trên cây; trạng thái thật do BE (`finish-execution`) — facade gọi API rồi nạp lại cây. */
  confirmEnd(nodeId: string): void {
    const branchKey = this.model().meta.get(nodeId)?.branchKey;
    if (branchKey) {
      this.state.update((s) => ({ ...s, ended: { ...s.ended, [branchKey]: true } }));
    }
  }

  /** Bỏ bản ghi con vừa bấm "+" mà chưa lưu (trừ `keepId`). */
  private dropUnsaved(keepId?: string): void {
    const pending = this.pending;
    if (pending?.kind === 'qd-new' && keepId !== EXPORT_DECISION_NEW_ID) {
      this.pending = null;
      this.state.update((s) => ({ ...s, newDecision: false }));
      return;
    }
    if (pending?.kind !== 'doc' || pending.nodeId === keepId) {
      return;
    }
    const record = this.state().docs[pending.stepId]?.find((r) => r.id === pending.nodeId);
    if (!record || record.code) {
      return;
    }
    this.pending = null;
    this.state.update((s) => ({
      ...s,
      docs: { ...s.docs, [pending.stepId]: (s.docs[pending.stepId] ?? []).filter((r) => r.id !== pending.nodeId) },
    }));
  }

  private storageKey(): string {
    return `${PROCESS_TREE_STORAGE_PREFIX}:${this.direction()}:${this.processKey() ?? ''}`;
  }

  /** Cây xuất lưu node đang bung (khác nghĩa với danh sách node thu gọn của cây nhập) nên dùng khoá riêng. */
  private expandedStorageKey(): string {
    return `${this.storageKey()}:open`;
  }

  /** Node "Kết thúc nhập/xuất hàng" không nằm trong BPMN — nhãn và khoá theo chiều. */
  private endNode(): { stepKey: string; label: string } {
    return this.direction() === 'export'
      ? { stepKey: EXPORT_END_STEP_KEY, label: EXPORT_END_LABEL }
      : { stepKey: IMPORT_END_STEP_KEY, label: IMPORT_END_LABEL };
  }

  /** Gốc chứa nhánh (QĐ sinh nhánh của nó); nhánh lạ ⇒ gốc chính. */
  private rootOf(branch: DecisionTreeBranch): TreeRoot | undefined {
    return this.rootByBranch().get(branch) ?? this.roots()[0];
  }

  /**
   * Khoá nhánh: mã nhánh BE khi duy nhất trong cây; vắng (xuất, dữ liệu cũ) hoặc trùng thì số QĐ sinh nhánh của gốc chứa nó
   * + Chi cục — cùng Chi cục dưới QĐ cũ và QĐ thay thế là 2 nhánh.
   */
  private branchKey(branch: DecisionTreeBranch, root: TreeRoot | undefined = this.rootOf(branch)): string {
    const key = branch.branchKey?.trim();
    if (key && this.beBranchKeys().get(key) === 1) {
      return `bk:${key}`;
    }
    return `${root?.node?.docNo ?? ''}||${branch.branchUnitId ?? branch.branchName ?? ''}`;
  }

  /** Nhánh theo khoá, tìm trong mọi gốc. */
  private branchByKey(branchKey: string | null | undefined): DecisionTreeBranch | undefined {
    if (!branchKey) {
      return undefined;
    }
    for (const root of this.roots()) {
      const hit = root.branches.find((b) => this.branchKey(b, root) === branchKey);
      if (hit) {
        return hit;
      }
    }
    return undefined;
  }

  private docTypeName(code: string): string {
    return this.docTypes().find((d) => d.code === code)?.name ?? code;
  }

  private stateOf(tree: DecisionTree | null): ImportTreeState {
    const state: ImportTreeState = { giaoNv: {}, docs: {}, ended: {}, newDecision: false };
    for (const root of treeRoots(tree)) {
      for (const branch of root.branches) {
        if (branch.ended) {
          state.ended[this.branchKey(branch, root)] = true;
        }
      }
    }
    return state;
  }

  private targetOf(nodeId: string, mode: 'view' | 'add'): TreeOpenTarget {
    const meta = this.model().meta.get(nodeId);
    const kind = mode === 'add' ? (meta?.inspectionKind ?? null) : null;
    // Số QĐ của nhánh điền sẵn, người dùng vẫn đổi được (0-thiet-ke-tong-quan.md §4.4.1); QĐ Chi cục khác BE chặn khi lưu
    const decisionNo = mode === 'add' ? (meta?.giaoNvSo ?? null) : null;
    const quality = this.qualityRefs(meta, mode, decisionNo);
    return {
      nodeId,
      stepKey: meta?.stepKey ?? '',
      label: meta?.label ?? '',
      recordId: mode === 'view' ? (meta?.recordId ?? null) : null,
      mode,
      docTypeCode: meta?.docTypeCode ?? null,
      prefill:
        mode === 'add'
          ? {
              ...(meta?.prefill ?? {}),
              ...(decisionNo ? { [quality.decisionField]: decisionNo } : {}),
              ...(quality.contractNo ? { [IMPORT_DECISION_FIELD.contractNo]: quality.contractNo } : {}),
              ...(kind !== null ? { [IMPORT_DECISION_FIELD.inspectionKind]: kind } : {}),
            }
          : {},
      lockedFields: this.lockedFieldsOf(meta, mode, kind !== null, decisionNo, quality),
      ...(meta?.noSignChain ? { noSignChain: true } : {}),
      locked: meta?.afterFinish
        ? !(meta.branchKey && this.state().ended[meta.branchKey])
        : !!(meta?.branchKey && (this.state().ended[meta.branchKey] || this.isOverdue(meta.branchKey))),
    };
  }

  /**
   * Ô khoá khi mở từ cây: Loại kiểm tra của nhóm, Số HĐ / Số QĐ của biên bản QLCL, và Số QĐ của nhánh có mã nhánh lưu riêng
   * (BA chốt vòng 8 Q3 — lập mới khi có số; xem bản đã lưu luôn khoá, ô lưu rỗng thì workspace mở lại).
   */
  private lockedFieldsOf(
    meta: ImportNodeMeta | undefined,
    mode: 'view' | 'add',
    withKind: boolean,
    decisionNo: string | null,
    quality: { locked: string[]; decisionField: string },
  ): string[] {
    const lockDecision = !!meta?.decisionLocked && (mode === 'view' || !!decisionNo);
    return [
      ...new Set([
        ...(withKind ? [IMPORT_DECISION_FIELD.inspectionKind] : []),
        ...quality.locked,
        ...(lockDecision ? [quality.decisionField] : []),
      ]),
    ];
  }

  /**
   * Biên bản / phiếu QLCL lập từ cây: Số HĐ + Số QĐ theo nhánh và KHOÁ (không chọn, không tìm). Chỉ khoá ô đã có số để điền
   * (không để ô khoá mà trống); xem bản đã lưu thì khoá cả hai, giữ số đã lưu (workspace mở khoá lại ô lưu rỗng).
   */
  private qualityRefs(
    meta: ImportNodeMeta | undefined,
    mode: 'view' | 'add',
    decisionNo: string | null,
  ): { contractNo: string | null; locked: string[]; decisionField: string } {
    const { parentDecisionNo, contractNo: contractKey } = IMPORT_DECISION_FIELD;
    if (!this.isQualityDoc(meta?.docTypeCode)) {
      return { contractNo: null, locked: [], decisionField: parentDecisionNo };
    }
    // Biên bản Vật tư mang Số quyết định ở ORDER_NO (Số QĐ/Lệnh nhập kho → "Số quyết định xuất"), không phải DECISION_NO
    const decisionField = qualityDecisionFieldOf(meta?.docTypeCode) ?? parentDecisionNo;
    if (mode === 'view') {
      return { contractNo: null, locked: [decisionField, contractKey], decisionField };
    }
    const contractNo = this.branchContractNo(meta?.branchKey);
    return {
      contractNo,
      locked: [...(decisionNo ? [decisionField] : []), ...(contractNo ? [contractKey] : [])],
      decisionField,
    };
  }

  /** Mã loại chứng từ thuộc nhóm QLCL (`DOC_TYPE.DOC_GROUP`) — danh sách loại do trang chứa nạp, FE không giữ danh sách mã riêng. */
  private isQualityDoc(docTypeCode: string | null | undefined): boolean {
    if (!docTypeCode) {
      return false;
    }
    const group = this.docTypes().find((d) => d.code === docTypeCode)?.docGroup;
    return (group ?? '').trim().toUpperCase() === QUALITY_DOC_GROUP;
  }

  /**
   * Số hợp đồng của nhánh: `CONTRACT_NO` của các Quyết định còn hiệu lực của nhánh (`decisions` + `supplementaryDecisions`)
   * và của chứng từ đã lập trong nhánh (`docs[].contractNo` — Lệnh nhập/xuất kho mang số HĐ). Chỉ nhận khi cả nhánh có
   * ĐÚNG MỘT số; không có hoặc nhiều số khác nhau (nhiều hợp đồng) ⇒ null (ô để trống, người dùng tự chọn).
   */
  private branchContractNo(branchKey: string | null | undefined): string | null {
    const branch = this.branchByKey(branchKey);
    if (!branch) {
      return null;
    }
    const numbers = new Set(
      [...branch.decisions.filter((d) => !d.expired), ...(branch.supplementaryDecisions ?? [])]
        .map((d): string | null | undefined => d.attrs?.[IMPORT_DECISION_FIELD.contractNo])
        .concat((branch.docs ?? []).map((d) => d.contractNo))
        .map((no) => no?.trim())
        .filter((no): no is string => !!no),
    );
    return numbers.size === 1 ? [...numbers][0] : null;
  }

  private select(nodeId: string): void {
    this.selected.set(nodeId);
    // Chỉ bung đường tới node vừa chọn (cộng cấp 1 của cây nhập); nhánh / nhóm bước khác thu lại (md xuất hàng §4.3)
    this.setExpanded(new Set([...this.levelOneOpen(), ...this.pathTo(nodeId)]));
  }

  /** Bung mặc định khi chưa thao tác: cấp 1 + đường tới node đang chọn. */
  private defaultOpen(): ReadonlySet<string> {
    return new Set([...this.levelOneOpen(), ...this.pathTo(this.selectedId())]);
  }

  /** Cây nhập: node cấp 1 (QĐ / nhánh Chi cục) luôn bung sẵn để thấy bước con. Cây xuất: nhóm QĐ gốc đã luôn bung (applyExpanded). */
  private levelOneOpen(): string[] {
    return this.direction() === 'export'
      ? []
      : this.model()
          .nodes.filter((n) => n.children.length > 0)
          .map((n) => n.id);
  }

  private setExpanded(next: ReadonlySet<string>): void {
    this.expandedIds.set(next);
    writeSession(this.expandedStorageKey(), [...next]);
  }

  /** Các node cha từ gốc tới `nodeId` (không gồm chính nó). */
  private pathTo(nodeId: string | null): ReadonlySet<string> {
    const meta = this.model().meta;
    const path = new Set<string>();
    let parentId = nodeId ? (meta.get(nodeId)?.parentId ?? null) : null;
    while (parentId && !path.has(parentId)) {
      path.add(parentId);
      parentId = meta.get(parentId)?.parentId ?? null;
    }
    return path;
  }

  private applyExpanded(nodes: ProcessTreeNode[], expanded: ReadonlySet<string>): ProcessTreeNode[] {
    return nodes.map((n) => ({
      ...n,
      collapsed: n.children.length > 0 && n.id !== EXPORT_DECISION_GROUP_ID && !expanded.has(n.id),
      children: this.applyExpanded(n.children, expanded),
    }));
  }

  private build(tree: DecisionTree | null, flow: ImportFlow | null, state: ImportTreeState): ImportModel {
    const meta = new Map<string, ImportNodeMeta>();
    const decisionNodes = new Map<string, string>();
    const nodes: ProcessTreeNode[] = [];
    const exportTree = this.direction() === 'export';
    if (flow && !tree && exportTree) {
      // Màn lập mới QĐ xuất: node nhóm + node QĐ chưa mã đang lập
      return { nodes: this.exportGroup([], flow, true, meta), meta, decisionNodes };
    }
    if (!(flow && tree)) {
      return { nodes, meta, decisionNodes };
    }

    let top = 0;
    const anchor = tree.chain.at(-1) ?? null;
    // Chuỗi cấp trên QĐ sinh nhánh; QĐ sinh nhánh (cuối chuỗi) dựng cùng các gốc ngang cấp bên dưới
    tree.chain.forEach((q, i) => {
      if (q === anchor) {
        return;
      }
      top += 1;
      const id = `qd-chain-${i + 1}`;
      if (q.expired) {
        // Bản đã bị thay thế: chỉ đọc, đứng ngay trước bản thay thế, không mở màn
        nodes.push(this.expiredNode(q, { id, level: 0, circleText: String(top), label: this.decisionLabel(q, flow) }));
        return;
      }
      nodes.push(this.decisionNode(q, { id, top }, flow, meta));
      decisionNodes.set(String(q.docHeaderId), id);
    });

    // Gốc ngang cấp (thay QĐ Cục — §4.3.2): mỗi gốc một node QĐ + bộ nhánh riêng, sắp theo docHeaderId
    for (const root of this.roots()) {
      const main = root.node === anchor;
      const rootId = main ? `qd-chain-${tree.chain.length}` : `qd-peer-${root.node?.docHeaderId}`;
      if (root.node) {
        top += 1;
        nodes.push(this.decisionNode(root.node, { id: rootId, top }, flow, meta));
        decisionNodes.set(String(root.node.docHeaderId), rootId);
      }
      root.branches.forEach((branch, ci) => {
        top += 1;
        const id = main ? `chi-cuc-${ci + 1}` : `${rootId}-chi-cuc-${ci + 1}`;
        const node = this.buildBranch(branch, { id, top, root }, flow, state, meta);
        const headId = meta.get(node.id)?.recordId;
        if (headId) {
          decisionNodes.set(headId, node.id);
        }
        nodes.push(node);
      });
    }
    if (exportTree) {
      return { nodes: this.exportGroup(nodes, flow, state.newDecision, meta), meta, decisionNodes };
    }
    return { nodes, meta, decisionNodes };
  }

  /**
   * Cây xuất: mọi Quyết định của đợt (chuỗi + nhánh Chi cục) là con của node nhóm "Quyết định/Công văn xuất hàng";
   * `withNew` = thêm node QĐ chưa mã đang lập ở cuối nhóm.
   */
  private exportGroup(
    children: ProcessTreeNode[],
    flow: ImportFlow,
    withNew: boolean,
    meta: Map<string, ImportNodeMeta>,
  ): ProcessTreeNode[] {
    const label = flow.labelByDocType[flow.branchDocType] || EXPORT_DECISION_GROUP_LABEL;
    const base: ImportNodeMeta = {
      parentId: EXPORT_DECISION_GROUP_ID,
      branchKey: null,
      chiCuc: null,
      giaoNvSo: null,
      stepKey: flow.branchStepKey,
      label,
      docTypeCode: flow.branchDocType,
      inspectionKind: null,
      hasRecord: false,
      recordId: null,
    };
    for (const child of children) {
      const m = meta.get(child.id);
      if (m) {
        meta.set(child.id, { ...m, parentId: EXPORT_DECISION_GROUP_ID });
      }
    }
    const kids = children.map((n) => this.shiftLevel(n));
    if (withNew) {
      kids.push(
        makeNode({ id: EXPORT_DECISION_NEW_ID, kind: 'decision', level: 1, circleText: String(kids.length + 1), label }),
      );
      meta.set(EXPORT_DECISION_NEW_ID, base);
    }
    meta.set(EXPORT_DECISION_GROUP_ID, { ...base, parentId: null });
    return [
      makeNode({
        id: EXPORT_DECISION_GROUP_ID,
        kind: 'group',
        level: 0,
        circleText: '1',
        label,
        // Quyết định xuất do cấp trên ban hành, nhập từ Quản lý văn bản — không tạo trong cây (md §4.3): nhóm không có "+"
        // và không có mục chuột phải "Thêm quyết định"
        canAdd: false,
        addTarget: null,
        stepKey: flow.branchStepKey,
        children: kids,
      }),
    ];
  }

  private shiftLevel(node: ProcessTreeNode): ProcessTreeNode {
    return { ...node, level: node.level + 1, children: node.children.map((c) => this.shiftLevel(c)) };
  }

  /** Nhãn node QĐ: nhãn cấp theo mã QĐ (treeLabel của bước BPMN khai mã đó — Thủ tướng Chính phủ, Bộ Tài chính…). */
  private decisionLabel(q: DecisionTreeNode, flow: ImportFlow): string {
    const typeLabel = (q.docTypeCode && flow.labelByDocType[q.docTypeCode]) || q.docNo || '';
    return this.direction() === 'export' ? this.exportDecisionLabel(q.attrs, typeLabel) : typeLabel;
  }

  /**
   * Node QĐ trong chuỗi / gốc cây: badge Trạng thái thực hiện, mở được màn QĐ. Gốc ngang cấp đã Hết hiệu lực vẫn mở được
   * (tra cứu) và giữ nhánh của nó, badge theo tên trạng thái BE.
   */
  private decisionNode(
    q: DecisionTreeNode,
    slot: { id: string; top: number },
    flow: ImportFlow,
    meta: Map<string, ImportNodeMeta>,
  ): ProcessTreeNode {
    const label = this.decisionLabel(q, flow);
    const badge = q.expired ? expiredBadge(q) : execBadge('import', toExec(q.executionStatus));
    meta.set(slot.id, {
      parentId: null,
      branchKey: null,
      chiCuc: null,
      giaoNvSo: null,
      stepKey: q.docTypeCode ?? '',
      label,
      docTypeCode: q.docTypeCode,
      inspectionKind: null,
      hasRecord: true,
      recordId: String(q.docHeaderId),
    });
    return makeNode({
      id: slot.id,
      kind: 'decision',
      level: 0,
      circleText: String(slot.top),
      circle: circleFromBadge(badge) ?? 'active',
      label,
      code: q.docNo,
      badge,
      navigable: true,
      stepKey: q.docTypeCode,
    });
  }

  /** Node từng QĐ của cây xuất: `QĐ/CV` + Đơn vị ban hành (§3.3); chưa có đơn vị thì giữ nhãn cũ. */
  private exportDecisionLabel(attrs: Record<string, string> | null | undefined, fallback: string): string {
    const org = attrs?.[EXPORT_DECISION_ORG_FIELD]?.trim();
    return org ? `${EXPORT_DECISION_NODE_PREFIX} ${org}` : fallback;
  }

  /**
   * Node chọn sẵn khi chưa bấm node nào: cây xuất ở màn lập mới QĐ ⇒ node QĐ chưa mã; còn lại node của bản ghi đang mở
   * (QĐ, hoặc chứng từ của nhánh như Biên bản tịnh kho mở từ danh sách bên ngoài).
   */
  private defaultSelection(): string | null {
    const model = this.model();
    if (!this.tree()) {
      return this.direction() === 'export' && model.meta.has(EXPORT_DECISION_NEW_ID) ? EXPORT_DECISION_NEW_ID : null;
    }
    const focus = this.focusRecord();
    if (!focus) {
      return null;
    }
    const decision = model.decisionNodes.get(focus);
    if (decision) {
      return decision;
    }
    for (const [id, m] of model.meta) {
      if (m.recordId === focus) {
        return id;
      }
    }
    return null;
  }

  private buildBranch(
    branch: DecisionTreeBranch,
    slot: { id: string; top: number; root: TreeRoot },
    flow: ImportFlow,
    state: ImportTreeState,
    meta: Map<string, ImportNodeMeta>,
  ): ProcessTreeNode {
    const { id, top, root } = slot;
    const name = branch.branchName || (branch.branchUnitId ? `Chi cục #${branch.branchUnitId}` : '');
    const branchKey = this.branchKey(branch, root);
    const importTree = this.direction() === 'import';
    if (importTree && (branch.started === false || branch.readOnly)) {
      return this.notStartedBranch(branch, { id, top, name, branchKey }, flow, meta);
    }
    // Bỏ bản Hết hiệu lực — văn bản mở nhánh là bản đang hiệu lực
    const current = branch.decisions.filter((d) => !d.expired);
    const head = this.branchHead(current, flow);
    const nodeLabel = this.direction() === 'export' ? this.exportDecisionLabel(head?.attrs, name) : name;
    const headNo = state.giaoNv[branchKey] || head?.docNo || null;
    if (!importTree && branch.started === false && head) {
      return this.unopenedExportBranch(head, { id, top, name, branchKey, label: nodeLabel }, flow, meta);
    }
    // Chứng từ lấy số QĐ giao nhiệm vụ của nhánh nếu có (điều chuyển nội bộ: QĐ ĐC nội bộ → QĐ giao NV), không thì QĐ
    // đầu nhánh; nhánh không bắt buộc QĐ đầu nhánh (kiểm kê, điều chuyển) mà Chi cục chưa ra QĐ riêng thì QĐ sinh nhánh
    const assignNo = this.assignDecisionNo(branch, current);
    const giaoNv = assignNo || headNo || (flow.branchHeadOptional ? root.node?.docNo || null : null);
    const done = !!state.ended[branchKey];
    // Xuất: nhánh quá hạn chỉ xem toàn bộ (BR9b) — mất ⊕, form khoá, node QĐ gắn 🔒
    const overdue = !importTree && !!branch.overdue && !done;
    // Nhập: nhánh đã bắt đầu là Đang thực hiện (0-thiet-ke-tong-quan.md §4.3.1); xuất theo QĐ đầu nhánh
    const exec = importTree ? ('DangTH' as const) : toExec(head?.executionStatus);
    const shownExec = done ? ('DaTH' as const) : exec;
    const badge: ProcessTreeBadge = overdue
      ? { labelKey: 'processTree.overdue.badge', tone: 'rejected' }
      : execBadge('import', shownExec);
    // Nhập: "+" ở node Chi cục chỉ là nút Bắt đầu — đã bắt đầu thì không còn "+", QĐ giao nhiệm vụ lập ở màn Quản lý
    // văn bản rồi tự gắn vào nhánh (prototype lt-dau-thau-workflow-common.js:1337-1344). Xuất: "+" lập QĐ đầu nhánh
    const canAdd = !(importTree || headNo || done || overdue);
    const headRecordId = head ? String(head.docHeaderId) : null;
    const branchCtx: BranchContext = {
      parentId: id,
      branchKey,
      chiCuc: name,
      giaoNvSo: giaoNv,
      ...(importTree && branch.branchKey?.trim() ? { decisionLocked: true } : {}),
    };
    const build: BranchBuild = {
      state,
      locked: done || overdue,
      records: this.branchRecords(branch, done),
      ctx: branchCtx,
      meta,
      lockedTypes: new Set(branch.lockedDocTypes ?? []),
      storehouses: branch.stocktakeStorehouses ?? [],
    };

    const children = this.buildBranchChildren(branch, id, flow, build, done, headRecordId);

    meta.set(id, {
      parentId: null,
      branchKey,
      chiCuc: name,
      giaoNvSo: headNo,
      stepKey: flow.branchStepKey,
      label: name,
      docTypeCode: flow.branchDocType,
      inspectionKind: null,
      hasRecord: !!headNo,
      recordId: headRecordId,
      branchUnitId: branch.branchUnitId != null ? String(branch.branchUnitId) : null,
    });
    return makeNode({
      id,
      kind: 'branch',
      level: 0,
      circleText: String(top),
      circle: circleFromBadge(badge) ?? 'active',
      label: nodeLabel,
      code: headNo,
      badge,
      navigable: !!headNo,
      docGroup: canAdd,
      canAdd,
      addTarget: this.docTypeName(flow.branchDocType),
      stepKey: flow.branchStepKey,
      children,
    });
  }

  private buildBranchChildren(
    branch: DecisionTreeBranch,
    id: string,
    flow: ImportFlow,
    build: BranchBuild,
    done: boolean,
    headRecordId: string | null,
  ): ProcessTreeNode[] {
    const children: ProcessTreeNode[] = branch.decisions
      .filter((d) => d.expired)
      .map((d) =>
        this.expiredNode(d, {
          id: `${id}-expired-${d.docHeaderId}`,
          level: 1,
          circleText: '',
          label: d.attrs?.[IMPORT_DECISION_KIND_FIELD] || (d.docTypeCode && flow.labelByDocType[d.docTypeCode]) || '',
        }),
      );

    const context = branch.conditionContext ?? {};
    const block = this.branchBlock(flow, context);
    const beforeFinish = block.filter((item) => !item.afterFinish);
    const afterFinish = block.filter((item) => item.afterFinish);

    beforeFinish.forEach((item, bi) => {
      this.appendBranchStepItem(children, item, String(bi + 1), id, build, done);
    });

    this.appendSupplementaryDecisions(branch, id, flow, build, children);

    // Kết thúc nằm trước các bước hậu kỳ được khai bằng BRANCH_FINISHED=true trong BPMN.
    const end = this.endNode();
    const endId = `${id}-ket-thuc`;
    if (branchConditionMatches(flow.finishWhen, context)) {
      children.push(
        makeNode({
          id: endId,
          kind: 'end',
          level: 1,
          circleText: String(beforeFinish.length + 1),
          circle: done ? 'completed' : 'active',
          label: end.label,
          badge: done ? execBadge('import', 'DaTH') : null,
          navigable: true,
          stepKey: end.stepKey,
        }),
      );
    }
    build.meta.set(endId, {
      ...build.ctx,
      stepKey: end.stepKey,
      label: end.label,
      docTypeCode: null,
      inspectionKind: null,
      hasRecord: false,
      recordId: headRecordId,
    });

    afterFinish.forEach((item, index) => {
      this.appendBranchStepItem(children, item, String(beforeFinish.length + 1 + index), id, build, done);
    });
    children.forEach((child, index) => {
      child.circleText = String(index + 1);
    });

    return children;
  }

  private appendBranchStepItem(
    children: ProcessTreeNode[],
    item: ImportFlow['block'][number],
    circleText: string,
    id: string,
    build: BranchBuild,
    done: boolean,
  ): void {
    const itemBuild = item.afterFinish ? { ...build, locked: !done } : build;
    if (item.type === 'qlcl') {
      const groupId = `${id}-${item.stepKey}`;
      const groupBuild: BranchBuild = { ...itemBuild, ctx: { ...build.ctx, parentId: groupId } };
      const kids = item.children.map((ch, k) =>
        this.docNode(
          { id: `${groupId}-${ch.stepKey}`, level: 2, circleText: String(k + 1), inGroup: true },
          item.afterFinish ? { ...ch, afterFinish: true } : ch,
          groupBuild,
        ),
      );
      children.push(makeNode({ id: groupId, kind: 'group', level: 1, circleText, label: item.label, children: kids }));
      build.meta.set(groupId, {
        ...build.ctx,
        stepKey: item.stepKey,
        label: item.label,
        docTypeCode: null,
        inspectionKind: null,
        hasRecord: false,
        recordId: null,
        afterFinish: item.afterFinish,
      });
      return;
    }
    const slot: DocSlot = { id: `${id}-${item.stepKey}`, level: 1, circleText, inGroup: false };
    const storehouses = this.storehousesOf(item, itemBuild.storehouses);
    children.push(
      storehouses.length ? this.storehouseStepNode(slot, item, itemBuild, storehouses) : this.docNode(slot, item, itemBuild),
    );
  }

  /**
   * Bước lập theo từng nhà kho (BA chốt vòng 8 Q32): nhánh kiểm kê có `stocktakeStorehouses` và `treeWhen` của bước khớp
   * ngữ cảnh RIÊNG của ít nhất một nhà kho (BE: `STOCKTAKE_HAS_DIFFERENCE` theo nhà kho). Bước không `treeWhen` hoặc
   * điều kiện cần khoá cấp nhánh (vd `STOCKTAKE_RESOLUTION_APPROVED`) không tách. Không khai mã chứng từ nào ở FE.
   */
  private storehousesOf(step: ImportStepItem, storehouses: StocktakeStorehouse[]): StocktakeStorehouse[] {
    if (!(step.treeWhen?.trim() && storehouses.length)) {
      return [];
    }
    return storehouses.filter((s) => branchConditionMatches(step.treeWhen, s.conditionContext ?? {}));
  }

  /**
   * Node bước theo nhà kho: mỗi nhà kho một dòng (nhãn = tên nhà kho), bản ghi gắn theo `storehouseId`; lập mới điền sẵn
   * nhà kho. Bản ghi của bước không thuộc dòng nào (BE cũ chưa trả nhà kho / nhà kho không còn khớp) vẫn hiện, chỉ xem.
   */
  private storehouseStepNode(
    slot: DocSlot,
    step: ImportStepItem,
    build: BranchBuild,
    storehouses: StocktakeStorehouse[],
  ): ProcessTreeNode {
    const { id, level, circleText } = slot;
    const ids = new Set(storehouses.map((s) => s.storehouseId));
    const own = (r: BranchRecord): boolean => r.docTypeCode === step.docTypeCode;
    const ctx: BranchContext = { ...build.ctx, parentId: id };
    const kids = storehouses.map((s, k) =>
      this.docNode(
        { id: `${id}-sh-${s.storehouseId}`, level: level + 1, circleText: `${circleText}.${k + 1}`, inGroup: true },
        { ...step, label: s.storehouseName || s.storehouseId },
        {
          ...build,
          ctx,
          records: build.records.filter((r) => !own(r) || r.storehouseId === s.storehouseId),
          prefill: { [IMPORT_STOREHOUSE_FIELD]: s.storehouseId },
          // Nhà kho đã có BC còn hiệu lực ⇒ ẩn ⊕ loại đó ở riêng dòng nhà kho (dòng khác vẫn lập được)
          lockedTypes: new Set([...build.lockedTypes, ...(s.lockedDocTypes ?? [])]),
        },
      ),
    );
    const stray = build.records.filter((r) => own(r) && !(r.storehouseId && ids.has(r.storehouseId)));
    stray.forEach((r, k) => {
      const recId = this.apiRecordId(id, String(r.docHeaderId));
      const badge = recordBadge(r);
      build.meta.set(recId, {
        ...ctx,
        stepKey: step.stepKey,
        label: step.label,
        docTypeCode: step.docTypeCode,
        inspectionKind: step.inspectionKind,
        hasRecord: true,
        recordId: String(r.docHeaderId),
      });
      kids.push(
        makeNode({
          id: recId,
          kind: 'record',
          level: level + 1,
          circleText: `${circleText}.${storehouses.length + k + 1}`,
          circle: circleFromBadge(badge) ?? 'active',
          label: step.label,
          code: r.docNo || `#${r.docHeaderId}`,
          badge,
          navigable: true,
          stepKey: step.stepKey,
        }),
      );
    });
    build.meta.set(id, {
      ...build.ctx,
      stepKey: step.stepKey,
      label: step.label,
      docTypeCode: step.docTypeCode,
      inspectionKind: step.inspectionKind,
      afterFinish: step.afterFinish,
      hasRecord: false,
      recordId: null,
    });
    return makeNode({
      id,
      kind: 'doc',
      level,
      circleText,
      circle: kids.some((n) => n.code) ? 'completed' : 'active',
      label: step.label,
      docGroup: true,
      stepKey: step.stepKey,
      children: kids,
    });
  }


  /**
   * QĐ đầu nhánh = văn bản mở nhánh BE đã ghép theo 3 khoá; BE bản cũ (không gửi cờ) thì QĐ mang mã của GROUP nhánh
   * trong BPMN (vd QDGNVDK).
   */
  private branchHead(
    current: DecisionTreeBranch['decisions'],
    flow: ImportFlow,
  ): DecisionTreeBranch['decisions'][number] | undefined {
    if (current.some((d) => d.branchOpening !== undefined)) {
      return current.find((d) => d.branchOpening);
    }
    return current.find((d) => d.docTypeCode === flow.branchDocType);
  }

  /** Khối bước hiện của nhánh; bước lập sau mốc Kết thúc (BPMN hoặc cấu hình BE) đánh dấu để đặt sau node Kết thúc. */
  private branchBlock(flow: ImportFlow, context: Record<string, string>): ImportBlockItem[] {
    const afterTypes = new Set(this.tree()?.afterFinishDocTypes ?? []);
    return visibleBranchBlock(flow, context).map((item) => markAfterFinish(item, afterTypes));
  }

  /** Số QĐ giao nhiệm vụ của nhánh — trong QĐ của nhánh, hoặc là văn bản phụ (điều chuyển nội bộ, BA 1.2). */
  private assignDecisionNo(branch: DecisionTreeBranch, current: DecisionTreeBranch['decisions']): string | null {
    const isAssign = (d: DecisionTreeBranch['decisions'][number]): boolean =>
      d.attrs?.[IMPORT_DECISION_KIND_FIELD] === IMPORT_ASSIGN_DECISION_KIND;
    return (current.find(isAssign) ?? branch.supplementaryDecisions?.find(isAssign))?.docNo ?? null;
  }

  private appendSupplementaryDecisions(
    branch: DecisionTreeBranch,
    id: string,
    flow: ImportFlow,
    build: BranchBuild,
    children: ProcessTreeNode[],
  ): void {
    // Văn bản phụ đầu nhánh đứng ngay sau các node Hết hiệu lực; QĐ xử lý chênh lệch đứng sau BB / BC kiểm kê.
    // Nhiều văn bản đầu nhánh cùng loại (vd nhiều QĐ nhập kho — chốt BA 1.5): bản đầu là node, các bản sau là node con
    let leadingAt = branch.decisions.filter((d) => d.expired).length;
    const leadingByKind = new Map<string, ProcessTreeNode>();
    for (const decision of branch.supplementaryDecisions ?? []) {
      const decisionId = `${id}-supplement-${decision.docHeaderId}`;
      const label = decision.attrs?.[IMPORT_DECISION_KIND_FIELD] || 'Quyết định';
      const first = decision.leading ? leadingByKind.get(label) : undefined;
      if (first) {
        first.children.push(makeNode({ id: decisionId, kind: 'record', level: 2,
          circleText: String(first.children.length + 1), label, code: decision.docNo, navigable: true }));
      } else {
        const insertAt = decision.leading ? leadingAt++ : Math.min(2, children.length);
        const node = makeNode({ id: decisionId, kind: 'record', level: 1,
          circleText: String(insertAt + 1), label, code: decision.docNo, navigable: true });
        children.splice(insertAt, 0, node);
        if (decision.leading) {
          leadingByKind.set(label, node);
        }
      }
      build.meta.set(decisionId, { ...build.ctx, stepKey: flow.branchStepKey, label,
        docTypeCode: decision.docTypeCode, inspectionKind: null,
        hasRecord: true, recordId: String(decision.docHeaderId) });
    }
  }

  /**
   * Nhánh nhập chưa "Bắt đầu thực hiện nhập hàng": chỉ node Chi cục, "+" là nút Bắt đầu (0-thiet-ke-tong-quan.md:308). Văn bản
   * mở nhánh đã có (vd QĐ Chi cục tự phát sinh đứng gốc) nằm trên chính node — mang số, bấm mở QĐ (§4.3.2).
   * `readOnly` (Chi cục có ở cả QĐ Cục cũ, BA chốt vòng 7): node chỉ đọc, không ⊕; bấm báo nhánh đang nhập trên QĐ cũ.
   */
  private notStartedBranch(
    branch: DecisionTreeBranch,
    slot: { id: string; top: number; name: string; branchKey: string },
    flow: ImportFlow,
    meta: Map<string, ImportNodeMeta>,
  ): ProcessTreeNode {
    const { id, top, name, branchKey } = slot;
    const readOnly = !!branch.readOnly;
    const head = this.branchHead(
      branch.decisions.filter((d) => !d.expired),
      flow,
    );
    meta.set(id, {
      parentId: null,
      branchKey,
      chiCuc: name,
      giaoNvSo: null,
      stepKey: flow.branchStepKey,
      label: name,
      docTypeCode: head?.docTypeCode ?? flow.branchDocType,
      inspectionKind: null,
      hasRecord: !!head,
      recordId: head ? String(head.docHeaderId) : null,
      branchUnitId: branch.branchUnitId != null ? String(branch.branchUnitId) : null,
      notStarted: true,
      startBlocked: branch.startBlockedReason ?? null,
      ...(readOnly ? { readOnlyBranch: true } : {}),
    });
    const badge: ProcessTreeBadge = readOnly
      ? { labelKey: '', label: importContinuedLabel(branch.continuedOnDocNo), tone: 'canceled' }
      : execBadge('import', 'ChuaTH');
    return makeNode({
      id,
      kind: 'branch',
      level: 0,
      circleText: String(top),
      circle: readOnly ? 'inactive' : (circleFromBadge(badge) ?? 'active'),
      label: name,
      code: head?.docNo ?? null,
      badge,
      navigable: !!head,
      inactive: readOnly,
      docGroup: !readOnly,
      canAdd: !readOnly,
      addTarget: readOnly ? null : IMPORT_START_LABEL,
      stepKey: flow.branchStepKey,
    });
  }

  /**
   * Nhánh xuất chưa mở bộ hồ sơ: chỉ node QĐ cấp Chi cục (bấm vẫn mở QĐ), "+" = Hiển thị bộ hồ sơ đi kèm
   * (quyet-dinh-xuat-giao-nhiem-vu.md:71). Trạng thái theo chính QĐ — mở hồ sơ không đổi trạng thái (§6.1).
   */
  private unopenedExportBranch(
    head: DecisionTreeBranch['decisions'][number],
    slot: { id: string; top: number; name: string; branchKey: string; label: string },
    flow: ImportFlow,
    meta: Map<string, ImportNodeMeta>,
  ): ProcessTreeNode {
    const { id, top, name, branchKey, label } = slot;
    meta.set(id, {
      parentId: null,
      branchKey,
      chiCuc: name,
      giaoNvSo: head.docNo,
      stepKey: flow.branchStepKey,
      label: name,
      docTypeCode: flow.branchDocType,
      inspectionKind: null,
      hasRecord: true,
      recordId: String(head.docHeaderId),
      notStarted: true,
    });
    const badge = execBadge('import', toExec(head.executionStatus));
    return makeNode({
      id,
      kind: 'branch',
      level: 0,
      circleText: String(top),
      circle: circleFromBadge(badge) ?? 'active',
      label,
      code: head.docNo,
      badge,
      navigable: true,
      docGroup: true,
      canAdd: true,
      addTarget: EXPORT_OPEN_LABEL,
      stepKey: flow.branchStepKey,
    });
  }

  /** Node Quyết định Hết hiệu lực: chỉ đọc, không mở màn, không "+", badge theo tên trạng thái BE trả. */
  private expiredNode(
    decision: DecisionTreeNode,
    slot: { id: string; level: number; circleText: string; label: string },
  ): ProcessTreeNode {
    return makeNode({
      ...slot,
      kind: 'record',
      circle: 'inactive',
      code: decision.docNo,
      badge: expiredBadge(decision),
    });
  }

  /** Mở sẵn nhánh vừa "Bắt đầu thực hiện nhập hàng" để thấy ngay bộ chứng từ (như prototype). */
  expand(nodeId: string): void {
    this.setExpanded(new Set([...(this.expandedIds() ?? this.defaultOpen()), nodeId]));
  }

  /**
   * Quyết định sinh nhánh + Chi cục của node nhánh chưa bắt đầu — facade gọi BE Bắt đầu thực hiện.
   * Xuất: chính QĐ cấp Chi cục của node (mở bộ hồ sơ), không cần Chi cục.
   */
  startTarget(nodeId: string): { anchorId: number; branchUnitId: number | null } | null {
    const meta = this.model().meta.get(nodeId);
    if (this.direction() === 'export') {
      const headId = Number(meta?.recordId);
      return meta?.notStarted && headId ? { anchorId: headId, branchUnitId: null } : null;
    }
    if (!meta?.notStarted || meta.readOnlyBranch) {
      return null;
    }
    const branch = this.branchByKey(meta.branchKey);
    const anchorId = branch ? this.rootOf(branch)?.node?.docHeaderId : undefined;
    const branchUnitId = Number(meta.branchUnitId) || null;
    const startId = Number(branch?.startDocHeaderId) || null;
    if (startId) {
      // BE chỉ đích: QĐ sinh nhánh ⇒ cần Chi cục; QĐ Chi cục tự phát sinh (khác gốc cây, vd căn cứ QĐ kiểm kê từ Cục) ⇒
      // ghi trên chính nó, Chi cục có thể rỗng
      return startId !== anchorId || branchUnitId ? { anchorId: startId, branchUnitId } : null;
    }
    if (anchorId) {
      return branchUnitId ? { anchorId, branchUnitId } : null;
    }
    // Chuỗi rỗng = QĐ Chi cục tự phát sinh đứng gốc (QĐ ĐCNB Chi cục, QĐ kiểm kê): ⊕ ghi trên chính QĐ mở nhánh (BE
    // start-execution: id = QĐ đó, branchUnitId = Chi cục của nhánh — có thể rỗng khi BE không suy được)
    const headId = Number(meta.recordId);
    return headId ? { anchorId: headId, branchUnitId } : null;
  }

  /** QĐ của nhánh (vd QĐ nhập kho — BE trả trong `decisions`) và chứng từ của nhánh, cùng một nguồn để gắn vào bước. */
  private branchRecords(branch: DecisionTreeBranch, done: boolean): BranchRecord[] {
    const decisions = branch.decisions.filter((d) => !d.expired).map(
      (d): BranchRecord => ({
        docHeaderId: d.docHeaderId,
        docNo: d.docNo,
        docTypeCode: d.docTypeCode,
        inspectionKind: null,
        status: null,
        exec: done ? 'DaTH' : toExec(d.executionStatus),
        progress: null,
      }),
    );
    const docs = (branch.docs ?? []).map(
      (d): BranchRecord => ({
        docHeaderId: d.docHeaderId,
        docNo: d.docNo,
        docTypeCode: d.docTypeCode,
        inspectionKind: d.inspectionKind ?? null,
        status: normalizeDocStatus(d.approvalStatus) ?? 'DuThao',
        exec: null,
        // Nhập hàng vào kho: trạng thái theo serial (Đang nhập / Hoàn thành), không theo vòng đời văn bản (md §4.3)
        progress: progressBadge(d),
        storehouseId: d.storehouseId ?? null,
      }),
    );
    return [...decisions, ...docs];
  }

  /**
   * Bước cấp 1: nhóm chứa các bản ghi con (1.1, 1.2…) — "+" thêm bản ghi, bấm dòng để thu/mở.
   * Con của nhóm: một bản ghi hiện ngay trên node, không có node con, luôn mở được màn. Nhánh có từ 2 bản ghi
   * trở lên (vd nhiều BB bàn giao kho, mỗi ngăn một biên bản) thì vẽ như bước cấp 1 để không bản ghi nào bị khuất.
   */
  private docNode(slot: DocSlot, step: ImportStepItem, build: BranchBuild): ProcessTreeNode {
    const { id, level, circleText, inGroup } = slot;
    const { state, locked, records, ctx: branchCtx, meta } = build;
    // Loại lập nhiều bản: node nhóm, thêm luôn được; loại khác một bản / nhánh — dữ liệu cũ lỡ có nhiều bản thì tách
    // nhóm để xem, không cho thêm (quy-uoc-ql-nk.md §Tiến trình)
    const multiType = this.isMultiRecord(step.docTypeCode, inGroup);
    const inline = !multiType && this.recordsOf(id, step, false, records, state).length <= 1;
    const recs = this.recordsOf(id, step, inline, records, state);
    const stepMeta = {
      ...branchCtx,
      stepKey: step.stepKey,
      label: step.label,
      docTypeCode: step.docTypeCode,
      inspectionKind: step.inspectionKind,
      afterFinish: step.afterFinish,
      ...(step.noSignChain ? { noSignChain: true } : {}),
      ...(build.prefill ? { prefill: build.prefill } : {}),
    };
    // BE khoá ⊕ loại chứng từ này trong nhánh (vd BB kiểm kê khi đã có BC kiểm kê Chờ duyệt / Đã duyệt — vòng 8 Q9)
    const addLocked = locked || build.lockedTypes.has(step.docTypeCode);
    if (inline) {
      const rec = recs[0];
      const hasRecord = !!rec?.code;
      const badge = rec?.code ? recordBadge(rec) : null;
      meta.set(id, { ...stepMeta, hasRecord, recordId: rec?.recordId ?? null });
      return makeNode({
        id,
        kind: 'doc',
        level,
        circleText,
        circle: circleFromBadge(badge) ?? 'active',
        label: step.label,
        code: rec?.code ?? null,
        badge,
        navigable: true,
        canAdd: !(hasRecord || addLocked),
        addTarget: step.label,
        stepKey: step.stepKey,
      });
    }
    meta.set(id, { ...stepMeta, hasRecord: false, recordId: null });
    const children = recs.map((rec, k) => {
      const badge = rec.code ? recordBadge(rec) : null;
      meta.set(rec.id, { ...stepMeta, parentId: id, hasRecord: !!rec.code, recordId: rec.recordId });
      return makeNode({
        id: rec.id,
        kind: 'record',
        level: level + 1,
        circleText: `${circleText}.${k + 1}`,
        circle: circleFromBadge(badge) ?? 'active',
        label: step.label,
        code: rec.code,
        badge,
        navigable: true,
        stepKey: step.stepKey,
      });
    });
    return makeNode({
      id,
      kind: 'doc',
      level,
      circleText,
      // Đã có bản ghi con → vòng tròn đỏ đặc, nhãn đỏ (is-doc-filled); chưa có → chữ xám
      circle: children.length ? 'completed' : 'active',
      label: step.label,
      docGroup: true,
      canAdd: multiType && !addLocked,
      addTarget: step.label,
      stepKey: step.stepKey,
      children,
    });
  }

  /**
   * Bản ghi của bước = bản ghi API cùng mã loại chứng từ (bước thuộc nhóm `appliesWhen` thì cùng cả Loại kiểm tra;
   * chưa có Loại kiểm tra coi như Trước khi nhập kho) + bản ghi lập trong phiên chưa có ở API.
   */
  private recordsOf(
    stepId: string,
    step: ImportStepItem,
    inline: boolean,
    records: BranchRecord[],
    state: ImportTreeState,
  ): DocRecord[] {
    const fromApi: DocRecord[] = records
      .filter(
        (r) =>
          r.docTypeCode === step.docTypeCode &&
          (step.inspectionKind === null || (r.inspectionKind || IMPORT_DEFAULT_INSPECTION_KIND) === step.inspectionKind),
      )
      .map((r) => ({
        id: inline ? stepId : this.apiRecordId(stepId, String(r.docHeaderId)),
        code: r.docNo || `#${r.docHeaderId}`,
        status: r.status,
        exec: r.exec,
        recordId: String(r.docHeaderId),
        progress: r.progress,
      }));
    const known = new Set(fromApi.map((r) => r.recordId));
    const session = (state.docs[stepId] ?? [])
      .filter((r) => !(r.recordId && known.has(r.recordId)))
      // Bản ghi lập ngay trên node (id = id bước) mà bước đã tách thành nhóm: đổi id để không trùng node nhóm
      .map((r) => (!inline && r.id === stepId ? { ...r, id: this.apiRecordId(stepId, r.recordId ?? 'moi') } : r));
    return [...fromApi, ...session];
  }

  /** Loại chứng từ lập nhiều bản theo cấu hình BE; BE bản cũ (không gửi danh sách) thì bước ngoài nhóm là nhiều bản. */
  private isMultiRecord(docTypeCode: string, inGroup: boolean): boolean {
    const types = this.tree()?.multiRecordDocTypes;
    return types ? types.includes(docTypeCode) : !inGroup;
  }

  private apiRecordId(stepId: string, docHeaderId: string): string {
    return `${stepId}-d-${docHeaderId}`;
  }
}
