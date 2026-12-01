import {
    Component,
    EventEmitter,
    Input,
    OnChanges,
    OnInit,
    Output,
    SimpleChanges,
    inject,
    signal,
} from '@angular/core';

import {
    AbstractControl,
    FormControl,
    FormGroup,
    ReactiveFormsModule,
    ValidationErrors,
    ValidatorFn,
    Validators,
} from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextareaDirective,
    CmmTextDirective,
    CommonDialogService,
    DIALOG_ICON_ENUM,
    DialogConfirmComponent,
    ValidationDirective,
} from '@cdtnn-core/ui';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { PermissionService } from '@core/services/permission.service';

import {
    WAREHOUSE_CHILD_LEVEL,
    WAREHOUSE_LEVEL_LABEL_KEY,
    WAREHOUSE_PARENT_LEVEL,
    WAREHOUSE_PERMISSION,
    WAREHOUSE_STATUS,
    type WarehouseDomainOption,
} from '../../constants/warehouse.const';

import {
    WAREHOUSE_MAX_LENGTH,
    type Warehouse,
    type WarehouseAttachment,
    type WarehouseFormMode,
    type WarehouseLevel,
    type WarehouseRequest,
    type WarehouseSavePayload,
    type WarehouseTreeNode,
} from '../../dto/warehouse.dto';
import { WarehouseService } from '../../services/warehouse.service';

const DECIMAL_12_2_MAX = 9_999_999_999.99;
const GPS_LONGITUDE_MIN = -180;
const GPS_LONGITUDE_MAX = 180;
const GPS_LATITUDE_MIN = -90;
const GPS_LATITUDE_MAX = 90;
// JS Number cannot retain the fractional part near 10^15; this safe integer stays within DECIMAL(18,3).
const DECIMAL_18_3_MAX = 999_999_999_999_999;

function decimalScale(maxScale: number): ValidatorFn {
    return (control: AbstractControl): ValidationErrors | null => {
        const value = control.value;
        if (value === null || value === undefined || value === '') {
            return null;
        }
        const text = String(value).toLowerCase();
        const [coefficient, exponentText] = text.split('e');
        const fractionLength = coefficient.split('.')[1]?.length ?? 0;
        const exponent = exponentText ? Number(exponentText) : 0;
        const actualScale = Math.max(0, fractionLength - exponent);
        return actualScale > maxScale
            ? { decimalScale: { maxScale, actualScale } }
            : null;
    };
}

function usableCapacityNotAboveDesign(control: AbstractControl): ValidationErrors | null {
    const level = control.get('whLevel')?.value as WarehouseLevel | null;
    if (!['BUILDING', 'COMPARTMENT', 'LOT'].includes(level ?? '')) {
        return null;
    }

    const designCapacity = control.get('designCapacity')?.value;
    const usableCapacity = control.get('usableCapacity')?.value;
    if (typeof designCapacity !== 'number' || typeof usableCapacity !== 'number') {
        return null;
    }

    return usableCapacity > designCapacity ? { usableCapacityExceedsDesign: true } : null;
}

/**
 * Kiểu dữ liệu của Reactive Form.
 *
 * Khai báo rõ kiểu giúp TypeScript kiểm tra giá trị form
 * trước khi gửi lên backend.
 */
interface WarehouseFormControls {
    id: FormControl<number | null>;
    code: FormControl<string>;
    name: FormControl<string>;
    parentId: FormControl<number | null>;
    parentName: FormControl<string>;
    parentCode: FormControl<string>;
    whLevel: FormControl<WarehouseLevel>;
    address: FormControl<string>;
    gpsLongitude: FormControl<string | null>;
    gpsLatitude: FormControl<string | null>;
    province: FormControl<string>;
    structureType: FormControl<string>;
    buildArea: FormControl<number | null>;
    designCapacity: FormControl<number | null>;
    usableCapacity: FormControl<number | null>;
    /** Legacy API field retained while existing CAPACITY data is phased out. */
    capacity: FormControl<string>;
    completionYear: FormControl<number | null>;
    techCondition: FormControl<string>;
    usageState: FormControl<string>;
    aisle: FormControl<string>;
    area: FormControl<number | null>;
    lotOccupancy: FormControl<string>;
    preservationCondition: FormControl<string>;
    keeper: FormControl<string>;
    note: FormControl<string>;
    sortOrder: FormControl<number | null>;
    status: FormControl<number>;
}

/**
 * Form xem/thêm/sửa thông tin kho.
 *
 * Component không gọi API. Nó chỉ phát:
 * - saveRequested
 * - cancelRequested
 * - editRequested
 * - deleteRequested
 */
@Component({
    selector: 'cdtnn-warehouse-form',
    standalone: true,
    imports: [
        ReactiveFormsModule,
        TranslatePipe,
        HasPermissionDirective,
        CmmButtonComponent,
        CmmHeadingDirective,
        CmmInputText,
        CmmSelectComponent,
        CmmTextareaDirective,
        CmmTextDirective,
        ValidationDirective,
    ],
    templateUrl: './warehouse-form.component.html',
    styleUrl: './warehouse-form.component.scss',
})
export class WarehouseFormComponent
    implements OnInit, OnChanges {
    readonly permissions = WAREHOUSE_PERMISSION;
    readonly maxLength = WAREHOUSE_MAX_LENGTH;
    readonly currentYear = new Date().getFullYear();
    readonly decimal12_2Max = DECIMAL_12_2_MAX;
    readonly gpsLongitudeMin = GPS_LONGITUDE_MIN;
    readonly gpsLongitudeMax = GPS_LONGITUDE_MAX;
    readonly gpsLatitudeMin = GPS_LATITUDE_MIN;
    readonly gpsLatitudeMax = GPS_LATITUDE_MAX;
    readonly decimal18_3Max = DECIMAL_18_3_MAX;
    private readonly warehouseService = inject(WarehouseService);
    private readonly translate = inject(TranslateService);
    private readonly permissionService = inject(PermissionService);
    private readonly feedback = inject(CrudFeedbackService);
    private readonly dialogService = inject(CommonDialogService);
    private domainLoadErrorShown = false;
    /** Chế độ hiện tại của form. */
    @Input()
    mode: WarehouseFormMode = 'view';

    /** Thông tin chi tiết khi xem hoặc sửa. */
    @Input()
    warehouse: Warehouse | null = null;

    /**
     * Node đang chọn.
     *
     * Khi thêm mới, node này được dùng làm node cha.
     */
    @Input()
    parentNode: WarehouseTreeNode | null = null;

    /** Đang gọi API lưu dữ liệu. */
    @Input()
    saving = false;

    /** Phát payload khi người dùng bấm Lưu. */
    @Output()
    readonly saveRequested =
        new EventEmitter<WarehouseSavePayload>();

    /** Phát khi người dùng bấm Hủy. */
    @Output()
    readonly cancelRequested = new EventEmitter<void>();

    /** Phát khi người dùng bấm Sửa. */
    @Output()
    readonly editRequested = new EventEmitter<void>();

    /** Phát khi người dùng bấm Xóa. */
    @Output()
    readonly deleteRequested = new EventEmitter<void>();

    readonly levelLabelKeys = WAREHOUSE_LEVEL_LABEL_KEY;
    readonly activeStatus = WAREHOUSE_STATUS.active;

    /** Danh sách lựa chọn tải động hoàn toàn từ AP_DOMAIN. */
    structureTypeOptions: WarehouseDomainOption[] = [];
    techConditionOptions: WarehouseDomainOption[] = [];
    lotOccupancyOptions: WarehouseDomainOption[] = [];
    provinceOptions: string[] = [];

    get provinceSelectOptions(): Array<{ label: string; value: string }> {
        return this.provinceOptions.map((p) => ({ label: p, value: p }));
    }

    selectedFiles: File[] = [];
    /**
     * Danh sách file lấy bất đồng bộ từ backend.
     */
    readonly attachments = signal<WarehouseAttachment[]>([]);
    attachmentError = '';

    ngOnInit(): void {
        this.loadApDomainOptions();
    }

    /**
     * Tải các danh mục dùng chung từ nguồn AP_DOMAIN và tự động đồng bộ lại form khi hoàn tất.
     */
    private loadApDomainOptions(): void {
        // 1. Loại kiến trúc / kết cấu kho
        this.warehouseService.getApDomainsByType('WAREHOUSE_STRUCTURE_TYPE').subscribe({
            next: (items) => {
                if (items && items.length > 0) {
                    this.structureTypeOptions = items.map((i) => ({
                        code: i.code || '',
                        value: i.name || i.code || '',
                        label: i.name || i.code || '',
                    }));
                    this.syncFormWithLoadedOptions('structureType');
                }
            },
            error: () => this.notifyDomainLoadError(),
        });

        // 2. Tình trạng kỹ thuật
        this.warehouseService.getApDomainsByType('WAREHOUSE_TECH_CONDITION').subscribe({
            next: (items) => {
                if (items && items.length > 0) {
                    this.techConditionOptions = items.map((i) => ({
                        code: i.code || '',
                        value: i.name || i.code || '',
                        label: i.name || i.code || '',
                    }));
                    this.syncFormWithLoadedOptions('techCondition');
                }
            },
            error: () => this.notifyDomainLoadError(),
        });

        // 3. Trạng thái ngăn / lô
        this.warehouseService.getApDomainsByType('WAREHOUSE_OCCUPANCY').subscribe({
            next: (items) => {
                if (items && items.length > 0) {
                    this.lotOccupancyOptions = items.map((i) => ({
                        code: i.code || '',
                        value: i.name || i.code || '',
                        label: i.name || i.code || '',
                    }));
                    this.syncFormWithLoadedOptions('lotOccupancy');
                }
            },
            error: () => this.notifyDomainLoadError(),
        });

        // 4. Danh mục Tỉnh / Thành phố: ưu tiên VN_PROVINCE theo seed, fallback sang PROVINCE
        this.warehouseService.getApDomainsByType('VN_PROVINCE').subscribe({
            next: (items) => {
                if (items && items.length > 0) {
                    this.provinceOptions = items.map((i) => i.name || i.value || i.code);
                    this.syncFormWithLoadedOptions('province');
                } else {
                    this.loadFallbackProvinceOptions();
                }
            },
            error: () => {
                this.loadFallbackProvinceOptions();
            },
        });
    }

    private loadFallbackProvinceOptions(): void {
        this.warehouseService.getApDomainsByType('PROVINCE').subscribe({
            next: (items) => {
                if (items && items.length > 0) {
                    this.provinceOptions = items.map((i) => i.name || i.value || i.code);
                    this.syncFormWithLoadedOptions('province');
                }
            },
            error: () => this.notifyDomainLoadError(),
        });
    }

    private notifyDomainLoadError(): void {
        if (this.domainLoadErrorShown) {
            return;
        }
        this.domainLoadErrorShown = true;
        this.feedback.showLocalError('common.loadFailed');
    }

    /**
     * Reactive Form chứa toàn bộ field của sáu cấp.
     *
     * Template sẽ chỉ hiển thị nhóm field phù hợp
     * với whLevel hiện tại.
     */
    readonly form = new FormGroup<WarehouseFormControls>({
        id: new FormControl<number | null>(null),

        code: new FormControl('', {
            nonNullable: true,
            validators: [
                Validators.required,
                Validators.maxLength(WAREHOUSE_MAX_LENGTH.code),
                Validators.pattern(/^[A-Z0-9_-]+$/),
            ],
        }),

        name: new FormControl('', {
            nonNullable: true,
            validators: [
                Validators.required,
                Validators.maxLength(WAREHOUSE_MAX_LENGTH.name),
            ],
        }),

        parentId: new FormControl<number | null>(null),
        parentName: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.name)],
        }),
        parentCode: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.code)],
        }),

        whLevel: new FormControl<WarehouseLevel>('DEPT', {
            nonNullable: true,
            validators: [Validators.required],
        }),

        address: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.address)],
        }),
        gpsLongitude: new FormControl<string | null>(null, {
            validators: [
                Validators.pattern(/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/),
                Validators.min(GPS_LONGITUDE_MIN),
                Validators.max(GPS_LONGITUDE_MAX),
                decimalScale(6),
            ],
        }),
        gpsLatitude: new FormControl<string | null>(null, {
            validators: [
                Validators.pattern(/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/),
                Validators.min(GPS_LATITUDE_MIN),
                Validators.max(GPS_LATITUDE_MAX),
                decimalScale(6),
            ],
        }),
        province: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.province)],
        }),
        structureType: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.structureType)],
        }),
        buildArea: new FormControl<number | null>(null, {
            validators: [Validators.max(DECIMAL_12_2_MAX), decimalScale(2)],
        }),
        designCapacity: new FormControl<number | null>(null, {
            validators: [Validators.max(DECIMAL_18_3_MAX), decimalScale(3)],
        }),
        usableCapacity: new FormControl<number | null>(null, {
            validators: [Validators.min(0), Validators.max(DECIMAL_18_3_MAX), decimalScale(3)],
        }),
        capacity: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.capacity)],
        }),
        completionYear: new FormControl<number | null>(null, {
            validators: [Validators.min(1900), Validators.max(this.currentYear)],
        }),
        techCondition: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.techCondition)],
        }),
        usageState: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.usageState)],
        }),
        aisle: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.aisle)],
        }),
        area: new FormControl<number | null>(null, {
            validators: [Validators.max(DECIMAL_12_2_MAX), decimalScale(2)],
        }),
        lotOccupancy: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.lotOccupancy)],
        }),
        preservationCondition: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.preservationCondition)],
        }),
        keeper: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.keeper)],
        }),
        note: new FormControl('', {
            nonNullable: true,
            validators: [Validators.maxLength(WAREHOUSE_MAX_LENGTH.note)],
        }),
        sortOrder: new FormControl<number | null>(null),

        status: new FormControl(WAREHOUSE_STATUS.active, {
            nonNullable: true,
            validators: [Validators.required],
        }),
    }, { validators: [usableCapacityNotAboveDesign] });

    /**
     * Cấp hiện tại của form.
     */
    get currentLevel(): WarehouseLevel {
        return this.form.controls.whLevel.getRawValue();
    }

    /**
     * Cho biết form đang chỉ đọc.
     */
    get isViewMode(): boolean {
        return this.mode === 'view';
    }

    /** Bản ghi xóa mềm chỉ được xem, không cho sửa hoặc xóa lại. */
    get isInactive(): boolean {
        return this.warehouse?.status === WAREHOUSE_STATUS.inactive;
    }

    get title(): string {
        // currentLevel được suy ra từ node cha nên tiêu đề tự đổi theo từng form:
        // Thêm mới Chi cục, Thêm mới Điểm kho, Thêm mới Nhà kho, Ngăn hoặc Lô.
        if (this.mode === 'create') {
            return this.translate.instant('warehouse.form.createTitle', { level: this.levelLabel });
        }
        if (this.mode === 'edit') {
            return this.translate.instant('warehouse.form.editTitle', { level: this.levelLabel });
        }
        return this.translate.instant('warehouse.form.viewTitle', { level: this.levelLabel });
    }

    get levelLabel(): string {
        return this.translate.instant(this.levelLabelKeys[this.currentLevel]);
    }

    /** Nhãn cấp cha đúng theo phân cấp nghiệp vụ, không phụ thuộc node đang chọn. */
    get parentLevelLabel(): string {
        const parentLevel = WAREHOUSE_PARENT_LEVEL[this.currentLevel];
        return parentLevel ? this.translate.instant(this.levelLabelKeys[parentLevel]) : '';
    }

    get parentDisplayValue(): string {
        const parentName = this.form.controls.parentName.value;
        const parentCode = this.form.controls.parentCode.value;
        if (!parentName) {
            return parentCode;
        }
        return parentCode ? `${parentName} [${parentCode}]` : parentName;
    }

    /** Một số cấp dùng nhãn nghiệp vụ cụ thể hơn chữ "Tên" chung. */
    get nameFieldLabel(): string {
        switch (this.currentLevel) {
            case 'BUILDING': return this.translate.instant('warehouse.field.buildingName');
            case 'COMPARTMENT': return this.translate.instant('warehouse.field.compartmentName');
            case 'LOT': return this.translate.instant('warehouse.field.lotName');
            default: return this.translate.instant('warehouse.field.nameByLevel', { level: this.levelLabel });
        }
    }

    get codeFieldLabel(): string {
        return this.translate.instant('warehouse.field.codeByLevel', { level: this.levelLabel });
    }

    /**
     * Khi mode, warehouse hoặc parentNode thay đổi,
     * dựng lại dữ liệu và trạng thái form.
     */
    ngOnChanges(changes: SimpleChanges): void {
        if (
            changes['mode'] ||
            changes['warehouse'] ||
            changes['parentNode']
        ) {
            this.initializeForm();
        }

        if (changes['saving']) {
            this.updateDisabledState();
        }
    }

    maxLengthMessages(field: string, max: number): Record<string, string> {
        return {
            maxlength: this.translate.instant('warehouse.validation.maxLength', { field, max }),
        };
    }

    decimalMessages(field: string, integerDigits: number, decimalDigits: number): Record<string, string> {
        const message = this.translate.instant('warehouse.validation.decimalPrecision', {
            field,
            integerDigits,
            decimalDigits,
        });
        return { max: message, min: message, decimalScale: message };
    }

    coordinateMessages(field: string, min: number, max: number): Record<string, string> {
        const rangeMessage = this.translate.instant('warehouse.validation.coordinateRange', {
            field,
            min,
            max,
        });
        const precisionMessage = this.translate.instant('warehouse.validation.decimalPrecision', {
            field,
            integerDigits: 3,
            decimalDigits: 6,
        });
        return {
            min: rangeMessage,
            max: rangeMessage,
            pattern: this.translate.instant('warehouse.validation.invalidNumberFormat'),
            decimalScale: precisionMessage,
        };
    }

    private coordinateValue(value: string | null): number | null {
        const normalized = value?.trim();
        return normalized ? Number(normalized) : null;
    }

    completionYearMessages(): Record<string, string> {
        const message = this.translate.instant('warehouse.validation.completionYearRange', {
            min: 1900,
            max: this.currentYear,
        });
        return { min: message, max: message };
    }

    /** Chuyển giá trị mã sang chữ hoa khi nhập/dán, giữ con trỏ và chờ bộ gõ hoàn tất ký tự. */
    normalizeCodeInput(event: Event): void {
        if ((event as InputEvent).isComposing) {
            return;
        }
        const input = event.target as HTMLInputElement;
        const normalized = input.value.toUpperCase();
        if (input.value === normalized) {
            return;
        }
        const { selectionStart, selectionEnd, selectionDirection } = input;
        this.form.controls.code.setValue(normalized);
        input.value = normalized;
        if (selectionStart !== null && selectionEnd !== null) {
            input.setSelectionRange(selectionStart, selectionEnd, selectionDirection ?? undefined);
        }
    }

    /**
     * Xử lý submit form.
     */
    handleSubmit(): void {
        this.trimTextControlsForSubmit();

        // Không phát sự kiện nếu form sai; markAllAsTouched để hiện lỗi bắt buộc.
        if (this.form.invalid) {
            this.form.markAllAsTouched();
            return;
        }

        const raw = this.form.getRawValue();
        const usesLotOccupancy =
            this.currentLevel === 'COMPARTMENT' || this.currentLevel === 'LOT';
        const usesCapacity = ['BUILDING', 'COMPARTMENT', 'LOT'].includes(this.currentLevel);

        // getRawValue vẫn lấy được các control bị disable như id, cấp và mã khi sửa.
        const request: WarehouseRequest = {
            id: raw.id ?? undefined,
            code: raw.code.trim().replace(/\s+/g, ' ').toUpperCase(),
            name: raw.name.trim(),
            parentId: raw.parentId,
            whLevel: raw.whLevel,
            address: this.emptyToNull(raw.address),
            gpsLongitude: this.currentLevel === 'BUILDING'
                ? this.coordinateValue(raw.gpsLongitude)
                : null,
            gpsLatitude: this.currentLevel === 'BUILDING'
                ? this.coordinateValue(raw.gpsLatitude)
                : null,
            province: this.emptyToNull(raw.province),
            structureType: this.emptyToNull(raw.structureType),
            buildArea: raw.buildArea,
            designCapacity: usesCapacity ? raw.designCapacity : null,
            usableCapacity: usesCapacity ? raw.usableCapacity : null,
            capacity: this.emptyToNull(raw.capacity),
            completionYear: raw.completionYear,
            techCondition: this.emptyToNull(raw.techCondition),
            usageState: this.currentLevel === 'SITE'
                ? this.emptyToNull(raw.usageState)
                : null,
            aisle: this.currentLevel === 'COMPARTMENT'
                ? this.emptyToNull(raw.aisle)
                : null,
            area: raw.area,
            lotOccupancy: usesLotOccupancy
                ? this.emptyToNull(raw.lotOccupancy)
                : null,
            preservationCondition: this.emptyToNull(
                raw.preservationCondition,
            ),
            keeper: this.emptyToNull(raw.keeper),
            note: this.emptyToNull(raw.note),
            sortOrder: raw.sortOrder,
            status: raw.status,
        };

        this.saveRequested.emit({ request, files: [...this.selectedFiles] });
    }

    private trimTextControlsForSubmit(): void {
        const controls = this.form.controls;
        controls.code.setValue(
            controls.code.value.trim().replace(/\s+/g, ' ').toUpperCase(),
            { emitEvent: false },
        );
        [
            controls.name,
            controls.address,
            controls.province,
            controls.structureType,
            controls.capacity,
            controls.techCondition,
            controls.usageState,
            controls.aisle,
            controls.lotOccupancy,
            controls.preservationCondition,
            controls.keeper,
            controls.note,
        ].forEach((control) => {
            control.setValue(control.value.trim(), { emitEvent: false });
        });
        this.form.updateValueAndValidity({ emitEvent: false });
    }

    /** Kiểm tra xem form hoặc danh sách file đính kèm mới có thay đổi chưa lưu hay không. */
    private isDirty(): boolean {
        return this.form.dirty || this.selectedFiles.length > 0;
    }

    handleCancel(): void {
        if (this.isViewMode || !this.isDirty()) {
            this.cancelRequested.emit();
            return;
        }

        this.dialogService
            .openDialog(DialogConfirmComponent, {
                title: this.translate.instant('warehouse.message.exitConfirmTitle'),
                description: this.translate.instant('warehouse.message.exitConfirmDesc'),
                iconType: DIALOG_ICON_ENUM.WARNING,
                btnCancelLabel: 'common.cancel',
                btnConfirmLabel: 'common.confirm',
                submitHandler: (ref: DynamicDialogRef) => {
                    ref.close(true);
                    this.cancelRequested.emit();
                },
                closeHandler: (ref: DynamicDialogRef) => ref.close(false),
            })
            .subscribe();
    }

    handleEdit(): void {
        this.editRequested.emit();
    }

    handleDelete(): void {
        this.deleteRequested.emit();
    }

    handleFiles(event: Event): void {
        if (!this.permissionService.hasPermission(this.permissions.ATTACHMENT_UPLOAD)) {
            return;
        }

        // FileList của input được đổi thành mảng để template có thể dùng @for.
        // Chưa gửi file vào WarehouseRequest vì backend chưa có endpoint upload.
        const input = event.target as HTMLInputElement;
        this.selectedFiles = Array.from(input.files ?? []);
        input.value = '';
    }

    removeFile(index: number): void {
        this.selectedFiles = this.selectedFiles.filter((_, current) => current !== index);
    }

    formatFileSize(size: number): string {
        return size < 1024 * 1024
            ? `${Math.ceil(size / 1024)} KB`
            : `${(size / 1024 / 1024).toFixed(1)} MB`;
    }

    downloadAttachment(file: WarehouseAttachment): void {
        if (!this.permissionService.hasPermission(this.permissions.ATTACHMENT_DOWNLOAD)) {
            return;
        }

        this.warehouseService.downloadAttachment(file.id).subscribe({
            next: (response) => {
                if (!response.body) {
                    return;
                }
                const url = URL.createObjectURL(response.body);
                const link = document.createElement('a');
                link.href = url;
                link.download = file.fileName;
                link.click();
                URL.revokeObjectURL(url);
            },
            error: () => {
                this.attachmentError = this.translate.instant('warehouse.attachment.downloadFailed');
            },
        });
    }

    /** Xác nhận xóa file dùng chung qua CrudFeedbackService. */
    deleteAttachment(file: WarehouseAttachment): void {
        if (!this.permissionService.hasPermission(this.permissions.ATTACHMENT_DELETE)) {
            return;
        }

        this.attachmentError = '';
        this.feedback.confirm({
            titleKey: 'warehouse.attachment.deleteTitle',
            descriptionKey: this.translate.instant('warehouse.attachment.deleteConfirm', { fileName: file.fileName }),
            iconType: DIALOG_ICON_ENUM.DELETE,
            btnCancelLabel: 'warehouse.action.back',
            btnConfirmLabel: 'warehouse.action.confirm',
            onConfirm: () => {
                this.warehouseService.deleteAttachment(file.id).subscribe({
                    next: () => {
                        this.attachments.update((files) =>
                            files.filter((item) => item.id !== file.id));
                    },
                    error: () => {
                        this.attachmentError = this.translate.instant('warehouse.attachment.deleteFailed');
                    },
                });
            },
        });
    }

    /**
     * Khởi tạo form theo mode hiện tại.
     */
    private initializeForm(): void {
        this.selectedFiles = [];
        this.attachments.set([]);
        this.attachmentError = '';
        if (this.mode === 'create') {
            this.initializeCreateForm();
        } else if (this.warehouse) {
            this.initializeExistingForm(this.warehouse);
        } else {
            this.form.reset();
        }

        // Mỗi cấp có các trường bắt buộc khác nhau nên validator cũng phải đổi theo cấp.
        this.applyLevelValidators();
        this.updateDisabledState();
        if (this.warehouse?.id) {
            this.loadAttachments(this.warehouse.id);
        }
    }

    /**
     * Dựng form thêm mới.
     */
    private initializeCreateForm(): void {
        const parent = this.parentNode;

        /**
         * Không chọn cha thì thêm node gốc DEPT.
         */
        const childLevel: WarehouseLevel =
            parent
                ? WAREHOUSE_CHILD_LEVEL[parent.whLevel] ?? 'DEPT'
                : 'DEPT';

        this.form.reset({
            id: null,
            code: '',
            name: '',
            parentId: parent?.id ?? null,
            parentName: parent?.name ?? '',
            parentCode: parent?.code ?? '',
            whLevel: childLevel,
            address: '',
            gpsLongitude: null,
            gpsLatitude: null,
            province: '',
            // Các select có giá trị mặc định đúng như bản thiết kế khi tạo mới.
            structureType: childLevel === 'BUILDING'
                ? (this.structureTypeOptions[0]?.value ?? '')
                : '',
            buildArea: null,
            designCapacity: null,
            usableCapacity: null,
            capacity: '',
            completionYear: null,
            techCondition: childLevel === 'BUILDING'
                ? (this.techConditionOptions[0]?.value ?? '')
                : '',
            usageState: '',
            aisle: '',
            area: null,
            lotOccupancy: childLevel === 'COMPARTMENT' || childLevel === 'LOT'
                ? (this.lotOccupancyOptions[0]?.value ?? '')
                : '',
            preservationCondition: '',
            keeper: '',
            note: '',
            sortOrder: null,
            status: WAREHOUSE_STATUS.active,
        });
    }

    /**
     * Dựng form xem hoặc sửa bản ghi đã tồn tại.
     */
    private initializeExistingForm(
        warehouse: Warehouse,
    ): void {
        this.form.reset({
            id: warehouse.id,
            code: warehouse.code,
            name: warehouse.name,
            parentId: warehouse.parentId,
            parentName: warehouse.parentName ?? '',
            parentCode: warehouse.parentCode ?? '',
            whLevel: warehouse.whLevel,
            address: warehouse.address ?? '',
            gpsLongitude: warehouse.gpsLongitude == null ? null : String(warehouse.gpsLongitude),
            gpsLatitude: warehouse.gpsLatitude == null ? null : String(warehouse.gpsLatitude),
            province: this.findMatchingProvince(this.provinceOptions, warehouse.province),
            structureType: this.findMatchingOptionValue(this.structureTypeOptions, warehouse.structureType),
            buildArea: warehouse.buildArea ?? null,
            designCapacity: warehouse.designCapacity ?? null,
            usableCapacity: warehouse.usableCapacity ?? null,
            capacity: warehouse.capacity ?? '',
            completionYear: warehouse.completionYear ?? null,
            techCondition: this.findMatchingOptionValue(this.techConditionOptions, warehouse.techCondition),
            usageState: warehouse.usageState ?? '',
            aisle: warehouse.aisle ?? '',
            area: warehouse.area ?? null,
            lotOccupancy: this.findMatchingOptionValue(this.lotOccupancyOptions, warehouse.lotOccupancy),
            preservationCondition:
                warehouse.preservationCondition ?? '',
            keeper: warehouse.keeper ?? '',
            note: warehouse.note ?? '',
            sortOrder: warehouse.sortOrder ?? null,
            status: warehouse.status,
        });
    }

    /**
     * Khóa/mở form theo mode.
     */
    private updateDisabledState(): void {
        // Chế độ xem hoặc đang gửi request: khóa toàn bộ form để tránh sửa ngoài ý muốn.
        if (this.mode === 'view' || this.saving) {
            this.form.disable({ emitEvent: false });
            return;
        }

        this.form.enable({ emitEvent: false });

        /**
         * Các field hệ thống không cho người dùng tự sửa.
         */
        this.form.controls.parentId.disable({
            emitEvent: false,
        });
        this.form.controls.parentName.disable({
            emitEvent: false,
        });
        this.form.controls.parentCode.disable({
            emitEvent: false,
        });
        this.form.controls.whLevel.disable({
            emitEvent: false,
        });

        /**
         * Theo tài liệu, mã chỉ nhập khi thêm mới;
         * cập nhật thì mã bị khóa.
         */
        if (this.mode === 'edit') {
            this.form.controls.code.disable({
                emitEvent: false,
            });
        }
    }

    /**
     * Gắn validation đúng tài liệu nghiệp vụ:
     * Nhà kho, Ngăn và Lô không dùng chung một bộ trường bắt buộc.
     */
    private applyLevelValidators(): void {
        const conditionalControls = [
            this.form.controls.structureType,
            this.form.controls.buildArea,
            this.form.controls.designCapacity,
            this.form.controls.usableCapacity,
            this.form.controls.capacity,
            this.form.controls.techCondition,
            this.form.controls.area,
            this.form.controls.usageState,
            this.form.controls.lotOccupancy,
        ];
        conditionalControls.forEach((control) => {
            control.clearValidators();
        });

        this.form.controls.structureType.setValidators(
            Validators.maxLength(WAREHOUSE_MAX_LENGTH.structureType),
        );
        this.form.controls.buildArea.setValidators([
            Validators.max(DECIMAL_12_2_MAX),
            decimalScale(2),
        ]);
        this.form.controls.designCapacity.setValidators([
            Validators.max(DECIMAL_18_3_MAX),
            decimalScale(3),
        ]);
        this.form.controls.usableCapacity.setValidators([
            Validators.min(0),
            Validators.max(DECIMAL_18_3_MAX),
            decimalScale(3),
        ]);
        this.form.controls.capacity.setValidators(
            Validators.maxLength(WAREHOUSE_MAX_LENGTH.capacity),
        );
        this.form.controls.techCondition.setValidators(
            Validators.maxLength(WAREHOUSE_MAX_LENGTH.techCondition),
        );
        this.form.controls.area.setValidators([
            Validators.max(DECIMAL_12_2_MAX),
            decimalScale(2),
        ]);
        this.form.controls.usageState.setValidators(
            Validators.maxLength(WAREHOUSE_MAX_LENGTH.usageState),
        );
        this.form.controls.lotOccupancy.setValidators(
            Validators.maxLength(WAREHOUSE_MAX_LENGTH.lotOccupancy),
        );

        if (this.currentLevel === 'BUILDING') {
            this.form.controls.structureType.addValidators(Validators.required);
            this.form.controls.buildArea.addValidators([Validators.required, Validators.min(0.01)]);
            this.form.controls.designCapacity.addValidators([Validators.required, Validators.min(0.001)]);
            this.form.controls.techCondition.addValidators(Validators.required);
        } else if (this.currentLevel === 'COMPARTMENT') {
            this.form.controls.area.addValidators([Validators.required, Validators.min(0.01)]);
            this.form.controls.designCapacity.addValidators([Validators.required, Validators.min(0.001)]);
            this.form.controls.lotOccupancy.addValidators(Validators.required);
        } else if (this.currentLevel === 'LOT') {
            this.form.controls.designCapacity.addValidators([Validators.required, Validators.min(0.001)]);
            this.form.controls.lotOccupancy.addValidators(Validators.required);
        }

        conditionalControls.forEach((control) => {
            control.updateValueAndValidity({ emitEvent: false });
        });
    }

    private emptyToNull(value: string): string | null {
        const trimmed = value.trim();
        return trimmed || null;
    }

    private loadAttachments(warehouseId: number): void {
        this.warehouseService.getAttachments(warehouseId).subscribe({
            next: (files) => {
                if (this.warehouse?.id === warehouseId) {
                    this.attachments.set(files);
                }
            },
            error: () => {
                if (this.warehouse?.id === warehouseId) {
                    this.attachmentError = this.translate.instant('warehouse.attachment.listFailed');
                }
            },
        });
    }

    /**
     * So khớp thông minh giá trị từ database/backend với danh sách options tải từ AP_DOMAIN.
     */
    private findMatchingOptionValue(
        options: WarehouseDomainOption[],
        value?: string | null,
    ): string {
        if (!value) {
            return '';
        }
        const trimmed = value.trim();
        const lower = trimmed.toLowerCase();

        const match = options.find(
            (opt) => opt.value === trimmed || opt.code === trimmed || opt.value.toLowerCase() === lower,
        );
        if (match) {
            return match.value;
        }

        return trimmed;
    }

    private findMatchingProvince(options: string[], value?: string | null): string {
        if (!value) {
            return '';
        }
        const trimmed = value.trim();
        const lower = trimmed.toLowerCase();
        const found = options.find((opt) => opt.toLowerCase() === lower);
        return found || trimmed;
    }

    private syncControlValue(
        control: FormControl<string>,
        options: WarehouseDomainOption[],
        val?: string | null,
    ): void {
        if (!val) {
            return;
        }
        const matched = this.findMatchingOptionValue(options, val);
        if (matched) {
            // The warehouse detail and AP_DOMAIN options load independently. Re-write the
            // same value when options arrive so the select's CVA can resolve its label.
            control.setValue(matched, { emitEvent: false });
        }
    }

    private syncProvinceValue(val?: string | null): void {
        if (!val) {
            return;
        }
        const matched = this.findMatchingProvince(this.provinceOptions, val);
        if (matched) {
            // Refresh the select after its asynchronously loaded options become available,
            // even when the stored province string itself did not change.
            this.form.controls.province.setValue(matched, { emitEvent: false });
        }
    }

    /**
     * Tự động đồng bộ lại giá trị các trường dropdown khi API AP_DOMAIN phản hồi.
     */
    private syncFormWithLoadedOptions(field?: 'structureType' | 'techCondition' | 'lotOccupancy' | 'province'): void {
        if (!this.warehouse) {
            this.syncCreateDefault(field);
            return;
        }
        const w = this.warehouse;
        const c = this.form.controls;

        if (!field || field === 'structureType') {
            this.syncControlValue(c.structureType, this.structureTypeOptions, w.structureType || c.structureType.value);
        }
        if (!field || field === 'techCondition') {
            this.syncControlValue(c.techCondition, this.techConditionOptions, w.techCondition || c.techCondition.value);
        }
        if (!field || field === 'lotOccupancy') {
            this.syncControlValue(c.lotOccupancy, this.lotOccupancyOptions, w.lotOccupancy || c.lotOccupancy.value);
        }
        if (!field || field === 'province') {
            this.syncProvinceValue(w.province || c.province.value);
        }
    }

    /** Chọn giá trị đầu tiên do AP_DOMAIN trả về cho form tạo mới. */
    private syncCreateDefault(
        field?: 'structureType' | 'techCondition' | 'lotOccupancy' | 'province',
    ): void {
        if (this.mode !== 'create') {
            return;
        }

        const controls = this.form.controls;
        if (field === 'structureType' && this.currentLevel === 'BUILDING' && !controls.structureType.value) {
            controls.structureType.setValue(this.structureTypeOptions[0]?.value ?? '');
        } else if (field === 'techCondition' && this.currentLevel === 'BUILDING' && !controls.techCondition.value) {
            controls.techCondition.setValue(this.techConditionOptions[0]?.value ?? '');
        } else if (field === 'lotOccupancy'
            && ['COMPARTMENT', 'LOT'].includes(this.currentLevel)
            && !controls.lotOccupancy.value) {
            controls.lotOccupancy.setValue(this.lotOccupancyOptions[0]?.value ?? '');
        }
    }
}
