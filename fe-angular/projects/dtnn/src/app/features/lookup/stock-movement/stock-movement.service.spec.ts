import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { apiDtnn } from '@core/api.dtnn.const';
import { firstValueFrom, of, throwError } from 'rxjs';
import { StockMovementService } from './stock-movement.service';
import { stockMovementPreview } from './stock-movement-preview';

describe('StockMovementService', () => {
  let service: StockMovementService;
  let http: jasmine.SpyObj<AppHttpApiService>;
  beforeEach(() => {
    http = jasmine.createSpyObj('AppHttpApiService', ['get', 'post']);
    TestBed.configureTestingModule({ providers: [StockMovementService, { provide: AppHttpApiService, useValue: http }] });
    service = TestBed.inject(StockMovementService);
  });
  it('converts UI page indexes to API pages and exports the entire applied filter', () => {
    http.post.and.returnValue(of({})); service.search({ goodsId: 5 }, 2, 20); service.export({ goodsId: 5 });
    expect(http.post.calls.argsFor(0)[1]).toEqual({ filter: { goodsId: 5 }, pagination: { page: 3, size: 20 } });
    expect(http.post.calls.argsFor(1)[1]).toEqual({ filter: { goodsId: 5 } });
  });
  it('preserves the rendered PDF when a saved print template is available', async () => {
    const pdf = new Blob(['pdf'], { type: 'application/pdf' }); http.get.and.returnValue(of(pdf));
    expect(await firstValueFrom(service.preview(40))).toBe(pdf); expect(http.get).toHaveBeenCalledTimes(1);
    expect(http.get.calls.mostRecent().args[1]).toBe(apiDtnn.importDoc.businessMinutes.renderFile);
  });
  it('shows saved document content when its type has no print template', async () => {
    http.get.and.returnValues(throwError(() => new Error('no template')),
      of({ docHeaderId: 40, docTypeCode: 'PNK', docNo: 'PNK/01', docTypeName: 'Phiếu nhập kho', approvalStatus: 'DaDuyet', note: 'Nội dung thật', createdBy: 'tester' }),
      of({ code: 'PNK', name: 'Phiếu nhập kho', status: 1, templatePath: null }));
    const html = await (await firstValueFrom(service.preview(40))).text();
    expect(html).toContain('PNK/01'); expect(html).toContain('Nội dung thật'); expect(html).toContain('tester');
  });
  it('reports rendering failures for configured templates instead of substituting content', async () => {
    const error = new Error('PDF unavailable'); http.get.and.returnValues(throwError(() => error),
      of({ docTypeCode: 'PNK', approvalStatus: 'DaDuyet' }), of({ templatePath: '/pnk.docx' }));
    await expectAsync(firstValueFrom(service.preview(40))).toBeRejectedWith(error);
    expect(http.get).toHaveBeenCalledTimes(3);
  });
  it('escapes saved content in the fallback preview and shows configured labels', async () => {
    const blob = stockMovementPreview({ docNo: '<img onerror="alert(1)">', attrs: { FULL_NAME: '<script>evil()</script>' },
      gridAttrs: { GOODS: [{ GOODS_NAME: 'Gạo', QTY: '580' }] } }, {
      code: 'BB', name: 'Biên bản', status: 1,
      fields: [{ fieldKey: 'FULL_NAME', label: 'Họ tên', widget: 'TEXT' }],
      grids: [{ gridKey: 'GOODS', name: 'Chi tiết hàng', sourceKind: 'MANUAL', cols: ['GOODS_NAME', 'QTY'] }],
    });
    const html = await blob.text(); expect(html).not.toContain('<script>'); expect(html).not.toContain('<img ');
    expect(html).toContain('&lt;script&gt;'); expect(html).toContain('Họ tên'); expect(html).not.toContain('FULL_NAME');
    expect(html).toContain('Chi tiết hàng'); expect(html).toContain('580');
  });
});
