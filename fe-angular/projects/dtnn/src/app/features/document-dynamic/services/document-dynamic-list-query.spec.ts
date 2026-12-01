import { TestBed } from '@angular/core/testing';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { of } from 'rxjs';
import type { DocHeaderSearchParams } from '../dto/document-dynamic.dto';
import { DocumentDynamicService } from './document-dynamic.service';

/** Body lọc của `POST /business-minutes/search` và `/export` — mọi trường của `DocHeaderSearchParams` phải tới BE. */
describe('DocumentDynamicService — điều kiện lọc danh sách', () => {
  let service: DocumentDynamicService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  const params: DocHeaderSearchParams = {
    direction: 'import',
    docTypeCode: 'BBLM',
    goodsGroup: 'MUOI',
    page: 1,
    pageSize: 10,
  };

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'get']);
    TestBed.configureTestingModule({
      providers: [
        DocumentDynamicService,
        { provide: AppHttpApiService, useValue: http },
        { provide: DocTypeService, useValue: {} },
      ],
    });
    service = TestBed.inject(DocumentDynamicService);
  });

  function sentFilter(): Record<string, unknown> {
    const [, body] = http.post.calls.mostRecent().args as unknown as [null, { filter: Record<string, unknown> }];
    return body.filter;
  }

  it('tìm kiếm gửi goodsGroup lên BE', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0 }));
    service.searchDocuments(params).subscribe();

    const [, , url] = http.post.calls.mostRecent().args as unknown as [null, unknown, string];
    expect(url).toBe(apiDtnn.importDoc.businessMinutes.search);
    expect(sentFilter()).toEqual(jasmine.objectContaining({ docTypeCode: 'BBLM', goodsGroup: 'MUOI' }));
  });

  it('xuất danh sách cũng gửi goodsGroup — không lệch với danh sách đang xem', () => {
    http.post.and.returnValue(of(new Blob()));
    service.exportList(params).subscribe();

    const [, , url] = http.post.calls.mostRecent().args as unknown as [null, unknown, string];
    expect(url).toBe(apiDtnn.importDoc.businessMinutes.export);
    expect(sentFilter()['goodsGroup']).toBe('MUOI');
  });

  it('không có goodsGroup thì không gửi khoá đó', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0 }));
    service.searchDocuments({ ...params, goodsGroup: undefined }).subscribe();

    expect('goodsGroup' in sentFilter()).toBeFalse();
  });

  it('màn QLCL: Loại kiểm tra, Quý, Ngày kiểm tra và trạng thái loại trừ tới BE ở cả tìm kiếm lẫn xuất danh sách', () => {
    const qlcl: DocHeaderSearchParams = {
      ...params,
      inspectionKind: '3',
      inspectionPeriodNo: '2',
      inspectionDate: '2026-10-22',
      excludeApprovalStatuses: ['DaHuy'],
    };
    http.post.and.returnValue(of({ content: [], totalElements: 0 }));
    service.searchDocuments(qlcl).subscribe();
    expect(sentFilter()).toEqual(
      jasmine.objectContaining({
        inspectionKind: '3',
        inspectionPeriodNo: '2',
        inspectionDate: '2026-10-22',
        excludeApprovalStatuses: ['DaHuy'],
      }),
    );

    http.post.and.returnValue(of(new Blob()));
    service.exportList(qlcl).subscribe();
    expect(sentFilter()).toEqual(
      jasmine.objectContaining({ inspectionKind: '3', inspectionPeriodNo: '2', excludeApprovalStatuses: ['DaHuy'] }),
    );
  });

  it('màn chứng từ động khác không gửi Quý / Ngày / loại trừ trạng thái khi không khai', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0 }));
    service.searchDocuments({ ...params, excludeApprovalStatuses: [] }).subscribe();

    const filter = sentFilter();
    expect('inspectionPeriodNo' in filter).toBeFalse();
    expect('inspectionDate' in filter).toBeFalse();
    expect('excludeApprovalStatuses' in filter).toBeFalse();
  });

  it('withLabels: chỉ gửi khi bật và có loại chứng từ (BE cần docTypeCode để tra tên)', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0 }));

    service.searchDocuments({ ...params, withLabels: true }).subscribe();
    expect(sentFilter()['withLabels']).toBeTrue();

    service.searchDocuments({ ...params, withLabels: true, docTypeCode: undefined }).subscribe();
    expect('withLabels' in sentFilter()).toBeFalse();

    service.searchDocuments(params).subscribe();
    expect('withLabels' in sentFilter()).toBeFalse();
  });
});
