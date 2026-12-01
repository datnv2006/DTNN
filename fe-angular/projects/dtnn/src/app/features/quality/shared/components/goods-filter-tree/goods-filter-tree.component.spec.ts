import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import type { TreeNodeSelectEvent } from 'primeng/tree';
import type { GoodsFilterNode } from '../../utils/goods-filter-tree.util';
import { GoodsFilterTreeComponent } from './goods-filter-tree.component';

describe('GoodsFilterTreeComponent — cây cmm-tree (anh Hà 20/10: bỏ nút tự vẽ)', () => {
  const leaf: GoodsFilterNode = {
    key: 'G:11',
    kind: 'goods',
    id: 11,
    code: 'G1',
    name: 'Gạo tẻ',
    categoryId: 1,
    categoryName: 'Lương thực',
    children: [],
  };
  const branch: GoodsFilterNode = {
    key: 'C:1',
    kind: 'category',
    id: 1,
    code: 'LT',
    name: 'Lương thực',
    categoryId: 1,
    categoryName: 'Lương thực',
    children: [leaf],
  };

  function create(selectedKey: string | null = null) {
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: { instant: (key: string) => key } }],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core.
    TestBed.overrideComponent(GoodsFilterTreeComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(GoodsFilterTreeComponent);
    fixture.componentRef.setInput('nodes', [branch]);
    fixture.componentRef.setInput('selectedKey', selectedKey);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('dựng nút cho cmm-tree giữ đúng cấp; nhánh mặc định đóng, node lá đánh dấu leaf', () => {
    const cmp = create();
    const [root] = cmp.treeNodes();

    expect(root.label).toBe('Lương thực');
    expect(root.expanded).toBeFalse();
    expect(root.leaf).toBeFalse();
    expect(root.children?.[0].leaf).toBeTrue();
    expect(root.children?.[0].data).toBe(leaf);
  });

  it('bấm node: phát đúng node gốc; mũi tên chỉ mở/đóng nhánh, không chọn', () => {
    const cmp = create();
    const picked = jasmine.createSpy('nodeSelected');
    cmp.nodeSelected.subscribe(picked);
    const [root] = cmp.treeNodes();

    cmp.handleNodeToggle({ node: { ...root, expanded: true } } as never);
    expect(cmp.isExpanded(branch)).toBeTrue();
    expect(picked).not.toHaveBeenCalled();

    cmp.handleNodeSelect({ node: cmp.treeNodes()[0].children![0] } as TreeNodeSelectEvent);
    expect(picked).toHaveBeenCalledOnceWith(leaf);
  });

  it('mở/đóng nhánh không dựng lại mảng nút (dựng lại làm cây cuộn về đầu); dựng lại sau vẫn giữ nhánh đã mở', () => {
    const cmp = create();
    const before = cmp.treeNodes();

    cmp.handleNodeToggle({ node: { ...before[0], expanded: true } } as never);
    expect(cmp.treeNodes()).toBe(before);

    cmp.retainSelection();
    expect(cmp.treeNodes()).not.toBe(before);
    expect(cmp.treeNodes()[0].expanded).toBeTrue();
  });

  it('mở lại màn: nhánh chứa node đang chọn tự mở, node chọn lấy đúng tham chiếu trong cây', () => {
    const cmp = create('G:11');

    expect(cmp.isExpanded(branch)).toBeTrue();
    expect(cmp.selectedNode()).toBe(cmp.treeNodes()[0].children![0]);
  });

  it('tìm "gạo": nhánh khớp tự mở; xoá từ khoá thì đóng lại', () => {
    const cmp = create();

    cmp.handleKeyword('gạo');
    expect(cmp.treeNodes()[0].expanded).toBeTrue();

    cmp.clearKeyword();
    expect(cmp.treeNodes()[0].expanded).toBeFalse();
  });
});
