import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { CmmTreeComponent } from '@cdtnn-core/ui';
import type { TreeNode } from 'primeng/api';

import { WAREHOUSE_LEVEL_LABEL_KEY, WAREHOUSE_STATUS } from '../../constants/warehouse.const';
import type { WarehouseLevel, WarehouseTreeNode } from '../../dto/warehouse.dto';

/** Cây kho dùng cmm-tree; component chỉ ánh xạ dữ liệu và phát node được chọn về trang cha. */
@Component({
    selector: 'cdtnn-warehouse-tree',
    standalone: true,
    imports: [CmmTreeComponent, TranslatePipe],
    templateUrl: './warehouse-tree.component.html',
    styleUrl: './warehouse-tree.component.scss',
})
export class WarehouseTreeComponent implements OnChanges {
    @Input() nodes: WarehouseTreeNode[] = [];
    @Input() selectedNodeId: number | null = null;
    @Output() readonly nodeSelected = new EventEmitter<WarehouseTreeNode>();

    readonly activeStatus = WAREHOUSE_STATUS.active;
    coreNodes: TreeNode<WarehouseTreeNode>[] = [];
    private readonly expandedIds = new Set<number>();

    get selectedCoreNode(): TreeNode<WarehouseTreeNode> | null {
        return this.selectedNodeId === null ? null : this.findCoreNode(this.coreNodes, this.selectedNodeId);
    }

    ngOnChanges(changes: SimpleChanges): void {
        if (changes['nodes']) {
            this.expandedIds.clear();
            this.expandInitialLevels(this.nodes, 0);
        }

        if (changes['selectedNodeId'] && this.selectedNodeId !== null) {
            this.expandPathToSelected(this.nodes, this.selectedNodeId);
        }

        this.coreNodes = this.toCoreNodes(this.nodes);
    }

    setExpanded(nodeId: number, expanded: boolean): void {
        if (expanded) {
            this.expandedIds.add(nodeId);
        } else {
            this.expandedIds.delete(nodeId);
        }
    }

    getIcon(level: WarehouseLevel): string {
        switch (level) {
            case 'DEPT':
                return 'pi pi-building';
            case 'BRANCH':
                return 'pi pi-sitemap';
            case 'SITE':
                return 'pi pi-map-marker';
            case 'BUILDING':
                return 'pi pi-home';
            case 'COMPARTMENT':
                return 'pi pi-inbox';
            case 'LOT':
                return 'pi pi-box';
            default:
                return 'pi pi-circle';
        }
    }

    getLevelLabelKey(level: WarehouseLevel): string {
        return WAREHOUSE_LEVEL_LABEL_KEY[level];
    }

    selectNode(node: WarehouseTreeNode): void {
        this.nodeSelected.emit(node);
    }

    private toCoreNodes(nodes: WarehouseTreeNode[]): TreeNode<WarehouseTreeNode>[] {
        return nodes.map((node) => ({
            key: String(node.id),
            label: node.name,
            data: node,
            icon: this.getIcon(node.whLevel),
            expanded: this.expandedIds.has(node.id),
            children: this.toCoreNodes(node.children ?? []),
            leaf: !node.children?.length,
        }));
    }

    private findCoreNode(nodes: TreeNode<WarehouseTreeNode>[], id: number): TreeNode<WarehouseTreeNode> | null {
        for (const node of nodes) {
            if (node.data?.id === id) {
                return node;
            }
            const child = this.findCoreNode(node.children ?? [], id);
            if (child) {
                return child;
            }
        }
        return null;
    }

    private expandInitialLevels(nodes: WarehouseTreeNode[], level: number): void {
        for (const node of nodes) {
            if (level <= 1 && node.children?.length) {
                this.expandedIds.add(node.id);
            }
            this.expandInitialLevels(node.children ?? [], level + 1);
        }
    }

    private expandPathToSelected(nodes: WarehouseTreeNode[], selectedId: number): boolean {
        for (const node of nodes) {
            if (node.id === selectedId) {
                return true;
            }
            if (this.expandPathToSelected(node.children ?? [], selectedId)) {
                this.expandedIds.add(node.id);
                return true;
            }
        }
        return false;
    }
}
