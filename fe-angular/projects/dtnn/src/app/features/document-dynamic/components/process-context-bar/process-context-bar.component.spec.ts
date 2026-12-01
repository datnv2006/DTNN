import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import type { ProcessOption } from '@core/services/process-option.service';
import { TranslateModule } from '@ngx-translate/core';
import { ProcessContextBarComponent } from './process-context-bar.component';

const METHODS: ProcessOption[] = [
  { value: 'XUAT_XBAN', label: 'Xuất theo kế hoạch' },
  { value: 'XUAT_XKHAC', label: 'Xuất khác' },
];
const HINT = '(xuất cấp không trong kế hoạch, sửa chữa, xuất hao hụt)';

describe('ProcessContextBarComponent — chú giải hình thức', () => {
  let fixture: ComponentFixture<ProcessContextBarComponent>;
  let cmp: ProcessContextBarComponent;

  const render = (direction: 'import' | 'export', hints: Record<string, string>): void => {
    fixture.componentRef.setInput('direction', direction);
    fixture.componentRef.setInput('goodsOptions', [{ value: 'LT', label: 'Lương thực' }]);
    fixture.componentRef.setInput('methodOptions', METHODS);
    fixture.componentRef.setInput('goods', 'LT');
    fixture.componentRef.setInput('method', 'XUAT_XKHAC');
    fixture.componentRef.setInput('methodHints', hints);
    fixture.detectChanges();
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProcessContextBarComponent, NoopAnimationsModule, TranslateModule.forRoot()],
    }).compileComponents();
    fixture = TestBed.createComponent(ProcessContextBarComponent);
    cmp = fixture.componentInstance;
  });

  it('tooltipOf: hình thức có chú giải thì dùng chú giải, không thì hiện lại nhãn', () => {
    render('export', { XUAT_XKHAC: HINT });
    const tooltipOf = (item: ProcessOption): string =>
      (cmp as unknown as { tooltipOf(i: ProcessOption): string }).tooltipOf(item);
    expect(tooltipOf(METHODS[1])).toBe(HINT);
    expect(tooltipOf(METHODS[0])).toBe('Xuất theo kế hoạch');
  });

  it('pill: mỗi hình thức bọc một vùng chú giải, nhãn vẫn hiện', () => {
    render('import', { XUAT_XKHAC: HINT });
    const wrappers = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('span.inline-flex'));
    expect(wrappers).toHaveSize(2);
    expect(wrappers[1].textContent).toContain('Xuất khác');
  });

  it('dropdown (xuất): ô đang chọn hiện tên hình thức qua template riêng, có hay không có chú giải', async () => {
    for (const hints of [{ XUAT_XKHAC: HINT }, {}] as Array<Record<string, string>>) {
      render('export', hints);
      await fixture.whenStable();
      fixture.detectChanges();
      const label = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('.p-select-label')).at(-1);
      expect(label?.textContent?.trim()).toBe('Xuất khác');
      expect(label?.querySelector('span')).not.toBeNull();
    }
  });

  it('không có lựa chọn Loại hàng thì ẩn hẳn ô (cả pill lẫn dropdown), không còn dòng "Chưa có loại hàng"', () => {
    for (const direction of ['import', 'export'] as const) {
      fixture.componentRef.setInput('direction', direction);
      fixture.componentRef.setInput('goodsOptions', []);
      fixture.componentRef.setInput('methodOptions', METHODS);
      fixture.detectChanges();
      const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
      expect(text).not.toContain('Chưa có loại hàng');
      expect(text).not.toMatch(/Loại hàng/i);
      expect(text).toMatch(/Hình thức/i);
    }
  });

  it('không có lựa chọn Hình thức, hoặc showMethod=false, thì ẩn ô Hình thức', () => {
    for (const direction of ['import', 'export'] as const) {
      fixture.componentRef.setInput('direction', direction);
      fixture.componentRef.setInput('goodsOptions', [{ value: 'LT', label: 'Lương thực' }]);
      fixture.componentRef.setInput('methodOptions', []);
      fixture.componentRef.setInput('showMethod', true);
      fixture.detectChanges();
      expect(((fixture.nativeElement as HTMLElement).textContent ?? '')).not.toMatch(/Hình thức/i);

      fixture.componentRef.setInput('methodOptions', METHODS);
      fixture.componentRef.setInput('showMethod', false);
      fixture.detectChanges();
      expect(((fixture.nativeElement as HTMLElement).textContent ?? '')).not.toMatch(/Hình thức/i);
    }
  });
});
