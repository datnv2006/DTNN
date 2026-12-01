/** Facade cây tiến trình — chỗ duy nhất component gọi vào: ngữ cảnh, store dùng chung nhập/xuất, thao tác trên cây. */
import { computed, Injectable, inject, signal } from '@angular/core';
import { FacadeRegistry } from '@core/base/facade-registry';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { catchError, map, type Observable, of } from 'rxjs';
import type {
  FinishShortfall,
  ProcessTreeDirection,
  ProcessTreeNode,
  TreeAction,
  TreeOpenTarget,
} from './dto/process-tree.dto';
import { importFlowOf, stepDocType } from './process-tree.util';
import { ImportTreeStore } from './store/import-tree.store';

const NONE: TreeAction = { type: 'none' };

/** Trạng thái nạp BPMN của quy trình. */
type FlowStatus = 'loading' | 'ready' | 'noBpmn' | 'noGrid';

@Injectable()
export class ProcessTreeFacade extends FacadeRegistry {
  /** Store dùng chung cho cả chiều nhập và xuất: chuỗi QĐ + nhánh từ BE, khối bước dưới nhánh từ BPMN. */
  private readonly store = inject(ImportTreeStore);
  private readonly documentService = inject(DocumentDynamicService);
  /** Quyết định trang chứa đang mở — gốc để nạp chuỗi + nhánh. */
  private readonly decisionId = signal<number | null>(null);
  private readonly flowStatus = signal<FlowStatus>('loading');
  private suppliedProcessKey: string | null = null;

  readonly direction = signal<ProcessTreeDirection>('import');
  /** Quy trình của tổ hợp Loại hàng × Hình thức do trang chứa chọn (cây dựng khối bước theo BPMN của quy trình này). */
  readonly processKey = signal<string | null>(null);
  /** Tên hiển thị của quy trình (lấy từ flowName trong WfDefinition). */
  readonly processName = signal<string | null>(null);

  /** Nạp cây từ BE lỗi — panel báo và cho thử lại, không để cây trống giống "chưa mở Quyết định nào". */
  readonly treeError = signal(false);

  /** Khoá dịch thông báo khi quy trình chưa dựng được cây (tham số `processKey`); null = dựng được. */
  readonly unsupportedKey = computed<string | null>(() => {
    if (!this.processKey()) {
      return 'processTree.unsupported.noProcess';
    }
    const status = this.flowStatus();
    if (status === 'noBpmn') {
      return 'processTree.unsupported.noBpmn';
    }
    return status === 'noGrid' ? 'processTree.unsupported.noGridBranch' : null;
  });

  /** Cây đang chờ BPMN của quy trình. */
  readonly flowLoading = computed(() => !!this.processKey() && this.flowStatus() === 'loading');

  readonly nodes = computed<ProcessTreeNode[]>(() => (this.unsupportedKey() ? [] : this.store.nodes()));
  readonly selectedId = computed(() => (this.unsupportedKey() ? null : this.store.selectedId()));

  init(): void {
    this.reload();
  }

  destroy(): void {
    this.treeError.set(false);
    this.store.reset();
  }

  setDirection(direction: ProcessTreeDirection): void {
    if (direction !== this.direction()) {
      this.direction.set(direction);
      this.store.setDirection(direction);
      this.reload();
    }
  }

  /** Quy trình đổi ⇒ nạp lại BPMN rồi dựng lại cây nhập. */
  setProcessKey(processKey: string | null): void {
    this.suppliedProcessKey = processKey;
    if (processKey === this.processKey()) {
      return;
    }
    this.processKey.set(processKey);
    this.loadFlow();
    this.reload();
  }

  /** Quyết định đang mở ở trang chứa; null = bỏ cây. */
  loadDecision(id: number | null): void {
    this.decisionId.set(id);
    this.store.focus(id);
    this.refreshTree();
  }

  /** Nạp lại chuỗi + nhánh từ BE (sau khi lưu chứng từ / Kết thúc nhập, xuất hàng). */
  refreshTree(): void {
    const id = this.decisionId();
    this.treeError.set(false);
    if (!id) {
      this.store.applyTree(null);
      return;
    }
    this.documentService.getDecisionTree(id).subscribe({
      next: (tree) => {
        if (this.decisionId() === id) {
          if (!this.suppliedProcessKey && tree.processKey && tree.processKey !== this.processKey()) {
            this.processKey.set(tree.processKey);
            this.loadFlow();
          }
          this.store.applyTree(tree);
        }
      },
      error: () => {
        // Chỉ xử lý lỗi của Quyết định đang mở — lời gọi cũ trả lỗi muộn không được xoá cây của Quyết định mới
        if (this.decisionId() === id) {
          this.store.applyTree(null);
          this.treeError.set(true);
        }
      },
    });
  }

  activate(nodeId: string): TreeAction {
    return this.unsupportedKey() ? NONE : this.store.activate(nodeId);
  }

  nextStep(recordId: number): TreeAction {
    return this.unsupportedKey() ? NONE : this.store.nextStep(recordId);
  }

  toggle(nodeId: string): void {
    if (!this.unsupportedKey()) {
      this.store.toggle(nodeId);
    }
  }

  add(nodeId: string): TreeAction {
    return this.unsupportedKey() ? NONE : this.store.add(nodeId);
  }

  saved(values: Record<string, unknown> | null, recordId?: string | null): TreeOpenTarget | null {
    return this.unsupportedKey() ? null : this.store.saved(values, recordId);
  }

  /**
   * Kết thúc nhập/xuất hàng của nhánh qua BE (`finish-execution` trên QĐ đầu nhánh) rồi nạp lại cây —
   * trạng thái thật do BE suy ra.
   */
  confirmEnd(nodeId: string, done?: (ok: boolean, message?: string) => void, reason?: string | null): void {
    const target = this.store.endTarget(nodeId);
    if (!target) {
      done?.(false);
      return;
    }
    this.documentService.finishExecution(target.id, reason, target.branchUnitId).subscribe({
      next: () => {
        this.store.confirmEnd(nodeId);
        this.refreshTree();
        done?.(true);
      },
      error: (err) => {
        this.refreshTree();
        done?.(false, err?.error?.message);
      },
    });
  }

  /** Thông báo quá hạn của nhánh chứa node đang chọn — hiện phía trên cây (md §6.4); `null` khi chưa quá hạn. */
  readonly overdueNotice = computed(() => this.store.overdueNoticeOf(this.store.selectedId()));

  /** "Mở lại hồ sơ xuất hàng" của nhánh có node Kết thúc `nodeId` (BE gỡ mốc Kết thúc trên QĐ đầu nhánh) rồi nạp lại cây. */
  reopen(nodeId: string, done?: (ok: boolean, message?: string) => void): void {
    const target = this.store.endTarget(nodeId);
    if (!target) {
      done?.(false);
      return;
    }
    this.documentService.reopenExecution(target.id).subscribe({
      next: () => {
        this.refreshTree();
        done?.(true);
      },
      error: (err) => {
        this.refreshTree();
        done?.(false, err?.error?.message);
      },
    });
  }

  /**
   * "Bắt đầu thực hiện nhập hàng" cho node Chi cục `nodeId` (BE ghi trên QĐ sinh nhánh) / "Hiển thị bộ hồ sơ đi kèm" ở
   * QĐ xuất cấp Chi cục (BE ghi trên chính QĐ đó) rồi nạp lại cây.
   */
  startBranch(nodeId: string, done?: (ok: boolean, message?: string) => void): void {
    const target = this.store.startTarget(nodeId);
    if (!target) {
      done?.(false);
      return;
    }
    this.documentService.startBranchExecution(target.anchorId, target.branchUnitId).subscribe({
      next: () => {
        // Id node nhánh giữ nguyên sau khi nạp lại cây — mở sẵn để thấy bộ chứng từ vừa sinh
        this.store.expand(nodeId);
        this.refreshTree();
        done?.(true);
      },
      error: (err) => {
        this.refreshTree();
        done?.(false, err?.error?.message);
      },
    });
  }

  /**
   * Đối chiếu chỉ tiêu của nhánh nhập trước khi Kết thúc (BE `finish-execution/check` trên QĐ đầu nhánh). Lỗi hoặc
   * nhánh chưa có QĐ ⇒ không thiếu: BE vẫn chặn khi Kết thúc nếu thiếu lý do.
   */
  checkEnd(nodeId: string): Observable<FinishShortfall[]> {
    return this.checkEndState(nodeId).pipe(map((state) => state.shortfalls));
  }

  /**
   * Như {@link checkEnd}, kèm `blockedReason` — câu BE sẽ trả nếu Kết thúc ngay (chiều nhập: còn Dự thảo / Chờ duyệt, NHVK
   * Đang nhập, thiếu BC kiểm kê… theo luật bật ở BE). Xuất / BE cũ không trả ⇒ null, popup như trước.
   */
  checkEndState(nodeId: string): Observable<{ shortfalls: FinishShortfall[]; blockedReason: string | null }> {
    const none = { shortfalls: [] as FinishShortfall[], blockedReason: null };
    const target = this.store.endTarget(nodeId);
    if (!target) {
      return of(none);
    }
    // Nhập: đối chiếu chỉ tiêu; xuất: SL giao trên QĐ với PXK Đã duyệt theo mặt hàng + ĐVT (cùng API, BE tách theo chiều)
    return this.documentService.checkFinishExecution(target.id, target.branchUnitId).pipe(
      map((check) => ({ shortfalls: check?.shortfalls ?? [], blockedReason: check?.blockedReason?.trim() || null })),
      catchError(() => of(none)),
    );
  }

  /** Bước có mã DOC_TYPE (theo BPMN) mở đúng mã đó; chưa có mã thì dò DocType trùng tên bước. */
  resolveDocType(target: TreeOpenTarget, docTypes: DocType[]): DocType | null {
    if (target.docTypeCode) {
      return docTypes.find((d) => d.code === target.docTypeCode) ?? null;
    }
    return stepDocType(target.label, docTypes);
  }

  /** DocType của trang chứa — cây lấy tên biểu mẫu cho nút "+" của node nhánh. */
  setDocTypes(docTypes: DocType[]): void {
    this.store.setDocTypes(docTypes);
  }

  /** BPMN của quy trình → khối bước dưới nhánh; chưa có BPMN / không có GROUP `GRID:` thì báo, không dựng khối cố định. */
  private loadFlow(): void {
    const key = this.processKey();
    this.store.setFlow(null);
    this.flowStatus.set('loading');
    this.processName.set(null);
    if (!key) {
      return;
    }
    this.documentService.getFlowDefinition(key).subscribe((def) => {
      if (this.processKey() !== key) {
        return;
      }
      const flow = def ? importFlowOf(def.rootNodes) : null;
      if (def) {
        this.flowStatus.set(flow ? 'ready' : 'noGrid');
      } else {
        this.flowStatus.set('noBpmn');
      }
      this.processName.set(def?.flowName ?? key);
      this.store.setFlow(flow);
    });
  }

  private reload(): void {
    this.store.init(this.processKey());
    this.refreshTree();
  }
}
