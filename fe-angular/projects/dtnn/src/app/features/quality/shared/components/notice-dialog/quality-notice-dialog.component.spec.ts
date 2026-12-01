import { TestBed } from '@angular/core/testing';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { QualityNoticeDialogComponent, type QualityNoticeDialogData } from './quality-notice-dialog.component';

describe('QualityNoticeDialogComponent — popup "Thông báo" (nút OK)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  function create(data?: QualityNoticeDialogData): QualityNoticeDialogComponent {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo bộ cmm-* của core (cùng cách spec các dialog khác trong repo).
    TestBed.overrideComponent(QualityNoticeDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(QualityNoticeDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('hiện đúng câu báo được truyền vào', () => {
    expect(create({ message: 'Số lượng theo lô phải là số nguyên lớn hơn 0.' }).message).toBe(
      'Số lượng theo lô phải là số nguyên lớn hơn 0.',
    );
  });

  it('không truyền dữ liệu thì câu báo rỗng, không vỡ', () => {
    expect(create(undefined).message).toBe('');
  });

  it('bấm OK (hoặc ×) chỉ đóng popup, không trả giá trị', () => {
    const cmp = create({ message: 'x' });

    cmp.handleClose();

    expect(dialogRef.close).toHaveBeenCalledOnceWith();
  });
});
