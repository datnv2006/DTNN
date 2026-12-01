import { HttpHeaders } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import type { DocHeaderDto } from '../dto/document-dynamic.dto';
import { DocumentSavedNotifier } from './document-saved-notifier.service';
import { DocumentDynamicService } from './document-dynamic.service';

/**
 * PM-747: lỗi kiểm tra của BE khi Lưu (vd ô tự động lệch nguồn) phải theo ngôn ngữ GIAO DIỆN, không theo ngôn ngữ
 * trình duyệt — `app-interceptor.ts` không gắn `Accept-Language` cho request thường nên service tự gắn.
 */
describe('DocumentDynamicService — Accept-Language', () => {
  let service: DocumentDynamicService;
  let http: jasmine.SpyObj<AppHttpApiService>;
  let currentLang: string | undefined;

  beforeEach(() => {
    currentLang = 'vi';
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'put']);
    http.post.and.returnValue(of({}));
    http.put.and.returnValue(of({}));
    TestBed.configureTestingModule({
      providers: [
        DocumentDynamicService,
        { provide: AppHttpApiService, useValue: http },
        { provide: DocTypeService, useValue: {} },
        { provide: DocumentSavedNotifier, useValue: { notify: () => undefined } },
        { provide: TranslateService, useValue: { getCurrentLang: () => currentLang } },
      ],
    });
    service = TestBed.inject(DocumentDynamicService);
  });

  function sentLang(spy: jasmine.Spy): string | null {
    const options = spy.calls.mostRecent().args[3] as { headers: HttpHeaders };
    return options.headers.get('Accept-Language');
  }

  it('Lưu khi sửa / tạo mới / lưu và gửi duyệt gửi ngôn ngữ giao diện', () => {
    const dto = { docTypeCode: 'PKNCL' } as DocHeaderDto;

    service.updateMinutes(dto).subscribe();
    expect(sentLang(http.put)).toBe('vi');

    service.createMinutes(dto).subscribe();
    expect(sentLang(http.post)).toBe('vi');

    service.saveAndSubmit(dto, {} as never).subscribe();
    expect(sentLang(http.post)).toBe('vi');
  });

  it('giao diện tiếng Anh thì gửi en; chưa có ngôn ngữ thì mặc định vi', () => {
    currentLang = 'en';
    service.updateMinutes({} as DocHeaderDto).subscribe();
    expect(sentLang(http.put)).toBe('en');

    currentLang = undefined;
    service.updateMinutes({} as DocHeaderDto).subscribe();
    expect(sentLang(http.put)).toBe('vi');
  });
});
