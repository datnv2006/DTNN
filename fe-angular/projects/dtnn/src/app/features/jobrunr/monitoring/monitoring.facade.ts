import { Injectable, computed, inject, signal } from '@angular/core';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';
import type {
  IActive,
  IAddHostRequest,
  IDashboard,
  IProcess,
  ISchedulingEntity,
} from './dto/monitoring.dto';
import { MonitoringService } from './services/monitoring.service';

@Injectable()
export class MonitoringFacade {
  private readonly monitoringService = inject(MonitoringService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  private autoRefreshTimer: ReturnType<typeof setInterval> | null = null;

  // Signals
  readonly dashboard = signal<IDashboard | null>(null);
  readonly dashboardLoadError = signal<boolean>(false);
  readonly historyLoadError = signal<boolean>(false);
  readonly isAutoRefresh = signal<boolean>(false);
  readonly treeNodes = signal<IProcess[]>([]);
  readonly processStatusFilter = signal<'ACTIVE' | 'INACTIVE' | null>(null);
  readonly allProcesses = signal<IProcess[]>([]);
  readonly selectedThread = signal<IProcess | null>(null);

  readonly historyJobs = signal<IActive[]>([]);
  readonly recurringJobs = signal<IActive[]>([]);
  readonly selectedJobDetail = signal<IActive | null>(null);

  readonly isRecurringView = signal<boolean>(false);
  readonly filterState = signal<string | null>(null);
  readonly keyword = signal<string>('');
  readonly page = signal<number>(0);
  readonly pageSize = signal<number>(10);
  readonly totalElements = signal<number>(0);

  readonly sortState = signal<{ field: string | null; order: 'asc' | 'desc' | null }>({
    field: null,
    order: null,
  });

  readonly loadingDashboard = signal<boolean>(false);
  readonly loadingTree = signal<boolean>(false);
  readonly loadingHistory = signal<boolean>(false);

  readonly visibleTreeNodes = computed(() => {
    const filter = this.processStatusFilter();
    const nodes = this.treeNodes();
    if (!filter) {
      return nodes;
    }

    const expectedStatus = filter === 'ACTIVE' ? 1 : 0;
    const filterNodes = (items: IProcess[]): IProcess[] =>
      items.flatMap((item) => {
        if (item.type === 'THREAD') {
          return Number(item.status) === expectedStatus ? [item] : [];
        }
        const children = filterNodes(item.children ?? []);
        return children.length > 0 ? [{ ...item, children }] : [];
      });

    return filterNodes(nodes);
  });

  // Computed displayed jobs (handles in-memory sorting & fallback)
  readonly displayedJobs = computed(() => {
    const isRecurring = this.isRecurringView();
    let list = isRecurring ? [...this.recurringJobs()] : [...this.historyJobs()];

    // Search keyword filter
    const kw = this.keyword().trim().toLowerCase();
    if (kw) {
      list = list.filter(
        (j) =>
          j.id?.toLowerCase().includes(kw) ||
          j.jobName?.toLowerCase().includes(kw) ||
          j.state?.toLowerCase().includes(kw),
      );
    }

    // Sort
    const sort = this.sortState();
    if (sort.field && sort.order) {
      const field = sort.field;
      const orderFactor = sort.order === 'asc' ? 1 : -1;
      list.sort((a, b) =>
        this.compareSortValues(this.getJobSortValue(a, field), this.getJobSortValue(b, field), orderFactor),
      );
    }

    // Calculate STT
    return list.map((item, index) => ({
      ...item,
      stt: this.page() * this.pageSize() + index + 1,
    }));
  });

  private getJobSortValue(job: IActive, field: string): unknown {
    if (field === 'createdAt') {
      const lastHistoryCreatedAt = job.jobHistory?.at(-1)?.createdAt ?? '';
      return job.createdAt || lastHistoryCreatedAt || '';
    }
    if (field === 'scheduledTime') {
      return job.scheduledTime || job.nextRun || '';
    }
    return (job as Record<string, unknown>)[field];
  }

  private compareSortValues(valA: unknown, valB: unknown, orderFactor: number): number {
    if (typeof valA === 'string' && typeof valB === 'string') {
      return valA.localeCompare(valB, 'vi') * orderFactor;
    }
    if (valA == null) {
      return 1;
    }
    if (valB == null) {
      return -1;
    }
    const a = valA as number;
    const b = valB as number;
    if (a < b) {
      return -orderFactor;
    }
    if (a > b) {
      return orderFactor;
    }
    return 0;
  }

  async init(): Promise<void> {
    await Promise.all([this.loadDashboard(), this.loadTree()]);
    await this.loadHistory();
  }

  async loadDashboard(): Promise<void> {
    try {
      this.loadingDashboard.set(true);
      this.dashboardLoadError.set(false);
      const data = await firstValueFrom(this.monitoringService.getDashboard());
      if (!data) {
        throw new Error('Dashboard response is empty');
      }
      this.dashboard.set(data);
    } catch {
      this.dashboard.set(null);
      this.dashboardLoadError.set(true);
    } finally {
      this.loadingDashboard.set(false);
    }
  }

  async loadTree(): Promise<void> {
    try {
      this.loadingTree.set(true);
      const [groups, allProc, activeApps] = await Promise.all([
        firstValueFrom(this.monitoringService.getGroupTree()).catch(() => []),
        firstValueFrom(this.monitoringService.getAllProcess()).catch(() => []),
        firstValueFrom(this.monitoringService.getActiveApps()).catch(() => []),
      ]);

      this.allProcesses.set(allProc);
      const tree = this.buildTreeNodes(groups, allProc, activeApps);
      this.treeNodes.set(tree);

      // Extract thread IDs to query recurring next run
      const threadIds = allProc.map((p) => p.id);
      if (threadIds.length > 0) {
        this.fetchNextRuns(threadIds);
      }
    } catch {
      // Handled silently
    } finally {
      this.loadingTree.set(false);
    }
  }

  private async fetchNextRuns(threadIds: string[]): Promise<void> {
    try {
      const nextRuns = await firstValueFrom(this.monitoringService.findRecurringJobs(threadIds));
      if (nextRuns && nextRuns.length > 0) {
        const nextRunMap = new Map<string, string>();
        for (const nr of nextRuns) {
          if (nr.id && nr.nextRun) {
            nextRunMap.set(nr.id, nr.nextRun);
          }
        }
        // Update nextRun in treeNodes
        this.treeNodes.update((nodes) => this.assignNextRunToNodes(nodes, nextRunMap));
      }
    } catch {
      // Ignored
    }
  }

  private assignNextRunToNodes(nodes: IProcess[], nextRunMap: Map<string, string>): IProcess[] {
    return nodes.map((n) => {
      const updated = { ...n };
      if (nextRunMap.has(n.id)) {
        updated.nextRun = nextRunMap.get(n.id);
      }
      if (updated.children && updated.children.length > 0) {
        updated.children = this.assignNextRunToNodes(updated.children, nextRunMap);
      }
      return updated;
    });
  }

  private buildTreeNodes(groups: IProcess[], processes: IProcess[], activeApps: IProcess[]): IProcess[] {
    const appMap = new Map<string, IProcess>();
    for (const app of activeApps) {
      appMap.set(app.id, { ...app, type: 'APP', children: [] });
    }

    const groupMap = new Map<string, IProcess>();
    const parentIds = new Map<string, string | null>();
    this.collectGroupNodes(groups, null, appMap, groupMap, parentIds);
    const orphanGroups = this.attachGroupsToParents(groupMap, parentIds, appMap);

    for (const proc of processes) {
      this.attachThreadNode(proc, groupMap, appMap);
    }

    return [...appMap.values(), ...orphanGroups];
  }

  /** Duyệt cây nhóm từ API, gom nhóm (bỏ qua node là app) kèm id cha của từng nhóm. */
  private collectGroupNodes(
    nodes: IProcess[],
    parentId: string | null,
    appMap: Map<string, IProcess>,
    groupMap: Map<string, IProcess>,
    parentIds: Map<string, string | null>,
  ): void {
    for (const node of nodes) {
      if (!appMap.has(node.id)) {
        groupMap.set(node.id, { ...node, type: 'GROUP', children: [] });
        parentIds.set(node.id, node.parentId ?? parentId);
      }
      this.collectGroupNodes(node.children ?? [], node.id, appMap, groupMap, parentIds);
    }
  }

  /** Gắn mỗi nhóm vào nhóm cha hoặc app cha; trả về các nhóm không tìm thấy cha. */
  private attachGroupsToParents(
    groupMap: Map<string, IProcess>,
    parentIds: Map<string, string | null>,
    appMap: Map<string, IProcess>,
  ): IProcess[] {
    const orphanGroups: IProcess[] = [];
    for (const [id, group] of groupMap) {
      const parentId = parentIds.get(id);
      const parent = parentId ? groupMap.get(parentId) ?? appMap.get(parentId) : undefined;
      if (parent) {
        parent.children?.push(group);
      } else {
        orphanGroups.push(group);
      }
    }
    return orphanGroups;
  }

  /** Gắn tiến trình vào nhóm, rồi tới app; không có thì đưa vào node gốc dự phòng. */
  private attachThreadNode(proc: IProcess, groupMap: Map<string, IProcess>, appMap: Map<string, IProcess>): void {
    const threadNode: IProcess = { ...proc, type: 'THREAD' };
    if (proc.groupId && groupMap.has(proc.groupId)) {
      groupMap.get(proc.groupId)?.children?.push(threadNode);
      return;
    }
    if (proc.appId && appMap.has(proc.appId)) {
      appMap.get(proc.appId)?.children?.push(threadNode);
      return;
    }
    const rootKey = proc.appId || 'default';
    if (!appMap.has(rootKey)) {
      appMap.set(rootKey, { id: rootKey, name: rootKey, type: 'APP', children: [] });
    }
    appMap.get(rootKey)?.children?.push(threadNode);
  }

  async loadHistory(): Promise<void> {
    try {
      this.loadingHistory.set(true);
      this.historyLoadError.set(false);
      const selected = this.selectedThread();
      const state = this.filterState();
      const page = this.page();
      const size = this.pageSize();

      const payload = {
        filter: {
          jobName: selected ? selected.name : undefined,
          threadId: selected ? selected.id : undefined,
          state: state || undefined,
        },
        pagination: { page, size },
        sorts: [{ field: 'updatedAt', direction: 'DESC' as const }],
      };

      const res = await firstValueFrom(this.monitoringService.queryJobs(payload));
      if (res) {
        const content = (res.content || []).map((item) => {
          let createdAt = item.createdAt;
          if (!createdAt && item.jobHistory && item.jobHistory.length > 0) {
            createdAt = item.jobHistory[item.jobHistory.length - 1].createdAt;
          }

          let scheduledTime = item.scheduledTime;
          if (!scheduledTime && item.jobHistory && item.jobHistory.length > 0) {
            const lastHistory = item.jobHistory[item.jobHistory.length - 1];
            if (lastHistory.state === 'ENQUEUED') {
              scheduledTime = lastHistory.createdAt;
            } else {
              scheduledTime = item.jobHistory[0]?.scheduledAt || lastHistory.createdAt;
            }
          }

          const resolvedState = item.state || (item.jobHistory && item.jobHistory.length > 0 ? item.jobHistory[item.jobHistory.length - 1].state : 'UNKNOWN');

          return {
            ...item,
            createdAt,
            scheduledTime,
            state: resolvedState,
          };
        });

        this.historyJobs.set(content);
        this.totalElements.set(res.totalElements || content.length);
        const selectedId = this.selectedJobDetail()?.id;
        const refreshedSelection = selectedId ? content.find((item) => item.id === selectedId) : undefined;
        this.selectJob(refreshedSelection ?? content[0] ?? null);
      }
    } catch {
      this.historyJobs.set([]);
      this.totalElements.set(0);
      this.selectJob(null);
      this.historyLoadError.set(true);
    } finally {
      this.loadingHistory.set(false);
    }
  }

  selectThread(thread: IProcess | null): void {
    this.isRecurringView.set(false);
    this.selectedThread.set(thread);
    this.page.set(0);
    this.loadHistory();
  }

  selectJob(job: IActive | null): void {
    this.selectedJobDetail.set(job);
  }

  setFilterState(state: string | null): void {
    this.isRecurringView.set(false);
    this.filterState.set(state);
    this.page.set(0);
    this.loadHistory();
  }

  setProcessStatusFilter(status: 'ACTIVE' | 'INACTIVE' | null): void {
    this.processStatusFilter.set(status);
  }

  async toggleRecurringView(): Promise<void> {
    this.isRecurringView.set(true);
    this.filterState.set(null);
    this.page.set(0);

    const threadIds = this.allProcesses().map((p) => p.id);
    if (threadIds.length > 0) {
      try {
        this.loadingHistory.set(true);
        const res = await firstValueFrom(this.monitoringService.findRecurringJobs(threadIds));
        this.recurringJobs.set(res || []);
        this.totalElements.set(res ? res.length : 0);
        if (res && res.length > 0) {
          this.selectJob(res[0]);
        } else {
          this.selectJob(null);
        }
      } catch {
        this.recurringJobs.set([]);
        this.totalElements.set(0);
        this.selectJob(null);
      } finally {
        this.loadingHistory.set(false);
      }
    }
  }

  setKeyword(kw: string): void {
    this.keyword.set(kw);
  }

  setPage(page: number, pageSize?: number): void {
    this.page.set(page);
    if (pageSize) {
      this.pageSize.set(pageSize);
    }
    if (!this.isRecurringView()) {
      this.loadHistory();
    }
  }

  /**
   * Nhận sắp xếp từ tiêu đề cột của `cdtnn-table` (`order`: 1 tăng, -1 giảm). Core chỉ có 2 trạng
   * thái nên không còn bước "hủy sắp xếp" như bộ sắp xếp tự làm trước 25/09.
   */
  applyTableSort(field?: string, order?: number): void {
    this.sortState.set(field && order ? { field, order: order > 0 ? 'asc' : 'desc' } : { field: null, order: null });
  }

  toggleAutoRefresh(): void {
    const nextState = !this.isAutoRefresh();
    this.isAutoRefresh.set(nextState);

    if (this.autoRefreshTimer) {
      clearInterval(this.autoRefreshTimer);
      this.autoRefreshTimer = null;
    }

    if (nextState) {
      this.autoRefreshTimer = setInterval(() => {
        this.loadDashboard();
        if (!this.isRecurringView()) {
          this.loadHistory();
        }
      }, 10000);
    }
  }

  destroy(): void {
    if (this.autoRefreshTimer) {
      clearInterval(this.autoRefreshTimer);
      this.autoRefreshTimer = null;
    }
  }

  async deleteJob(jobId: string): Promise<boolean> {
    try {
      await firstValueFrom(this.monitoringService.deleteJob(jobId));
      this.toast.success(this.translate.instant('monitoring.message.deleteSuccess'));
      await Promise.all([this.loadDashboard(), this.loadHistory()]);
      return true;
    } catch {
      this.toast.error(this.translate.instant('monitoring.message.deleteFailed'));
      return false;
    }
  }

  async enqueueJob(entity: IProcess): Promise<boolean> {
    try {
      if (entity.type === 'THREAD') {
        await firstValueFrom(this.monitoringService.enqueueingJob(entity.id));
      } else {
        await firstValueFrom(this.monitoringService.enqueueingAllJob(entity.id));
      }
      const successKey =
        entity.type === 'THREAD'
          ? 'monitoring.message.runOnceSuccess'
          : 'monitoring.message.runAllProcessesSuccess';
      this.toast.success(this.translate.instant(successKey));
      await Promise.all([this.loadDashboard(), this.loadHistory()]);
      return true;
    } catch {
      const failedKey =
        entity.type === 'THREAD'
          ? 'monitoring.message.runOnceFailed'
          : 'monitoring.message.runAllProcessesFailed';
      this.toast.error(this.translate.instant(failedKey));
      return false;
    }
  }

  async recurringJob(entity: IProcess): Promise<boolean> {
    try {
      if (entity.type === 'THREAD') {
        await firstValueFrom(this.monitoringService.recurringJob(entity.id));
      } else {
        await firstValueFrom(this.monitoringService.recurringAllJob(entity.id));
      }
      this.toast.success(this.translate.instant('monitoring.message.recurringSuccess'));
      await Promise.all([this.loadDashboard(), this.loadHistory()]);
      return true;
    } catch {
      this.toast.error(this.translate.instant('monitoring.message.recurringFailed'));
      return false;
    }
  }

  async scheduleJob(entity: ISchedulingEntity): Promise<boolean> {
    try {
      await firstValueFrom(this.monitoringService.schedulingJob(entity));
      this.toast.success(this.translate.instant('monitoring.message.scheduleSuccess'));
      await Promise.all([this.loadDashboard(), this.loadHistory()]);
      return true;
    } catch {
      this.toast.error(this.translate.instant('monitoring.message.scheduleFailed'));
      return false;
    }
  }

  async deleteEntityJob(entity: IProcess): Promise<boolean> {
    try {
      if (entity.type === 'THREAD') {
        await firstValueFrom(this.monitoringService.deleteJob(entity.id));
      } else {
        await firstValueFrom(this.monitoringService.deleteAllJob(entity.id));
      }
      this.toast.success(this.translate.instant('monitoring.message.deleteSuccess'));
      await Promise.all([this.loadDashboard(), this.loadHistory()]);
      return true;
    } catch {
      this.toast.error(this.translate.instant('monitoring.message.deleteFailed'));
      return false;
    }
  }

  async addHost(payload: IAddHostRequest): Promise<boolean> {
    try {
      await firstValueFrom(this.monitoringService.saveApp(payload));
      this.toast.success(this.translate.instant('monitoring.message.saveHostSuccess'));
      await this.loadTree();
      return true;
    } catch {
      this.toast.error(this.translate.instant('monitoring.message.saveHostFailed'));
      return false;
    }
  }
}
