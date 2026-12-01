import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CmmButtonComponent,
  CmmScrollpanelComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import type {
  FinishShortfall,
  ProcessTreeDirection,
  ProcessTreeNode,
  ProcessTreeOpenStep,
  TreeAction,
  TreeOpenTarget,
} from '../../dto/process-tree.dto';
import { ProcessTreeFacade } from '../../process-tree.facade';
import { ImportTreeStore } from '../../store/import-tree.store';
import { ProcessTreeComponent } from '../process-tree/process-tree.component';
import { ProcessTreeEndDialogComponent } from '../process-tree-end-dialog/process-tree-end-dialog.component';

/** Khối cây tiến trình tự chứa (cây + popup Kết thúc; Loại hàng × Hình thức do trang chứa chọn, panel chỉ nhận `processKey`) — trang chứa chỉ mở form theo `openStep`. */
@Component({
  selector: 'cdtnn-process-tree-panel',
  standalone: true,
  imports: [
    TranslatePipe,
    CmmButtonComponent,
    CmmScrollpanelComponent,
    ProcessTreeComponent,
    ProcessTreeEndDialogComponent,
  ],
  templateUrl: './process-tree-panel.component.html',
  styleUrl: './process-tree-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [ProcessTreeFacade, ImportTreeStore],
})
export class ProcessTreePanelComponent {
  readonly facade = inject(ProcessTreeFacade);

  /** Cây dài thì cuộn trong khung (ScrollPanel của core cần chiều cao cố định); 260px = header + thanh chọn loại hàng/hình thức + đầu khối cây. */
  readonly treeScrollStyle = { width: '100%', height: 'calc(100vh - 260px)' };

  readonly direction = input<ProcessTreeDirection>('import');
  /** DocType để tra form cho bước đang chọn. */
  readonly docTypes = input<DocType[]>([]);
  /** Quy trình của tổ hợp đang chọn (`MENU_ITEM_PROCESS.PROCESS_KEY`) — cây (nhập và xuất) đọc khối bước từ BPMN của nó. */
  readonly processKey = input<string | null>(null);
  /** Quyết định trang chứa đang mở — gốc để nạp chuỗi + nhánh. */
  readonly decisionId = input<number | null>(null);
  /** F5 trên URL lập mới từ cây: node cần bấm "+" lại khi cây và DocType đã nạp (một lần). */
  readonly restoreAddNode = input<string | null>(null);

  readonly openStep = output<ProcessTreeOpenStep>();
  /** Dữ liệu nghiệp vụ đổi từ trong cây (Bắt đầu / Kết thúc nhập/xuất hàng) — trang chứa báo kết quả, nạp lại form đang mở. */
  readonly changed = output<{ ok: boolean; message?: string; action: 'start' | 'end' | 'reopen' }>();
  /** Quy trình chưa dựng được cây (chưa map quy trình / chưa có BPMN / chưa khai nhánh) — trang chứa tự quyết định có dùng cách khác không. */
  readonly unsupported = output<boolean>();

  /** Tên bước chưa tìm được DocType tương ứng. */
  readonly missingDocTypeLabel = signal<string | null>(null);
  /** Chi cục chưa lập QĐ giao nhiệm vụ mà bấm lập chứng từ của nhánh. */
  readonly needGiaoNvLabel = signal<string | null>(null);
  /** Nhánh chưa Bắt đầu được (thiếu văn bản mở nhánh Đã duyệt) — thông báo BE. */
  readonly startBlockedMessage = signal<string | null>(null);
  /** `shortfalls`: mặt hàng nhập thiếu chỉ tiêu (nhập); `null` = đang đối chiếu. */
  readonly endDialog = signal<{
    nodeId: string;
    allowed: boolean;
    branchLabel: string;
    pending: string[];
    shortfalls: FinishShortfall[] | null;
    /** Câu BE chặn Kết thúc (chiều nhập) — có thì popup chỉ báo, không cho Xác nhận. */
    blockedReason?: string | null;
  } | null>(null);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly dialogService = inject(CommonDialogService);
  constructor() {
    this.facade.init();
    effect(() => {
      const direction = this.direction();
      untracked(() => this.facade.setDirection(direction));
    });
    effect(() => {
      const processKey = this.processKey();
      untracked(() => this.facade.setProcessKey(processKey));
    });
    effect(() => {
      const docTypes = this.docTypes();
      untracked(() => this.facade.setDocTypes(docTypes));
    });
    effect(() => {
      const id = this.decisionId();
      untracked(() => this.facade.loadDecision(id));
    });
    effect(() => {
      const unsupported = this.facade.unsupportedKey() !== null;
      untracked(() => this.unsupported.emit(unsupported));
    });
    // Đặt sau effect processKey: setProcessKey dựng lại cây (bỏ bản ghi trong phiên) phải chạy trước khi bấm "+" lại
    let restored: string | null = null;
    effect(() => {
      const nodeId = this.restoreAddNode();
      const ready = this.facade.nodes().length > 0 && this.docTypes().length > 0;
      if (!nodeId || !ready || nodeId === restored) {
        return;
      }
      restored = nodeId;
      untracked(() => this.run(this.facade.add(nodeId)));
    });
    inject(DestroyRef).onDestroy(() => this.facade.destroy());
  }

  /** Trang chứa gọi sau khi lưu chứng từ thành công — cây gắn số/badge cho node vừa bấm "+", rồi nạp lại từ BE. */
  notifySaved(values: Record<string, unknown> | null, recordId?: number | null): TreeOpenTarget | null {
    const target = this.facade.saved(values, recordId ? String(recordId) : null);
    this.facade.refreshTree();
    return target;
  }

  handleActivate(node: ProcessTreeNode): void {
    this.run(this.facade.activate(node.id));
  }

  openNextStep(recordId: number | null): boolean {
    if (!recordId) { return false; }
    const action = this.facade.nextStep(recordId);
    if (action.type === 'none') { return false; }
    this.run(action);
    return true;
  }

  handleToggle(node: ProcessTreeNode): void {
    this.facade.toggle(node.id);
  }

  handleAdd(node: ProcessTreeNode): void {
    this.run(this.facade.add(node.id));
  }

  confirmEnd(reason: string | null = null): void {
    const dlg = this.endDialog();
    if (dlg?.allowed) {
      this.facade.confirmEnd(dlg.nodeId, (ok, message) => this.changed.emit({ ok, message, action: 'end' }), reason);
    }
    this.endDialog.set(null);
  }

  closeEndDialog(): void {
    this.endDialog.set(null);
  }

  /** Nạp cây lỗi → bấm "Thử lại" để nạp lại từ BE. */
  retryTree(): void {
    this.facade.refreshTree();
  }

  private run(action: TreeAction): void {
    if (action.type === 'none') {
      return;
    }
    this.startBlockedMessage.set(action.type === 'startBlocked' ? action.message : null);
    if (action.type === 'startBlocked') {
      return;
    }
    if (action.type === 'needGiaoNv') {
      this.missingDocTypeLabel.set(null);
      this.needGiaoNvLabel.set(action.branchLabel);
      return;
    }
    this.needGiaoNvLabel.set(null);
    if (action.type === 'end') {
      this.openEndDialog(action.nodeId, action.allowed, action.branchLabel, action.pending);
      return;
    }
    if (action.type === 'start') {
      this.confirmStart(action.nodeId, action.branchLabel);
      return;
    }
    if (action.type === 'reopen') {
      this.confirmReopen(action.nodeId, action.branchLabel);
      return;
    }
    const docType = this.facade.resolveDocType(action.target, this.docTypes());
    this.missingDocTypeLabel.set(docType ? null : action.target.label);
    this.openStep.emit({ target: action.target, docType });
  }

  /**
   * Popup "Bắt đầu thực hiện nhập hàng cho [Chi cục]?" (Hủy · Xác nhận) — 0-thiet-ke-tong-quan.md:308. Xuất: "Bắt đầu
   * thực hiện xuất hàng cho [Chi cục]?" + dòng phụ khởi tạo bộ chứng từ (quyet-dinh-xuat-giao-nhiem-vu.md:71).
   */
  private confirmStart(nodeId: string, branchLabel: string): void {
    const exportTree = this.facade.direction() === 'export';
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: exportTree
          ? this.translate.instant('processTree.start.exportTitle', { label: branchLabel })
          : this.translate.instant('processTree.start.title'),
        description: exportTree
          ? this.translate.instant('processTree.start.exportDescription')
          : this.translate.instant('processTree.start.description', { label: branchLabel }),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: this.translate.instant('processTree.end.cancel'),
        btnConfirmLabel: this.translate.instant('processTree.end.confirm'),
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.facade.startBranch(nodeId, (ok, message) => this.changed.emit({ ok, message, action: 'start' }));
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe();
  }

  /** Popup "Mở lại hồ sơ xuất hàng" (Hủy · Mở lại) — quyet-dinh-xuat-giao-nhiem-vu.md:304. */
  private confirmReopen(nodeId: string, branchLabel: string): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('processTree.reopen.title'),
        description: this.translate.instant('processTree.reopen.description', { label: branchLabel }),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: this.translate.instant('processTree.end.cancel'),
        btnConfirmLabel: this.translate.instant('processTree.reopen.confirm'),
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.facade.reopen(nodeId, (ok, message) => this.changed.emit({ ok, message, action: 'reopen' }));
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe();
  }

  /**
   * Nhánh kết thúc được thì đối chiếu số lượng trước: nhập thiếu chỉ tiêu (qd-nhap-hang.md) / xuất lệch SL giao
   * (quyet-dinh-xuat-giao-nhiem-vu.md §6.3) thì popup đòi Lý do.
   */
  private openEndDialog(nodeId: string, allowed: boolean, branchLabel: string, pending: string[]): void {
    const needCheck = allowed && pending.length === 0;
    this.endDialog.set({ nodeId, allowed, branchLabel, pending, shortfalls: needCheck ? null : [] });
    if (!needCheck) {
      return;
    }
    this.facade
      .checkEndState(nodeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ shortfalls, blockedReason }) => {
        this.endDialog.update((dlg) =>
          dlg?.nodeId === nodeId
            ? { ...dlg, shortfalls, blockedReason, allowed: dlg.allowed && !blockedReason }
            : dlg,
        );
      });
  }
}
