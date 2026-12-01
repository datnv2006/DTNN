import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { CmmButtonComponent, CmmInputText, CmmTreeComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeCollapseEvent, TreeNodeExpandEvent, TreeNodeSelectEvent } from 'primeng/tree';
import type { DocRegisterTree, DocRegisterTreeCategory, DocRegisterTreeSelection } from '../../dto/doc-register.dto';
import { DOC_REGISTER_TREE_ALL, categoriesWithGoods, filterDocRegisterTree } from '../../utils/doc-register.util';

/** Dữ liệu gắn vào mỗi nút của `cmm-tree`. `empty` = dòng "Chưa có tên hàng" (không chọn được). */
export interface DocRegisterTreeNodeData {
  kind: 'all' | 'category' | 'goods' | 'empty';
  categoryId: number | null;
  goodsId: number | null;
  count: number | null;
}

/** `type` của mọi nút — PrimeNG chỉ áp `<ng-template #node>` của `cmm-tree` cho nút có `type = 'node'`. */
const NODE_TEMPLATE_TYPE = 'node';

/**
 * Cây **Loại hàng / Tên hàng** (cột trái màn Quản lý chứng thư, md dòng 33-37).
 *
 * Chỉ HIỂN THỊ, tìm trong cây và phát nút được chọn; nút nào đang chọn do màn cha giữ (nó quyết định điều kiện lọc
 * lưới). Tìm cây là lọc PHÍA FE trên cây đã nạp — gần đúng, không phân biệt dấu/hoa thường — nên số đếm trên từng nút
 * vẫn là số của TOÀN BỘ chứng thư, không đổi theo từ khóa hay bộ lọc.
 *
 * Làm riêng thay vì dùng `dtnn-goods-filter-tree`: cây đó lấy từ Danh mục hàng, không có số đếm, nút "Tất cả chứng thư"
 * và dòng "Chưa có tên hàng" của màn này.
 */
@Component({
  selector: 'dtnn-doc-register-tree',
  standalone: true,
  imports: [TranslatePipe, CmmInputText, CmmButtonComponent, CmmTreeComponent],
  templateUrl: './doc-register-tree.component.html',
  styleUrl: './doc-register-tree.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocRegisterTreeComponent {
  /** Cây đã nạp; `null` = chưa nạp được (nút "Tất cả chứng thư" vẫn hiện, không kèm số đếm). */
  readonly tree = input<DocRegisterTree | null>(null);
  /** Nút đang chọn. */
  readonly selection = input<DocRegisterTreeSelection>(DOC_REGISTER_TREE_ALL);
  readonly loading = input(false);

  readonly nodeSelected = output<DocRegisterTreeSelection>();

  readonly keyword = signal('');
  /** Các Loại hàng đang mở (mặc định đóng hết). */
  readonly expanded = signal<ReadonlySet<number>>(new Set());

  readonly searching = computed(() => this.keyword().trim().length > 0);
  /** Loại hàng còn hiển thị sau khi lọc theo từ khóa (kèm đúng các Tên hàng được phép hiện). */
  readonly categories = computed(() => filterDocRegisterTree(this.tree()?.categories ?? [], this.keyword()));

  /**
   * Nút cho `cmm-tree`: "Tất cả chứng thư" (ẩn khi đang tìm, md dòng 35) + Loại hàng → Tên hàng. Loại hàng chưa có Tên
   * hàng mở ra một dòng "Chưa có tên hàng" không chọn được. Dựng lại khi lọc / mở nhánh.
   */
  readonly treeNodes = computed<TreeNode<DocRegisterTreeNodeData>[]>(() => {
    const nodes: TreeNode<DocRegisterTreeNodeData>[] = [];
    if (!this.searching()) {
      nodes.push({
        key: 'ALL',
        type: NODE_TEMPLATE_TYPE,
        leaf: true,
        data: { kind: 'all', categoryId: null, goodsId: null, count: this.tree()?.total ?? null },
      });
    }
    for (const category of this.categories()) {
      nodes.push({
        key: `C${category.id}`,
        type: NODE_TEMPLATE_TYPE,
        label: category.name || category.code || '',
        expanded: this.expanded().has(category.id),
        leaf: false,
        data: { kind: 'category', categoryId: category.id, goodsId: null, count: category.count },
        children: category.goods.length
          ? category.goods.map<TreeNode<DocRegisterTreeNodeData>>((goods) => ({
              key: `G${category.id}-${goods.id}`,
              type: NODE_TEMPLATE_TYPE,
              label: goods.name || goods.code || '',
              leaf: true,
              data: { kind: 'goods' as const, categoryId: category.id, goodsId: goods.id, count: goods.count },
            }))
          : [
              {
                key: `E${category.id}`,
                type: NODE_TEMPLATE_TYPE,
                leaf: true,
                selectable: false,
                data: { kind: 'empty' as const, categoryId: category.id, goodsId: null, count: null },
              },
            ],
      });
    }
    return nodes;
  });

  /** Nút đang chọn — PHẢI lấy đúng tham chiếu trong `treeNodes()` thì cây mới tô dấu chọn. */
  readonly selectedNode = computed<TreeNode<DocRegisterTreeNodeData> | null>(() => {
    const { categoryId, goodsId } = this.selection();
    for (const node of this.treeNodes()) {
      const data = node.data;
      if (data?.kind === 'all' && categoryId == null && goodsId == null) {
        return node;
      }
      if (data?.kind !== 'category' || data.categoryId !== categoryId) {
        continue;
      }
      return goodsId == null ? node : (node.children?.find((child) => child.data?.goodsId === goodsId) ?? null);
    }
    return null;
  });

  /**
   * Gõ tới đâu lọc tới đó. Đang tìm thì mở mọi Loại hàng còn Tên hàng hiển thị (loại khớp → đủ Tên hàng con; chỉ Tên hàng
   * khớp → các Tên hàng khớp); xóa hết từ khóa thì chỉ còn mở Loại hàng đang chọn.
   */
  handleKeyword(value: string): void {
    this.keyword.set(value);
    if (value.trim().length > 0) {
      this.expanded.set(categoriesWithGoods(filterDocRegisterTree(this.tree()?.categories ?? [], value)));
      return;
    }
    const selectedCategory = this.selection().categoryId;
    this.expanded.set(selectedCategory == null ? new Set<number>() : new Set<number>([selectedCategory]));
  }

  clearKeyword(): void {
    this.handleKeyword('');
  }

  isExpanded(category: Pick<DocRegisterTreeCategory, 'id'>): boolean {
    return this.expanded().has(category.id);
  }

  /**
   * Bấm một nút. "Tất cả chứng thư": bỏ lọc theo cây. Tên hàng: lọc theo Loại hàng cha + Tên hàng (md dòng 37). Loại
   * hàng: lọc theo Loại hàng và mở/thu các Tên hàng con (md dòng 36) — đang đóng thì mở; đang mở mà chính nó đã được chọn
   * thì thu lại.
   */
  handleNodeSelect(event: TreeNodeSelectEvent): void {
    const data = event.node.data as DocRegisterTreeNodeData | undefined;
    if (!data || data.kind === 'empty') {
      return;
    }
    if (data.kind === 'all') {
      this.nodeSelected.emit(DOC_REGISTER_TREE_ALL);
      return;
    }
    if (data.kind === 'goods') {
      this.nodeSelected.emit({ categoryId: data.categoryId, goodsId: data.goodsId });
      return;
    }
    const categoryId = data.categoryId as number;
    const current = this.selection();
    const shouldCollapse = this.expanded().has(categoryId) && current.categoryId === categoryId && current.goodsId == null;
    this.nodeSelected.emit({ categoryId, goodsId: null });
    this.setExpanded(categoryId, !shouldCollapse);
  }

  /** Bấm mũi tên (hoặc → / ← trên bàn phím): chỉ mở/thu, không đổi nút đang chọn. */
  handleNodeToggle(event: TreeNodeExpandEvent | TreeNodeCollapseEvent): void {
    const data = event.node.data as DocRegisterTreeNodeData | undefined;
    if (data?.kind === 'category' && data.categoryId != null) {
      this.setExpanded(data.categoryId, event.node.expanded === true);
    }
  }

  /** Ctrl/Cmd + bấm vào nút đang chọn làm cây tự bỏ chọn — dựng lại nút để dấu chọn quay về lựa chọn hiện tại. */
  retainSelection(): void {
    this.expanded.update((current) => new Set(current));
  }

  private setExpanded(categoryId: number, open: boolean): void {
    this.expanded.update((current) => {
      const next = new Set(current);
      if (open) {
        next.add(categoryId);
      } else {
        next.delete(categoryId);
      }
      return next;
    });
  }
}
