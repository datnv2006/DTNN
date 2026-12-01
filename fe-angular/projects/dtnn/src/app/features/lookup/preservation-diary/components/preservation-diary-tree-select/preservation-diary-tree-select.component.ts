import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  EventEmitter,
  Input,
  Output,
  signal,
} from '@angular/core';
import { CmmTreeSelectComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';
import type { WarehouseTreeNode } from '../../../../quality/shared/services/quality-option.service';

export interface SelectedLocationInfo {
  id: number | null;
  name: string;
  level: string;
  path: string;
}

@Component({
  selector: 'dtnn-preservation-diary-tree-select',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmTreeSelectComponent],
  templateUrl: './preservation-diary-tree-select.component.html',
  styleUrl: './preservation-diary-tree-select.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationDiaryTreeSelectComponent {
  @Input() set warehouseRoots(roots: WarehouseTreeNode[] | null | undefined) {
    const list = roots ?? [];
    this.rawRoots.set(list);
    const tree = this.mapWarehouseToTreeNodes(list);
    this.treeNodes.set(tree);
    const selId = this.currentSelectedId();
    if (selId != null) {
      this.selectedNode.set(this.findNodeById(tree, selId));
    }
  }

  @Input() set selectedId(id: number | null | undefined) {
    const val = id ?? null;
    this.currentSelectedId.set(val);
    if (val == null) {
      this.selectedNode.set(null);
    } else {
      this.selectedNode.set(this.findNodeById(this.treeNodes(), val));
    }
  }

  @Input() placeholderKey = 'qualityPreservationDiary.filter.allUnits';
  @Input() inputId = 'preservation-diary-filter-location';

  @Output() readonly nodeSelect = new EventEmitter<SelectedLocationInfo | null>();
  @Output() readonly clear = new EventEmitter<void>();

  readonly rawRoots = signal<WarehouseTreeNode[]>([]);
  readonly treeNodes = signal<TreeNode<WarehouseTreeNode>[]>([]);
  readonly currentSelectedId = signal<number | null>(null);
  readonly selectedNode = signal<TreeNode<WarehouseTreeNode> | null>(null);

  handleNodeSelect(event: { node?: TreeNode<WarehouseTreeNode> } | TreeNode<WarehouseTreeNode>): void {
    const node = (event && 'node' in event && event.node ? event.node : event) as TreeNode<WarehouseTreeNode>;
    if (!node?.data) {
      return;
    }
    const data = node.data;
    const path = this.buildNodePath(this.rawRoots(), data.id);
    this.currentSelectedId.set(data.id);
    this.selectedNode.set(node);
    this.nodeSelect.emit({
      id: data.id,
      name: data.name,
      level: data.whLevel,
      path,
    });
  }

  handleClear(): void {
    this.currentSelectedId.set(null);
    this.selectedNode.set(null);
    this.clear.emit();
    this.nodeSelect.emit(null);
  }

  private mapWarehouseToTreeNodes(
    nodes: WarehouseTreeNode[],
    parentPathArr: string[] = [],
  ): TreeNode<WarehouseTreeNode>[] {
    return nodes.map((node) => {
      const currentPathArr = [...parentPathArr, node.name];
      return {
        key: String(node.id),
        label: node.name,
        data: node,
        icon: this.getNodeIcon(node.whLevel),
        expanded: parentPathArr.length < 1,
        selectable: true,
        children: node.children?.length ? this.mapWarehouseToTreeNodes(node.children, currentPathArr) : undefined,
      };
    });
  }

  private findNodeById(
    nodes: TreeNode<WarehouseTreeNode>[],
    id: number,
  ): TreeNode<WarehouseTreeNode> | null {
    for (const n of nodes) {
      if (n.data?.id === id) {
        return n;
      }
      if (n.children?.length) {
        const found = this.findNodeById(n.children, id);
        if (found) {
          return found;
        }
      }
    }
    return null;
  }

  private buildNodePath(roots: WarehouseTreeNode[], targetId: number): string {
    let result = '';
    const walk = (nodes: WarehouseTreeNode[], path: string[]): boolean => {
      for (const n of nodes) {
        const nextPath = [...path, n.name];
        if (n.id === targetId) {
          result = nextPath.slice(1).join(' / ') || n.name;
          return true;
        }
        if (n.children?.length && walk(n.children, nextPath)) {
          return true;
        }
      }
      return false;
    };
    walk(roots, []);
    return result;
  }

  getNodeIcon(level: string): string {
    switch (level) {
      case 'DEPT':
      case 'BRANCH':
        return 'pi pi-building';
      case 'SITE':
        return 'pi pi-warehouse';
      case 'BUILDING':
        return 'pi pi-home';
      case 'COMPARTMENT':
        return 'pi pi-server';
      case 'LOT':
        return 'pi pi-box';
      default:
        return 'pi pi-folder';
    }
  }
}
