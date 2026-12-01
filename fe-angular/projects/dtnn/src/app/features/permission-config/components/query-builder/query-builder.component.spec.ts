import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { PermissionDomainService } from '../../services/permission-domain.service';
import { QueryBuilderComponent } from './query-builder.component';

/**
 * Toán tử inPermittedWarehouse: backend tự lấy kho theo Phân quyền kho của user đăng nhập,
 * nên ô giá trị phải ẩn và rule lưu xuống phải có value = null (không gửi user/kho từ màn).
 */
describe('QueryBuilderComponent — inPermittedWarehouse', () => {
  let fixture: ComponentFixture<QueryBuilderComponent>;
  let component: QueryBuilderComponent;
  let emitted: string;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [QueryBuilderComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        {
          provide: PermissionDomainService,
          useValue: {
            getOperators: () =>
              of([
                { value: '=', label: 'Bằng (=)' },
                { value: 'inPermittedWarehouse', label: 'Thuộc kho được phân quyền (kể cả kho con)' },
              ]),
            getCombinators: () => of([{ value: 'and', label: 'VÀ (AND)' }]),
            getNoValueOperators: () => of(['isNull', 'isNotNull', 'inPermittedWarehouse']),
            getDateOperators: () => of(['=', 'isNull', 'isNotNull']),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(QueryBuilderComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    component.registerOnChange((value) => (emitted = value));
  });

  it('có trong danh sách toán tử chọn được (nạp từ AP_DOMAIN)', () => {
    expect(component.operatorOptions.map((o) => o.value)).toContain('inPermittedWarehouse');
  });

  it('không cần nhập giá trị (giống isNull/isNotNull)', () => {
    expect(component.needsValue('inPermittedWarehouse')).toBeFalse();
    expect(component.needsValue('isNull')).toBeFalse();
    expect(component.needsValue('=')).toBeTrue();
  });

  it('nạp rule đã lưu rồi phát lại JSON với value = null dù ô giá trị còn dữ liệu cũ', () => {
    component.writeValue(
      JSON.stringify({ combinator: 'and', rules: [{ field: 'WAREHOUSE_ID', operator: 'inPermittedWarehouse', value: null }] }),
    );
    component.rules.at(0).patchValue({ value: '123' });

    const rule = JSON.parse(emitted);
    expect(rule.rules).toEqual([{ field: 'WAREHOUSE_ID', operator: 'inPermittedWarehouse', value: null }]);
  });
});

/**
 * Toán tử inPermittedWarehouseTree (không giá trị) và inUserScope (giá trị là TÊN_VIEW.CỘT) — dùng bởi các rule
 * NH_READ_* của nhập hàng (102, 103, 104, 107). Màn phải nạp lại đúng toán tử đã lưu và không ép giá trị sang số.
 */
describe('QueryBuilderComponent — inPermittedWarehouseTree / inUserScope', () => {
  let fixture: ComponentFixture<QueryBuilderComponent>;
  let component: QueryBuilderComponent;
  let emitted: string;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [QueryBuilderComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        {
          provide: PermissionDomainService,
          useValue: {
            getOperators: () =>
              of([
                { value: '=', label: 'Bằng (=)' },
                { value: 'isNull', label: 'Rỗng (IS NULL)' },
                { value: 'inPermittedWarehouseTree', label: 'Thuộc cây kho được phân quyền' },
                { value: 'inUserScope', label: 'Thuộc phạm vi của người dùng' },
              ]),
            getCombinators: () =>
              of([
                { value: 'and', label: 'VÀ (AND)' },
                { value: 'or', label: 'HOẶC (OR)' },
              ]),
            getNoValueOperators: () => of(['isNull', 'isNotNull', 'inPermittedWarehouse', 'inPermittedWarehouseTree']),
            getDateOperators: () => of(['=', 'isNull', 'isNotNull']),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(QueryBuilderComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    component.registerOnChange((value) => (emitted = value));
  });

  it('có trong danh sách toán tử chọn được (nạp từ AP_DOMAIN)', () => {
    const values = component.operatorOptions.map((o) => o.value);
    expect(values).toContain('inPermittedWarehouseTree');
    expect(values).toContain('inUserScope');
  });

  it('inPermittedWarehouseTree không cần giá trị, inUserScope cần giá trị dạng tham chiếu', () => {
    expect(component.needsValue('inPermittedWarehouseTree')).toBeFalse();
    expect(component.needsValue('inUserScope')).toBeTrue();
    expect(component.isReferenceOperator('inUserScope')).toBeTrue();
    expect(component.isReferenceOperator('=')).toBeFalse();
  });

  it('nạp rule 102 (inPermittedWarehouseTree) giữ nguyên toán tử và phát value = null dù ô giá trị còn dữ liệu cũ', () => {
    component.writeValue(
      JSON.stringify({ combinator: 'and', rules: [{ field: 'WAREHOUSE_ID', operator: 'inPermittedWarehouseTree', value: null }] }),
    );
    component.rules.at(0).patchValue({ value: '123' });

    const rule = JSON.parse(emitted);
    expect(rule.combinator).toBe('and');
    expect(rule.rules).toEqual([{ field: 'WAREHOUSE_ID', operator: 'inPermittedWarehouseTree', value: null }]);
  });

  it('nạp rule 104 (OR của isNull và inPermittedWarehouseTree) giữ nguyên combinator và cả hai toán tử', () => {
    component.writeValue(
      JSON.stringify({
        combinator: 'or',
        rules: [
          { field: 'WAREHOUSE_ID', operator: 'isNull', value: null },
          { field: 'WAREHOUSE_ID', operator: 'inPermittedWarehouseTree', value: null },
        ],
      }),
    );
    component.rules.at(1).patchValue({ value: '' });

    const rule = JSON.parse(emitted);
    expect(rule.combinator).toBe('or');
    expect(rule.rules.map((r: { operator: string }) => r.operator)).toEqual(['isNull', 'inPermittedWarehouseTree']);
  });

  it('nạp rule 107 (inUserScope) giữ nguyên chuỗi tham chiếu, không ép sang số', () => {
    component.availableFields = [{ value: 'DOC_HEADER_ID', label: 'DOC_HEADER_ID', dataType: 'NUMBER' }];
    component.writeValue(
      JSON.stringify({
        combinator: 'and',
        rules: [{ field: 'DOC_HEADER_ID', operator: 'inUserScope', value: 'V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID' }],
      }),
    );
    component.rules.at(0).patchValue({ value: 'V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID' });

    const rule = JSON.parse(emitted);
    expect(rule.rules).toEqual([
      { field: 'DOC_HEADER_ID', operator: 'inUserScope', value: 'V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID' },
    ]);
  });

  it('thêm điều kiện inUserScope trên trường số: chỉ chấp nhận giá trị dạng TÊN_VIEW.CỘT', () => {
    component.availableFields = [{ value: 'DOC_HEADER_ID', label: 'DOC_HEADER_ID', dataType: 'NUMBER' }];
    component.addCondition();
    const row = component.rules.at(0);

    row.patchValue({ field: 'DOC_HEADER_ID', operator: 'inUserScope', value: 'V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID' });
    expect(row.get('value')?.valid).toBeTrue();

    // Giá trị số hợp lệ với trường số nhưng không phải tham chiếu view
    row.patchValue({ value: '123' });
    expect(row.get('value')?.valid).toBeFalse();
  });

  it('đổi từ inUserScope về toán tử thường thì trường số lại kiểm giá trị số', () => {
    component.availableFields = [{ value: 'DOC_HEADER_ID', label: 'DOC_HEADER_ID', dataType: 'NUMBER' }];
    component.addCondition();
    const row = component.rules.at(0);
    row.patchValue({ field: 'DOC_HEADER_ID', operator: 'inUserScope', value: 'V_NH_DOCUMENT_SCOPE.DOC_HEADER_ID' });

    row.patchValue({ operator: '=' });

    expect(row.get('value')?.valid).toBeFalse();
  });
});
