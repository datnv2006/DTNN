import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { CriteriaImportDialogComponent } from './criteria-import-dialog.component';

describe('CriteriaImportDialogComponent file picker', () => {
  let fixture: ComponentFixture<CriteriaImportDialogComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CriteriaImportDialogComponent, TranslateModule.forRoot()],
      providers: [
        provideNoopAnimations(),
        { provide: DynamicDialogRef, useValue: { close: jasmine.createSpy('close') } },
        { provide: DynamicDialogConfig, useValue: { data: {
          downloadTemplate: () => of(new Blob()),
          importFile: () => of({ imported: 1, errors: [] }),
          templateFileName: 'criteria.xlsx',
        } } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(CriteriaImportDialogComponent);
    fixture.detectChanges();
  });

  it('opens the labeled file input once from a focusable native button', () => {
    const root: HTMLElement = fixture.nativeElement;
    const picker = root.querySelector<HTMLButtonElement>('button.qc-import__drop');
    const input = root.querySelector<HTMLInputElement>('input[type="file"]');
    expect(picker).not.toBeNull();
    expect(input?.getAttribute('aria-label')).toBeTruthy();
    if (!picker || !input) return;
    expect(picker.type).toBe('button');
    expect(picker.tabIndex).toBe(0);
    expect(picker.querySelector('button, input')).toBeNull();
    const openFile = spyOn(input, 'click');
    picker.click();
    expect(openFile).toHaveBeenCalledTimes(1);
  });

  it('keeps the Import button disabled until a file is chosen, and enables it once one is picked (md)', async () => {
    const root: HTMLElement = fixture.nativeElement;
    // Nút cuối của chân popup là "Nhập dữ liệu" (trước nó là Hủy).
    const submit = (): HTMLButtonElement | undefined => {
      const buttons = root.querySelectorAll<HTMLButtonElement>('.qc-import__foot button');
      return buttons[buttons.length - 1];
    };
    expect(submit()?.disabled).toBeTrue();

    const file = new File(['sheet'], 'criteria.xlsx');
    spyOn(file, 'arrayBuffer').and.resolveTo(new Uint8Array([1]).buffer);
    fixture.componentInstance.handleFile(file);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.selectedFile()?.name).toBe('criteria.xlsx');
    expect(submit()?.disabled).toBeFalse();

    fixture.componentInstance.removeFile();
    fixture.detectChanges();
    expect(submit()?.disabled).toBeTrue();
  });

  it('still accepts a spreadsheet dropped onto the picker', async () => {
    const file = new File(['sheet'], 'criteria.xlsx');
    spyOn(file, 'arrayBuffer').and.resolveTo(new Uint8Array([115, 104, 101, 101, 116]).buffer);
    const transfer = new DataTransfer();
    transfer.items.add(file);
    const picker = (fixture.nativeElement as HTMLElement).querySelector('button.qc-import__drop');
    expect(picker).not.toBeNull();
    picker?.dispatchEvent(new DragEvent('drop', { dataTransfer: transfer, bubbles: true, cancelable: true }));
    await fixture.whenStable();
    expect(fixture.componentInstance.selectedFile()?.name).toBe(file.name);
    expect(await fixture.componentInstance.selectedFile()?.text()).toBe('sheet');
  });
});
