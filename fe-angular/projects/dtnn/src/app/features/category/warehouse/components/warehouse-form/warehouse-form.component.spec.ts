import { SimpleChange } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TranslateService } from '@ngx-translate/core';

import { MessageService } from 'primeng/api';
import { PermissionService } from '@core/services/permission.service';
import { WAREHOUSE_MAX_LENGTH, type WarehouseTreeNode } from '../../dto/warehouse.dto';
import { WarehouseService } from '../../services/warehouse.service';
import { WarehouseFormComponent } from './warehouse-form.component';

describe('WarehouseFormComponent', () => {
    let component: WarehouseFormComponent;

    beforeEach(() => {
        TestBed.configureTestingModule({
            imports: [WarehouseFormComponent],
            providers: [
                MessageService,
                {
                    provide: WarehouseService,
                    useValue: {
                        getApDomainsByType: () => of([
                            { code: 'OPTION_1', name: 'Option 1' },
                        ]),
                        getAttachments: () => of([]),
                    },
                },
                {
                    provide: TranslateService,
                    useValue: { instant: (key: string) => key },
                },
                {
                    provide: PermissionService,
                    useValue: {
                        isLoaded: () => true,
                        hasPermission: () => true,
                    },
                },
            ],
        });
        component = TestBed.createComponent(WarehouseFormComponent).componentInstance;
    });

    it('gửi trạng thái lô vào lotOccupancy, không ghi trùng sang usageState', () => {
        const parent: WarehouseTreeNode = {
            id: 10,
            code: 'NGAN-01',
            name: 'Ngăn 01',
            whLevel: 'COMPARTMENT',
            parentId: 9,
            sortOrder: 1,
            status: 1,
            children: [],
        };
        component.mode = 'create';
        component.parentNode = parent;
        component.ngOnChanges({
            mode: new SimpleChange('view', 'create', true),
            parentNode: new SimpleChange(null, parent, true),
        });
        component.form.patchValue({
            code: 'LO-01',
            name: ' Lô 01 ',
            capacity: '100 tấn',
            // Từ 11/10 cấp LOT bắt buộc Sức chứa thiết kế.
            designCapacity: 100,
            lotOccupancy: 'Đang chứa hàng',
            // Giá trị này mô phỏng bug cũ: payload LOT không được phép gửi nó.
            usageState: 'Đang chứa hàng',
        });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        expect(emit).toHaveBeenCalledTimes(1);
        const payload = emit.calls.mostRecent().args[0]!;
        expect(payload.request.whLevel).toBe('LOT');
        expect(payload.request.code).toBe('LO-01');
        expect(payload.request.lotOccupancy).toBe('Đang chứa hàng');
        expect(payload.request.usageState).toBeNull();
    });

    it('hiển thị đúng cấp cha của Nhà kho dù parentNode đang là chính Nhà kho', () => {
        component.form.controls.whLevel.setValue('BUILDING');
        component.parentNode = {
            id: 20,
            code: 'NK-01',
            name: 'Nhà kho 01',
            whLevel: 'BUILDING',
            parentId: 10,
            sortOrder: 1,
            status: 1,
            children: [],
        };

        expect(component.parentLevelLabel).toBe('warehouse.level.site');
    });

    it('chỉ trim và chuyển mã thành chữ in hoa khi submit', () => {
        component.mode = 'create';
        component.form.patchValue({
            code: '   kho_site-01   ',
            name: '  Điểm kho 01  ',
            whLevel: 'DEPT',
        });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        expect(emit).toHaveBeenCalledTimes(1);
        const payload = emit.calls.mostRecent().args[0]!;
        expect(payload.request.code).toBe('KHO_SITE-01');
        expect(payload.request.name).toBe('Điểm kho 01');
    });

    it('báo lỗi pattern khi nhập mã kho chứa ký tự đặc biệt hoặc tiếng Việt có dấu', () => {
        component.form.controls.code.setValue('KHO@01');
        expect(component.form.controls.code.hasError('pattern')).toBeTrue();

        component.form.controls.code.setValue('KHO 01');
        expect(component.form.controls.code.hasError('pattern')).toBeTrue();

        component.form.controls.code.setValue('KHÔ_01');
        expect(component.form.controls.code.hasError('pattern')).toBeTrue();

        component.form.controls.code.setValue('KHO_01-A');
        expect(component.form.controls.code.hasError('pattern')).toBeFalse();
        expect(component.form.controls.code.valid).toBeTrue();
    });

    it('báo lỗi maxlength cho mọi trường text có giới hạn', () => {
        const cases = [
            [component.form.controls.code, WAREHOUSE_MAX_LENGTH.code],
            [component.form.controls.name, WAREHOUSE_MAX_LENGTH.name],
            [component.form.controls.address, WAREHOUSE_MAX_LENGTH.address],
            [component.form.controls.usageState, WAREHOUSE_MAX_LENGTH.usageState],
            [component.form.controls.structureType, WAREHOUSE_MAX_LENGTH.structureType],
            [component.form.controls.capacity, WAREHOUSE_MAX_LENGTH.capacity],
            [component.form.controls.techCondition, WAREHOUSE_MAX_LENGTH.techCondition],
            [component.form.controls.keeper, WAREHOUSE_MAX_LENGTH.keeper],
            [component.form.controls.aisle, WAREHOUSE_MAX_LENGTH.aisle],
            [component.form.controls.lotOccupancy, WAREHOUSE_MAX_LENGTH.lotOccupancy],
            [component.form.controls.province, WAREHOUSE_MAX_LENGTH.province],
            [component.form.controls.preservationCondition, WAREHOUSE_MAX_LENGTH.preservationCondition],
            [component.form.controls.note, WAREHOUSE_MAX_LENGTH.note],
        ] as const;

        cases.forEach(([control, maxLength]) => {
            control.setValue('A'.repeat(maxLength + 1));
            expect(control.hasError('maxlength')).withContext(`maxLength=${maxLength}`).toBeTrue();
        });
    });

    it('giữ nguyên tên quá dài khi thêm mới, báo lỗi và không phát yêu cầu lưu', () => {
        const overlongName = 'A'.repeat(300);
        component.mode = 'create';
        component.ngOnChanges({
            mode: new SimpleChange('view', 'create', true),
        });
        component.form.patchValue({ code: 'CHICUC-01', name: overlongName });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        expect(component.form.controls.name.value).toBe(overlongName);
        expect(component.form.controls.name.hasError('maxlength')).toBeTrue();
        expect(component.form.controls.name.touched).toBeTrue();
        expect(emit).not.toHaveBeenCalled();
    });

    it('không cắt âm thầm dữ liệu cũ quá dài khi sửa và không phát yêu cầu lưu', () => {
        const overlongName = 'A'.repeat(WAREHOUSE_MAX_LENGTH.name + 1);
        component.mode = 'edit';
        component.warehouse = {
            id: 1,
            code: 'CUC-01',
            name: overlongName,
            parentId: null,
            whLevel: 'DEPT',
            status: 1,
        };
        component.ngOnChanges({
            mode: new SimpleChange('view', 'edit', true),
            warehouse: new SimpleChange(null, component.warehouse, true),
        });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        expect(component.form.controls.name.value).toBe(overlongName);
        expect(component.form.controls.name.hasError('maxlength')).toBeTrue();
        expect(emit).not.toHaveBeenCalled();
    });

    it('nạp các dropdown từ AP_DOMAIN', () => {
        component.ngOnInit();

        expect(component.lotOccupancyOptions.length).toBeGreaterThan(0);
        expect(component.structureTypeOptions.length).toBeGreaterThan(0);
        expect(component.techConditionOptions.length).toBeGreaterThan(0);
        expect(component.provinceOptions.length).toBeGreaterThan(0);
    });

    it('so khớp thông minh không phân biệt hoa thường khi nạp dữ liệu từ backend', () => {
        component.structureTypeOptions = [
            { code: 'KHO_KHUNG_THEP', value: 'Kho Khung Thép Mái Tôn', label: 'Kho Khung Thép Mái Tôn' },
        ];
        component.mode = 'view';
        component.warehouse = {
            id: 30,
            parentId: null,
            code: 'NK-01',
            name: 'Nhà kho 01',
            whLevel: 'BUILDING',
            structureType: 'Kho khung thép mái tôn', // backend gửi về chữ thường
            status: 1,
        };
        component.ngOnChanges({
            mode: new SimpleChange(null, 'view', true),
            warehouse: new SimpleChange(null, component.warehouse, true),
        });

        expect(component.form.controls.structureType.value).toBe('Kho Khung Thép Mái Tôn');
    });

    it('gửi GPS khi lưu cấp Nhà kho (BUILDING), và không gửi GPS khi lưu Điểm kho (SITE)', () => {
        component.mode = 'create';
        component.form.patchValue({
            code: 'DK-01',
            name: 'Điểm kho 01',
            whLevel: 'SITE',
            gpsLongitude: '105.7412',
            gpsLatitude: '21.0721',
        });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        let payload = emit.calls.mostRecent().args[0]!;
        expect(payload.request.whLevel).toBe('SITE');
        expect(payload.request.gpsLongitude).toBeNull();
        expect(payload.request.gpsLatitude).toBeNull();

        // Bây giờ đổi sang cấp BUILDING
        component.form.patchValue({
            code: 'NK-01',
            name: 'Nhà kho 01',
            whLevel: 'BUILDING',
            structureType: 'Kho cuốn kiên cố',
            buildArea: 500,
            capacity: '2.000 tấn thóc',
            techCondition: 'Bình thường',
            gpsLongitude: '105.7412',
            gpsLatitude: '21.0721',
        });

        component.handleSubmit();

        payload = emit.calls.mostRecent().args[0]!;
        expect(payload.request.whLevel).toBe('BUILDING');
        expect(payload.request.gpsLongitude).toBe(105.7412);
        expect(payload.request.gpsLatitude).toBe(21.0721);
    });

    it('gửi trường dãy (aisle) khi lưu cấp Ngăn (COMPARTMENT)', () => {
        component.mode = 'create';
        component.form.patchValue({
            code: 'NG-01',
            name: 'Ngăn 01',
            whLevel: 'COMPARTMENT',
            aisle: 'Dãy A',
            area: 120,
            capacity: '300 tấn thóc',
            lotOccupancy: 'Đang chứa hàng',
        });
        const emit = spyOn(component.saveRequested, 'emit');

        component.handleSubmit();

        const payload = emit.calls.mostRecent().args[0]!;
        expect(payload.request.whLevel).toBe('COMPARTMENT');
        expect(payload.request.aisle).toBe('Dãy A');
    });
});
