import { fakeAsync, TestBed, tick } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { DocFieldKeyFacade } from '../../doc-field-key.facade';
import { DocFieldKeyListComponent } from './doc-field-key-list.component';

describe('Từ điển trường — tìm kiếm và trạng thái', () => {
  let component: DocFieldKeyListComponent;
  let facade: jasmine.SpyObj<DocFieldKeyFacade>;
  beforeEach(() => {
    facade = jasmine.createSpyObj('facade', ['init', 'destroy', 'search', 'resetFilter', 'openFormDialog', 'confirmDelete']);
    TestBed.configureTestingModule({ providers: [FormBuilder,
      { provide: TranslateService, useValue: { instant: (key: string) => key } },
      { provide: DocFieldKeyFacade, useValue: facade },
    ] });
    component = TestBed.runInInjectionContext(() => new DocFieldKeyListComponent());
    component.ngOnInit();
  });
  it('tự tìm sau khi gõ, kết hợp kiểu/trạng thái, không gửi bộ lọc IS_LOCKED đã bỏ', fakeAsync(() => {
    component.filterForm.patchValue({ dataType: 'NUMBER', status: 1 });
    facade.search.calls.reset();
    component.quickForm.controls.keyword.setValue('  QTY  ');
    tick(299); expect(facade.search).not.toHaveBeenCalled();
    tick(1); expect(facade.search).toHaveBeenCalledOnceWith({ keyword: 'QTY', dataType: 'NUMBER', status: 1 });
  }));
  it('khóa hết hiệu lực chỉ được xem kể cả gọi handler trực tiếp', () => {
    const row = { docFieldKeyId: 1, fieldKey: 'QTY', labelVi: 'Lượng', dataType: 'NUMBER', storage: 'ATTR', status: 0 };
    component.handleEdit(row); component.handleDelete(row); component.handleView(row);
    expect(facade.confirmDelete).not.toHaveBeenCalled();
    expect(facade.openFormDialog).toHaveBeenCalledOnceWith('view', row);
  });
  it('có cột hành động và thứ tự cột không trùng', () => {
    const cols = component.columns.flat();
    expect(cols.map((c) => c.field)).toContain('clickAction');
    expect(new Set(cols.map((c) => c.index)).size).toBe(cols.length);
  });
});
