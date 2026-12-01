import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import type { EndpointConfig } from '../../dto/endpoint-config.dto';
import { EndpointConfigService } from '../../services/endpoint-config.service';
import { EndpointConfigFormDialogComponent } from './endpoint-config-form-dialog.component';

/**
 * Popup khai điểm kết nối.
 *
 * Khóa 2 luật của điểm NỘI BỘ (backend cũng chặn, đây là chặn sớm): không được khai xác thực riêng
 * — gọi bằng tài khoản kỹ thuật là mất phân quyền dữ liệu mà màn hình vẫn chạy bình thường; và bắt
 * buộc cặp trường giá trị/nhãn, thiếu thì dropdown không dựng được.
 *
 * Khóa thêm chỗ dễ hỏng: `getRawValue()` trả CẢ ô đã khóa, nên đổi loại sang nội bộ mà không lọc
 * là gửi kèm phần xác thực cũ còn sót lại.
 */
describe('EndpointConfigFormDialogComponent', () => {
  let fixture: ComponentFixture<EndpointConfigFormDialogComponent>;
  let component: EndpointConfigFormDialogComponent;
  let service: jasmine.SpyObj<EndpointConfigService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  const record: EndpointConfig = {
    id: 7,
    code: 'QLVB_SEND',
    name: 'Gửi văn bản sang QLVB',
    endpointType: 'EXTERNAL_SEND',
    baseUrl: 'http://qlvb.local',
    path: '/api/documents',
    httpMethod: 'POST',
    authType: 'BASIC',
    authUsername: 'svc_qlvb',
    retry: 2,
    active: 1,
  };

  const setup = async (data: {
    mode: 'add' | 'edit' | 'view';
    editData?: EndpointConfig;
  }): Promise<void> => {
    service = jasmine.createSpyObj<EndpointConfigService>('EndpointConfigService', [
      'create',
      'update',
      'deactivate',
      'search',
      'usedBy',
    ]);
    service.usedBy.and.returnValue(
      of([{ usageType: 'FIELD_KEY', refCode: 'warehouseId', refName: 'Kho' }]),
    );
    service.create.and.returnValue(of(record));
    service.update.and.returnValue(of(record));
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [
          EndpointConfigFormDialogComponent,
          NoopAnimationsModule,
          TranslateModule.forRoot(),
        ],
        providers: [
          { provide: EndpointConfigService, useValue: service },
          { provide: DynamicDialogRef, useValue: dialogRef },
          { provide: DynamicDialogConfig, useValue: { data } },
          {
            provide: ToastService,
            useValue: jasmine.createSpyObj<ToastService>('ToastService', [
              'success',
              'error',
              'warn',
              'info',
            ]),
          },
        ],
      })
      .compileComponents();

    fixture = TestBed.createComponent(EndpointConfigFormDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  };

  describe('Thêm mới', () => {
    beforeEach(async () => {
      await setup({ mode: 'add' });
    });

    it('thêm mới thì KHÔNG tra "Dùng ở" — chưa có mã để tra', () => {
      expect(service.usedBy).not.toHaveBeenCalled();
      expect(component.usages()).toEqual([]);
    });

    it('mặc định là điểm nội bộ: khóa phần xác thực, gợi sẵn cặp id/name và cache', () => {
      const raw = component.form.getRawValue();

      expect(component.isInternal()).toBe(true);
      expect(component.form.controls.authType.disabled).toBe(true);
      expect(raw.valueField).toBe('id');
      expect(raw.labelField).toBe('name');
      expect(raw.cacheTtlSec).toBe(600);
    });

    it('backend từ chối lưu: giữ popup mở, mở lại nút Lưu, KHÔNG tự hiện lỗi lần 2 (AppInterceptor đã hiện)', () => {
      const toast = TestBed.inject(ToastService) as jasmine.SpyObj<ToastService>;
      service.create.and.returnValue(throwError(() => ({ status: 400, error: { message: 'Mã "A" đã tồn tại.' } })));
      component.form.patchValue({ code: 'A', baseUrl: 'http://x' });

      component.handleSubmit();

      expect(dialogRef.close).not.toHaveBeenCalled();
      expect(component.submitting()).toBe(false);
      expect(toast.error).not.toHaveBeenCalled();
    });

    it('phương thức chỉ có GET · POST · PUT (diem-ket-noi.md §4.2)', () => {
      expect(component.methodOptions.map((option) => option.value)).toEqual(['GET', 'POST', 'PUT']);
    });

    it('điểm nội bộ: Kiểu xác thực vẫn hiện nhưng khóa, kèm cảnh báo đỏ; không có ghi chú bên thứ 3', () => {
      const el: HTMLElement = fixture.nativeElement;

      expect(el.querySelector('cmm-select[formControlName="authType"]')).not.toBeNull();
      expect(el.querySelector('#endpoint-credential')).toBeNull();
      expect(el.querySelector('.endpoint-config-form-dialog__note--danger')).not.toBeNull();
      expect(el.textContent).not.toContain('endpointConfig.hint.externalTemplates');
    });

    it('điểm bên thứ 3: bỏ cảnh báo đỏ, hiện ô khai đăng nhập và ghi chú 3 cột khuôn gọi', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.controls.authType.setValue('BEARER');
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;

      expect(el.querySelector('.endpoint-config-form-dialog__note--danger')).toBeNull();
      expect(el.querySelector('#endpoint-credential')).not.toBeNull();
      expect(el.textContent).toContain('endpointConfig.hint.externalTemplates');
    });

    it('điểm nội bộ thiếu Khóa làm nhãn thì chặn, không gọi API', () => {
      component.form.patchValue({ code: 'A', baseUrl: 'http://x', labelField: '' });

      component.handleSubmit();

      expect(service.create).not.toHaveBeenCalled();
    });

    it('chuyển sang điểm bên ngoài thì mở lại phần xác thực và bỏ ràng buộc cặp trường', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');

      expect(component.isInternal()).toBe(false);
      expect(component.form.controls.authType.enabled).toBe(true);
      expect(component.form.controls.valueField.hasValidator).toBeDefined();

      component.form.patchValue({ code: 'A', baseUrl: 'http://x', valueField: '', labelField: '' });
      component.handleSubmit();

      expect(service.create).toHaveBeenCalled();
    });

    it('Kiểu xác thực: nội bộ chỉ có "theo phiên" (khóa); bên thứ 3 bỏ "theo phiên", mặc định "Không xác thực"', () => {
      const values = () => component.authTypeOptions().map((option) => option.value);

      expect(values()).toContain('');
      expect(component.form.controls.authType.value).toBe('');

      component.form.controls.endpointType.setValue('EXTERNAL_SEND');

      expect(values()).toEqual(['NONE', 'BASIC', 'BEARER', 'API_KEY']);
      expect(component.form.controls.authType.value).toBe('NONE');

      component.form.controls.endpointType.setValue('INTERNAL_LOOKUP');

      expect(values()).toContain('');
      expect(component.form.controls.authType.value).toBe('');
    });

    it('điểm bên thứ 3 chọn "Không xác thực" thì gửi NONE', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.patchValue({ code: 'A', baseUrl: 'http://x' });

      component.handleSubmit();

      expect(service.create.calls.mostRecent().args[0].authType).toBe('NONE');
    });

    it('điểm LẤY DỮ LIỆU BÊN THỨ 3 cũng hiện khối Dựng danh sách chọn và bắt buộc cặp trường', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_LOOKUP');

      expect(component.isLookupType()).toBe(true);
      // Vẫn khai được xác thực (chỉ điểm nội bộ mới cấm).
      expect(component.form.controls.authType.enabled).toBe(true);

      component.form.patchValue({ code: 'A', baseUrl: 'http://x', labelField: '' });
      component.handleSubmit();
      expect(service.create).not.toHaveBeenCalled();

      component.form.patchValue({ labelField: 'name' });
      component.handleSubmit();
      expect(service.create.calls.mostRecent().args[0].labelField).toBe('name');
    });

    it('điểm GỬI ĐI không gửi cặp trường lẫn Cache', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.patchValue({ code: 'A', baseUrl: 'http://x' });

      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(component.isLookupType()).toBe(false);
      expect(payload.valueField).toBe('');
      expect(payload.labelField).toBe('');
      expect(payload.cacheTtlSec).toBe(0);
    });

    it('điểm GỬI ĐI không gửi Cache dù form có sẵn 600', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.patchValue({ code: 'A', baseUrl: 'http://x', cacheTtlSec: 600 });

      component.handleSubmit();

      expect(service.create.calls.mostRecent().args[0].cacheTtlSec).toBe(0);
    });

    it('điểm nội bộ KHÔNG gửi kèm phần xác thực còn sót của loại trước đó', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.patchValue({ authType: 'BASIC', authUsername: 'svc', credentialEnc: 'abc' });

      component.form.controls.endpointType.setValue('INTERNAL_LOOKUP');
      // Ô đã khóa vẫn gán giá trị được, và `getRawValue()` đọc cả ô khóa — payload phải tự lọc,
      // không dựa vào việc ô đã bị xóa lúc đổi loại.
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.authUsername.setValue('svc');
      component.form.controls.credentialEnc.setValue('abc');
      component.form.patchValue({ code: 'A', baseUrl: 'http://x' });
      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.authType).toBeNull();
      expect(payload.authUsername).toBe('');
      expect(payload.credentialEnc).toBeUndefined();
    });
  });

  // PM-638 — diem-ket-noi.md §4.3: ô xác thực hiện theo Kiểu xác thực, ô ẩn không bắt buộc / không gửi.
  describe('Ô xác thực theo kiểu (PM-638)', () => {
    const visible = (): Record<string, boolean> => {
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      return {
        username: !!el.querySelector('#endpoint-auth-username'),
        apiKeyHeader: !!el.querySelector('#endpoint-api-key-header'),
        credential: !!el.querySelector('#endpoint-credential'),
      };
    };

    beforeEach(async () => {
      await setup({ mode: 'add' });
      component.form.patchValue({ code: 'TEST_SEC_01', baseUrl: 'http://x.local' });
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
    });

    it('NONE: không hiện ô nào', () => {
      component.form.controls.authType.setValue('NONE');
      expect(visible()).toEqual({ username: false, apiKeyHeader: false, credential: false });
    });

    it('BASIC: Tài khoản + Bí mật', () => {
      component.form.controls.authType.setValue('BASIC');
      expect(visible()).toEqual({ username: true, apiKeyHeader: false, credential: true });
    });

    it('BEARER: chỉ Bí mật', () => {
      component.form.controls.authType.setValue('BEARER');
      expect(visible()).toEqual({ username: false, apiKeyHeader: false, credential: true });
    });

    it('API_KEY: Tên header khoá + Bí mật', () => {
      component.form.controls.authType.setValue('API_KEY');
      expect(visible()).toEqual({ username: false, apiKeyHeader: true, credential: true });
    });

    it('điểm nội bộ: không hiện ô nào dù kiểu cũ là BASIC', () => {
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.endpointType.setValue('INTERNAL_LOOKUP');
      expect(visible()).toEqual({ username: false, apiKeyHeader: false, credential: false });
    });

    it('ô ẩn bị khóa: giá trị sai còn sót (vượt giới hạn) không chặn Lưu', () => {
      component.form.controls.authType.setValue('API_KEY');
      component.form.controls.authUsername.setValue('x'.repeat(500));
      component.form.controls.apiKeyHeader.setValue('X-Api-Key');

      expect(component.form.controls.authUsername.disabled).toBe(true);
      expect(component.form.valid).toBe(true);
    });

    it('BEARER: chỉ gửi bí mật, KHÔNG gửi tài khoản / tên header nhập trước khi đổi kiểu', () => {
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.authUsername.setValue('svc');
      component.form.controls.authType.setValue('API_KEY');
      component.form.controls.apiKeyHeader.setValue('X-Api-Key');
      component.form.controls.authType.setValue('BEARER');
      component.form.controls.credentialEnc.setValue('abc123');

      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.authType).toBe('BEARER');
      expect(payload.authUsername).toBe('');
      expect(payload.apiKeyHeader).toBe('');
      expect(payload.credentialEnc).toBe('abc123');
    });

    it('BASIC: gửi tài khoản + bí mật, không gửi tên header', () => {
      component.form.controls.authType.setValue('API_KEY');
      component.form.controls.apiKeyHeader.setValue('X-Api-Key');
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.authUsername.setValue('svc');
      component.form.controls.credentialEnc.setValue('pw');

      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.authUsername).toBe('svc');
      expect(payload.apiKeyHeader).toBe('');
      expect(payload.credentialEnc).toBe('pw');
    });

    it('API_KEY: gửi tên header + bí mật, không gửi tài khoản', () => {
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.authUsername.setValue('svc');
      component.form.controls.authType.setValue('API_KEY');
      component.form.controls.apiKeyHeader.setValue('X-Api-Key');
      component.form.controls.credentialEnc.setValue('k');

      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.authUsername).toBe('');
      expect(payload.apiKeyHeader).toBe('X-Api-Key');
      expect(payload.credentialEnc).toBe('k');
    });

    it('NONE: không gửi bí mật / tài khoản / tên header còn sót', () => {
      component.form.controls.authType.setValue('BASIC');
      component.form.controls.authUsername.setValue('svc');
      component.form.controls.credentialEnc.setValue('pw');
      component.form.controls.authType.setValue('NONE');

      component.handleSubmit();

      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.authType).toBe('NONE');
      expect(payload.authUsername).toBe('');
      expect(payload.apiKeyHeader).toBe('');
      expect(payload.credentialEnc).toBeUndefined();
    });

    it('Sửa bản ghi BASIC: nạp lên hiện đúng Tài khoản + Bí mật', async () => {
      await setup({ mode: 'edit', editData: record });
      expect(visible()).toEqual({ username: true, apiKeyHeader: false, credential: true });
    });
  });

  describe('Xem chi tiết', () => {
    beforeEach(async () => {
      await setup({ mode: 'view', editData: record });
    });

    it('khóa TOÀN BỘ ô — xem là chỉ đọc, không sửa nhầm được', () => {
      expect(component.isView).toBe(true);
      expect(component.form.disabled).toBe(true);
      expect(component.form.getRawValue().code).toBe('QLVB_SEND');
    });

    it('không gọi API dù có ai gọi thẳng handleSubmit', () => {
      component.handleSubmit();

      expect(service.create).not.toHaveBeenCalled();
      expect(service.update).not.toHaveBeenCalled();
    });

    it('đổi loại trong chế độ Xem KHÔNG mở khóa ô xác thực', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_LOOKUP');

      expect(component.form.controls.authType.disabled).toBe(true);
      expect(component.form.controls.credentialEnc.disabled).toBe(true);
    });

    it('vẫn tra "Dùng ở" như màn sửa', () => {
      expect(service.usedBy).toHaveBeenCalledWith(7);
      expect(component.usages()).toHaveSize(1);
    });
  });

  describe('Cập nhật', () => {
    beforeEach(async () => {
      await setup({ mode: 'edit', editData: record });
    });

    it('khóa ô Mã và nạp đúng dữ liệu cũ', () => {
      expect(component.form.controls.code.disabled).toBe(true);
      expect(component.form.getRawValue().code).toBe('QLVB_SEND');
      expect(component.form.getRawValue().authUsername).toBe('svc_qlvb');
    });

    it('để trống ô bí mật thì KHÔNG gửi lên — backend giữ bí mật cũ', () => {
      component.handleSubmit();

      const payload = service.update.calls.mostRecent().args[0];
      expect(payload.id).toBe(7);
      expect(payload.credentialEnc).toBeUndefined();
    });

    it('hàng bên thứ 3 cũ chưa khai xác thực (null) nạp lên là "Không xác thực", ô chọn không trống', async () => {
      await setup({ mode: 'edit', editData: { ...record, authType: null } });

      expect(component.form.controls.authType.value).toBe('NONE');
    });

    it('nạp danh sách "Dùng ở" của điểm đang sửa', () => {
      expect(service.usedBy).toHaveBeenCalledWith(7);
      expect(component.usages()).toHaveSize(1);
      expect(component.usageLabel('FIELD_KEY')).toBe('endpointConfig.usage.fieldKey');
    });

    it('nhập bí mật mới thì gửi lên, đã cắt khoảng trắng', () => {
      component.form.patchValue({ credentialEnc: '  bi-mat-moi  ' });

      component.handleSubmit();

      expect(service.update.calls.mostRecent().args[0].credentialEnc).toBe('bi-mat-moi');
    });

    // 15/10/2026: trước đây màn không có các ô này và lưu là backend ghi đè thành rỗng (gateway SMS hỏng im lặng).
    it('giữ nguyên phần tích hợp + filePartName khi sửa trường khác; ô trống gửi null', async () => {
      await setup({
        mode: 'edit',
        editData: {
          ...record,
          contentType: 'application/json',
          headerTemplate: '{"X-Request-Id":"${input.requestId}"}',
          requestTemplate: '{"to":"${input.phone}"}',
          responseExtract: '{"id":"$.data.messageId"}',
          resultCheck: '$.data.messageId',
          filePartName: 'file',
          signingEnabled: 0,
        },
      });
      component.form.patchValue({ name: 'Đổi tên thôi', responseExtract: '   ' });

      component.handleSubmit();

      const payload = service.update.calls.mostRecent().args[0];
      expect(payload.contentType).toBe('application/json');
      expect(payload.headerTemplate).toBe('{"X-Request-Id":"${input.requestId}"}');
      expect(payload.requestTemplate).toBe('{"to":"${input.phone}"}');
      expect(payload.resultCheck).toBe('$.data.messageId');
      expect(payload.responseExtract).toBeNull();
      expect(payload.filePartName).toBe('file');
      expect(payload.signingEnabled).toBe(0);
    });
  });

  /**
   * Lỗi tester báo 07/10 (màn Cấu hình API): nhập mã toàn dấu cách, vượt độ dài cột, hoặc số âm /
   * quá lớn → hoặc toast tiếng Anh, hoặc lỗi Oracle kèm cả câu INSERT, hoặc bấm Lưu mà im lặng.
   * Chặn sớm ở form, thông báo tiếng Việt ngay dưới ô (backend cũng chặn — đây là chặn sớm).
   */
  describe('Kiểm tra dữ liệu nhập', () => {
    beforeEach(async () => {
      await setup({ mode: 'add' });
      component.form.patchValue({ code: 'API_X', baseUrl: 'http://x' });
    });

    /** Bấm Lưu bằng sự kiện submit thật để màn OnPush vẽ lại và hiện lỗi dưới ô. */
    const submitForm = (): void => {
      (fixture.nativeElement as HTMLElement).querySelector('form')?.dispatchEvent(new Event('submit'));
      fixture.detectChanges();
    };
    const pageText = (): string => (fixture.nativeElement as HTMLElement).textContent ?? '';

    it('form hợp lệ tối thiểu thì gọi API (đối chứng cho các ca bên dưới)', () => {
      submitForm();

      expect(service.create).toHaveBeenCalled();
    });

    it('Mã toàn dấu cách: chặn, báo "Chưa nhập mã…" ngay dưới ô — không đẩy lên backend thành toast', () => {
      component.form.patchValue({ code: '   ' });

      submitForm();

      expect(service.create).not.toHaveBeenCalled();
      expect(component.form.controls.code.errors).toEqual({ required: true });
      expect(pageText()).toContain('endpointConfig.validation.codeRequired');
    });

    it('Địa chỉ gốc toàn dấu cách cũng bị chặn', () => {
      component.form.patchValue({ baseUrl: '   ' });

      submitForm();

      expect(service.create).not.toHaveBeenCalled();
      expect(pageText()).toContain('endpointConfig.validation.baseUrlRequired');
    });

    it('Mã 101 ký tự (ca của tester): chặn, báo vượt độ dài; đúng 100 thì qua', () => {
      component.form.patchValue({ code: 'A'.repeat(100) });
      expect(component.form.controls.code.valid).toBe(true);

      component.form.patchValue({ code: 'A'.repeat(101) });
      submitForm();

      expect(service.create).not.toHaveBeenCalled();
      expect(component.form.controls.code.errors?.['maxlength']).toBeDefined();
      expect(pageText()).toContain('endpointConfig.validation.maxLength');
    });

    it('giới hạn theo BYTE: 167 chữ "ệ" (167 ký tự, 501 byte) vượt Tên gọi VARCHAR2(500)', () => {
      component.form.patchValue({ name: 'ệ'.repeat(166) });
      expect(component.form.controls.name.valid).toBe(true);

      component.form.patchValue({ name: 'ệ'.repeat(167) });
      expect(component.form.controls.name.errors?.['maxlength']).toBeDefined();
    });

    it('Địa chỉ gốc 1000 · Đường dẫn 2000 · Tài khoản 200 · Tên header 100 · Bí mật 1400 (bản rõ) · Khóa 60', () => {
      // EXTERNAL_LOOKUP: vừa mở ô xác thực (điểm nội bộ khóa chúng) vừa còn cặp trường giá trị/nhãn.
      component.form.controls.endpointType.setValue('EXTERNAL_LOOKUP');
      type TextField = 'baseUrl' | 'path' | 'authUsername' | 'apiKeyHeader' | 'credentialEnc' | 'valueField' | 'labelField';
      // Ô xác thực chỉ mở theo kiểu (PM-638) — ô khóa không báo lỗi, nên chọn kiểu có ô đó.
      // Bí mật 1400: cột 2000 giữ bản mã ENC(v2:...) dài hơn bản rõ (PM-637).
      const cases: [TextField, number, string][] = [
        ['baseUrl', 1000, 'NONE'],
        ['path', 2000, 'NONE'],
        ['authUsername', 200, 'BASIC'],
        ['apiKeyHeader', 100, 'API_KEY'],
        ['credentialEnc', 1400, 'BEARER'],
        ['valueField', 60, 'NONE'],
        ['labelField', 60, 'NONE'],
      ];
      for (const [field, max, authType] of cases) {
        component.form.controls.authType.setValue(authType);
        const control = component.form.controls[field];
        control.setValue('x'.repeat(max));
        expect(control.errors?.['maxlength'] ?? null).withContext(`${field} = ${max}`).toBeNull();
        control.setValue('x'.repeat(max + 1));
        expect(control.errors?.['maxlength']).withContext(`${field} = ${max + 1}`).toBeDefined();
      }
    });

    it('Số lần thử lại = -1 (ca của tester): KHÔNG im lặng — hiện lỗi dưới ô và không gọi API', () => {
      component.form.patchValue({ retry: -1 });

      submitForm();

      expect(service.create).not.toHaveBeenCalled();
      expect(component.form.controls.retry.errors?.['min']).toBeDefined();
      expect(pageText()).toContain('endpointConfig.validation.retryRange');
    });

    it('Số lần thử lại phải 0–99999 (NUMBER(5)): 99999 qua, 100000 và 999999 bị chặn', () => {
      component.form.patchValue({ retry: 99999 });
      expect(component.form.controls.retry.valid).toBe(true);

      for (const bad of [100000, 999999]) {
        component.form.patchValue({ retry: bad });
        expect(component.form.controls.retry.errors?.['max']).withContext(`${bad}`).toBeDefined();
      }
    });

    it('Cache = -5 (ca của tester) bị chặn, báo lỗi dưới ô', () => {
      component.form.patchValue({ cacheTtlSec: -5 });

      submitForm();

      expect(service.create).not.toHaveBeenCalled();
      expect(component.form.controls.cacheTtlSec.errors?.['min']).toBeDefined();
      expect(pageText()).toContain('endpointConfig.validation.cacheRange');
    });

    it('Cache phải 0–999999 (NUMBER(6)): 999999 qua, 1234567 bị chặn', () => {
      component.form.patchValue({ cacheTtlSec: 999999 });
      expect(component.form.controls.cacheTtlSec.valid).toBe(true);

      component.form.patchValue({ cacheTtlSec: 1234567 });
      expect(component.form.controls.cacheTtlSec.errors?.['max']).toBeDefined();
    });

    it('Cache sai nhưng đã đổi sang điểm GỬI ĐI (ô Cache bị ẩn): không chặn Lưu ngầm, gửi cache = 0', () => {
      component.form.patchValue({ cacheTtlSec: -5 });
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');

      expect(component.form.controls.cacheTtlSec.disabled).toBe(true);
      submitForm();

      expect(service.create).toHaveBeenCalled();
      expect(service.create.calls.mostRecent().args[0].cacheTtlSec).toBe(0);
    });

    it('đổi lại sang loại có danh sách chọn thì ô Cache bật lại và kiểm tra lại', () => {
      component.form.controls.endpointType.setValue('EXTERNAL_SEND');
      component.form.controls.endpointType.setValue('EXTERNAL_LOOKUP');

      expect(component.form.controls.cacheTtlSec.enabled).toBe(true);
    });

    it('Xem chi tiết: ô Cache vẫn khóa dù đổi loại', async () => {
      await setup({ mode: 'view', editData: { ...record, endpointType: 'INTERNAL_LOOKUP', authType: null } });

      component.form.controls.endpointType.setValue('EXTERNAL_LOOKUP');

      expect(component.form.controls.cacheTtlSec.disabled).toBe(true);
    });
  });

  describe('Mục "Đang được dùng ở"', () => {
    it('chưa nơi nào trỏ vào: hiện câu của tài liệu §4.5, không dùng chữ "Chưa dùng" của cột lưới', async () => {
      await setup({ mode: 'view', editData: record });
      service.usedBy.and.returnValue(of([]));
      component.usages.set([]);
      fixture.detectChanges();

      expect((fixture.nativeElement as HTMLElement).textContent).toContain('endpointConfig.usedBy.noneDetail');
    });
  });
});
