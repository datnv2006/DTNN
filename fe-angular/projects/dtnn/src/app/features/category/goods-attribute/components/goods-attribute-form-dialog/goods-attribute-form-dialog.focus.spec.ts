import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import { GoodsAttribute } from '../../dto/goods-attribute.dto';
import { GoodsAttributeService } from '../../services/goods-attribute.service';
import { GoodsAttributeFormDialogComponent } from './goods-attribute-form-dialog.component';

/**
 * Quy định chung #34 — báo lỗi xong con trỏ về trường lỗi: ô form, ô lưới giá trị, lỗi trùng mã từ backend.
 *
 * Template rút gọn chỉ giữ đúng các ô con trỏ phải tới, cùng thuộc tính tra cứu như template thật
 * (`formcontrolname`, `data-value-cell`, class nút Thêm giá trị) — template thật kéo cả bộ cmm-* của core.
 */
const STUB_TEMPLATE = `
  <input id="ma" formcontrolname="maThuocTinh" />
  <input id="ten" formcontrolname="tenThuocTinh" />
  @for (row of valuelistRows(); track $index) {
    <input [attr.data-value-cell]="$index + '-code'" />
    <input [attr.data-value-cell]="$index + '-label'" />
  }
  <div class="goods-attribute-form-dialog__add-value"><button id="them">+</button></div>
`;

describe('GoodsAttributeFormDialogComponent — con trỏ về trường lỗi', () => {
  let fixture: ComponentFixture<GoodsAttributeFormDialogComponent>;
  let cmp: GoodsAttributeFormDialogComponent;
  let service: jasmine.SpyObj<GoodsAttributeService>;

  const active = () => document.activeElement as HTMLElement | null;
  const cell = (key: string) => fixture.nativeElement.querySelector(`[data-value-cell="${key}"]`);

  beforeEach(() => {
    service = jasmine.createSpyObj<GoodsAttributeService>('GoodsAttributeService', [
      'getGoodsCategoryOptions',
      'getGoodsRows',
      'getById',
      'create',
      'update',
      'resolveGoodsLabel',
    ]);
    service.getGoodsCategoryOptions.and.returnValue(of([]));
    service.getGoodsRows.and.returnValue(of([]));
    service.create.and.returnValue(of({} as GoodsAttribute));

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data: { mode: 'add' } } },
        { provide: GoodsAttributeService, useValue: service },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    TestBed.overrideComponent(GoodsAttributeFormDialogComponent, { set: { template: STUB_TEMPLATE, imports: [] } });
    fixture = TestBed.createComponent(GoodsAttributeFormDialogComponent);
    cmp = fixture.componentInstance;
    // Ngoài tài liệu thì `focus()` không ăn.
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });

  afterEach(() => fixture.nativeElement.remove());

  /** Kiểu Dropdown + nạp sẵn lưới giá trị. */
  const valueList = (rows: { valueCode: string; valueLabel: string }[]) => {
    cmp.form.patchValue({ maThuocTinh: 'TT_A', tenThuocTinh: 'A', kieuDuLieu: 'DROPDOWN' });
    cmp.valuelistRows.set(rows);
    fixture.detectChanges();
  };

  it('chỉ thiếu Tên -> focus ô Tên, không phải ô Mã phía trên', () => {
    cmp.form.patchValue({ maThuocTinh: 'TT_A', kieuDuLieu: 'TEXT' });

    cmp.handleSubmit();

    expect(active()?.id).toBe('ten');
  });

  it('Tên toàn dấu cách -> lỗi bắt buộc tại ô Tên (Quy định chung #32), không gọi API', () => {
    cmp.form.patchValue({ maThuocTinh: 'TT_A', tenThuocTinh: '   ', kieuDuLieu: 'TEXT' });

    cmp.handleSubmit();

    expect(cmp.form.get('tenThuocTinh')?.hasError('required')).toBeTrue();
    expect(service.create).not.toHaveBeenCalled();
    expect(active()?.id).toBe('ten');
  });

  it('lưới: dòng 2 có Mã mà thiếu Tên giá trị -> focus ô Tên giá trị của dòng 2', () => {
    valueList([
      { valueCode: 'A', valueLabel: 'Một' },
      { valueCode: 'B', valueLabel: '' },
    ]);

    cmp.handleSubmit();

    expect(active()).toBe(cell('1-label'));
  });

  it('lưới: trùng mã giá trị (khác hoa/thường) -> focus ô Mã của dòng trùng thứ hai', () => {
    valueList([
      { valueCode: 'A', valueLabel: 'Một' },
      { valueCode: '', valueLabel: '' },
      { valueCode: 'a', valueLabel: 'Hai' },
    ]);

    cmp.handleSubmit();

    expect(active()).toBe(cell('2-code'));
  });

  it('lưới: không còn dòng nào -> focus nút Thêm giá trị', () => {
    valueList([]);

    cmp.handleSubmit();

    expect(active()?.id).toBe('them');
  });

  it('backend báo trùng mã thuộc tính -> focus ô Mã', () => {
    service.create.and.returnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'BUSINESS_VALIDATION_FAILED', detail: 'Thuộc tính hàng hóa với mã TT_A đã tồn tại' },
          }),
      ),
    );
    cmp.form.patchValue({ maThuocTinh: 'TT_A', tenThuocTinh: 'A', kieuDuLieu: 'TEXT' });

    cmp.handleSubmit();

    expect(active()?.id).toBe('ma');
  });
});
