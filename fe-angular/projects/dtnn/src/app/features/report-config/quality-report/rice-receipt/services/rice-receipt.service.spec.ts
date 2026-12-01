import { HttpContext } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { apiDtnn } from '@core/api.dtnn.const';
import { RiceReceiptService } from './rice-receipt.service';
import { ReportCriteria } from '../dto/rice-receipt.dto';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';

describe('RiceReceiptService', () => {
  let service: RiceReceiptService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  const criteria: ReportCriteria = {
    orgId: 121,
    orgLevel: 'BRANCH',
    year: 2025,
    batch: 'BATCH-CODE',
    approvalStatus: 'DRAFT',
  };

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['get', 'post', 'delete']);
    http.get.and.returnValue(of(null) as never);
    http.post.and.returnValue(of(null) as never);
    http.delete.and.returnValue(of(null) as never);

    TestBed.configureTestingModule({
      providers: [RiceReceiptService, { provide: AppHttpApiService, useValue: http }],
    });
    service = TestBed.inject(RiceReceiptService);
  });

  it('sends search filters and one-based paging through the shared quality-report API', () => {
    service.search('CLGNK', criteria, { page: 2, pageSize: 20 });

    expect(http.post).toHaveBeenCalledWith(
      null,
      {
        filter: {
          reportConfigCode: 'CLGNK',
          orgId: 121,
          orgLevel: 'BRANCH',
          year: 2025,
          batch: 'BATCH-CODE',
          approvalStatus: 'DRAFT',
        },
        pagination: { page: 2, size: 20 },
        sorts: [],
      },
      apiDtnn.qualityReport.search,
      jasmine.any(Object),
    );
  });

  it('maps preview criteria to report parameters and requests a Blob response', () => {
    service.preview({
      reportConfigCode: 'CLGNK',
      criteria,
      source: 'SIGNED',
      format: 'PDF',
      forCreate: false,
    });

    expect(http.post).toHaveBeenCalledWith(
      null,
      {
        reportConfigCode: 'CLGNK',
        orgId: 121,
        source: 'SIGNED',
        orgLevel: 'BRANCH',
        format: 'PDF',
        forCreate: false,
        params: { CHUKYBC: 'N', NAM: 2025, DOT_NHAP: 'BATCH-CODE' },
      },
      apiDtnn.qualityReport.preview,
      jasmine.objectContaining({ responseType: 'blob', observe: 'response' }),
    );
    // Lỗi của Xem / Xuất hiện bằng popup Thông báo của màn, không để interceptor bật thêm toast.
    const options = http.post.calls.mostRecent().args[3] as { context: HttpContext };
    expect(options.context.get(SKIP_ERROR_TOAST)).toBeTrue();
  });

  it('does not send the unit level for the create screen preview', () => {
    service.preview({ reportConfigCode: 'CLGNK', criteria, source: null, format: 'XLSX', forCreate: true });

    expect((http.post.calls.mostRecent().args[1] as { orgLevel: unknown }).orgLevel).toBeNull();
  });

  it('uses the same report parameters for check-create and create without sending the selected org', () => {
    const expectedBody = {
      reportConfigCode: 'CLGNK',
      params: { CHUKYBC: 'N', NAM: 2025, DOT_NHAP: 'BATCH-CODE' },
    };

    service.checkCreate('CLGNK', criteria);
    expect(http.post.calls.mostRecent().args[1]).toEqual(expectedBody);
    expect(http.post.calls.mostRecent().args[2]).toBe(apiDtnn.qualityReport.checkCreate);
    const options = http.post.calls.mostRecent().args[3] as { context: HttpContext };
    expect(options.context.get(SKIP_ERROR_TOAST)).toBeTrue();

    service.create('CLGNK', criteria);
    expect(http.post.calls.mostRecent().args[1]).toEqual(expectedBody);
    expect(http.post.calls.mostRecent().args[2]).toBe(apiDtnn.qualityReport.create);
  });

  it('requests the selected stored PDF variant and XLSX export as binary responses', () => {
    service.file(7, 'unsigned');
    expect(http.get.calls.mostRecent().args[1]).toBe(`${apiDtnn.qualityReport.file}?variant=unsigned`);
    expect(http.get.calls.mostRecent().args[2]).toEqual(
      jasmine.objectContaining({ id: 7, responseType: 'blob', observe: 'response' }),
    );

    service.export(7);
    expect(http.get.calls.mostRecent().args[1]).toBe(`${apiDtnn.qualityReport.export}?format=xlsx`);
    expect(http.get.calls.mostRecent().args[2]).toEqual(
      jasmine.objectContaining({ id: 7, responseType: 'blob', observe: 'response' }),
    );
  });

  it('deletes only by report instance ID', () => {
    service.delete(7);

    expect(http.delete).toHaveBeenCalledWith(null, apiDtnn.qualityReport.delete, jasmine.objectContaining({ id: 7 }));
  });
});
