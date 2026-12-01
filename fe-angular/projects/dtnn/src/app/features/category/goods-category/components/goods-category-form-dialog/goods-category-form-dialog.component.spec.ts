import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { GoodsCategoryDto } from '../../dto/goods-category.dto';
import { GoodsCategoryService } from '../../services/goods-category.service';
import { GoodsCategoryFormDialogComponent } from './goods-category-form-dialog.component';

describe('GoodsCategoryFormDialogComponent', () => {
  let service: jasmine.SpyObj<GoodsCategoryService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  function create(data: { mode: string; editData?: GoodsCategoryDto }): GoodsCategoryFormDialogComponent {
    service = jasmine.createSpyObj<GoodsCategoryService>('GoodsCategoryService', ['create', 'update']);
    service.create.and.returnValue(of({} as GoodsCategoryDto));
    service.update.and.returnValue(of({} as GoodsCategoryDto));
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    const apDomain = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['getByTypeActive']);
    apDomain.getByTypeActive.and.returnValue(of([]));

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: GoodsCategoryService, useValue: service },
        { provide: ApDomainService, useValue: apDomain },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic form — bỏ template để khỏi kéo cả bộ cmm-* của core.
    TestBed.overrideComponent(GoodsCategoryFormDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(GoodsCategoryFormDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  function fillRequired(cmp: GoodsCategoryFormDialogComponent): void {
    cmp.form.patchValue({ categoryCode: 'LT', goodsClassName: 'Lương thực', ministryCodes: ['BTC'], purpose: 'BAO_QUAN' });
  }

  it('Thêm mới: mã nhập tay, bắt buộc (kể cả chuỗi toàn khoảng trắng), tối đa 50 ký tự', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);
    const code = cmp.form.controls.categoryCode;

    expect(code.enabled).toBeTrue();
    expect(cmp.form.valid).toBeTrue();

    code.setValue('');
    expect(code.hasError('required')).toBeTrue();
    code.setValue('   ');
    expect(code.hasError('required')).toBeTrue();
    code.setValue('X'.repeat(51));
    expect(code.hasError('maxlength')).toBeTrue();
    code.setValue('X'.repeat(50));
    expect(code.valid).toBeTrue();
  });

  it('Thêm mới: mã chỉ nhận chữ in hoa, số, _ và - (chặn chèn tham số URL / công thức Excel)', () => {
    const cmp = create({ mode: 'create' });
    const code = cmp.form.controls.categoryCode;

    for (const bad of ['lt', 'A B', 'A&type=STATUS', 'A#x', '=1+1', '@SUM(A1)', 'MUỐI', 'A%25']) {
      code.setValue(bad);
      expect(code.hasError('pattern')).withContext(bad).toBeTrue();
    }
    code.setValue('VT-CHCN_01');
    expect(code.valid).toBeTrue();
  });

  it('Gõ chữ thường thì ô Mã tự đổi in hoa', () => {
    const cmp = create({ mode: 'create' });
    const input = document.createElement('input');
    input.value = 'vt-chcn';

    cmp.onCategoryCodeInput({ target: input } as unknown as Event);

    expect(cmp.form.controls.categoryCode.value).toBe('VT-CHCN');
    expect(cmp.form.controls.categoryCode.valid).toBeTrue();
  });

  it('Thêm mới: payload mang mã đã nhập', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);
    cmp.form.controls.categoryCode.setValue('VT-CHCN');

    cmp.handleSubmit();

    expect(service.create.calls.mostRecent().args[0].categoryCode).toBe('VT-CHCN');
  });

  it('Nhân bản: mã để trống, nhập được', () => {
    const cmp = create({
      mode: 'copy',
      editData: { id: 5, categoryCode: '03', categoryName: 'Muối', ministryCodes: ['BTC'], purpose: 'DU_TRU', status: 1 },
    });

    expect(cmp.form.controls.categoryCode.value).toBe('');
    expect(cmp.form.controls.categoryCode.enabled).toBeTrue();
    expect(cmp.form.controls.categoryCode.hasError('required')).toBeTrue();
  });

  it('Sửa: hiện mã đã có nhưng khoá, payload giữ mã cũ', () => {
    const cmp = create({
      mode: 'edit',
      editData: {
        id: 5,
        categoryCode: '03',
        categoryName: 'Muối',
        ministryCode: 'BTC',
        ministryCodes: ['BTC'],
        purpose: 'DU_TRU',
        status: 1,
      },
    });

    expect(cmp.form.controls.categoryCode.value).toBe('03');
    expect(cmp.form.controls.categoryCode.disabled).toBeTrue();

    cmp.handleSubmit();
    const payload = service.update.calls.mostRecent().args[0];
    expect(payload.categoryCode).toBe('03');
    expect(payload.id).toBe(5);
    expect(payload.purpose).toBe('DU_TRU');
  });

  it('Mục đích bắt buộc', () => {
    const cmp = create({ mode: 'create' });
    cmp.form.patchValue({ goodsClassName: 'Lương thực', ministryCodes: ['BTC'] });

    expect(cmp.form.controls.purpose.hasError('required')).toBeTrue();
    expect(cmp.form.valid).toBeFalse();
  });

  it('Mục đích ≠ KHAC: ô "Mục đích (Khác)" ẩn và không bắt buộc', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);

    expect(cmp.isPurposeOther()).toBeFalse();
    expect(cmp.form.controls.purposeOther.valid).toBeTrue();
  });

  it('Mục đích = KHAC: hiện ô, bắt buộc (kể cả chuỗi toàn khoảng trắng) và tối đa 100 ký tự', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);

    cmp.form.controls.purpose.setValue('KHAC');
    expect(cmp.isPurposeOther()).toBeTrue();
    expect(cmp.form.controls.purposeOther.hasError('required')).toBeTrue();
    expect(cmp.form.valid).toBeFalse();

    cmp.form.controls.purposeOther.setValue('   ');
    expect(cmp.form.controls.purposeOther.hasError('required')).toBeTrue();

    cmp.form.controls.purposeOther.setValue('a'.repeat(101));
    expect(cmp.form.controls.purposeOther.hasError('maxlength')).toBeTrue();

    cmp.form.controls.purposeOther.setValue('a'.repeat(100));
    expect(cmp.form.valid).toBeTrue();
  });

  it('Đổi từ KHAC sang mã khác thì ô Khác bị ẩn, xoá giá trị và không lọt vào payload', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);
    cmp.form.controls.purpose.setValue('KHAC');
    cmp.form.controls.purposeOther.setValue('Phục vụ lễ hội');

    cmp.form.controls.purpose.setValue('DU_TRU');

    expect(cmp.isPurposeOther()).toBeFalse();
    expect(cmp.form.controls.purposeOther.value).toBe('');
    cmp.handleSubmit();
    const payload = service.create.calls.mostRecent().args[0];
    expect(payload.purpose).toBe('DU_TRU');
    expect(payload.purposeOther).toBeNull();
  });

  it('Mục đích = KHAC: payload mang purposeOther đã trim', () => {
    const cmp = create({ mode: 'create' });
    fillRequired(cmp);
    cmp.form.controls.purpose.setValue('KHAC');
    cmp.form.controls.purposeOther.setValue('  Phục vụ lễ hội ');

    cmp.handleSubmit();

    const payload = service.create.calls.mostRecent().args[0];
    expect(payload.purpose).toBe('KHAC');
    expect(payload.purposeOther).toBe('Phục vụ lễ hội');
  });

  it('Xem bản ghi KHAC: nạp lại cả purpose lẫn purposeOther', () => {
    const cmp = create({
      mode: 'view',
      editData: { id: 1, categoryCode: '01', categoryName: 'X', purpose: 'KHAC', purposeOther: 'Tự nhập', ministryCodes: ['BTC'] },
    });

    expect(cmp.isPurposeOther()).toBeTrue();
    expect(cmp.form.controls.purposeOther.value).toBe('Tự nhập');
    expect(cmp.form.disabled).toBeTrue();
  });
});
