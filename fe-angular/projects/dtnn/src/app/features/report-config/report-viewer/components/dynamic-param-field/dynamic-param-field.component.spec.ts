import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { By } from '@angular/platform-browser';
import { TreeSelect } from 'primeng/treeselect';
import { TranslateModule } from '@ngx-translate/core';
import { PARAM_ELEMENT_TYPE } from '../../../report-management/constants/report-management.const';
import { ReportParameter } from '../../../report-management/dto/report-parameter.dto';
import { ParamOptionRow } from '../../dto/report-viewer.dto';
import { DynamicParamFieldComponent } from './dynamic-param-field.component';

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, DynamicParamFieldComponent],
  template: `<form [formGroup]="form"><cdtnn-dynamic-param-field [param]="param" [options]="options" /></form>`,
})
class HostComponent {
  form = new FormGroup({ pKhuVuc: new FormControl<unknown>(null) });
  param!: ReportParameter;
  options: ParamOptionRow[] = [];
}

const ROWS: ParamOptionRow[] = [
  { VALUE: 1, CODE: 'KV01', NAME: 'Khu vực I' },
  { VALUE: 2, CODE: 'KV02', NAME: 'Khu vực II' },
];

const param = (extra: Partial<ReportParameter> = {}): ReportParameter => ({
  reportParameterId: 1,
  name: 'Khu vực',
  hiddenName: 'pKhuVuc',
  type: 'STRING',
  elementType: PARAM_ELEMENT_TYPE.SELECTBOX,
  bindingValue: 'VALUE',
  bindingLabel: 'NAME',
  status: 1,
  ...extra,
});

describe('DynamicParamFieldComponent — dropdown dạng lưới', () => {
  let fixture: ComponentFixture<HostComponent>;

  const render = (p: ReportParameter): DynamicParamFieldComponent => {
    fixture.componentInstance.param = p;
    fixture.componentInstance.options = ROWS;
    fixture.detectChanges();
    return fixture.debugElement.children[0].children[0].componentInstance as DynamicParamFieldComponent;
  };

  const openDropdown = async (): Promise<void> => {
    const trigger = fixture.nativeElement.querySelector('.p-select, .p-multiselect') as HTMLElement;
    trigger.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HostComponent, TranslateModule.forRoot()],
      providers: [provideNoopAnimations()],
    });
    fixture = TestBed.createComponent(HostComponent);
  });

  afterEach(() => fixture.destroy());

  it('không khai COLUMNS_SHOW ⇒ option chỉ có nhãn, không gắn lớp lưới', () => {
    const cmp = render(param());

    expect(cmp.gridColumns).toEqual([]);
    expect(cmp.gridPanelClass).toBeUndefined();
    expect(cmp.selectOptions[0]).toEqual({ label: 'Khu vực I', value: 1 });
  });

  it('khai 3 trường ⇒ option mang ô theo cột, tìm được theo mọi cột', () => {
    const cmp = render(param({ columnsShow: 'code,name', headersShow: 'Mã,Tên', sizeColumnsShow: '100,200' }));

    expect(cmp.gridColumns.map((c) => c.key)).toEqual(['CODE', 'NAME']);
    expect(cmp.gridFilterBy).toBe('search');
    expect(cmp.selectOptions[1]).toEqual({ label: 'Khu vực II', value: 2, cells: ['KV02', 'Khu vực II'], search: 'KV02 Khu vực II' });
  });

  it('option chỉ dựng lại khi mảng option đổi — rê chuột / change detection không dựng lại', () => {
    const cmp = render(param({ columnsShow: 'CODE,NAME' }));
    const first = cmp.selectOptions;

    fixture.detectChanges();
    expect(cmp.selectOptions).toBe(first);

    fixture.componentInstance.options = [...ROWS, { VALUE: 3, CODE: 'KV03', NAME: 'Khu vực III' }];
    fixture.detectChanges();
    expect(cmp.selectOptions).not.toBe(first);
    expect(cmp.selectOptions).toHaveSize(3);
  });

  it('Selectbox mở ra là lưới: dòng tiêu đề + ô theo cột, độ rộng cố định', async () => {
    render(param({ columnsShow: 'CODE,NAME', headersShow: 'Mã,Tên', sizeColumnsShow: '100' }));
    await openDropdown();

    const panel = document.querySelector('.param-grid-panel') as HTMLElement;
    expect(panel).withContext('panel dropdown phải mang lớp param-grid-panel').not.toBeNull();
    const head = Array.from(panel.querySelectorAll('.param-grid-head .param-grid-row span')).map((s) => s.textContent?.trim());
    expect(head).toEqual(['Mã', 'Tên']);
    // PrimeNG đặt template header TRÊN ô tìm kiếm — CSS `order` phải kéo nó xuống sát danh sách.
    const filter = panel.querySelector('input.p-select-filter') as HTMLElement;
    const headRow = panel.querySelector('.param-grid-head') as HTMLElement;
    expect(headRow.getBoundingClientRect().top).toBeGreaterThanOrEqual(filter.getBoundingClientRect().bottom);
    const firstRow = panel.querySelectorAll('li .param-grid-row')[0];
    const cells = Array.from(firstRow.querySelectorAll('span')) as HTMLElement[];
    expect(cells.map((s) => s.textContent?.trim())).toEqual(['KV01', 'Khu vực I']);
    expect(cells[0].style.flex).toContain('100px');
  });

  it('MultiSelect mở ra cũng là lưới', async () => {
    render(param({ elementType: PARAM_ELEMENT_TYPE.MULTI_SELECT, columnsShow: 'CODE,NAME', headersShow: 'Mã,Tên' }));
    await openDropdown();

    const panel = document.querySelector('.p-multiselect-overlay.param-grid-panel') as HTMLElement;
    expect(panel).not.toBeNull();
    expect(panel.querySelectorAll('.param-grid-head .param-grid-row span')).toHaveSize(2);
    expect(panel.querySelectorAll('li .param-grid-row')).toHaveSize(2);
  });

  const renderGoodsTree = (): DynamicParamFieldComponent => {
    const cmp = render(param({
      elementType: PARAM_ELEMENT_TYPE.TREE_SELECT,
      scriptOnChange: JSON.stringify({ reportParamRules: 1, emptyLabel: '-- Tất cả --', treeSearchIgnoreAccents: true }),
    }));
    fixture.componentInstance.options = [
      { VALUE: 0, PARENT_VALUE: null, NAME: 'Vật tư, thiết bị cứu hộ, cứu nạn' },
      { VALUE: 1, PARENT_VALUE: 0, NAME: 'Nhà bạt cứu sinh' },
      { VALUE: 2, PARENT_VALUE: 1, NAME: 'Nhà bạt cứu sinh loại 24,5 m²' },
      { VALUE: 3, PARENT_VALUE: 0, NAME: 'Phao áo cứu sinh' },
    ];
    fixture.detectChanges();
    return cmp;
  };

  const openTree = async (): Promise<void> => {
    fixture.debugElement.query(By.directive(TreeSelect)).componentInstance.show();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };

  it('Tên hàng mặc định hiện Tất cả và mở sẵn node gốc', () => {
    const cmp = renderGoodsTree();
    expect(cmp.treePlaceholder).toBe('-- Tất cả --');
    expect(cmp.treeValue).toBeNull();
    expect(cmp.treeOptions[0].expanded).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('-- Tất cả --');
  });

  it('chọn node cha cũng đóng cây và giữ đúng giá trị node', async () => {
    renderGoodsTree();
    await openTree();
    const label = Array.from(document.querySelectorAll('.p-tree-node-label')).find((node) => node.textContent?.trim() === 'Nhà bạt cứu sinh') as HTMLElement;
    expect(label).not.toBeUndefined();
    label.click();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.componentInstance.form.get('pKhuVuc')?.value).toBe('1');
    expect(fixture.debugElement.query(By.directive(TreeSelect)).componentInstance.overlayVisible).toBeFalse();
  });

  it('tìm tên hàng không dấu vẫn thấy node có dấu', async () => {
    renderGoodsTree();
    await openTree();
    const input = document.querySelector('input[aria-label="Tìm tên hàng"]') as HTMLInputElement;
    expect(input).not.toBeNull();
    input.value = 'nha bat';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const labels = Array.from(input.closest('.p-treeselect-overlay')!.querySelectorAll('.p-tree-node-label')).map((node) => node.textContent?.trim());
    expect(labels).toContain('Nhà bạt cứu sinh');
    expect(labels).not.toContain('Phao áo cứu sinh');
  });
});
