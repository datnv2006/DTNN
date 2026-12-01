import { Location } from '@angular/common';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { WarehouseFacade } from '../../warehouse.facade';
import { WarehouseManagementComponent } from './warehouse-management.component';

describe('WarehouseManagementComponent', () => {
    function createPage(query: Record<string, string>) {
        const facade = {
            filteredTreeNodes: signal([]), selectedNode: signal(null), selectedWarehouse: signal(null),
            mode: signal('view'), showInactive: signal(false), loadingTree: signal(false),
            loadingDetail: signal(false), saving: signal(false), importPreview: signal(null),
            init: jasmine.createSpy('init'), destroy: jasmine.createSpy('destroy'),
        };
        const params = convertToParamMap(query);
        TestBed.configureTestingModule({
            imports: [WarehouseManagementComponent],
            providers: [
                { provide: WarehouseFacade, useValue: facade },
                { provide: Location, useValue: { back: jasmine.createSpy('back') } },
                { provide: TranslateService, useValue: { instant: (key: string) => key } },
                { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: params } } },
            ],
        });
        TestBed.overrideComponent(WarehouseManagementComponent, { set: { imports: [], template: '' } });
        const fixture = TestBed.createComponent(WarehouseManagementComponent);
        fixture.detectChanges();
        return { fixture, facade };
    }

    it('chọn kho theo warehouseId trên URL', () => {
        const { fixture, facade } = createPage({ warehouseId: '2' });

        expect(facade.init).toHaveBeenCalledOnceWith(2);
        fixture.destroy();
    });

    for (const invalidId of ['0', '-1', '1e2', 'abc', '9007199254740992']) {
        it(`bỏ qua warehouseId không hợp lệ: ${invalidId}`, () => {
            const { fixture, facade } = createPage({ warehouseId: invalidId });

            expect(facade.init).toHaveBeenCalledOnceWith(undefined);
            fixture.destroy();
        });
    }

    it('cột Loại và Nội dung của bảng kết quả nhập có index để bảng dùng chung render ô', () => {
        const { fixture } = createPage({});

        const columns = fixture.componentInstance.importIssueColumns.flat();
        expect(columns.map((col) => [col.field, col.index])).toEqual([
            ['typeKey', 1],
            ['message', 2],
        ]);
        fixture.destroy();
    });
});
