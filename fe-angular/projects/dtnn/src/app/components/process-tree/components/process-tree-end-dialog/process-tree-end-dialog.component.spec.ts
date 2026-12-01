import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import type { FinishShortfall } from '../../dto/process-tree.dto';
import { ProcessTreeEndDialogComponent } from './process-tree-end-dialog.component';

/** Popup "Kết thúc xuất hàng" (quyet-dinh-xuat-giao-nhiem-vu.md §6.3; checklist xuất hàng 2.2). */
describe('ProcessTreeEndDialogComponent — Kết thúc xuất hàng', () => {
  let fixture: ComponentFixture<ProcessTreeEndDialogComponent>;
  let cmp: ProcessTreeEndDialogComponent;
  let emitted: Array<string | null>;

  const lech: FinishShortfall[] = [
    { goodsId: 1, goodsName: 'Gạo tẻ', uom: 'kg', quota: 1000, imported: 800, missing: 200 },
    { goodsId: 1, goodsName: 'Gạo tẻ', uom: 'bao', quota: 0, imported: 10, missing: -10 },
  ];

  const open = (inputs: Partial<Record<'allowed' | 'pending' | 'shortfalls', unknown>>, direction = 'export') => {
    fixture.componentRef.setInput('direction', direction);
    fixture.componentRef.setInput('branchLabel', 'QĐ/CV Chi cục KV I');
    for (const [key, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(key, value);
    }
    fixture.detectChanges();
  };
  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const buttons = () => Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button'));

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProcessTreeEndDialogComponent, TranslateModule.forRoot()],
    }).compileComponents();
    fixture = TestBed.createComponent(ProcessTreeEndDialogComponent);
    cmp = fixture.componentInstance;
    emitted = [];
    cmp.confirmed.subscribe((reason) => emitted.push(reason));
  });

  it('khớp số lượng: chỉ tiêu đề + Hủy · Xác nhận, xác nhận không gửi lý do', () => {
    open({ allowed: true, pending: [], shortfalls: [] });

    expect(text()).toContain('processTree.end.exportTitle');
    expect(text()).not.toContain('processTree.end.diffTitle');
    expect(buttons()).toHaveSize(2);
    expect(cmp.canConfirm()).toBeTrue();
    cmp.confirm();
    expect(emitted).toEqual([null]);
  });

  it('đang đối chiếu: chưa cho xác nhận', () => {
    open({ allowed: true, pending: [], shortfalls: null });

    expect(text()).toContain('processTree.end.exportChecking');
    expect(cmp.canConfirm()).toBeFalse();
  });

  it('lệch: khối cảnh báo đỏ + bảng từng mặt hàng · ĐVT, chênh lệch có dấu ±', () => {
    open({ allowed: true, pending: [], shortfalls: lech });

    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.ktxh-alert')?.textContent).toContain('processTree.end.diffTitle');
    const rows = Array.from(host.querySelectorAll('.ktxh-table tbody tr')).map((r) => r.textContent?.replace(/\s+/g, ' ').trim());
    expect(rows).toHaveSize(2);
    expect(rows[0]).toContain('Gạo tẻ (kg)');
    expect(rows[0]).toContain('-200');
    expect(rows[1]).toContain('Gạo tẻ (bao)');
    expect(rows[1]).toContain('+10');
  });

  it('lệch: bắt buộc Lý do chênh lệch — ô viền đỏ, chưa nhập thì chặn, nhập rồi vẫn cho kết thúc', () => {
    open({ allowed: true, pending: [], shortfalls: lech });
    const textarea = (fixture.nativeElement as HTMLElement).querySelector('textarea') as HTMLTextAreaElement;

    expect(textarea.classList).toContain('ktxh-textarea--invalid');
    expect(cmp.canConfirm()).toBeFalse();
    cmp.confirm();
    expect(emitted).toEqual([]);

    textarea.value = '  Hao hụt khi vận chuyển  ';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(textarea.classList).not.toContain('ktxh-textarea--invalid');
    expect(cmp.canConfirm()).toBeTrue();
    cmp.confirm();
    expect(emitted).toEqual(['Hao hụt khi vận chuyển']);
  });

  it('còn chứng từ Chờ duyệt: liệt kê và chỉ có Đóng', () => {
    open({ allowed: false, pending: ['PXK-01', 'BBGN-02'], shortfalls: [] });

    expect(text()).toContain('PXK-01');
    expect(buttons()).toHaveSize(1);
    expect(text()).toContain('processTree.end.close');
  });

  it('chiều nhập, BE chặn Kết thúc (blockedReason): hiện nguyên câu BE, chỉ nút Đóng', () => {
    fixture.componentRef.setInput('blockedReason', 'Còn 1 chứng từ Dự thảo: BBGN-3.');
    open({ allowed: false, pending: [], shortfalls: [] }, 'import');

    expect(text()).toContain('Còn 1 chứng từ Dự thảo: BBGN-3.');
    expect(buttons()).toHaveSize(1);
    expect(text()).toContain('processTree.end.close');
  });

  it('chiều xuất bỏ qua blockedReason (BE không trả cho xuất): popup như cũ', () => {
    fixture.componentRef.setInput('blockedReason', 'CAU-CHAN-KET-THUC');
    open({ allowed: true, pending: [], shortfalls: [] });

    expect(text()).not.toContain('CAU-CHAN-KET-THUC');
    expect(text()).toContain('processTree.end.exportTitle');
  });

  it('chiều nhập giữ nguyên: bảng thiếu chỉ tiêu dùng nhãn nhập, không có khối cảnh báo xuất', () => {
    open({ allowed: true, pending: [], shortfalls: [lech[0]] }, 'import');

    expect(text()).toContain('processTree.end.shortfallTitle');
    expect(text()).toContain('processTree.end.quota');
    expect((fixture.nativeElement as HTMLElement).querySelector('.ktxh-alert')).toBeNull();
  });
});
