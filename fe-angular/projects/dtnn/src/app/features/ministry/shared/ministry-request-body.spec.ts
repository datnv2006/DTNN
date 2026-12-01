import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { MinistryExportService, toRequestBody as exportBody } from '../ministry-export/services/ministry-export.service';
import { MinistryImportService, toRequestBody as importBody } from '../ministry-import/services/ministry-import.service';
import type { MinistryRequest } from './ministry.dto';

const req: MinistryRequest = {
  ministryCode: 'BQP',
  date: '2026-10-20',
  method: 'X',
  goodsCategoryId: 3,
  goodsId: 9,
  qty: 10,
  unitPrice: 5,
  warehouseId: 7,
  note: 'ghi chú',
  files: [{ documentId: 4, content: 'Hợp đồng' }],
};

/** Khoá đủ trường BE: thiếu hoặc thừa một trường là đỏ (toEqual so cả bộ khoá). */
describe('body gửi BE', () => {
  it('Xuất = MinistryExportReq', () => {
    expect(exportBody(req)).toEqual({
      ministryCode: 'BQP',
      movementDate: '2026-10-20',
      method: 'X',
      goodsCategoryId: 3,
      goodsId: 9,
      warehouseId: 7,
      qty: 10,
      unitPrice: 5,
      description: 'ghi chú',
      files: [{ documentId: 4, content: 'Hợp đồng' }],
    });
  });

  it('Nhập = MinistryImportRequest', () => {
    expect(importBody(req)).toEqual({
      ministryCode: 'BQP',
      importDate: '2026-10-20',
      method: 'X',
      goodsCategoryId: 3,
      goodsId: 9,
      qty: 10,
      unitPrice: 5,
      warehouseId: 7,
      note: 'ghi chú',
      files: [{ documentId: 4, content: 'Hợp đồng' }],
    });
  });

  it('create() thật sự gửi body đó qua HTTP (Xuất + Nhập)', () => {
    const http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post']);
    http.post.and.returnValue(of({}) as never);
    TestBed.configureTestingModule({ providers: [{ provide: AppHttpApiService, useValue: http }] });
    TestBed.inject(MinistryExportService).create(req).subscribe();
    expect(http.post.calls.mostRecent().args[1]).toEqual(exportBody(req) as never);
    TestBed.inject(MinistryImportService).create(req).subscribe();
    expect(http.post.calls.mostRecent().args[1]).toEqual(importBody(req) as never);
  });
});
