import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { Subject, of, throwError } from 'rxjs';
import type { DocRegisterImportResult } from '../../dto/doc-register.dto';
import { DocRegisterService } from '../../services/doc-register.service';
import { DocRegisterImportDialogComponent } from './doc-register-import-dialog.component';

describe('DocRegisterImportDialogComponent — logic của popup (bỏ template)', () => {
  let service: jasmine.SpyObj<DocRegisterService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let cmp: DocRegisterImportDialogComponent;

  const result: DocRegisterImportResult = { imported: 2, skipped: 1, errors: ['Dòng 4: thiếu số chứng thư'] };
  const file = new File(['x'], 'chung-thu.xlsx');

  /** Popup đọc nội dung file bằng Promise thật (`File.arrayBuffer`) nên chờ theo điều kiện, không theo giờ cố định. */
  const until = async (condition: () => boolean): Promise<void> => {
    for (let attempt = 0; attempt < 200 && !condition(); attempt++) {
      await new Promise<void>((resolve) => setTimeout(resolve, 5));
    }
  };

  beforeEach(() => {
    service = jasmine.createSpyObj<DocRegisterService>('DocRegisterService', ['importFile', 'downloadTemplate']);
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DocRegisterService, useValue: service },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic — bỏ template để khỏi kéo cả bộ cmm-* của core.
    TestBed.overrideComponent(DocRegisterImportDialogComponent, { set: { template: '', imports: [] } });
    cmp = TestBed.createComponent(DocRegisterImportDialogComponent).componentInstance;
  });

  it('chưa chọn file thì báo lỗi và không gửi gì', () => {
    cmp.handleImport();

    expect(cmp.errorMessage()).toBe('qualityDocRegister.import.fileRequired');
    expect(service.importFile).not.toHaveBeenCalled();
  });

  it('md: chỉ MỘT vùng chọn file — gửi đúng file Excel đã chọn, không kèm tệp nào khác', async () => {
    service.importFile.and.returnValue(of(result));
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => service.importFile.calls.count() > 0);

    const args = service.importFile.calls.mostRecent().args;
    expect(args).toHaveSize(1);
    expect(args[0].name).toBe('chung-thu.xlsx');
  });

  it('md: nhập xong không dòng nào lỗi → đóng popup ngay, trả kết quả để màn danh sách báo "Đã nhập N bản ghi."', async () => {
    const ok: DocRegisterImportResult = { imported: 458, skipped: 0, errors: [] };
    service.importFile.and.returnValue(of(ok));
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => dialogRef.close.calls.count() > 0);

    expect(dialogRef.close).toHaveBeenCalledOnceWith(ok);
    expect(cmp.result()).toBeNull();
  });

  it('có dòng lỗi: popup ở lại hiện kết quả từng dòng; Đóng trả kết quả về cho màn danh sách nạp lại', async () => {
    service.importFile.and.returnValue(of(result));
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => cmp.result() !== null);

    expect(cmp.result()).toEqual(result);
    expect(cmp.uploading()).toBeFalse();
    expect(dialogRef.close).not.toHaveBeenCalled();
    cmp.handleCancel();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(result);
  });

  it('đang gửi file thì KHÔNG đóng được — đóng lúc này sẽ mất kết quả dù backend vẫn nhập', async () => {
    const pending = new Subject<DocRegisterImportResult>();
    service.importFile.and.returnValue(pending);
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => service.importFile.calls.count() > 0);
    expect(cmp.uploading()).toBeTrue();

    cmp.handleCancel();
    expect(dialogRef.close).not.toHaveBeenCalled();

    pending.next(result);
    pending.complete();
    await until(() => !cmp.uploading());
    cmp.handleCancel();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(result);
  });

  it('file sai định dạng: khung lỗi hiện ĐÚNG câu backend ("File chưa đúng định dạng" + thiếu cột / cột lạ)', async () => {
    const message = 'File chưa đúng định dạng\nThiếu cột bắt buộc: Loại hàng (*)\nCột không hợp lệ: STT';
    service.importFile.and.returnValue(throwError(() => ({ status: 400, error: { message } })));
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => cmp.errorMessage() !== null);

    expect(cmp.errorMessage()).toBe(message);
    expect(cmp.result()).toBeNull();
  });

  it('gửi lỗi không có câu backend: hiện khung lỗi theo loại lỗi, không có kết quả và Đóng trả rỗng', async () => {
    service.importFile.and.returnValue(throwError(() => ({ status: 0 })));
    cmp.onFilesChange([file]);

    cmp.handleImport();
    await until(() => cmp.errorMessage() !== null);
    expect(cmp.errorMessage()).toBe('qualityDocRegister.import.networkError');

    service.importFile.and.returnValue(throwError(() => ({ status: 500 })));
    cmp.handleImport();
    await until(() => cmp.errorMessage() === 'qualityDocRegister.import.failed');
    expect(cmp.errorMessage()).toBe('qualityDocRegister.import.failed');

    cmp.handleCancel();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(null);
  });
});
