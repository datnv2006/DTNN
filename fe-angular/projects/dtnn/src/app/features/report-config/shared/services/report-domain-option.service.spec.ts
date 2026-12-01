import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { firstValueFrom, of } from 'rxjs';
import { apiDtnn } from '@core/api.dtnn.const';
import { ReportDomainOptionService } from './report-domain-option.service';

describe('ReportDomainOptionService', () => {
  let service: ReportDomainOptionService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['get']);
    http.get.and.returnValue(of([]) as never);
    TestBed.configureTestingModule({
      providers: [ReportDomainOptionService, { provide: AppHttpApiService, useValue: http }],
    });
    service = TestBed.inject(ReportDomainOptionService);
  });

  it('reads inactive codes and sorts them by AP_DOMAIN.VALUE while preserving the code and current name', async () => {
    http.get.and.returnValue(
      of([
        { type: 'DOTNHAP', code: 'BATCH-10', name: 'Đợt mười đã dừng', value: '10', status: 0 },
        { type: 'DOTNHAP', code: 'BATCH-2', name: 'Đợt hai đã dừng', value: '2', status: 0 },
      ]) as never,
    );

    const options = await firstValueFrom(service.domainOptionsByStatus('DOTNHAP', 0, true));

    expect(options).toEqual([
      { value: 'BATCH-2', label: 'Đợt hai đã dừng' },
      { value: 'BATCH-10', label: 'Đợt mười đã dừng' },
    ]);
    expect(http.get).toHaveBeenCalledWith(
      null,
      apiDtnn.apDomain.byType,
      jasmine.objectContaining({ type: 'DOTNHAP', status: 0 }),
    );
  });

  it('loads only active batch codes and orders choices by AP_DOMAIN.VALUE', async () => {
    http.get.and.returnValue(
      of([
        { type: 'DOTNHAP', code: 'BATCH-10', name: 'Đợt mười', value: '10', status: 1 },
        { type: 'DOTNHAP', code: 'BATCH-2', name: 'Đợt hai', value: '2', status: 1 },
      ]) as never,
    );

    const options = await firstValueFrom(service.domainOptions('DOTNHAP', [], true));

    expect(options).toEqual([
      { value: 'BATCH-2', label: 'Đợt hai' },
      { value: 'BATCH-10', label: 'Đợt mười' },
    ]);
    expect(http.get).toHaveBeenCalledWith(
      null,
      apiDtnn.apDomain.byTypeActive,
      jasmine.objectContaining({ type: 'DOTNHAP' }),
    );
  });

  it('can discard cached options so reopening the report reads current category names', async () => {
    http.get.and.returnValues(
      of([{ code: 'BATCH-1', name: 'Tên cũ', value: '1' }]) as never,
      of([{ code: 'BATCH-1', name: 'Tên mới', value: '1' }]) as never,
    );

    expect(await firstValueFrom(service.domainOptions('DOTNHAP', [], true))).toEqual([
      { value: 'BATCH-1', label: 'Tên cũ' },
    ]);
    service.refreshDomainOptions('DOTNHAP');
    expect(await firstValueFrom(service.domainOptions('DOTNHAP', [], true))).toEqual([
      { value: 'BATCH-1', label: 'Tên mới' },
    ]);
  });
});
