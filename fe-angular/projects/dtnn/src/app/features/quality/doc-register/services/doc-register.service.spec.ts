import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of, throwError } from 'rxjs';
import type { DocRegisterUploadedDocument } from '../dto/doc-register.dto';
import { DocRegisterService, DocRegisterUploadError } from './doc-register.service';

describe('DocRegisterService — upload tệp đính kèm', () => {
  let http: jasmine.SpyObj<AppHttpApiService>;
  let service: DocRegisterService;

  const file = new File(['x'], 'scan.pdf', { type: 'application/pdf' });

  /** Chạy `uploadDocument` rồi gom kết quả / lỗi (các nguồn trong spec đều đồng bộ). */
  const upload = () => {
    const out: { value?: DocRegisterUploadedDocument; error?: unknown } = {};
    service.uploadDocument(file, 'Bản scan').subscribe({
      next: (value) => {
        out.value = value;
      },
      error: (error: unknown) => {
        out.error = error;
      },
    });
    return out;
  };

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'delete']);
    http.delete.and.returnValue(of(undefined));
    TestBed.configureTestingModule({ providers: [{ provide: AppHttpApiService, useValue: http }] });
    service = TestBed.inject(DocRegisterService);
  });

  it('gửi phần document (JSON) và phần files; backend trả đủ documentId + tệp đã lưu thì dùng được ngay', () => {
    http.post.and.returnValue(
      of({
        documentId: 3,
        documentName: 'Bản scan',
        files: [{ fileId: 30, fileName: 'scan-luu.pdf', fileSize: 123 }],
      }),
    );

    const out = upload();

    const formData = http.post.calls.mostRecent().args[1] as FormData;
    expect((formData.get('document') as Blob).type).toBe('application/json');
    expect((formData.get('files') as File).name).toBe('scan.pdf');
    expect(out.value).toEqual({
      documentId: 3,
      documentName: 'Bản scan',
      fileId: 30,
      fileName: 'scan-luu.pdf',
      fileSize: 123,
    });
    expect(http.delete).not.toHaveBeenCalled();
  });

  it('backend không trả documentId thì báo DocRegisterUploadError, không xóa gì', () => {
    http.post.and.returnValue(of({}));

    const out = upload();

    expect(out.error).toEqual(jasmine.any(DocRegisterUploadError));
    expect(out.value).toBeUndefined();
    expect(http.delete).not.toHaveBeenCalled();
  });

  it('có documentId nhưng backend không lưu tệp (tệp rỗng / kho lỗi): xóa ngầm tài liệu rỗng rồi báo DocRegisterUploadError', () => {
    http.post.and.returnValue(of({ documentId: 3, documentName: 'Bản scan', files: [] }));

    const out = upload();

    expect(out.error).toEqual(jasmine.any(DocRegisterUploadError));
    expect(out.value).toBeUndefined();
    expect(http.delete).toHaveBeenCalledTimes(1);
    expect((http.delete.calls.mostRecent().args[2] as unknown as { id: number }).id).toBe(3);
  });

  it('xóa tài liệu rỗng cũng lỗi thì vẫn báo DocRegisterUploadError (không nuốt mất lỗi upload)', () => {
    http.post.and.returnValue(of({ documentId: 3, files: [{ fileId: null }] }));
    http.delete.and.returnValue(throwError(() => new Error('500')));

    const out = upload();

    expect(out.error).toEqual(jasmine.any(DocRegisterUploadError));
  });
});
