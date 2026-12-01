import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import type { TreeNodeSelectEvent } from 'primeng/tree';
import type { PreservationCriteriaTreeNode, PreservationCriteriaTreePick } from '../../dto/preservation-criteria.dto';
import { PreservationCriteriaTreeComponent } from './preservation-criteria-tree.component';

const NODES: PreservationCriteriaTreeNode[] = [
  { name: 'Gạo', goods: ['Gạo tẻ', 'Gạo nếp'] },
  { name: 'Muối', goods: ['Muối ăn'] },
  { name: 'Xuồng', goods: [] },
];

describe('PreservationCriteriaTreeComponent', () => {
  let fixture: ComponentFixture<PreservationCriteriaTreeComponent>;
  let component: PreservationCriteriaTreeComponent;
  let picks: PreservationCriteriaTreePick[];

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PreservationCriteriaTreeComponent, TranslateModule.forRoot()],
    });
    fixture = TestBed.createComponent(PreservationCriteriaTreeComponent);
    component = fixture.componentInstance;
    picks = [];
    component.pick.subscribe((p) => picks.push(p));
    fixture.componentRef.setInput('nodes', NODES);
    fixture.detectChanges();
  });

  it('dựng 2 cấp: Loại hàng (có con) → Tên hàng; Loại không có Tên hàng là lá', () => {
    const tree = component.treeNodes();
    expect(tree.map((n) => n.label)).toEqual(['Gạo', 'Muối', 'Xuồng']);
    expect(tree[0].children?.map((c) => c.label)).toEqual(['Gạo tẻ', 'Gạo nếp']);
    expect(tree[0].data).toEqual({ loaiHang: 'Gạo', tenHang: null });
    expect(tree[0].children?.[1].data).toEqual({ loaiHang: 'Gạo', tenHang: 'Gạo nếp' });
    expect(tree[2].leaf).toBeTrue();
    expect(tree.every((n) => !n.expanded)).toBeTrue();
  });

  it('bấm nhãn phát pick đúng Loại hàng / Tên hàng', () => {
    const [gao] = component.treeNodes();
    component.onNodeSelect({ node: gao } as TreeNodeSelectEvent);
    component.onNodeSelect({ node: gao.children![0] } as TreeNodeSelectEvent);
    expect(picks).toEqual([
      { loaiHang: 'Gạo', tenHang: null },
      { loaiHang: 'Gạo', tenHang: 'Gạo tẻ' },
    ]);
  });

  it('mở / thu nhánh Loại hàng được nhớ; bấm mũi tên không phát pick', () => {
    const [gao] = component.treeNodes();
    component.onNodeToggle({ node: { ...gao, expanded: true } } as never);
    expect(component.treeNodes()[0].expanded).toBeTrue();
    component.onNodeToggle({ node: { ...gao, expanded: false } } as never);
    expect(component.treeNodes()[0].expanded).toBeFalse();
    expect(picks).toEqual([]);
  });

  it('node đang chọn lấy từ cây hiện tại (cùng tham chiếu) để cây tô dấu chọn', () => {
    fixture.componentRef.setInput('selected', { loaiHang: 'Gạo', tenHang: 'Gạo nếp' });
    expect(component.selection()).toBe(component.treeNodes()[0].children![1]);
    fixture.componentRef.setInput('selected', { loaiHang: 'Muối', tenHang: null });
    expect(component.selection()).toBe(component.treeNodes()[1]);
    fixture.componentRef.setInput('selected', { loaiHang: null, tenHang: null });
    expect(component.selection()).toBeNull();
  });

  it('tìm bỏ dấu: chỉ hiện nhánh khớp và tự mở; bỏ từ khóa thì quay về trạng thái đã nhớ', () => {
    component.searchCtrl.setValue('nep');
    const tree = component.treeNodes();
    expect(tree.map((n) => n.label)).toEqual(['Gạo']);
    expect(tree[0].children?.map((c) => c.label)).toEqual(['Gạo nếp']);
    expect(tree[0].expanded).toBeTrue();
    component.searchCtrl.setValue('');
    expect(component.treeNodes().map((n) => n.label)).toEqual(['Gạo', 'Muối', 'Xuồng']);
    expect(component.treeNodes()[0].expanded).toBeFalse();
  });

  it('Ctrl+bấm bỏ chọn: dựng lại node để dấu chọn quay về lựa chọn hiện tại', () => {
    fixture.componentRef.setInput('selected', { loaiHang: 'Gạo', tenHang: null });
    const before = component.selection();
    component.retainSelection();
    const after = component.selection();
    expect(after).not.toBe(before);
    expect(after?.data).toEqual({ loaiHang: 'Gạo', tenHang: null });
  });

  it('cmm-tree thật vẽ ra các node Loại hàng', () => {
    const labels = Array.from(fixture.nativeElement.querySelectorAll('.p-tree-node-label, .p-tree-node-content')).map((el) =>
      (el as HTMLElement).textContent?.trim(),
    );
    expect(labels.join('|')).toContain('Gạo');
    expect(labels.join('|')).toContain('Muối');
  });
});
