import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { GoodsCategoryTreeNode, GoodsTreeNode } from '../../dto/goods.dto';
import { GOODS_STATUS } from '../../constants/goods.const';
import { CmmButtonComponent, CmmCheckboxComponent, CmmInputText, CmmSelectComponent, CmmTreeComponent } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';

type GoodsTreeItem =
  | { kind: 'category'; category: GoodsCategoryTreeNode }
  | { kind: 'goods'; goods: GoodsTreeNode; category: GoodsCategoryTreeNode };

@Component({
  selector: 'cdtnn-goods-tree',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, CmmButtonComponent, CmmCheckboxComponent, CmmInputText, CmmSelectComponent, CmmTreeComponent],
  templateUrl: './goods-tree.component.html',
  styleUrl: './goods-tree.component.scss',
})
export class GoodsTreeComponent implements OnChanges {
  @Input() categories: GoodsCategoryTreeNode[] = [];
  @Input() selectedGoodsId: number | null = null;
  @Input() selectedCategoryId: number | null = null;
  @Input() showInactive = false;
  @Input() ministryOptions: Array<{ value: string; label: string }> = [];
  @Output() readonly goodsSelected = new EventEmitter<{ goods: GoodsTreeNode; category: GoodsCategoryTreeNode }>();
  @Output() readonly categorySelected = new EventEmitter<GoodsCategoryTreeNode>();
  @Output() readonly addRequested = new EventEmitter<GoodsCategoryTreeNode | null>();
  @Output() readonly importRequested = new EventEmitter<void>();
  @Output() readonly exportRequested = new EventEmitter<void>();
  @Output() readonly showInactiveChange = new EventEmitter<boolean>();

  readonly activeStatus = GOODS_STATUS.active;
  keyword = '';
  selectedMinistry = '';
  expanded = new Set<string>();
  filteredCategories: GoodsCategoryTreeNode[] = [];
  coreTree: TreeNode<GoodsTreeItem>[] = [];

  get coreSelection(): TreeNode<GoodsTreeItem> | null {
    const key = this.selectedGoodsId !== null
      ? this.goodsKey(this.selectedGoodsId)
      : this.selectedCategoryId !== null
        ? this.categoryKey(this.selectedCategoryId)
        : null;
    if (!key) {
      return null;
    }

    const find = (nodes: TreeNode<GoodsTreeItem>[]): TreeNode<GoodsTreeItem> | null => {
      for (const node of nodes) {
        if (node.key === key) {
          return node;
        }
        const child = find(node.children ?? []);
        if (child) {
          return child;
        }
      }
      return null;
    };
    return find(this.coreTree);
  }

  hasCategoryGoods(category: GoodsCategoryTreeNode): boolean {
    return (category.goodsList?.length ?? 0) > 0;
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['categories'] || changes['ministryOptions'] || changes['selectedGoodsId'] || changes['selectedCategoryId'] || changes['showInactive']) {
      if (changes['ministryOptions'] && this.ministryOptions.length > 0
        && !this.ministryOptions.some(option => option.value === this.selectedMinistry)) {
        this.selectedMinistry = this.ministryOptions[0].value;
      }
      this.applyFilter();
      if (changes['categories']) {
        this.expanded.clear();
        this.expandInitialLevels(this.categories);
      }
      if (changes['selectedGoodsId'] && this.selectedGoodsId !== null) {
        this.expandPathToGoods(this.categories, this.selectedGoodsId);
      }
      this.updateCoreTree();
    }
  }

  applyFilter(): void {
    const keyword = this.keyword.trim().toLocaleLowerCase();
    this.filteredCategories = this.categories.reduce<GoodsCategoryTreeNode[]>((result, category) => {
      if (!this.showInactive && category.status === 0) {
        return result;
      }
      if (this.ministryOptions.length > 0 && !(category.ministryCodes ?? []).includes(this.selectedMinistry)) {
        return result;
      }
      const categoryMatches = !keyword || category.code.toLocaleLowerCase().includes(keyword) || category.name.toLocaleLowerCase().includes(keyword);
      const goodsList = this.filterGoods(category.goodsList ?? [], keyword, categoryMatches);
      if (categoryMatches || goodsList.length > 0) {
        result.push({ ...category, goodsList });
      }
      return result;
    }, []);
    this.updateCoreTree();
  }

  private filterGoods(nodes: GoodsTreeNode[], keyword: string, includeAll: boolean): GoodsTreeNode[] {
    return nodes.reduce<GoodsTreeNode[]>((result, goods) => {
      if (!this.showInactive && goods.status === 0) {
        return result;
      }
      const matches = includeAll || !keyword
        || goods.code.toLocaleLowerCase().includes(keyword)
        || goods.name.toLocaleLowerCase().includes(keyword);
      const children = this.filterGoods(goods.children ?? [], keyword, matches);
      if (matches || children.length > 0) {
        result.push({ ...goods, children });
      }
      return result;
    }, []);
  }

  isCategoryExpanded(category: GoodsCategoryTreeNode): boolean {
    return this.expanded.has(this.categoryKey(category.id));
  }

  isGoodsExpanded(goods: GoodsTreeNode): boolean {
    return this.expanded.has(this.goodsKey(goods.id));
  }

  hasChildren(goods: GoodsTreeNode): boolean {
    return (goods.children?.length ?? 0) > 0;
  }

  handleTreeNodeSelect(event: { node: TreeNode<GoodsTreeItem> }): void {
    const item = event.node.data;
    if (item?.kind === 'category') {
      this.selectCategory(item.category);
    } else if (item?.kind === 'goods') {
      this.selectGoods(item.goods, item.category);
    }
  }

  handleTreeNodeExpand(event: { node: TreeNode<GoodsTreeItem> }): void {
    const key = event.node.key;
    if (key) {
      this.expanded.add(key);
      event.node.expanded = true;
    }
  }

  handleTreeNodeCollapse(event: { node: TreeNode<GoodsTreeItem> }): void {
    const key = event.node.key;
    if (key) {
      this.expanded.delete(key);
      event.node.expanded = false;
    }
  }

  selectCategory(category: GoodsCategoryTreeNode): void { this.categorySelected.emit(category); }
  selectGoods(goods: GoodsTreeNode, category: GoodsCategoryTreeNode): void { this.goodsSelected.emit({ goods, category }); }

  updateShowInactive(showInactive: boolean): void {
    this.showInactive = showInactive;
    this.showInactiveChange.emit(showInactive);
    this.applyFilter();
  }

  add(): void {
    const category = this.categories.find(item => item.id === this.selectedCategoryId)
      ?? this.categories.find(item => this.containsGoods(item.goodsList, this.selectedGoodsId))
      ?? this.categories[0]
      ?? null;
    this.addRequested.emit(category);
  }

  private containsGoods(nodes: GoodsTreeNode[], id: number | null): boolean {
    return id !== null && nodes.some(goods => goods.id === id || this.containsGoods(goods.children ?? [], id));
  }

  private categoryKey(id: number): string {
    return `category:${id}`;
  }

  private goodsKey(id: number): string {
    return `goods:${id}`;
  }

  private toGoodsTreeNode(goods: GoodsTreeNode, category: GoodsCategoryTreeNode): TreeNode<GoodsTreeItem> {
    return {
      key: this.goodsKey(goods.id),
      label: goods.name,
      data: { kind: 'goods', goods, category },
      expanded: this.isGoodsExpanded(goods),
      children: (goods.children ?? []).map(child => this.toGoodsTreeNode(child, category)),
    };
  }

  private updateCoreTree(): void {
    this.coreTree = this.filteredCategories.map(category => ({
      key: this.categoryKey(category.id),
      label: category.name,
      data: { kind: 'category', category },
      expanded: this.isCategoryExpanded(category),
      children: (category.goodsList ?? []).map(goods => this.toGoodsTreeNode(goods, category)),
    }));
  }

  private expandInitialLevels(categories: GoodsCategoryTreeNode[]): void {
    for (const category of categories) {
      if (this.hasCategoryGoods(category)) {
        this.expanded.add(this.categoryKey(category.id));
      }
      for (const goods of category.goodsList ?? []) {
        if (this.hasChildren(goods)) {
          this.expanded.add(this.goodsKey(goods.id));
        }
      }
    }
  }

  private expandPathToGoods(categories: GoodsCategoryTreeNode[], selectedId: number): boolean {
    for (const category of categories) {
      if (this.expandPathInGoods(category.goodsList ?? [], selectedId)) {
        this.expanded.add(this.categoryKey(category.id));
        return true;
      }
    }
    return false;
  }

  private expandPathInGoods(nodes: GoodsTreeNode[], selectedId: number): boolean {
    for (const goods of nodes) {
      if (goods.id === selectedId) {
        return true;
      }
      if (this.expandPathInGoods(goods.children ?? [], selectedId)) {
        this.expanded.add(this.goodsKey(goods.id));
        return true;
      }
    }
    return false;
  }
}
