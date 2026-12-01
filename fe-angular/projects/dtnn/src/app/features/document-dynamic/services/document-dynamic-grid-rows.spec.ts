import { TestBed } from '@angular/core/testing';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { of } from 'rxjs';
import { DocumentDynamicService } from './document-dynamic.service';

/** `POST /business-minutes/grid-rows` — dòng sinh sẵn của lưới có nguồn. */
describe('DocumentDynamicService.getGridRows', () => {
  let service: DocumentDynamicService;
  let http: jasmine.SpyObj<AppHttpApiService>;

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

  it('gửi mã chứng từ + mã lưới + giá trị ô cha đúng địa chỉ', () => {
    http.post.and.returnValue(of([{ GOODS_ID: '12' }]));

    let rows: Record<string, unknown>[] = [];
    service.getGridRows('BBKTKT', 'GOODS', { CONTRACT_NO: 'HD-01/2026/VTTB' }).subscribe((r) => (rows = r));

    const [, body, url] = http.post.calls.mostRecent().args as unknown as [null, unknown, string];
    expect(url).toBe(apiDtnn.importDoc.businessMinutes.gridRows);
    expect(body).toEqual({ code: 'BBKTKT', gridKey: 'GOODS', params: { CONTRACT_NO: 'HD-01/2026/VTTB' } });
    expect(rows).toEqual([{ GOODS_ID: '12' }]);
  });

  it('phản hồi không phải mảng ⇒ coi như không có dòng', () => {
    http.post.and.returnValue(of(null as unknown as Record<string, unknown>[]));

    let rows: Record<string, unknown>[] | undefined;
    service.getGridRows('BBKTNQ', 'CRITERIA', {}).subscribe((r) => (rows = r));

    expect(rows).toEqual([]);
  });
});

/** `POST /field-options/batch` — ô cây phải giữ `parentId`/`selectable` mà BE trả. */
describe('DocumentDynamicService.getRemoteFieldOptions (ô cây)', () => {
  let service: DocumentDynamicService;
  let http: jasmine.SpyObj<AppHttpApiService>;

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

  it('giữ ngày và nhà cung cấp của hợp đồng để ô chọn tìm cả dòng phụ', async () => {
    const description = 'Ngày hợp đồng: 12/03/2026 · Nhà cung cấp: Lương thực Kinh Bắc';
    http.post.and.returnValue(of([{ fieldKey: 'CONTRACT_NO', options: [{ value: 'HD-1', label: 'HD-1', description }] }]));
    const options = await new Promise<unknown[]>((resolve) => service.getRemoteFieldOptions('BBBGHSO', 'CONTRACT_NO').subscribe(resolve));
    expect(options).toEqual([{ value: 'HD-1', label: 'HD-1', description }]);
  });

  it('xem file gửi key trong query params, giữ nguyên dấu cách và ký tự đặc biệt', () => {
    http.get.and.returnValue(of(new Blob()));
    const key = 'category/hồ sơ/a b+#.pdf';
    service.viewStoredFile(key).subscribe();
    const [, url, options] = http.get.calls.mostRecent().args as unknown as [null, string, { params: { key: string } }];
    expect(url).toBe(apiDtnn.filesManagement.view);
    expect(options.params).toEqual({ key });
  });

  it('giữ selectGroup khi BE trả; null/rỗng thì không thêm khoá', async () => {
    http.post.and.returnValue(
      of([
        {
          fieldKey: 'WAREHOUSE_ID',
          options: [
            { value: 'A', label: 'A', selectGroup: 'G1' },
            { value: 'B', label: 'B', selectGroup: null },
            { value: 'C', label: 'C', selectGroup: '' },
          ],
        },
      ]),
    );

    const opts = await new Promise<unknown[]>((resolve) =>
      service.getRemoteFieldOptions('PNK', 'WAREHOUSE_ID').subscribe(resolve),
    );

    expect(opts).toEqual([
      { value: 'A', label: 'A', selectGroup: 'G1' },
      { value: 'B', label: 'B' },
      { value: 'C', label: 'C' },
    ]);
  });

  it('giữ parentId + selectable; không thêm khoá thừa cho lựa chọn phẳng', async () => {
    http.post.and.returnValue(
      of([
        {
          fieldKey: 'WAREHOUSE_ID',
          options: [
            { value: 'CC', label: 'Chi cục', parentId: null, selectable: false },
            { value: 'NK', label: 'Nhà kho', parentId: 'CC', selectable: true },
            { value: 'X', label: 'Phẳng' },
          ],
        },
      ]),
    );

    const opts = await new Promise<unknown[]>((resolve) =>
      service.getRemoteFieldOptions('PNK', 'WAREHOUSE_ID').subscribe(resolve),
    );

    expect(opts).toEqual([
      { value: 'CC', label: 'Chi cục', selectable: false },
      { value: 'NK', label: 'Nhà kho', parentId: 'CC', selectable: true },
      { value: 'X', label: 'Phẳng' },
    ]);
  });
});

/** `POST /business-minutes/handover-dossier-rows` — chứng từ của Biên bản bàn giao hồ sơ. */
describe('DocumentDynamicService.getHandoverDossierRows', () => {
  let service: DocumentDynamicService;
  let http: jasmine.SpyObj<AppHttpApiService>;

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

  it('gửi số biên bản đúng địa chỉ và trả các dòng chứng từ', () => {
    http.post.and.returnValue(of([{ ATTACH_DOC_NO: 'CT-001' }]));

    let rows: Record<string, unknown>[] = [];
    service.getHandoverDossierRows('BBBGHS-0001').subscribe((r) => (rows = r));

    const [, body, url] = http.post.calls.mostRecent().args as unknown as [null, unknown, string];
    expect(url).toBe(apiDtnn.importDoc.businessMinutes.handoverDossierRows);
    expect(body).toEqual({ docNo: 'BBBGHS-0001' });
    expect(rows).toEqual([{ ATTACH_DOC_NO: 'CT-001' }]);
  });

  it('phản hồi không phải mảng ⇒ danh sách rỗng', () => {
    http.post.and.returnValue(of(null));
    let rows: Record<string, unknown>[] | undefined;
    service.getHandoverDossierRows('X').subscribe((r) => (rows = r));
    expect(rows).toEqual([]);
  });
});
