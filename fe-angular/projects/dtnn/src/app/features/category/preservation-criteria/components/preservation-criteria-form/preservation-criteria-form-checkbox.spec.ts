import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { CmmCheckboxComponent } from '@cdtnn-core/ui';

/** Hai ô tick của form tiêu chí (Bắt buộc / Chỉ tiêu hệ thống): `cmm-checkbox` + `formControlName`, bấm chuột thật. */
@Component({
  standalone: true,
  imports: [ReactiveFormsModule, CmmCheckboxComponent],
  template: `
    <form [formGroup]="form">
      <label class="item"><span>Bắt buộc</span><cmm-checkbox formControlName="batBuoc" [binary]="true" /></label>
      <label class="item"><span>Chỉ tiêu hệ thống</span><cmm-checkbox formControlName="chiTieuHeThong" [binary]="true" /></label>
    </form>
  `,
})
class HostComponent {
  readonly form = new FormGroup({ batBuoc: new FormControl(false), chiTieuHeThong: new FormControl(true) });
}

describe('ô tick của form tiêu chí (cmm-checkbox + formControlName)', () => {
  const settle = async (f: { detectChanges(): void; whenStable(): Promise<unknown> }): Promise<void> => {
    f.detectChanges();
    await f.whenStable();
    await new Promise((r) => setTimeout(r, 50));
    f.detectChanges();
  };

  it('hiện đúng giá trị ban đầu; bấm vào ô thì control đổi và dấu tick giữ nguyên; bấm vào chữ trong <label> cũng chỉ đổi 1 lần', async () => {
    await TestBed.configureTestingModule({ imports: [HostComponent] }).compileComponents();
    const fixture = TestBed.createComponent(HostComponent);
    await settle(fixture);
    const inputs = (): HTMLInputElement[] => Array.from(fixture.nativeElement.querySelectorAll('input')) as HTMLInputElement[];
    const form = fixture.componentInstance.form;

    expect(inputs().map((i) => i.checked)).toEqual([false, true]);

    inputs()[0].click();
    await settle(fixture);
    expect(form.value.batBuoc).toBeTrue();
    expect(inputs()[0].checked).toBeTrue();

    (fixture.nativeElement.querySelectorAll('.item span')[1] as HTMLElement).click();
    await settle(fixture);
    expect(form.value.chiTieuHeThong).toBeFalse();
    expect(inputs()[1].checked).toBeFalse();

    inputs()[0].click();
    await settle(fixture);
    expect(form.value.batBuoc).toBeFalse();
    expect(inputs()[0].checked).toBeFalse();
  });
});
