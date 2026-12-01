import { TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { By } from '@angular/platform-browser';
import { CmmSelectComponent } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { TranslateModule } from '@ngx-translate/core';
import { ConfigSelectComponent } from './config-select.component';

describe('ConfigSelectComponent accessibility and search', () => {
  beforeEach(() => TestBed.configureTestingModule({
    imports: [ConfigSelectComponent, TranslateModule.forRoot()],
    providers: [provideNoopAnimations(), provideCdtnnTheme('dtnn_v1')],
  }));

  it('forwards labels and id to the focusable combobox', () => {
    const fixture = TestBed.createComponent(ConfigSelectComponent);
    fixture.componentRef.setInput('inputId', 'field-key');
    fixture.componentRef.setInput('ariaLabel', 'Khoá trường');
    fixture.componentRef.setInput('ariaLabelledBy', 'field-key-label');
    fixture.detectChanges();
    const input = (fixture.nativeElement as HTMLElement).querySelector('#field-key');
    expect(input).not.toBeNull();
    expect(input?.getAttribute('role')).toBe('combobox');
    expect(input?.getAttribute('aria-label')).toBe('Khoá trường');
    expect(input?.getAttribute('aria-labelledby')).toBe('field-key-label');
  });

  it('keeps object values while searching their labels and scalar codes', () => {
    const fixture = TestBed.createComponent(ConfigSelectComponent);
    const value = { id: 7 };
    fixture.componentRef.setInput('options', [
      { value, label: 'Kiểm tra' }, { value: 0, label: 'Không hoạt động' },
    ]);
    fixture.detectChanges();
    const inner = fixture.debugElement.query(By.directive(CmmSelectComponent)).componentInstance as CmmSelectComponent;
    const options = inner.computedProps().options as { value: unknown; search: string }[];
    expect(options[0].value).toBe(value);
    expect(options[0].search).toContain('kiem tra');
    expect(options[0].search).not.toContain('[object Object]');
    expect(options[1].search).toContain('0');
  });
});
