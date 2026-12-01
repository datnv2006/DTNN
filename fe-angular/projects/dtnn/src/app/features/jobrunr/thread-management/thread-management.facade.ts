import { Injectable, inject } from '@angular/core';
import { CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { forkJoin } from 'rxjs';
import { ProcessFormDialogComponent } from './components/process-form-dialog/process-form-dialog.component';
import { THREAD_MANAGEMENT_STATUS } from './constants/thread-management.const';
import type {
  ThreadGroupNode,
  ThreadGroupSaveRequest,
  ThreadManagementDialogMode,
  ThreadManagementDialogResult,
  ThreadProcess,
} from './dto/thread-management.dto';
import { ThreadManagementService } from './services/thread-management.service';
import { ThreadManagementStore } from './store/thread-management.store';

@Injectable()
export class ThreadManagementFacade extends FacadeRegistry {
  private readonly service = inject(ThreadManagementService);
  private readonly store = inject(ThreadManagementStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  readonly tree = this.store.getTree;
  readonly flatTree = this.store.getFlatTree;
  readonly list = this.store.getProcesses;
  readonly activeApps = this.store.getActiveApps;
  readonly selectedGroupId = this.store.getSelectedGroupId;
  readonly loadingTree = this.store.getLoadingTree;
  readonly loading = this.store.getLoadingProcesses;

  init(): void {
    this.loadTreeAndApps();
    this.loadProcesses();
  }

  destroy(): void {
    this.store.reset();
  }

  selectGroup(node: ThreadGroupNode): void {
    this.store.setSelectedGroupId(node.id);
    this.loadProcesses(node.id);
  }

  refresh(): void {
    this.loadTreeAndApps();
    this.loadProcesses(this.selectedGroupId());
  }

  openProcessDialog(mode: ThreadManagementDialogMode, editData?: ThreadProcess): void {
    setTimeout(() => this.showProcessDialog(mode, editData), 0);
  }

  private showProcessDialog(mode: ThreadManagementDialogMode, editData?: ThreadProcess): void {
    this.dialogService
      .openDialog(
        ProcessFormDialogComponent,
        {
          mode,
          editData,
          activeApps: this.activeApps(),
          groupTree: this.tree(),
        },
        { width: 'calc(100vw - 120px)', height: 'calc(100vh - 80px)' },
      )
      .subscribe((result) => {
        const dialogResult = result as ThreadManagementDialogResult | null;
        if (!dialogResult) {
          return;
        }
        this.feedback.showSuccess(
          dialogResult.savedMode === 'edit'
            ? 'threadManagement.message.updateProcessSuccess'
            : 'threadManagement.message.createProcessSuccess',
        );
        this.loadProcesses(this.selectedGroupId());
      });
  }

  saveGroup(request: ThreadGroupSaveRequest): void {
    const { mode, node, name } = request;
    const payload: ThreadProcess =
      mode === 'edit'
        ? {
            id: node.id,
            code: node.code,
            name,
            parentId: node.parentId,
            status: node.status ?? THREAD_MANAGEMENT_STATUS.active,
          }
        : {
            name,
            parentId: node.id,
            status: THREAD_MANAGEMENT_STATUS.active,
          };

    this.service.saveGroup(payload).subscribe({
      next: () => {
        this.feedback.showSuccess(
          mode === 'edit'
            ? 'threadManagement.message.updateGroupSuccess'
            : 'threadManagement.message.createGroupSuccess',
        );
        this.loadTreeAndApps();
        this.loadProcesses(this.selectedGroupId());
      },
    });
  }

  confirmDeleteGroup(node: ThreadGroupNode): void {
    this.feedback.confirmHardDelete({
      delete$: () => this.service.deleteGroup(node.id),
      successKey: 'threadManagement.message.deleteGroupSuccess',
      onDone: () => {
        this.store.setSelectedGroupId(null);
        this.loadTreeAndApps();
        this.loadProcesses();
      },
    });
  }

  confirmDeleteProcess(row: ThreadProcess): void {
    if (!row.id || String(row.status) !== THREAD_MANAGEMENT_STATUS.active) {
      return;
    }
    const processId = row.id;
    this.feedback.confirmHardDelete({
      delete$: () => this.service.deleteProcess(processId),
      successKey: 'threadManagement.message.deleteProcessSuccess',
      onDone: () => this.loadProcesses(this.selectedGroupId()),
    });
  }

  private loadTreeAndApps(): void {
    this.store.setLoadingTree(true);
    forkJoin({ tree: this.service.getGroupTree(), apps: this.service.getActiveApps() }).subscribe({
      next: ({ tree, apps }: { tree: ThreadGroupNode[]; apps: ThreadProcess[] }) => {
        this.store.setTree(tree ?? []);
        this.store.setActiveApps(apps ?? []);
        this.store.setLoadingTree(false);
      },
      error: () => this.store.setLoadingTree(false),
    });
  }

  private loadProcesses(groupId?: string | null): void {
    this.store.setLoadingProcesses(true);
    this.service.getProcesses(groupId).subscribe({
      next: (rows: ThreadProcess[]) => {
        this.store.setProcesses(rows ?? []);
        this.store.setLoadingProcesses(false);
      },
      error: () => this.store.setLoadingProcesses(false),
    });
  }
}
