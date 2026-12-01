import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { PreservationSignDialogData } from '../../dto/preservation-book.dto';
import { PreservationSignDialogComponent } from './preservation-sign-dialog.component';

describe('PreservationSignDialogComponent — logic của popup ký số (bỏ template)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  function create(data?: PreservationSignDialogData): PreservationSignDialogComponent {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(PreservationSignDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(PreservationSignDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('phê duyệt sổ: popup "Phê duyệt — Ký số" có Loại chữ ký số (USB Token) + Chứng thư số (đầu danh sách) + Mã PIN', () => {
    const cmp = create({ mode: 'book' });

    expect(cmp.isBookMode).toBeTrue();
    expect(cmp.titleKey).toBe('qualityWorkflow.sign.title');
    expect(cmp.confirmKey).toBe('qualityWorkflow.sign.submit');
    expect(cmp.form.getRawValue()).toEqual({ signType: 'USB_TOKEN', certificate: 'DEFAULT', pin: '' });
    expect(cmp.signTypeOptions.map((option) => option.label)).toEqual(['qualityWorkflow.sign.typeUsbToken']);
    expect(cmp.certificateOptions.map((option) => option.label)).toEqual(['qualityWorkflow.sign.certificateDefault']);
  });

  it('ký số ghi chép (tester 16/10): tiêu đề "Ký số ghi chép", nút "Xác nhận ký", chỉ nhập Mã PIN — KHÔNG mượn nhãn "Phê duyệt"', () => {
    const cmp = create({ mode: 'log' });

    expect(cmp.isBookMode).toBeFalse();
    expect(cmp.titleKey).toBe('qualityPreservationBook.sign.logTitle');
    expect(cmp.confirmKey).toBe('qualityPreservationBook.sign.logConfirm');
    expect(cmp.titleKey).not.toContain('qualityWorkflow');
    expect(cmp.confirmKey).not.toContain('qualityWorkflow.action.approve');
  });

  it('phê duyệt bìa sổ: có dòng hướng dẫn riêng của sổ + dòng "Chứng từ: <Số sổ>" + 2 ô khóa', () => {
    const cmp = create({ mode: 'book', bookNo: 'SBQ-2026-0001' });

    expect(cmp.showSignFields).toBeTrue();
    expect(cmp.showDocument).toBeTrue();
    expect(cmp.hintKey).toBe('qualityPreservationBook.sign.bookHint');
    expect(cmp.bookNo).toBe('SBQ-2026-0001');
  });

  it('gửi duyệt (md 28/10): "Gửi duyệt — Ký số" — Loại chữ ký số · Chứng thư số · Mã PIN, nút "Ký số và gửi duyệt", không có dòng Chứng từ / hướng dẫn', () => {
    const cmp = create({ mode: 'submit' });

    expect(cmp.isBookMode).toBeFalse();
    expect(cmp.showSignFields).toBeTrue();
    expect(cmp.showDocument).toBeFalse();
    expect(cmp.hintKey).toBeNull();
    expect(cmp.titleKey).toBe('qualityWorkflow.sign.submitTitle');
    expect(cmp.confirmKey).toBe('qualityWorkflow.sign.submitConfirm');
    expect(cmp.form.getRawValue()).toEqual({ signType: 'USB_TOKEN', certificate: 'DEFAULT', pin: '' });
  });

  it('phê duyệt chứng từ khác sổ (hồ sơ bảo hành): "Phê duyệt — Ký số", dòng hướng dẫn do nơi gọi truyền, KHÔNG có dòng Chứng từ', () => {
    const cmp = create({ mode: 'approve', hintKey: 'qualityMaintenance.sign.approveHint' });

    expect(cmp.titleKey).toBe('qualityWorkflow.sign.title');
    expect(cmp.confirmKey).toBe('qualityWorkflow.sign.submit');
    expect(cmp.showSignFields).toBeTrue();
    expect(cmp.showDocument).toBeFalse();
    expect(cmp.hintKey).toBe('qualityMaintenance.sign.approveHint');
  });

  it('ký số ghi chép: chỉ ô Mã PIN — không hiện 2 ô khóa, không dòng Chứng từ, không dòng hướng dẫn', () => {
    const cmp = create({ mode: 'log' });

    expect(cmp.showSignFields).toBeFalse();
    expect(cmp.showDocument).toBeFalse();
    expect(cmp.hintKey).toBeNull();
  });

  it('gửi duyệt: Mã PIN bắt buộc như các chế độ khác — để trống thì KHÔNG đóng popup', () => {
    const cmp = create({ mode: 'submit' });

    cmp.handleSubmit();

    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(cmp.form.controls.pin.errors).toEqual({ required: true });

    cmp.form.controls.pin.setValue(' 654321 ');
    cmp.handleSubmit();
    expect(dialogRef.close).toHaveBeenCalledOnceWith('654321');
  });

  it('không truyền dữ liệu: mặc định là phê duyệt sổ', () => {
    expect(create(undefined).isBookMode).toBeTrue();
  });

  it('Mã PIN bắt buộc: để trống hoặc toàn khoảng trắng thì KHÔNG đóng popup, ô PIN báo thiếu và đã chạm', () => {
    const cmp = create({ mode: 'book' });

    for (const pin of ['', '    ']) {
      cmp.form.controls.pin.setValue(pin);
      cmp.handleSubmit();

      expect(dialogRef.close).not.toHaveBeenCalled();
      expect(cmp.form.controls.pin.errors).toEqual({ required: true });
      expect(cmp.form.controls.pin.touched).toBeTrue();
    }
  });

  it('có Mã PIN: đóng popup và trả đúng PIN đã cắt khoảng trắng', () => {
    const cmp = create({ mode: 'log' });
    cmp.form.controls.pin.setValue('  123456 ');

    cmp.handleSubmit();

    expect(dialogRef.close).toHaveBeenCalledOnceWith('123456');
  });

  it('Hủy: đóng popup trả null (nơi gọi không làm gì)', () => {
    const cmp = create({ mode: 'book' });

    cmp.handleCancel();

    expect(dialogRef.close).toHaveBeenCalledOnceWith(null);
  });
});
