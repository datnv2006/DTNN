import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { WarehouseService } from './warehouse.service';

describe('WarehouseService export', () => {
    it('chỉ gửi từ khóa và cờ hiển thị bản ghi hết hiệu lực khi xuất danh sách', () => {
        const http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['get']);
        http.get.and.returnValue(of(null));
        TestBed.configureTestingModule({
            providers: [
                WarehouseService,
                { provide: AppHttpApiService, useValue: http },
            ],
        });

        TestBed.inject(WarehouseService).exportFile(' CC-01 ', false).subscribe();

        expect(http.get.calls.mostRecent().args[2]?.['params']).toEqual({
            keyword: 'CC-01',
            showInactive: 'false',
        });
    });
});
