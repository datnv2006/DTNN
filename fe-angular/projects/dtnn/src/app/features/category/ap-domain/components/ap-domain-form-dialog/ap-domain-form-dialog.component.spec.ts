import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonDialogService } from '@cdtnn-core/ui';
import { provideTranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import { ApDomain, ApDomainDialogMode } from '../../dto/ap-domain.dto';
import { ApDomainService } from '../../services/ap-domain.service';
import { ApDomainFormDialogComponent } from './ap-domain-form-dialog.component';

/**
 * Hai luồng đưa con trỏ của popup Danh mục dùng chung:
 *  1. **Mở popup** -> ô nhập đầu tiên còn bật.
 *  2. **Bấm Lưu mà form hỏng** -> trường LỖI đầu tiên.
 *  3. **Backend báo trùng (Loại, Mã)** -> ô Mã.
 *
 * Bẫy của luồng 2: cách làm phổ biến là quét DOM `querySelector('.ng-invalid input')`, nhưng
 * `NgControlStatusGroup` của Angular khớp cả `[formGroup]` nên **thẻ `<form>` cũng mang
 * `.ng-invalid`** khi form hỏng ⇒ selector đó khớp MỌI input và trả về ô TRÊN CÙNG, dù ô đó
 * không lỗi. Focus vào ô không lỗi thì vô nghĩa. `regulation-type-form-dialog.component.ts:409`
 * đang dính đúng lỗi này.
 *
 * Dựng DOM thật (`createComponent`) chứ không inject component trần: điểm dễ vỡ nằm ở chỗ khớp
 * giữa tên control và `id` trên template, inject trần không bắt được.
 */
describe('ApDomainFormDialogComponent — con trỏ', () => {
  let fixture: ComponentFixture<ApDomainFormDialogComponent>;
  let component: ApDomainFormDialogComponent;
  let service: jasmine.SpyObj<ApDomainService>;

  /** Id trên template đặt theo khuôn `ap-domain-<tên control>`. */
  const o = (key: string) =>
    fixture.nativeElement.querySelector(`#ap-domain-${key}`) as HTMLElement | null;

  const banGhi: ApDomain = { id: 1, type: 'T', code: 'C', name: 'N', value: 'V', status: 1 };

  /**
   * `mode` chốt ngay lúc khởi tạo component nên mỗi chế độ phải dựng lại TestBed từ đầu:
   * `overrideProvider` ném lỗi *"Cannot override provider when the test module has already been
   * instantiated"* nếu gọi sau `createComponent`.
   */
  const dung = async (mode: ApDomainDialogMode, editData?: ApDomain) => {
    TestBed.resetTestingModule();

    service = jasmine.createSpyObj<ApDomainService>('ApDomainService', [
      'create',
      'update',
      'getByTypeActive',
    ]);
    service.getByTypeActive.and.returnValue(of([]));
    // Form hợp lệ thì `handleSubmit()` gọi thẳng API — không stub là spy trả `undefined`
    // rồi `.subscribe()` nổ, test đỏ vì lý do chẳng liên quan gì tới con trỏ.
    service.create.and.returnValue(of(banGhi));

    await TestBed.configureTestingModule({
      imports: [ApDomainFormDialogComponent],
      providers: [
        provideTranslateService(),
        { provide: ApDomainService, useValue: service },
        { provide: DynamicDialogRef, useValue: { close: () => undefined } },
        { provide: DynamicDialogConfig, useValue: { data: { mode, editData } } },
        { provide: CommonDialogService, useValue: { openDialog: () => of(null) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(ApDomainFormDialogComponent);
    component = fixture.componentInstance;
    // Popup dựng ngoài luồng tài liệu trong test -> gắn vào body, không thì focus() không ăn.
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  };

  afterEach(() => fixture?.nativeElement.remove());

  // Quy định chung #40 (hanx đổi 20/10, trước đó chỉ Thêm mới): mọi chế độ sửa được đều đưa con
  // trỏ vào ô ĐẦU TIÊN còn bật.
  describe('mở popup -> con trỏ vào ô nhập đầu tiên còn sửa được', () => {
    it('Thêm mới -> Loại tham số', async () => {
      await dung('add');

      expect(document.activeElement).toBe(o('type'));
    });

    it('Nhân bản -> Loại tham số', async () => {
      await dung('copy', banGhi);

      expect(document.activeElement).toBe(o('type'));
    });

    it('Sửa -> Tên tham số (Loại + Mã đã khoá)', async () => {
      await dung('edit', banGhi);

      expect(document.activeElement).toBe(o('name'));
    });

    it('Xem -> KHÔNG focus ô nào', async () => {
      await dung('view', banGhi);

      expect(document.activeElement).not.toBe(o('type'));
      expect(document.activeElement).not.toBe(o('name'));
    });
  });

  describe('bấm Lưu mà form hỏng -> trường LỖI đầu tiên', () => {
    beforeEach(async () => {
      await dung('add');
    });

    it('bỏ trống hết -> focus ô ĐẦU TIÊN (Loại danh mục)', () => {
      component.handleSubmit();

      expect(document.activeElement).toBe(o('type'));
    });

    it('điền Loại + Mã + Tên, để trống Giá trị -> focus ô GIÁ TRỊ, KHÔNG phải ô trên cùng', () => {
      component.form.patchValue({ type: 'COMMON_STATUS', code: 'ACTIVE', name: 'Hiệu lực' });

      component.handleSubmit();

      expect(document.activeElement).toBe(o('value'));
      // Chốt lại đúng cái bẫy: ô trên cùng hợp lệ thì tuyệt đối không được nhận con trỏ.
      expect(document.activeElement).not.toBe(o('type'));
    });

    it('chỉ thiếu Tên -> focus ô TÊN, bỏ qua 2 ô hợp lệ phía trên', () => {
      component.form.patchValue({ type: 'COMMON_STATUS', code: 'ACTIVE', value: '1' });

      component.handleSubmit();

      expect(document.activeElement).toBe(o('name'));
    });

    it('Tên chỉ toàn dấu cách -> coi là bỏ trống, focus ô TÊN (Quy định chung #32)', () => {
      component.form.patchValue({ type: 'T', code: 'C', name: '   ', value: 'V' });

      component.handleSubmit();

      expect(component.form.controls.name.hasError('required')).toBeTrue();
      expect(service.create).not.toHaveBeenCalled();
      expect(document.activeElement).toBe(o('name'));
    });

    it('Mô tả không bắt buộc -> để trống vẫn không bao giờ bị coi là lỗi', () => {
      component.form.patchValue({ type: 'T', code: 'C', name: 'N', value: 'V', description: '' });

      expect(component.form.valid).toBeTrue();
    });

    it('form hợp lệ -> không đụng tới con trỏ', () => {
      component.form.patchValue({ type: 'T', code: 'C', name: 'N', value: 'V' });
      o('type')?.blur();

      component.handleSubmit();

      expect(document.activeElement).not.toBe(o('type'));
      expect(document.activeElement).not.toBe(o('value'));
    });
  });

  describe('backend báo lỗi -> con trỏ về trường lỗi (Quy định chung #34)', () => {
    const loi = (detail: string) =>
      new HttpErrorResponse({ status: 400, error: { code: 'BUSINESS_VALIDATION_FAILED', detail, message: detail } });

    beforeEach(async () => {
      await dung('add');
      component.form.patchValue({ type: 'T', code: 'C', name: 'N', value: 'V' });
      o('type')?.blur();
    });

    it('trùng Loại + Mã -> focus ô MÃ', () => {
      service.create.and.returnValue(throwError(() => loi('Loại danh mục T và Mã danh mục C đã tồn tại')));

      component.handleSubmit();

      expect(document.activeElement).toBe(o('code'));
      expect(component.submitting()).toBeFalse();
    });

    it('lỗi khác -> không đụng tới con trỏ', () => {
      service.create.and.returnValue(throwError(() => loi('Hệ thống bận')));

      component.handleSubmit();

      expect(document.activeElement).not.toBe(o('code'));
    });
  });
});
