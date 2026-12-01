import { ChangeDetectionStrategy, Component, type OnInit, computed, input, output, signal, untracked } from '@angular/core';
import { CmmButtonComponent, CmmInputText, CmmTreeComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeCollapseEvent, TreeNodeExpandEvent, TreeNodeSelectEvent } from 'primeng/tree';
import { type GoodsFilterNode, ancestorKeys, filterGoodsTree } from '../../utils/goods-filter-tree.util';

/**
 * Cây lọc Loại hàng → Tên hàng (khung trái màn Yêu cầu về nhà kho; md 12/10).
 *
 * Chỉ HIỂN THỊ và phát node được chọn — dựng cây, lọc không dấu và tập mặt hàng của node nằm ở
 * `goods-filter-tree.util.ts` để test không cần dựng component. Màn cha giữ node đang chọn (`selectedKey`) vì chính nó
 * quyết định node nào được chọn mặc định và khi nào nút Thêm mới bật.
 *
 * Làm riêng thay vì dùng lại `cdtnn-goods-tree` của màn Danh mục hàng: cây đó gắn với bộ lọc Bộ ngành, nút
 * Thêm/Nhập/Xuất của màn quản trị danh mục — không có trong md màn này.
 */
@Component({
  selector: 'dtnn-goods-filter-tree',
  standalone: true,
  imports: [TranslatePipe, CmmInputText, CmmButtonComponent, CmmTreeComponent],
  templateUrl: './goods-filter-tree.component.html',
  styleUrl: './goods-filter-tree.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsFilterTreeComponent implements OnInit {
  /** Cây đã dựng (`buildGoodsFilterTree`) — bản ghi ngừng dùng đã bị loại. */
  readonly nodes = input.required<GoodsFilterNode[]>();
  /** Khoá node đang chọn (`GoodsFilterNode.key`); rỗng = chưa chọn. */
  readonly selectedKey = input<string | null>(null);
  readonly loading = input(false);

  readonly nodeSelected = output<GoodsFilterNode>();

  readonly keyword = signal('');
  /** Các node đang mở; mặc định rỗng = mọi nhánh đóng (md). */
  readonly expanded = signal<ReadonlySet<string>>(new Set());

  private readonly filtered = computed(() => filterGoodsTree(this.nodes(), this.keyword()));
  readonly visibleNodes = computed(() => this.filtered().nodes);
  readonly searching = computed(() => this.keyword().trim().length > 0);

  /** Tăng để buộc dựng lại nút (lọc từ khoá, giữ lại dấu chọn). */
  private readonly rebuild = signal(0);

  /**
   * Nút cho `cmm-tree` — `data` là node gốc để phát ra khi chọn. Chỉ dựng lại khi đổi dữ liệu / lọc, KHÔNG khi mở nhánh:
   * cây tự gán `node.expanded`, còn mảng mới làm cây vẽ lại toàn bộ → khung cuộn co lại và nhảy về đầu.
   */
  readonly treeNodes = computed<TreeNode<GoodsFilterNode>[]>(() => {
    this.rebuild();
    const nodes = this.visibleNodes();
    return untracked(() => this.toTreeNodes(nodes));
  });

  /** Nút đang chọn — PHẢI lấy đúng tham chiếu trong `treeNodes()` thì cây mới tô dấu chọn. */
  readonly selectedNode = computed<TreeNode<GoodsFilterNode> | null>(() => {
    const key = this.selectedKey();
    return key ? findTreeNode(this.treeNodes(), key) : null;
  });

  /**
   * Cây được vẽ lại khi quay về danh sách (sau Lưu/Hủy ở form) — mở sẵn nhánh chứa node đang chọn, nếu không node chọn
   * nằm trong nhánh đóng nên trông như mất chọn.
   */
  ngOnInit(): void {
    const keys = ancestorKeys(this.nodes(), this.selectedKey());
    if (keys.length > 0) {
      this.expanded.set(new Set(keys));
    }
  }

  /** Gõ tới đâu lọc tới đó; nhánh khớp tự mở, xoá từ khoá thì đóng hết lại. */
  handleKeyword(value: string): void {
    this.keyword.set(value);
    this.expanded.set(new Set(filterGoodsTree(this.nodes(), value).expandedKeys));
    this.rebuild.update((n) => n + 1);
  }

  clearKeyword(): void {
    this.handleKeyword('');
  }

  isExpanded(node: GoodsFilterNode): boolean {
    return this.expanded().has(node.key);
  }

  /** Bấm một node: chọn node đó (màn cha lọc lưới theo node). */
  handleNodeSelect(event: TreeNodeSelectEvent): void {
    const node = event.node.data as GoodsFilterNode | undefined;
    if (node) {
      this.nodeSelected.emit(node);
    }
  }

  /** Bấm mũi tên (hoặc → / ←): chỉ mở/đóng nhánh, không chọn node (md: "Có mũi tên mở/đóng nhánh"). */
  handleNodeToggle(event: TreeNodeExpandEvent | TreeNodeCollapseEvent): void {
    const node = event.node.data as GoodsFilterNode | undefined;
    if (node) {
      this.setExpanded(node, event.node.expanded === true);
    }
  }

  /** Ctrl/Cmd + bấm vào node đang chọn làm cây tự bỏ chọn — dựng lại nút để dấu chọn quay về lựa chọn hiện tại. */
  retainSelection(): void {
    this.rebuild.update((n) => n + 1);
  }

  private toTreeNodes(nodes: GoodsFilterNode[]): TreeNode<GoodsFilterNode>[] {
    return nodes.map((node) => ({
      key: node.key,
      label: node.name,
      data: node,
      leaf: node.children.length === 0,
      expanded: this.expanded().has(node.key),
      children: this.toTreeNodes(node.children),
    }));
  }

  private setExpanded(node: GoodsFilterNode, open: boolean): void {
    this.expanded.update((current) => {
      const next = new Set(current);
      if (open) {
        next.add(node.key);
      } else {
        next.delete(node.key);
      }
      return next;
    });
  }
}

function findTreeNode(nodes: TreeNode<GoodsFilterNode>[], key: string): TreeNode<GoodsFilterNode> | null {
  for (const node of nodes) {
    if (node.key === key) {
      return node;
    }
    const found = findTreeNode(node.children ?? [], key);
    if (found) {
      return found;
    }
  }
  return null;
}
