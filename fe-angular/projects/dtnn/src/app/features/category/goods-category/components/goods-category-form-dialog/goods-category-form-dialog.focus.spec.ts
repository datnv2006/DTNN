import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { GoodsCategoryDto } from '../../dto/goods-category.dto';
import { GoodsCategoryService } from '../../services/goods-category.service';
import { GoodsCategoryFormDialogComponent } from './goods-category-form-dialog.component';

/**
 * Quy định chung #34 — bấm Lưu mà form hỏng thì con trỏ về trường lỗi ĐẦU TIÊN.
 *
 * Template rút gọn giữ đúng thứ tự + `formcontrolname` của template thật; ô Bộ ngành dựng như
 * `p-multiselect` (input ẩn-truy-cập nằm trong thẻ bọc) để thử luôn đường tra vào thẻ bọc.
 */
const STUB_TEMPLATE = `
  <input id="ma" formcontrolname="categoryCode" />
  <input id="ten" formcontrolname="goodsClassName" />
  <div formcontrolname="ministryCodes"><input id="bo" role="combobox" /></div>
  <div formcontrolname="purpose"><span id="muc-dich" role="combobox" tabindex="0"></span></div>
`;

describe('GoodsCategoryFormDialogComponent — con trỏ về trường lỗi', () => {
  let fixture: ComponentFixture<GoodsCategoryFormDialogComponent>;
  let cmp: GoodsCategoryFormDialogComponent;
  let service: jasmine.SpyObj<GoodsCategoryService>;

  const active = () => (document.activeElement as HTMLElement | null)?.id;

  beforeEach(() => {
    service = jasmine.createSpyObj<GoodsCategoryService>('GoodsCategoryService', ['create', 'update']);
    service.create.and.returnValue(of({} as GoodsCategoryDto));
    const apDomain = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['getByTypeActive']);
    apDomain.getByTypeActive.and.returnValue(of([]));

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data: { mode: 'create' } } },
        { provide: GoodsCategoryService, useValue: service },
        { provide: ApDomainService, useValue: apDomain },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    TestBed.overrideComponent(GoodsCategoryFormDialogComponent, { set: { template: STUB_TEMPLATE, imports: [] } });
    fixture = TestBed.createComponent(GoodsCategoryFormDialogComponent);
    cmp = fixture.componentInstance;
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });

  afterEach(() => fixture.nativeElement.remove());

  it('bỏ trống hết -> focus ô Mã (nhập tay khi Thêm mới, md 21/10)', () => {
    cmp.handleSubmit();

    expect(active()).toBe('ma');
  });

  it('đã có Mã, thiếu Tên -> focus ô Tên', () => {
    cmp.form.patchValue({ categoryCode: 'LT' });

    cmp.handleSubmit();

    expect(active()).toBe('ten');
  });

  it('đã có Tên, thiếu Bộ ngành -> focus vào ô chọn Bộ ngành', () => {
    cmp.form.patchValue({ categoryCode: 'LT', goodsClassName: 'Lương thực' });

    cmp.handleSubmit();

    expect(active()).toBe('bo');
  });

  it('chỉ thiếu Mục đích -> focus ô chọn Mục đích', () => {
    cmp.form.patchValue({ categoryCode: 'LT', goodsClassName: 'Lương thực', ministryCodes: ['BTC'] });

    cmp.handleSubmit();

    expect(active()).toBe('muc-dich');
    expect(service.create).not.toHaveBeenCalled();
  });
});
