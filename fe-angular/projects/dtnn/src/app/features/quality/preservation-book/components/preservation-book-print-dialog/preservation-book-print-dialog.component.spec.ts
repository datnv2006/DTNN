import { TestBed } from '@angular/core/testing';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { PreservationBook, PreservationBookPrintDialogData } from '../../dto/preservation-book.dto';
import { PreservationBookPrintDialogComponent } from './preservation-book-print-dialog.component';

/** "Bảng chữ ký" 4 ô của bìa sổ (So-bao-quan.md 28/10): họ tên + "✓ Đã ký số" / "✕ Từ chối" / trống. */
describe('PreservationBookPrintDialogComponent — Bảng chữ ký (bỏ template)', () => {
  function create(book: Partial<PreservationBook>): PreservationBookPrintDialogComponent {
    const data: PreservationBookPrintDialogData = { book: book as PreservationBook, logs: [] };
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data } },
      ],
    });
    TestBed.overrideComponent(PreservationBookPrintDialogComponent, { set: { template: '', imports: [] } });
    return TestBed.createComponent(PreservationBookPrintDialogComponent).componentInstance;
  }

  it('luôn đủ 4 ô theo thứ tự bản in, mỗi ô đi với dữ liệu cùng vị trí', () => {
    const cmp = create({
      signSlots: [
        { role: 'thuKho', status: 'SIGNED', signerName: 'Nguyễn Văn A' },
        { role: 'truongDiemKho', status: 'REJECTED', signerName: 'Trần Thị B' },
        { role: 'truongPhongKtbq', status: 'PENDING' },
        { role: 'ktChiCucTruong', status: 'PENDING' },
      ],
    });

    expect(cmp.signCells().map((cell) => cell.role)).toEqual([
      'THỦ KHO',
      'TRƯỞNG ĐIỂM KHO',
      'TRƯỞNG PHÒNG KTBQ',
      'CHI CỤC TRƯỞNG',
    ]);
    expect(cmp.signCells().map((cell) => cell.slot?.status)).toEqual(['SIGNED', 'REJECTED', 'PENDING', 'PENDING']);
    expect(cmp.signCells()[0].slot?.signerName).toBe('Nguyễn Văn A');
  });

  it('sổ Đã duyệt từ trước: backend trả đủ 4 ô đã ký (không họ tên) — bảng hiện đủ 4 ô đã ký', () => {
    const cmp = create({
      signSlots: ['thuKho', 'truongDiemKho', 'truongPhongKtbq', 'ktChiCucTruong'].map((role) => ({
        role,
        status: 'SIGNED' as const,
      })),
    });

    expect(cmp.signCells().every((cell) => cell.slot?.status === 'SIGNED')).toBeTrue();
    expect(cmp.signCells().every((cell) => !cell.slot?.signerName)).toBeTrue();
  });

  it('chưa có dữ liệu chữ ký (sổ Dự thảo, backend cũ): vẫn đủ 4 ô, ô trống', () => {
    const cmp = create({});

    expect(cmp.signCells()).toHaveSize(4);
    expect(cmp.signCells().every((cell) => cell.slot === null)).toBeTrue();
  });
});
