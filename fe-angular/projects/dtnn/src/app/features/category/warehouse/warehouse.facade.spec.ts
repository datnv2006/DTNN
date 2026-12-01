
import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { of, Subject, throwError } from 'rxjs';

import type { Warehouse, WarehouseTreeNode } from './dto/warehouse.dto';
import { WarehouseService } from './services/warehouse.service';
import { WarehouseStore } from './store/warehouse.store';
import { WarehouseFacade } from './warehouse.facade';

describe('WarehouseFacade', () => {
    let facade: WarehouseFacade;
    let store: WarehouseStore;
    let service: jasmine.SpyObj<WarehouseService>;
    let toast: jasmine.SpyObj<ToastService>;
    let feedback: jasmine.SpyObj<CrudFeedbackService>;

    const savedWarehouse: Warehouse = {
        id: 20,
        code: 'LO-01',
        name: 'Lô 01',
        parentId: 10,
        whLevel: 'LOT',
        status: 1,
    };

    beforeEach(() => {
        service = jasmine.createSpyObj<WarehouseService>('WarehouseService', [
            'create',
            'update',
            'uploadAttachments',
            'getTree',
            'getById',
            'importFile',
        ]);
        toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
        feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['showLocalError']);
        TestBed.configureTestingModule({
            providers: [
                WarehouseFacade,
                WarehouseStore,
                { provide: WarehouseService, useValue: service },
                { provide: ToastService, useValue: toast },
                { provide: TranslateService, useValue: { instant: (key: string) => key } },
                { provide: CrudFeedbackService, useValue: feedback },
            ],
        });
        facade = TestBed.inject(WarehouseFacade);
        store = TestBed.inject(WarehouseStore);
    });

    it('không báo lưu kho thất bại khi chỉ upload file bị lỗi', () => {
        store.setMode('create');
        service.create.and.returnValue(of(savedWarehouse));
        service.uploadAttachments.and.returnValue(throwError(() => new Error('upload failed')));
        service.getTree.and.returnValue(of([]));

        facade.save({
            request: {
                code: 'LO-01',
                name: 'Lô 01',
                parentId: 10,
                whLevel: 'LOT',
                lotOccupancy: 'Trống',
                status: 1,
            },
            files: [new File(['abc'], 'note.txt')],
        });

        expect(store.getSaving()).toBeFalse();
        expect(toast.success).toHaveBeenCalledWith(
            'warehouse.message.createSuccess',
            'warehouse.message.attachmentUploadFailed',
        );
        expect(service.getTree).toHaveBeenCalled();
    });

    it('không hiện toast lần 2 khi backend báo trùng mã kho (AppInterceptor đã hiện)', () => {
        store.setMode('create');
        service.create.and.returnValue(throwError(() => new HttpErrorResponse({
            status: 400,
            error: { message: 'Mã kho DK123 đã tồn tại' },
        })));

        facade.save({
            request: { code: 'DK123', name: 'Điểm kho', parentId: 10, whLevel: 'SITE', status: 1 },
            files: [],
        });

        expect(store.getSaving()).toBeFalse();
        expect(store.getMode()).toBe('create');
        expect(toast.error).not.toHaveBeenCalled();
    });

    it('vẫn hiện toast khi lỗi lưu không đi qua HTTP', () => {
        store.setMode('create');
        service.create.and.returnValue(throwError(() => new Error('boom')));

        facade.save({
            request: { code: 'DK123', name: 'Điểm kho', parentId: 10, whLevel: 'SITE', status: 1 },
            files: [],
        });

        expect(toast.error).toHaveBeenCalledWith('warehouse.message.createFailed', 'boom', { sticky: true });
    });

    it('bỏ qua lỗi chi tiết của node cũ sau khi đã chọn node mới', () => {
        const firstResponse = new Subject<Warehouse>();
        const secondResponse = new Subject<Warehouse>();
        const firstNode = node(1);
        const secondNode = node(2);
        service.getById.and.returnValues(firstResponse, secondResponse);

        facade.selectNode(firstNode);
        facade.selectNode(secondNode);
        firstResponse.error(new Error('old request failed'));

        expect(store.getSelectedNode()?.id).toBe(2);
        expect(store.getLoadingDetail()).toBeTrue();

        secondResponse.next({ ...savedWarehouse, id: 2 });
        secondResponse.complete();
        expect(store.getSelectedWarehouse()?.id).toBe(2);
        expect(store.getLoadingDetail()).toBeFalse();
    });

    it('dùng toast chung khi Lô không thể tạo thêm cấp con', () => {
        store.setSelectedNode({
            id: 30,
            code: 'LO-01',
            name: 'Lô 01',
            parentId: 20,
            whLevel: 'LOT',
            sortOrder: 1,
            status: 1,
            children: [],
        });

        facade.startCreate();

        expect(toast.error).toHaveBeenCalledWith('warehouse.message.lowestLevelNoChild');
        expect(store.getMode()).toBe('view');
    });

    it('tự động tải file log khi import hoàn tất có fileContent', () => {
        const dummyBase64 = btoa('test excel content');
        const createObjectURLSpy = spyOn(URL, 'createObjectURL').and.returnValue('blob:dummy');
        const revokeObjectURLSpy = spyOn(URL, 'revokeObjectURL');
        service.getTree.and.returnValue(of([]));
        service.importFile.and.returnValue(of({
            applied: true,
            totalRows: 1,
            added: 1,
            updated: 0,
            skipped: 0,
            warnings: [],
            errors: [],
            fileContent: dummyBase64,
            fileName: 'log_import_kho_DEPT.xlsx',
        }));

        store.setImportPreview({
            level: 'DEPT',
            file: new File(['content'], 'test.xlsx'),
            result: {
                applied: false,
                totalRows: 1,
                added: 1,
                updated: 0,
                skipped: 0,
                warnings: [],
                errors: [],
                fileContent: dummyBase64,
            },
        });

        facade.confirmImportPreview();

        expect(service.importFile).toHaveBeenCalledWith('DEPT', jasmine.any(File), true);
        expect(createObjectURLSpy).toHaveBeenCalled();
        expect(revokeObjectURLSpy).toHaveBeenCalledWith('blob:dummy');
        expect(toast.success).toHaveBeenCalled();
    });

    it('tải file log kiểm tra khi người dùng bấm tải từ preview', () => {
        const dummyBase64 = btoa('test excel content');
        const createObjectURLSpy = spyOn(URL, 'createObjectURL').and.returnValue('blob:dummy');
        const revokeObjectURLSpy = spyOn(URL, 'revokeObjectURL');

        store.setImportPreview({
            level: 'DEPT',
            file: new File(['content'], 'test.xlsx'),
            result: {
                applied: false,
                totalRows: 1,
                added: 1,
                updated: 0,
                skipped: 0,
                warnings: [],
                errors: [],
                fileContent: dummyBase64,
            },
        });

        facade.downloadPreviewLog();

        expect(createObjectURLSpy).toHaveBeenCalled();
        expect(revokeObjectURLSpy).toHaveBeenCalledWith('blob:dummy');
    });
    function node(id: number): WarehouseTreeNode {
        return {
            id,
            code: `KHO-${id}`,
            name: `Kho ${id}`,
            parentId: null,
            whLevel: 'DEPT',
            sortOrder: id,
            status: 1,
            children: [],
        };
    }
});
