import { TestBed } from '@angular/core/testing';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { SimSignPinDialogComponent } from './sim-sign-pin-dialog.component';

describe('SimSignPinDialogComponent (pinOnWeb)', () => {
  function create(subject?: string) {
    const ref = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: ref },
        { provide: DynamicDialogConfig, useValue: { data: { subject } } },
      ],
    });
    const fixture = TestBed.createComponent(SimSignPinDialogComponent);
    fixture.detectChanges();
    return { fixture, ref, host: fixture.nativeElement as HTMLElement, cmp: fixture.componentInstance };
  }

  it('hiện đúng nhãn: tiêu đề, hint, loại chữ ký số chỉ đọc, chứng thư chỉ đọc = subject, PIN password', () => {
    const { host } = create('NGUYỄN VĂN A');
    const text = host.textContent ?? '';
    expect(text).toContain('Phê duyệt — Ký số');
    expect(text).toContain('Vui lòng nhập mã PIN để ký số phê duyệt chứng từ.');
    expect(text).toContain('Loại chữ ký số');
    const type = host.querySelector<HTMLInputElement>('#sim-sign-type');
    expect(type?.value).toBe('HSM – SIM PKI');
    expect(type?.readOnly).toBeTrue();
    const cert = host.querySelector<HTMLInputElement>('#sim-sign-cert');
    expect(cert?.value).toBe('NGUYỄN VĂN A');
    expect(cert?.readOnly).toBeTrue();
    const pin = host.querySelector<HTMLInputElement>('#sim-sign-pin');
    expect(pin?.type).toBe('password');
    expect(pin?.placeholder).toBe('Nhập mã PIN');
    expect(pin?.getAttribute('autocomplete')).toBe('off');
    expect(text).toContain('Hủy');
    expect(text).toContain('Ký số và phê duyệt');
  });

  it('PIN rỗng ⇒ lỗi inline "Vui lòng nhập mã PIN.", KHÔNG đóng', () => {
    const { fixture, ref, host, cmp } = create();
    cmp.handleSubmit();
    fixture.detectChanges();
    expect(ref.close).not.toHaveBeenCalled();
    expect(host.querySelector('[role="alert"]')?.textContent).toContain('Vui lòng nhập mã PIN.');
  });

  it('PIN toàn khoảng trắng ⇒ vẫn lỗi', () => {
    const { ref, cmp } = create();
    cmp.onPinInput('    ');
    cmp.handleSubmit();
    expect(ref.close).not.toHaveBeenCalled();
    expect(cmp.error()).toBe('Vui lòng nhập mã PIN.');
  });

  it('PIN sai định dạng (chữ, <4, >8 ký tự) ⇒ "Mã PIN gồm 4–8 chữ số.", KHÔNG đóng', () => {
    for (const bad of ['123', 'abcd', '12a456', '123456789', '12 34']) {
      const { ref, cmp } = create();
      cmp.onPinInput(bad);
      cmp.handleSubmit();
      expect(ref.close).not.toHaveBeenCalled();
      expect(cmp.error()).withContext(bad).toBe('Mã PIN gồm 4–8 chữ số.');
      TestBed.resetTestingModule();
    }
  });

  it('ô PIN: inputmode numeric, maxlength 8', () => {
    const { host } = create();
    const pin = host.querySelector<HTMLInputElement>('#sim-sign-pin');
    expect(pin?.getAttribute('inputmode')).toBe('numeric');
    expect(pin?.maxLength).toBe(8);
  });

  it('PIN hợp lệ ⇒ đóng trả PIN đã trim và xoá khỏi ô', () => {
    const { ref, cmp } = create();
    cmp.onPinInput(' 123456 ');
    cmp.handleSubmit();
    expect(ref.close).toHaveBeenCalledOnceWith('123456');
    expect(cmp.pin()).toBe('');
  });

  it('Hủy ⇒ đóng trả null, xoá PIN', () => {
    const { ref, cmp } = create();
    cmp.onPinInput('999');
    cmp.handleCancel();
    expect(ref.close).toHaveBeenCalledOnceWith(null);
    expect(cmp.pin()).toBe('');
  });

  it('gõ lại sau khi báo lỗi thì lỗi biến mất', () => {
    const { cmp } = create();
    cmp.handleSubmit();
    expect(cmp.error()).not.toBeNull();
    cmp.onPinInput('1');
    expect(cmp.error()).toBeNull();
  });
});
