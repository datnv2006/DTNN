import { TestBed } from '@angular/core/testing';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { of } from 'rxjs';
import type { DocumentManagement } from '../dto/document-management.dto';
import { DocumentManagementService } from './document-management.service';

const row = (id: number): DocumentManagement => ({
  id,
  docTypeCode: 'QDNH',
  nhapXuat: 'nhap',
  trangThai: 'DuThao',
  trangThaiThucHien: 'ChuaThucHien',
  source: 'soan-thao',
});

describe('DocumentManagementService (danh sách QDNH + QDXH)', () => {
  let service: DocumentManagementService;
  let http: jasmine.SpyObj<AppHttpApiService>;
  let dynamic: jasmine.SpyObj<DocumentDynamicService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'get']);
    dynamic = jasmine.createSpyObj<DocumentDynamicService>('DocumentDynamicService', ['deleteDocument']);
    TestBed.configureTestingModule({
      providers: [
        DocumentManagementService,
        { provide: AppHttpApiService, useValue: http },
        { provide: DocumentDynamicService, useValue: dynamic },
      ],
    });
    service = TestBed.inject(DocumentManagementService);
  });

  it('search gửi bộ lọc + phân trang 1-based tới /document-management/search và trả nguyên dòng BE', (done) => {
    http.post.and.returnValue(of({ content: [row(1), row(2)], totalElements: 12 }) as never);

    service.search({ keyword: 'abc', hinhThuc: 'NHAP_DTHAU' }, 2, 10).subscribe((page) => {
      expect(page.totalElements).toBe(12);
      expect(page.content.map((r) => r.id)).toEqual([1, 2]);
      const [, body, url] = http.post.calls.mostRecent().args as unknown as [
        unknown,
        { filter: unknown; pagination: unknown },
        string,
      ];
      expect(url).toBe(apiDtnn.documentManagement.search);
      expect(body).toEqual({ filter: { keyword: 'abc', hinhThuc: 'NHAP_DTHAU' }, pagination: { page: 2, size: 10 } });
      done();
    });
  });

  it('search chịu được phản hồi rỗng', (done) => {
    http.post.and.returnValue(of(null) as never);
    service.search({}, 1, 10).subscribe((page) => {
      expect(page).toEqual({ content: [], totalElements: 0 });
      done();
    });
  });

  it('searchAll đọc hết các trang cỡ 200 rồi ghép lại theo thứ tự', (done) => {
    http.post.and.callFake(((_a: unknown, body: { pagination: { page: number } }) => {
      const { page } = body.pagination;
      return of({ content: [row(page)], totalElements: 450 });
    }) as never);

    service.searchAll({}).subscribe((rows) => {
      expect(http.post).toHaveBeenCalledTimes(3);
      expect(rows.map((r) => r.id)).toEqual([1, 2, 3]);
      done();
    });
  });

  it('searchAll chỉ gọi một lần khi kết quả vừa một trang', (done) => {
    http.post.and.returnValue(of({ content: [row(1)], totalElements: 1 }) as never);
    service.searchAll({}).subscribe((rows) => {
      expect(http.post).toHaveBeenCalledTimes(1);
      expect(rows).toHaveSize(1);
      done();
    });
  });

  it('listDonVi trả danh sách tên, phản hồi sai kiểu thì rỗng', (done) => {
    http.get.and.returnValue(of(['Cục Dự trữ Nhà nước']) as never);
    service.listDonVi().subscribe((names) => {
      expect(names).toEqual(['Cục Dự trữ Nhà nước']);
      http.get.and.returnValue(of(null) as never);
      service.listDonVi().subscribe((empty) => {
        expect(empty).toEqual([]);
        done();
      });
    });
  });

  it('xóa đi qua API chứng từ động', (done) => {
    dynamic.deleteDocument.and.returnValue(of(undefined));
    service.delete(7).subscribe(() => {
      expect(dynamic.deleteDocument).toHaveBeenCalledWith(7);
      done();
    });
  });
});
