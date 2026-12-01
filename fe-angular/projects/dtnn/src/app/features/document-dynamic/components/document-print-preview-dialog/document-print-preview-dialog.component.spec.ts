import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { Observable, of, throwError } from 'rxjs';
import {
  DocumentPrintPreviewDialogComponent,
  type DocumentPrintPreviewData,
} from './document-print-preview-dialog.component';

/**
 * Popup Xem mẫu in: nhúng PDF blob vào iframe, hiện lỗi của BE (nằm trong Blob), thu hồi blob URL khi đóng.
 */
describe('DocumentPrintPreviewDialogComponent', () => {
  let fixture: ComponentFixture<DocumentPrintPreviewDialogComponent>;
  let component: DocumentPrintPreviewDialogComponent;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let createUrl: jasmine.Spy;
  let revokeUrl: jasmine.Spy;

  const pdf = (): Blob => new Blob(['%PDF-1.4'], { type: 'application/pdf' });
  const jsonBlob = (body: unknown): Blob => new Blob([JSON.stringify(body)], { type: 'application/json' });

  const setup = async (data: Partial<DocumentPrintPreviewData> & { source$: Observable<Blob> }): Promise<void> => {
    // setup() có thể chạy 2 lần trong một ca — tránh spy trùng.
    createUrl = jasmine.isSpy(URL.createObjectURL) ? (URL.createObjectURL as jasmine.Spy) : spyOn(URL, 'createObjectURL');
    createUrl.and.returnValue('blob:http://localhost/fake');
    createUrl.calls.reset();
    revokeUrl = jasmine.isSpy(URL.revokeObjectURL) ? (URL.revokeObjectURL as jasmine.Spy) : spyOn(URL, 'revokeObjectURL');
    revokeUrl.calls.reset();
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [DocumentPrintPreviewDialogComponent, NoopAnimationsModule, TranslateModule.forRoot()],
        providers: [
          { provide: DynamicDialogRef, useValue: dialogRef },
          { provide: DynamicDialogConfig, useValue: { data } },
        ],
      })
      .compileComponents();

    fixture = TestBed.createComponent(DocumentPrintPreviewDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    // `Blob.text()` là promise native, `whenStable()` không đợi — chờ tới khi popup rời trạng thái đang tải.
    for (let i = 0; i < 50 && component.loading(); i++) {
      await new Promise((resolve) => setTimeout(resolve, 10));
    }
    fixture.detectChanges();
  };

  it('tải được PDF thì tạo blob URL và hiện iframe, không còn trạng thái đang tải', async () => {
    await setup({ source$: of(pdf()) });

    expect(createUrl).toHaveBeenCalledTimes(1);
    expect(component.loading()).toBe(false);
    expect(component.failed()).toBe(false);
    expect(component.blobUrl()).toBe('blob:http://localhost/fake');
    expect(fixture.nativeElement.querySelector('iframe')).not.toBeNull();
  });

  it('Sửa/Xong saves only the editable content revision and reloads the PDF', async () => {
    const content = { docHeaderId: 7, revision: '2026-10-21T12:00:00', editable: true,
      fields: [{ fieldKey: 'CONTENT', label: 'Nội dung', html: '<p>Cũ</p>' }] };
    const saved = { ...content, revision: '2026-10-21T12:01:00', fields: [{ ...content.fields[0], html: '<p><b>Mới</b></p>' }] };
    const saveContent = jasmine.createSpy('saveContent').and.returnValue(of(saved));
    const onContentSaved = jasmine.createSpy('onContentSaved');
    const reloadSource = jasmine.createSpy('reloadSource').and.returnValue(of(pdf()));
    await setup({ source$: of(pdf()), loadContent: () => of(content), saveContent, onContentSaved, reloadSource });
    component.toggleContentEditing(); fixture.detectChanges();
    const editable = fixture.nativeElement.querySelector('[contenteditable="true"]') as HTMLElement;
    expect(editable).not.toBeNull();
    editable.innerHTML = '<p><b>Mới</b></p>';
    editable.dispatchEvent(new Event('input'));
    component.toggleContentEditing(); fixture.detectChanges();
    expect(saveContent).toHaveBeenCalledOnceWith({ revision: content.revision, contents: { CONTENT: '<p><b>Mới</b></p>' } });
    expect(onContentSaved).toHaveBeenCalledOnceWith(saved);
    expect(component.editing()).toBeFalse();
    expect(reloadSource).toHaveBeenCalledTimes(1);
    expect(createUrl).toHaveBeenCalledTimes(2);
    expect(revokeUrl).toHaveBeenCalledTimes(1);
  });

  it('an approved or unauthorized document cannot enter edit mode', async () => {
    const saveContent = jasmine.createSpy('saveContent');
    await setup({ source$: of(pdf()), loadContent: () => of({ docHeaderId: 7, revision: null, editable: false, fields: [] }), saveContent });
    component.toggleContentEditing(); fixture.detectChanges();
    expect(component.editing()).toBeFalse();
    expect(saveContent).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[contenteditable="true"]')).toBeNull();
  });

  it('keeps the edited content visible when the server rejects a stale save', async () => {
    await setup({ source$: of(pdf()), loadContent: () => of({ docHeaderId: 7, revision: null, editable: true,
      fields: [{ fieldKey: 'CONTENT', label: 'Nội dung', html: '<p>Đang sửa</p>' }] }),
      saveContent: () => throwError(() => ({ error: { detail: 'Văn bản đã được cập nhật' } })),
    });
    component.toggleContentEditing(); component.toggleContentEditing(); fixture.detectChanges();
    expect(component.editing()).toBeTrue();
    expect(component.savingContent()).toBeFalse();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Văn bản đã được cập nhật');
  });

  it('đóng popup thì thu hồi blob URL', async () => {
    await setup({ source$: of(pdf()) });

    fixture.destroy();

    expect(revokeUrl).toHaveBeenCalledOnceWith('blob:http://localhost/fake');
  });

  it('BE từ chối (vd loại chứng từ chưa có mẫu in) thì hiện đúng message của BE trong Blob', async () => {
    const message = 'Loại chứng từ PNK chưa có mẫu in nên chưa thể tạo văn bản.';
    await setup({ source$: throwError(() => ({ error: jsonBlob({ message }) })) });

    expect(component.failed()).toBe(true);
    expect(component.error()).toBe(message);
    expect(component.blobUrl()).toBeNull();
    expect(fixture.nativeElement.querySelector('iframe')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain(message);
  });

  it('lỗi không đọc được message (mất mạng, 502 HTML) vẫn báo lỗi chứ không để popup trống', async () => {
    await setup({ source$: throwError(() => new Error('Network')) });

    expect(component.failed()).toBe(true);
    expect(component.error()).toBeNull();
    expect(component.loading()).toBe(false);
    expect(fixture.nativeElement.querySelector('.doc-print-dialog__state--error')).not.toBeNull();
  });

  it('có banner thì hiện, không có thì không hiện khung chú thích', async () => {
    await setup({ source$: of(pdf()), banner: 'Mẫu trống — chưa có dữ liệu chứng từ' });
    expect(fixture.nativeElement.querySelector('.doc-print-dialog__banner')?.textContent).toContain('Mẫu trống');

    await setup({ source$: of(pdf()), banner: null });
    expect(fixture.nativeElement.querySelector('.doc-print-dialog__banner')).toBeNull();
  });

  it('nút Đóng đóng popup, không trả quyết định nào', async () => {
    await setup({ source$: of(pdf()) });

    component.handleClose();

    expect(dialogRef.close).toHaveBeenCalledWith();
  });

  const buttonLabels = (): string[] =>
    Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('.doc-print-dialog__actions cmm-button')).map(
      (b) => b.textContent?.trim() ?? '',
    );

  it('chứng từ không chờ duyệt: chỉ có In · Đóng (không Phê duyệt / Từ chối / Tải về)', async () => {
    await setup({ source$: of(pdf()) });

    expect(buttonLabels()).toEqual(['documentPrint.print', 'documentPrint.close']);
  });

  it('chứng từ chờ duyệt: Phê duyệt · Từ chối · In · Đóng theo đúng thứ tự tài liệu BA', async () => {
    await setup({ source$: of(pdf()), canDecide: true });

    expect(buttonLabels()).toEqual([
      'documentPrint.approve',
      'documentPrint.reject',
      'documentPrint.print',
      'documentPrint.close',
    ]);
  });

  it('Phê duyệt / Từ chối đóng popup và báo quyết định về màn gọi', async () => {
    await setup({ source$: of(pdf()), canDecide: true });

    component.handleDecision('approve');
    component.handleDecision('reject');

    expect(dialogRef.close.calls.allArgs()).toEqual([['approve'], ['reject']]);
  });
});
