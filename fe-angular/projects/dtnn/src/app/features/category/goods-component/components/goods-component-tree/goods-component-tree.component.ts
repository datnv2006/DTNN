import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { CmmSearchInputComponent, CmmTreeComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeCollapseEvent, TreeNodeExpandEvent, TreeNodeSelectEvent } from 'primeng/tree';
import type { GoodsComponentSelection, GoodsComponentTreeNode } from '../../dto/goods-component.dto';

const nodeKey = (node: Pick<GoodsComponentTreeNode, 'nodeType' | 'id'>): string => `${node.nodeType}|${node.id}`;

/**
 * Cây Hàng hóa vật tư bên trái màn Danh sách bộ phận/phụ kiện (Danh_muc_phu_kien.md §3.1).
 * Bấm nút → chọn và lọc danh sách (kèm nút con); bấm lại nút đang chọn → bỏ chọn.
 * Ô tìm gần đúng, bỏ dấu, theo Mã và Tên nút: hiện nút khớp cùng nút cha và tự mở nhánh.
 */
@Component({
  selector: 'dtnn-goods-component-tree',
  standalone: true,
  imports: [ReactiveFormsModule, TranslatePipe, CmmSearchInputComponent, CmmTreeComponent],
  templateUrl: './goods-component-tree.component.html',
  styleUrl: './goods-component-tree.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsComponentTreeComponent {
  readonly nodes = input.required<GoodsComponentTreeNode[]>();
  readonly selected = input<GoodsComponentSelection | null>(null);
  readonly pick = output<GoodsComponentSelection | null>();

  readonly searchCtrl = new FormControl('', { nonNullable: true });
  private readonly keyword = toSignal(this.searchCtrl.valueChanges, { initialValue: '' });

  /** Nhánh người dùng đã mở/thu thủ công; chưa chạm tới thì mọi cấp đều mở sẵn (như màn mẫu). */
  private readonly toggled = signal<ReadonlyMap<string, boolean>>(new Map());

  readonly searching = computed(() => this.normalize(this.keyword()).length > 0);

  readonly treeNodes = computed<TreeNode<GoodsComponentSelection>[]>(() => {
    const q = this.normalize(this.keyword());
    return this.nodes()
      .map((node) => this.filter(node, q))
      .filter((node): node is GoodsComponentTreeNode => node !== null)
      .map((node) => this.toTreeNode(node, q.length > 0));
  });

  /** Nút đang chọn — phải lấy từ `treeNodes()` hiện tại (cùng tham chiếu) thì cây mới tô dấu chọn. */
  readonly selection = computed<TreeNode<GoodsComponentSelection> | null>(() => {
    const current = this.selected();
    return current ? this.find(this.treeNodes(), `${current.nodeType}|${current.id}`) : null;
  });

  onNodeSelect(event: TreeNodeSelectEvent): void {
    const data = event.node.data as GoodsComponentSelection | undefined;
    if (data) {
      this.pick.emit({ nodeType: data.nodeType, id: data.id, code: data.code, name: data.name });
    }
  }

  onNodeUnselect(): void {
    this.pick.emit(null);
  }

  /** Mở / thu nhánh. Đang tìm kiếm thì nhánh tự mở theo kết quả, không ghi nhớ. */
  onNodeToggle(event: TreeNodeExpandEvent | TreeNodeCollapseEvent): void {
    const key = event.node.key;
    if (key && !this.searching()) {
      this.toggled.update((current) => new Map(current).set(key, event.node.expanded === true));
    }
  }

  private toTreeNode(node: GoodsComponentTreeNode, searching: boolean): TreeNode<GoodsComponentSelection> {
    const key = nodeKey(node);
    const children = (node.children ?? []).map((child) => this.toTreeNode(child, searching));
    return {
      key,
      label: node.count > 0 ? `${node.name} (${node.count})` : node.name,
      data: { nodeType: node.nodeType, id: node.id, code: node.code, name: node.name },
      expanded: searching ? children.length > 0 : (this.toggled().get(key) ?? true),
      leaf: children.length === 0,
      children,
    };
  }

  /** Nút khớp ⇒ giữ nguyên cả nhánh con; chỉ con khớp ⇒ giữ nút cha với các con khớp; không khớp ⇒ bỏ. */
  private filter(node: GoodsComponentTreeNode, q: string): GoodsComponentTreeNode | null {
    if (!q) {
      return node;
    }
    if (this.normalize(node.code).includes(q) || this.normalize(node.name).includes(q)) {
      return node;
    }
    const children = (node.children ?? [])
      .map((child) => this.filter(child, q))
      .filter((child): child is GoodsComponentTreeNode => child !== null);
    return children.length > 0 ? { ...node, children } : null;
  }

  private find(nodes: TreeNode<GoodsComponentSelection>[], key: string): TreeNode<GoodsComponentSelection> | null {
    for (const node of nodes) {
      if (node.key === key) {
        return node;
      }
      const found = this.find(node.children ?? [], key);
      if (found) {
        return found;
      }
    }
    return null;
  }

  private normalize(value: string | null | undefined): string {
    return stripVietnameseAccents(value ?? '');
  }
}
