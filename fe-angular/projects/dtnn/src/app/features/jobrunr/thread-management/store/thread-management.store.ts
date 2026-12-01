import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import type { ThreadGroupNode, ThreadProcess } from '../dto/thread-management.dto';

@Injectable()
export class ThreadManagementStore extends StoreBase {
  private readonly tree = signal<ThreadGroupNode[]>([]);
  private readonly flatTree = signal<ThreadGroupNode[]>([]);
  private readonly processes = signal<ThreadProcess[]>([]);
  private readonly activeApps = signal<ThreadProcess[]>([]);
  private readonly selectedGroupId = signal<string | null>(null);
  private readonly loadingTree = signal(false);
  private readonly loadingProcesses = signal(false);

  readonly getTree = computed(() => this.tree());
  readonly getFlatTree = computed(() => this.flatTree());
  readonly getProcesses = computed(() => this.processes());
  readonly getActiveApps = computed(() => this.activeApps());
  readonly getSelectedGroupId = computed(() => this.selectedGroupId());
  readonly getLoadingTree = computed(() => this.loadingTree());
  readonly getLoadingProcesses = computed(() => this.loadingProcesses());

  setTree(nodes: ThreadGroupNode[]): void {
    this.tree.set(nodes);
    this.flatTree.set(this.flatten(nodes));
  }

  setProcesses(rows: ThreadProcess[]): void {
    this.processes.set(rows);
  }

  setActiveApps(rows: ThreadProcess[]): void {
    this.activeApps.set(rows);
  }

  setSelectedGroupId(id: string | null): void {
    this.selectedGroupId.set(id);
  }

  setLoadingTree(value: boolean): void {
    this.loadingTree.set(value);
  }

  setLoadingProcesses(value: boolean): void {
    this.loadingProcesses.set(value);
  }

  override reset(): void {
    this.tree.set([]);
    this.flatTree.set([]);
    this.processes.set([]);
    this.activeApps.set([]);
    this.selectedGroupId.set(null);
    this.loadingTree.set(false);
    this.loadingProcesses.set(false);
  }

  private flatten(nodes: ThreadGroupNode[]): ThreadGroupNode[] {
    return nodes.flatMap((node) => [node, ...this.flatten(node.children ?? [])]);
  }
}
