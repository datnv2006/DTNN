import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeSelectEvent } from 'primeng/tree';
import type { DocRegisterTree, DocRegisterTreeCategory, DocRegisterTreeSelection } from '../../dto/doc-register.dto';
import { type DocRegisterTreeNodeData, DocRegisterTreeComponent } from './doc-register-tree.component';

describe('DocRegisterTreeComponent — cây cmm-tree (anh Hà 20/10: bỏ nút tự vẽ)', () => {
  const rice: DocRegisterTreeCategory = {
    id: 1,
    code: 'LT',
    name: 'Lương thực',
    count: 3,
    goods: [{ id: 11, code: 'G1', name: 'Gạo tẻ', count: 2 }],
  };
  const salt: DocRegisterTreeCategory = { id: 2, code: 'MU', name: 'Muối', count: 0, goods: [] };
  const tree: DocRegisterTree = { total: 3, categories: [rice, salt] };

  function create(selection?: DocRegisterTreeSelection) {
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: { instant: (key: string) => key } }],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(DocRegisterTreeComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(DocRegisterTreeComponent);
    fixture.componentRef.setInput('tree', tree);
    if (selection) {
      fixture.componentRef.setInput('selection', selection);
    }
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const emitted: DocRegisterTreeSelection[] = [];
    cmp.nodeSelected.subscribe((value) => emitted.push(value));
    return { cmp, fixture, emitted };
  }

  const select = (node: TreeNode<DocRegisterTreeNodeData>) => ({ node }) as TreeNodeSelectEvent;
  const byKey = (nodes: TreeNode<DocRegisterTreeNodeData>[], key: string) => nodes.find((node) => node.key === key)!;

  it('dựng nút: "Tất cả" (kèm tổng) + Loại hàng → Tên hàng; loại chưa có tên hàng có dòng "Chưa có tên hàng" không chọn được', () => {
    const { cmp } = create();
    const nodes = cmp.treeNodes();

    expect(nodes.map((node) => node.key)).toEqual(['ALL', 'C1', 'C2']);
    expect(nodes.every((node) => node.type === 'node')).toBeTrue();
    expect(byKey(nodes, 'ALL').data?.count).toBe(3);
    expect(byKey(nodes, 'C1').children?.map((child) => child.label)).toEqual(['Gạo tẻ']);
    const empty = byKey(nodes, 'C2').children![0];
    expect(empty.data?.kind).toBe('empty');
    expect(empty.selectable).toBeFalse();
  });

  it('bấm Loại hàng: lọc theo loại và mở nhánh; bấm lại khi đã chọn + đang mở thì thu nhánh', () => {
    const { cmp, fixture, emitted } = create();

    cmp.handleNodeSelect(select(byKey(cmp.treeNodes(), 'C1')));
    expect(emitted.at(-1)).toEqual({ categoryId: 1, goodsId: null });
    expect(cmp.isExpanded(rice)).toBeTrue();

    fixture.componentRef.setInput('selection', { categoryId: 1, goodsId: null });
    cmp.handleNodeSelect(select(byKey(cmp.treeNodes(), 'C1')));
    expect(cmp.isExpanded(rice)).toBeFalse();
  });

  it('bấm Tên hàng: lọc theo Loại hàng cha + Tên hàng; bấm "Tất cả": bỏ lọc; dòng "Chưa có tên hàng" không phát gì', () => {
    const { cmp, emitted } = create();

    cmp.handleNodeSelect(select(byKey(cmp.treeNodes(), 'C1').children![0]));
    expect(emitted.at(-1)).toEqual({ categoryId: 1, goodsId: 11 });

    cmp.handleNodeSelect(select(byKey(cmp.treeNodes(), 'ALL')));
    expect(emitted.at(-1)).toEqual({ categoryId: null, goodsId: null });

    const count = emitted.length;
    cmp.handleNodeSelect(select(byKey(cmp.treeNodes(), 'C2').children![0]));
    expect(emitted).toHaveSize(count);
  });

  it('nút đang chọn lấy đúng tham chiếu trong cây (để cmm-tree tô dấu chọn)', () => {
    const { cmp } = create({ categoryId: 1, goodsId: 11 });

    expect(cmp.selectedNode()).toBe(byKey(cmp.treeNodes(), 'C1').children![0]);
  });

  it('mũi tên mở/thu chỉ đổi nhánh, không đổi nút đang chọn; đang tìm thì ẩn "Tất cả" và tự mở loại có kết quả', () => {
    const { cmp, emitted } = create();
    const node = byKey(cmp.treeNodes(), 'C1');

    cmp.handleNodeToggle({ node: { ...node, expanded: true } } as never);
    expect(cmp.isExpanded(rice)).toBeTrue();
    expect(emitted).toHaveSize(0);

    cmp.handleKeyword('gạo');
    expect(cmp.treeNodes().map((n) => n.key)).toEqual(['C1']);
    expect(cmp.isExpanded(rice)).toBeTrue();
  });
});
