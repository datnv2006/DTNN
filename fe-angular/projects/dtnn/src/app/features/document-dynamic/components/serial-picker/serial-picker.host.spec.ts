import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { type SerialItem, SerialPickerComponent } from './serial-picker.component';

/** Giả lập đúng cách màn chứng từ động dùng picker: `[selected]` là mảng MỚI mỗi lần change detection, nhận `(selectedChange)` rồi ghi lại. */
@Component({
  standalone: true,
  imports: [SerialPickerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dtnn-serial-picker
      [title]="'Danh sách Serial trong kho'"
      [serials]="items"
      [required]="12"
      status="new"
      [selected]="current()"
      (selectedChange)="onSelected($event)"
    />
  `,
})
class HostComponent {
  readonly items: SerialItem[] = Array.from({ length: 12 }, (_, i) => ({
    serialNo: `XCH-${i}`,
    usedBy: i < 10 ? 'PXK-OTHER' : null,
  }));
  readonly rows = signal<string[]>([]);
  readonly emitted: string[][] = [];
  current = (): string[] => this.rows().map((s) => String(s));
  onSelected(serials: string[]): void {
    this.emitted.push(serials);
    this.rows.set([...serials]);
  }
}

describe('SerialPicker trong màn cha (vòng selected ⇄ selectedChange)', () => {
  const click = async (fixture: ComponentFixture<HostComponent>, el: HTMLElement): Promise<void> => {
    el.click();
    fixture.detectChanges();
    await fixture.whenStable();
    await new Promise((r) => setTimeout(r, 50));
    fixture.detectChanges();
  };
  const chipInput = (fixture: ComponentFixture<HostComponent>, i: number): HTMLInputElement =>
    fixture.nativeElement.querySelectorAll('.serial-picker__chip')[i].querySelector('input') as HTMLInputElement;

  let fixture: ComponentFixture<HostComponent>;
  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [HostComponent, NoopAnimationsModule, TranslateModule.forRoot()] }).compileComponents();
    fixture = TestBed.createComponent(HostComponent);
    fixture.detectChanges();
  });

  it('bấm ô tick serial còn trống: cha nhận được, đếm tăng và dấu tick giữ nguyên sau khi cha ghi lại', async () => {
    expect(chipInput(fixture, 10).disabled).withContext('serial còn trống phải bấm được').toBeFalse();
    await click(fixture, chipInput(fixture, 10));

    expect(fixture.componentInstance.emitted).toEqual([['XCH-10']]);
    expect(fixture.nativeElement.textContent).toContain('1 / 12 SERIAL');
    expect(chipInput(fixture, 10).checked).toBeTrue();
  });

  it('bấm lần nữa thì bỏ chọn và dấu tick biến mất', async () => {
    await click(fixture, chipInput(fixture, 10));
    await click(fixture, chipInput(fixture, 10));

    expect(fixture.componentInstance.emitted).toEqual([['XCH-10'], []]);
    expect(fixture.nativeElement.textContent).toContain('0 / 12 SERIAL');
    expect(chipInput(fixture, 10).checked).toBeFalse();
  });

  it('chọn hai serial lần lượt, cả hai cùng giữ dấu tick', async () => {
    await click(fixture, chipInput(fixture, 10));
    await click(fixture, chipInput(fixture, 11));

    expect(fixture.nativeElement.textContent).toContain('2 / 12 SERIAL');
    expect(chipInput(fixture, 10).checked).toBeTrue();
    expect(chipInput(fixture, 11).checked).toBeTrue();
  });

  it('"Chọn đủ số lượng theo phiếu": chọn hết serial còn trống (tối đa SL phiếu), giữ dấu tick, bấm lại thì bỏ hết', async () => {
    const all = (): HTMLInputElement => fixture.nativeElement.querySelector('.serial-picker__all input') as HTMLInputElement;
    await click(fixture, all());
    expect(fixture.nativeElement.textContent).toContain('2 / 12 SERIAL');
    expect(all().checked).withContext('ô Chọn đủ giữ dấu tick').toBeTrue(); // chỉ 2 serial còn trống, chọn hết ⇒ đủ
    expect(chipInput(fixture, 10).checked).toBeTrue();
    expect(chipInput(fixture, 11).checked).toBeTrue();

    await click(fixture, all());
    expect(fixture.nativeElement.textContent).toContain('0 / 12 SERIAL');
    expect(all().checked).toBeFalse();
    expect(chipInput(fixture, 10).checked).toBeFalse();
  });

  it('serial đã dùng ở phiếu khác bị khóa, bấm không chọn được', async () => {
    expect(chipInput(fixture, 0).disabled).toBeTrue();
  });
});
