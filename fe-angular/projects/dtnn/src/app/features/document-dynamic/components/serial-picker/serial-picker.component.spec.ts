import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { type SerialImportRow, type SerialItem, SerialPickerComponent, type SerialPickerStatus } from './serial-picker.component';

/**
 * Chọn serial theo phiếu (xuat-hang-theo-serial.md §2.2-2.4): hai cách nhập loại trừ nhau, trần theo SL phiếu,
 * serial dùng ở phiếu khác bị khoá, nút theo trạng thái.
 */
describe('SerialPickerComponent', () => {
  let fixture: ComponentFixture<SerialPickerComponent>;
  let component: SerialPickerComponent;

  const serials = (n: number, usedFrom = Infinity): SerialItem[] =>
    Array.from({ length: n }, (_, i) => ({
      serialNo: `SN-${String(i + 1).padStart(3, '0')}`,
      usedBy: i + 1 >= usedFrom ? '02/2026/PXK-X' : null,
    }));

  const setup = async (inputs: Partial<{
    serials: SerialItem[];
    required: number | null;
    status: SerialPickerStatus;
    importRows: SerialImportRow[];
    importError: string | null;
  }> = {}): Promise<void> => {
    await TestBed.resetTestingModule()
      .configureTestingModule({ imports: [SerialPickerComponent, NoopAnimationsModule, TranslateModule.forRoot()] })
      .compileComponents();
    fixture = TestBed.createComponent(SerialPickerComponent);
    component = fixture.componentInstance;
    for (const [key, value] of Object.entries({ serials: serials(10), required: 4, ...inputs })) {
      fixture.componentRef.setInput(key, value);
    }
    fixture.detectChanges();
  };

  const text = (): string => fixture.nativeElement.textContent as string;

  it('đếm "đã chọn / SL phiếu"; chưa biết SL phiếu thì đếm theo số serial có trong kho', async () => {
    await setup({ required: 120, serials: serials(3) });
    expect(text()).toContain('0 / 120 SERIAL');

    fixture.componentRef.setInput('required', null);
    fixture.detectChanges();
    expect(text()).toContain('0 / 3 SERIAL');
  });

  it('tick một serial thì thẻ Nhập từ file bị khoá; bỏ tick hết thì mở lại', async () => {
    await setup();
    expect(component.fileTabLocked()).toBe(false);

    component.select('SN-001');
    expect(component.selected()).toEqual(['SN-001']);
    expect(component.fileTabLocked()).toBe(true);
    component.setTab('file');
    expect(component.tab()).toBe('single'); // bấm thẻ bị khoá không chuyển được

    component.deselect('SN-001');
    expect(component.fileTabLocked()).toBe(false);
  });

  it('đã nhập file thì thẻ Nhập đơn lẻ bị khoá và ô tick không bấm được', async () => {
    await setup({ importRows: [{ serialNo: 'SN-001' }] });

    expect(component.source()).toBe('file');
    expect(component.singleTabLocked()).toBe(true);
    expect(component.canToggle({ serialNo: 'SN-002' })).toBe(false);
  });

  it('không chọn quá số lượng phiếu; đủ số lượng thì ô chưa chọn bị khoá, ô đã chọn vẫn bỏ được', async () => {
    await setup({ required: 2 });
    component.select('SN-001');
    component.select('SN-002');
    component.select('SN-003'); // vượt trần ⇒ bị chặn

    expect(component.selected()).toEqual(['SN-001', 'SN-002']);
    expect(component.canToggle({ serialNo: 'SN-003' })).toBe(false);
    expect(component.canToggle({ serialNo: 'SN-001' })).toBe(true);
  });

  it('serial đã dùng ở phiếu khác bị khoá tick', async () => {
    await setup({ serials: serials(5, 4) });

    expect(component.canToggle(component.serials()[2])).toBe(true);
    expect(component.canToggle(component.serials()[3])).toBe(false);
  });

  it('"Chọn đủ số lượng": tick = chọn đủ theo thứ tự bỏ qua serial đã dùng, bỏ tick = xoá hết; chỉ có dấu tick khi ĐỦ', async () => {
    await setup({ required: 3, serials: serials(6, 2) }); // chỉ SN-001 dùng được... SN-002 trở đi đã dùng
    component.toggleAll(true);
    expect(component.selected()).toEqual(['SN-001']);
    expect(component.allSelected()).toBe(false); // mới được 1/3 vì kho không đủ serial dùng được

    await setup({ required: 3, serials: serials(6) });
    component.select('SN-004');
    expect(component.allSelected()).toBe(false); // tick lẻ ⇒ để trống
    component.toggleAll(true);
    expect(component.selected()).toEqual(['SN-001', 'SN-002', 'SN-003']);
    expect(component.allSelected()).toBe(true);
    component.toggleAll(false);
    expect(component.selected()).toEqual([]);
  });

  it('nút theo trạng thái: mới = Lưu (khoá khi chưa chọn); đã lưu = Chỉnh sửa và khoá tick; đang sửa = Hủy + Lưu', async () => {
    await setup();
    const labels = (): string[] =>
      Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('.serial-picker__actions cmm-button')).map(
        (b) => b.textContent?.trim() ?? '',
      );

    expect(labels()).toEqual(['Lưu']);
    expect(component.canSave()).toBe(false);

    fixture.componentRef.setInput('status', 'saved');
    fixture.detectChanges();
    expect(labels()).toEqual(['Chỉnh sửa']);
    expect(component.canToggle({ serialNo: 'SN-001' })).toBe(false);

    fixture.componentRef.setInput('status', 'editing');
    fixture.detectChanges();
    expect(labels()).toEqual(['Hủy', 'Lưu']);
    expect(component.canToggle({ serialNo: 'SN-001' })).toBe(true);
  });

  it('Nhập dữ liệu phát file đã chọn; Hủy phát importCleared', async () => {
    await setup();
    const picked: File[] = [];
    let cleared = 0;
    component.importFile.subscribe((f) => picked.push(f));
    component.importCleared.subscribe(() => cleared++);

    component.files.set([new File(['x'], 'serial.xlsx')]);
    component.runImport();
    component.clearFile();

    expect(picked.map((f) => f.name)).toEqual(['serial.xlsx']);
    expect(cleared).toBe(1);
    expect(component.files()).toEqual([]);
  });

  it('bỏ file bằng nút × của vùng tải lên cũng xoá kết quả đã nạp', async () => {
    await setup({ importRows: [{ serialNo: 'SN-001' }] });
    let cleared = 0;
    component.importCleared.subscribe(() => cleared++);

    component.onFilesChange([]);

    expect(cleared).toBe(1);
  });

  it('thẻ Nhập từ file: hiện hộp lỗi đỏ khi file không hợp lệ, hiện bảng kết quả khi hợp lệ', async () => {
    await setup({ importError: 'SN-999 (không có trong kho)' });
    component.setTab('file');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.serial-picker__error')?.textContent).toContain('không có trong kho');
    expect(fixture.nativeElement.querySelector('.serial-picker__result')).toBeNull();

    fixture.componentRef.setInput('importError', null);
    fixture.componentRef.setInput('importRows', [{ serialNo: 'SN-001', goodsCode: 'MPD-H30', compartmentCode: 'A1', lotCode: '01' }]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.serial-picker__error')).toBeNull();
    expect(fixture.nativeElement.querySelector('.serial-picker__result')?.textContent).toContain('MPD-H30');
  });
  describe('bấm chuột thật vào ô tick (cmm-checkbox)', () => {
    const chip = (i: number): HTMLElement => fixture.nativeElement.querySelectorAll('.serial-picker__chip')[i] as HTMLElement;
    const box = (i: number): HTMLElement => chip(i).querySelector('.p-checkbox-box, .p-checkbox') as HTMLElement;

    it('bấm vào ô vuông tick chọn đúng 1 serial, bấm lại thì bỏ chọn', async () => {
      await setup();
      box(0).click();
      fixture.detectChanges();
      expect(component.selected()).toEqual(['SN-001']);

      box(0).click();
      fixture.detectChanges();
      expect(component.selected()).toEqual([]);
    });

    it('bấm vào input ẩn nằm trên ô vuông (chỗ chuột thật rơi vào) chọn đúng 1 serial', async () => {
      await setup();
      const input = chip(2).querySelector('input') as HTMLInputElement;
      expect(input).withContext('p-checkbox có input bên trong').not.toBeNull();
      input.click();
      fixture.detectChanges();
      expect(component.selected()).toEqual(['SN-003']);
      expect((chip(2).querySelector('input') as HTMLInputElement).checked).toBeTrue();
    });

    it('bấm đúng .p-checkbox-box (ô vuông) chọn đúng 1 serial', async () => {
      await setup();
      const sq = chip(3).querySelector('.p-checkbox-box') as HTMLElement;
      expect(sq).withContext('có .p-checkbox-box').not.toBeNull();
      sq.click();
      fixture.detectChanges();
      expect(component.selected()).toEqual(['SN-004']);
    });

    it('bấm vào chữ số serial (nằm trong thẻ) cũng chọn đúng 1 lần, không bị bật rồi tắt', async () => {
      await setup();
      (chip(1).querySelector('span') as HTMLElement).click();
      fixture.detectChanges();
      expect(component.selected()).toEqual(['SN-002']);
    });

    it('"Chọn đủ số lượng theo phiếu" chọn đủ SL phiếu, bấm lại thì bỏ hết', async () => {
      await setup({ required: 3 });
      const all = fixture.nativeElement.querySelector('.serial-picker__all .p-checkbox-box, .serial-picker__all .p-checkbox') as HTMLElement;
      all.click();
      fixture.detectChanges();
      expect(component.selected()).toHaveSize(3);

      all.click();
      fixture.detectChanges();
      expect(component.selected()).toHaveSize(0);
    });
  });
});
