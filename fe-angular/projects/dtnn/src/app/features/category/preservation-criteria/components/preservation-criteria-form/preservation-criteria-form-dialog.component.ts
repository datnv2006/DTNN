import { HttpErrorResponse } from '@angular/common/http';
import { CommonModule } from '@angular/common';
import {
    AfterViewInit,
    ChangeDetectionStrategy,
    ChangeDetectorRef,
    Component,
    computed,
    ElementRef,
    inject,
    OnInit,
    signal,
    TemplateRef,
    ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { catchError, distinctUntilChanged, forkJoin, of, switchMap } from 'rxjs';
import {
    CmmAutoFocusDirective,
    CmmButtonComponent,
    CmmCheckboxComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CmmTextareaDirective,
    CommonDialogService,
    type ColumnDefinition,
    DIALOG_ICON_ENUM,
    DialogConfirmComponent,
    ToastService,
    ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { FilterService } from 'primeng/api';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { setupVietnameseFilter, stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import {
    isValuelistType,
    PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS,
    PRESERVATION_CRITERIA_DOMAIN_TYPE,
    PRESERVATION_CRITERIA_MAX_LENGTH,
    PRESERVATION_CRITERIA_STATUS,
} from '../../constants/preservation-criteria.const';
import {
    PreservationCriteriaDialogMode,
    PreservationCriteriaFormDialogData,
    PreservationCriteriaRequest,
    PreservationCriteriaValue,
} from '../../dto/preservation-criteria.dto';
import { PreservationCriteriaService } from '../../services/preservation-criteria.service';
import { notBlank } from '../../utils/not-blank';
import { maxUtf8Bytes, utf8ByteLength } from '../../utils/utf8-byte-length';

interface PreservationCriteriaSelectOption {
    label: string;
    value: string;
    search: string;
}

const toSelectOption = (name: string): PreservationCriteriaSelectOption => {
    const trimmed = name?.trim() ?? '';
    return {
        label: trimmed,
        value: trimmed,
        search: `${trimmed} ${stripVietnameseAccents(trimmed)}`,
    };
};

const DIALOG_TITLE_KEYS = {
    add: 'preservationCriteria.form.addTitle',
    edit: 'preservationCriteria.form.editTitle',
} as const;

@Component({
    selector: 'dtnn-preservation-criteria-form-dialog',
    standalone: true,
    imports: [
        CommonModule,
        ReactiveFormsModule,
        TranslatePipe,
        CmmAutoFocusDirective,
        CmmHeadingDirective,
        CmmInputText,
        CmmSelectComponent,
        CmmButtonComponent,
        CmmCheckboxComponent,
        CmmTextDirective,
        CmmTextareaDirective,
        ValidationDirective,
        CDTNNTableModule,
    ],
    templateUrl: './preservation-criteria-form-dialog.component.html',
    styleUrl: './preservation-criteria-form-dialog.component.scss',
    changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationCriteriaFormDialogComponent implements OnInit, AfterViewInit {
    private readonly fb = inject(FormBuilder);
    private readonly el = inject(ElementRef);
    private readonly service = inject(PreservationCriteriaService);
    private readonly translate = inject(TranslateService);
    private readonly dialogConfig = inject(DynamicDialogConfig);
    private readonly dialogRef = inject(DynamicDialogRef);
    private readonly toastService = inject(ToastService);
    private readonly dialogService = inject(CommonDialogService);
    private readonly cdr = inject(ChangeDetectorRef);
    private readonly filterService = inject(FilterService);

    private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);

    private readonly dialogData = this.dialogConfig.data as PreservationCriteriaFormDialogData | undefined;
    private readonly initialMode: PreservationCriteriaDialogMode = this.dialogData?.mode ?? 'add';

    readonly mode = signal<PreservationCriteriaDialogMode>(this.initialMode);
    readonly editData = this.dialogData?.editData;
    readonly isEdit = computed(() => this.mode() === 'edit');

    readonly maxLength = PRESERVATION_CRITERIA_MAX_LENGTH;
    /** Giới hạn tính theo BYTE (cột DB), nên thông báo nói rõ byte để người dùng hiểu vì sao chữ có dấu "ngắn" vẫn vượt. */
    maxBytesMessages(field: string, max: number): Record<string, string> {
        return {
            required: `Vui lòng nhập: ${field}`,
            maxbytes: `${field} không được quá ${max} byte (chữ có dấu chiếm 2–3 byte mỗi ký tự)`,
        };
    }
    /** Ô chọn bắt buộc bỏ trống ⇒ "Vui lòng nhập: <tên trường>" (chi_tieu_so_bq.md). */
    requiredMessages(field: string): Record<string, string> {
        return { required: `Vui lòng nhập: ${field}` };
    }
    readonly submitting = signal(false);
    readonly dataTypeOptions = PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS;

    readonly loaiHangOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly loadingLoaiHang = signal(true);
    readonly tenHangOptions = signal<PreservationCriteriaSelectOption[]>([]);
    /** Loại chỉ tiêu (INDICATOR_TYPE) / Loại kiểm tra (STORAGE_CHECK) — danh mục dùng chung, chỉ bản ghi Hiệu lực. */
    readonly loaiChiTieuOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly loaiKiemTraOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly donViDoOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly loadingDomains = signal(true);
    readonly loadingTenHang = signal(true);

    readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);
    readonly isActive = computed(() => this.form.get('trangThaiHl')?.value === PRESERVATION_CRITERIA_STATUS.ACTIVE);

    readonly isValuelist = signal(false);
    readonly valuelistRows = signal<PreservationCriteriaValue[]>([]);
    readonly isValuelistDirty = signal(false);

    @ViewChild('valueActionCol', { static: true })
    valueActionCol!: TemplateRef<unknown>;
    @ViewChild('valueCodeCol', { static: true })
    valueCodeCol!: TemplateRef<unknown>;
    @ViewChild('valueLabelCol', { static: true })
    valueLabelCol!: TemplateRef<unknown>;

    /**
     * Cột bảng Giá trị (cdtnn-table của core); STT do core tự đánh (isShowOrder).
     * `noEllipsis: true`: mặc định core bọc ô bằng `.cdtnn-cell--ellipsis` (width 0, overflow hidden) — ô nhập bị cắt mất nửa;
     * bù lại khai bề rộng cột Mã, cột Giá trị lấy phần còn lại.
     */
    readonly valueColumns = computed<ColumnDefinition[][]>(() => [
        [
            {
                header: 'common.action',
                field: '',
                width: '150px',
                customTemplate: this.valueActionCol,
                showTooltip: false,
                noEllipsis: true,
                index: 1,
            },
            {
                header: 'preservationCriteria.valuelist.code',
                field: 'maGiaTri',
                width: '240px',
                customTemplate: this.valueCodeCol,
                showTooltip: false,
                noEllipsis: true,
                index: 2,
            },
            {
                header: 'preservationCriteria.valuelist.label',
                field: 'giaTri',
                customTemplate: this.valueLabelCol,
                showTooltip: false,
                noEllipsis: true,
                index: 3,
            },
        ],
    ]);
    readonly valueTableProps = computed(() => ({
        isShowOrder: true,
        colOrderName: 'common.order',
        paginator: false,
        columnToggle: false,
        emptyMessage: 'Bấm "Thêm giá trị" để thêm dòng',
    }));

    readonly form = this.fb.group({
        maChiTieu: [{ value: '', disabled: this.initialMode !== 'add' }, [Validators.required, notBlank, maxUtf8Bytes(this.maxLength.maChiTieu)]],
        tenChiTieu: ['', [Validators.required, notBlank, maxUtf8Bytes(this.maxLength.tenChiTieu)]],
        // Loại hàng / Tên hàng bắt buộc (chi_tieu_so_bq.md) — không còn chỉ tiêu "áp cho mọi hàng"
        loaiHang: [null as string | null, Validators.required],
        tenHang: [null as string | null, Validators.required],
        loaiChiTieu: [null as string | null],
        loaiKiemTra: [null as string | null, Validators.required],
        // QCVN/TCVN: tự điền theo Tên hàng, không cho nhập — backend gán lại khi lưu
        qcvnTcvn: [{ value: '', disabled: true }],
        kieuDuLieu: [null as string | null, Validators.required],
        donViDo: ['', maxUtf8Bytes(this.maxLength.donViDo)],
        trangThaiHl: [{ value: PRESERVATION_CRITERIA_STATUS.ACTIVE as number, disabled: true }, Validators.required],
        moTa: ['', maxUtf8Bytes(this.maxLength.moTa)],
        batBuoc: [false],
        chiTieuHeThong: [false],
    });

    private allTenHangOptions: PreservationCriteriaSelectOption[] = [];
    private readonly categoryNameToGoodsNames = new Map<string, string[]>();
    private readonly categoryNameToId = new Map<string, number | undefined>();

    ngOnInit(): void {
        setupVietnameseFilter(this.filterService);
        this.installUnsavedChangesGuard();
        this.applyInitialData();
        this.loadLoaiHangOptions();
        this.loadTenHangOptions();
        this.loadFilterAndTreeOptions();
        this.setupLoaiHangListener();
        this.setupTenHangListener();
        this.setupKieuDuLieuListener();
        this.loadDomainOptions();
    }

    ngAfterViewInit(): void {
        if (this.mode() === 'add') {
            this.focusFirstField();
        }
    }

    /** Cuộn tới và đưa con trỏ vào trường lỗi đầu tiên (theo thứ tự trên form). */
    private focusFirstInvalid(): void {
        const order = ['maChiTieu', 'tenChiTieu', 'loaiHang', 'tenHang', 'loaiKiemTra', 'loaiChiTieu', 'kieuDuLieu', 'donViDo', 'moTa'];
        const key = order.find((k) => this.form.get(k)?.invalid);
        const target = key ? document.getElementById(key) : null;
        if (target) {
            target.scrollIntoView({ block: 'center', behavior: 'smooth' });
            target.focus();
        }
    }

    private errorDetail(err: unknown): string {
        const response = err instanceof SilentHttpError ? err.response : (err as HttpErrorResponse | null);
        const body = response?.error as { detail?: string; message?: string; error?: string } | string | null | undefined;
        if (typeof body === 'string') {
            return body;
        }
        return body?.detail || body?.message || body?.error || '';
    }

    /** Mã trùng ⇒ popup "Mã đã tồn tại: {giá trị}, vui lòng nhập lại", xong đưa con trỏ về ô Mã. */
    private showDuplicateCodePopup(code: string): void {
        this.dialogService
            .openDialog(DialogConfirmComponent, {
                title: this.translate.instant('preservationCriteria.message.duplicateTitle'),
                description: this.translate.instant('preservationCriteria.message.duplicateDesc', { code: code.trim() }),
                iconType: DIALOG_ICON_ENUM.WARNING,
                btnCancelLabel: 'common.close',
                btnConfirmLabel: 'common.confirm',
                submitHandler: (ref: DynamicDialogRef) => ref.close(true),
                closeHandler: (ref: DynamicDialogRef) => ref.close(false),
            })
            .subscribe(() => this.focusFirstField());
    }

    private focusFirstField(): void {
        const doFocus = (): void => {
            const target =
                (document.getElementById('maChiTieu') as HTMLInputElement | null) ??
                this.el.nativeElement.querySelector('#maChiTieu');
            if (target && !target.disabled) {
                target.focus();
                target.select?.();
            }
        };

        setTimeout(doFocus, 50);
        setTimeout(doFocus, 200);
        setTimeout(doFocus, 350);
    }

    private loadLoaiHangOptions(): void {
        this.loadingLoaiHang.set(true);
        this.service.getLoaiHangOptions().subscribe({
            next: (names) => {
                if (names && names.length > 0) {
                    this.loaiHangOptions.set(names.map(toSelectOption));
                }
                this.loadingLoaiHang.set(false);
            },
            error: () => {
                if (this.loaiHangOptions().length === 0) {
                    this.loaiHangOptions.set([]);
                }
                this.loadingLoaiHang.set(false);
            },
        });
    }

    private loadTenHangOptions(): void {
        this.loadingTenHang.set(true);
        this.service.getTenHangOptions().subscribe({
            next: (names) => {
                const options = (names ?? []).map(toSelectOption);
                this.allTenHangOptions = options;
                if (!this.form.get('loaiHang')?.value) {
                    this.tenHangOptions.set(options);
                }
                this.loadingTenHang.set(false);
            },
            error: () => {
                if (this.allTenHangOptions.length === 0) {
                    this.tenHangOptions.set([]);
                }
                this.loadingTenHang.set(false);
            },
        });
    }

    private loadFilterAndTreeOptions(): void {
        this.service.getGoodsTree().subscribe({
            next: (tree) => {
                const activeCategories = (tree ?? []).filter((c) => c.status === 1 || c.status == null);
                this.categoryNameToGoodsNames.clear();
                this.categoryNameToId.clear();
                const allGoodsNamesSet = new Set<string>();

                for (const cat of activeCategories) {
                    const catName = cat.name?.trim();
                    if (!catName) {
                        continue;
                    }
                    // Trùng tên loại hàng (vd 2 loại "Muối" cùng Hiệu lực): không có id duy nhất ⇒ để undefined, BE tra theo tên và gộp hàng của mọi loại cùng tên
                    this.categoryNameToId.set(catName, this.categoryNameToId.has(catName) ? undefined : cat.id);

                    const goodsList = (cat.goodsList ?? [])
                        .filter((g) => g.status === 1 || g.status == null)
                        .map((g) => g.name?.trim())
                        .filter((name): name is string => Boolean(name));

                    const distinctGoods = Array.from(new Set([...(this.categoryNameToGoodsNames.get(catName) ?? []), ...goodsList]));
                    this.categoryNameToGoodsNames.set(catName, distinctGoods);
                    distinctGoods.forEach((name) => {
                        allGoodsNamesSet.add(name);
                    });
                }

                if (this.loaiHangOptions().length === 0) {
                    const catOptions = activeCategories
                        .map((c) => c.name?.trim())
                        .filter((name): name is string => Boolean(name))
                        .filter((name, index, all) => all.indexOf(name) === index)
                        .map(toSelectOption);
                    this.loaiHangOptions.set(catOptions);
                }

                if (this.allTenHangOptions.length === 0 && allGoodsNamesSet.size > 0) {
                    this.allTenHangOptions = Array.from(allGoodsNamesSet).map(toSelectOption);
                    if (!this.form.get('loaiHang')?.value) {
                        this.tenHangOptions.set(this.allTenHangOptions);
                    }
                }

                const currentLoaiHang = this.form.get('loaiHang')?.value;
                if (currentLoaiHang) {
                    this.updateTenHangOptionsByLoaiHang(currentLoaiHang, false);
                }
            },
            error: () => {
                // Bỏ qua lỗi tải cây hàng hóa
            },
        });
    }

    /** Đơn vị đo / Loại chỉ tiêu / Loại kiểm tra: chỉ liệt kê bản ghi Hiệu lực của danh mục dùng chung. */
    private loadDomainOptions(): void {
        forkJoin({
            indicator: this.service.getDomainOptions(PRESERVATION_CRITERIA_DOMAIN_TYPE.INDICATOR_TYPE).pipe(catchError(() => of([]))),
            check: this.service.getDomainOptions(PRESERVATION_CRITERIA_DOMAIN_TYPE.CHECK_TYPE).pipe(catchError(() => of([]))),
            unit: this.service.getDomainOptions(PRESERVATION_CRITERIA_DOMAIN_TYPE.UNIT).pipe(catchError(() => of([]))),
        }).subscribe(({ indicator, check, unit }) => {
            const withSearch = (o: { value: string; label: string }): PreservationCriteriaSelectOption => ({
                ...o,
                search: stripVietnameseAccents(o.label),
            });
            // Đơn vị đo lưu TÊN: value = label = tên (chi_tieu_so_bq.md)
            this.donViDoOptions.set(unit.map((u) => withSearch({ value: u.label, label: u.label })));
            this.loaiChiTieuOptions.set(indicator.map(withSearch));
            this.loaiKiemTraOptions.set(check.map(withSearch));
            this.loadingDomains.set(false);
            this.cdr.markForCheck();
        });
    }

    /** Chọn Tên hàng ⇒ ô QCVN/TCVN tự điền theo "Quy chuẩn, tiêu chuẩn" của hàng đó (readonly). */
    private setupTenHangListener(): void {
        this.form
            .get('tenHang')
            ?.valueChanges.pipe(
                distinctUntilChanged(),
                switchMap((name) =>
                    name
                        ? this.service.getRegulationPreview(name).pipe(catchError(() => of({ regulationName: '' })))
                        : of({ regulationName: '' }),
                ),
            )
            .subscribe((preview) => {
                this.form.get('qcvnTcvn')?.setValue(preview.regulationName ?? '', { emitEvent: false });
                this.cdr.markForCheck();
            });
    }

    private setupLoaiHangListener(): void {
        this.form.get('loaiHang')?.valueChanges.subscribe((value) => {
            this.updateTenHangOptionsByLoaiHang(value, true);
        });
    }

    private updateTenHangOptionsByLoaiHang(loaiHang: string | null, shouldResetIfInvalid: boolean): void {
        const currentTenHang = this.form.get('tenHang')?.value;

        if (!loaiHang) {
            this.tenHangOptions.set(this.allTenHangOptions);
            return;
        }

        const trimmedLoaiHang = loaiHang.trim();
        const categoryId = this.categoryNameToId.get(trimmedLoaiHang);

        const cachedGoodsNames = this.categoryNameToGoodsNames.get(trimmedLoaiHang);
        if (cachedGoodsNames) {
            const mappedOptions = cachedGoodsNames.map(toSelectOption);
            this.tenHangOptions.set(mappedOptions);
            if (shouldResetIfInvalid && currentTenHang && !mappedOptions.some((opt) => opt.value === currentTenHang)) {
                this.form.get('tenHang')?.setValue(null);
            }
        }

        this.loadingTenHang.set(true);
        this.service.getTenHangOptions(categoryId, trimmedLoaiHang).subscribe({
            next: (names) => {
                const serverOptions = (names ?? []).map(toSelectOption);
                this.tenHangOptions.set(serverOptions);
                this.categoryNameToGoodsNames.set(trimmedLoaiHang, serverOptions.map((o) => o.value));
                this.loadingTenHang.set(false);

                const latestTenHang = this.form.get('tenHang')?.value;
                if (shouldResetIfInvalid && latestTenHang && !serverOptions.some((opt) => opt.value === latestTenHang)) {
                    this.form.get('tenHang')?.setValue(null);
                }
            },
            error: () => {
                this.loadingTenHang.set(false);
                if (!cachedGoodsNames) {
                    this.tenHangOptions.set([]);
                    if (shouldResetIfInvalid) {
                        this.form.get('tenHang')?.setValue(null);
                    }
                }
            },
        });
    }

    private setupKieuDuLieuListener(): void {
        this.form.get('kieuDuLieu')?.valueChanges.subscribe((value) => {
            const isList = isValuelistType(value);
            this.isValuelist.set(isList);
            if (!isList) {
                this.valuelistRows.set([]);
            } else if (this.valuelistRows().length === 0) {
                this.valuelistRows.set([{ maGiaTri: '', giaTri: '' }]);
            }
            this.cdr.markForCheck();
        });
    }

    private applyInitialData(): void {
        const editData = this.editData;
        if (!editData) {
            return;
        }
        this.form.patchValue({
            maChiTieu: editData.maChiTieu,
            tenChiTieu: editData.tenChiTieu,
            loaiHang: editData.loaiHang ?? null,
            tenHang: editData.tenHang ?? null,
            loaiChiTieu: editData.loaiChiTieu ?? null,
            loaiKiemTra: editData.loaiKiemTra ?? null,
            qcvnTcvn: editData.qcvnTcvn ?? '',
            kieuDuLieu: editData.kieuDuLieu,
            donViDo: editData.donViDo ?? '',
            trangThaiHl: editData.trangThaiHl,
            moTa: editData.moTa ?? '',
            batBuoc: !!editData.batBuoc,
            chiTieuHeThong: !!editData.chiTieuHeThong,
        });

        if (editData.tenHang) {
            this.tenHangOptions.set([toSelectOption(editData.tenHang)]);
        }

        this.isValuelist.set(isValuelistType(editData.kieuDuLieu));
        this.valuelistRows.set((editData.giaTri ?? []).map((v) => ({ ...v })));
    }

    addValueRow(): void {
        this.isValuelistDirty.set(true);
        this.valuelistRows.update((rows) => [...rows, { maGiaTri: '', giaTri: '' }]);
        this.cdr.markForCheck();
    }

    removeValueRow(index: number): void {
        this.isValuelistDirty.set(true);
        this.valuelistRows.update((rows) => rows.filter((_, i) => i !== index));
        this.cdr.markForCheck();
    }

    moveValueRow(index: number, direction: -1 | 1): void {
        const target = index + direction;
        const rows = [...this.valuelistRows()];
        if (target < 0 || target >= rows.length) {
            return;
        }
        [rows[index], rows[target]] = [rows[target], rows[index]];
        this.isValuelistDirty.set(true);
        this.valuelistRows.set(rows);
        this.cdr.markForCheck();
    }

    /** Vị trí dòng trong danh sách — cdtnn-table chỉ đưa vào ô đối tượng dòng, không đưa chỉ số. */
    rowIndexOf(row: PreservationCriteriaValue): number {
        return this.valuelistRows().indexOf(row);
    }

    // Sửa TẠI CHỖ (giữ nguyên đối tượng dòng): thay bằng đối tượng mới thì bảng dựng lại dòng và ô nhập mất con trỏ sau mỗi phím.
    updateValueCode(index: number, code: string): void {
        const row = this.valuelistRows()[index];
        if (row) {
            if (row.maGiaTri !== code) {
                this.isValuelistDirty.set(true);
            }
            row.maGiaTri = code;
        }
    }

    updateValueLabel(index: number, label: string): void {
        const row = this.valuelistRows()[index];
        if (row) {
            if (row.giaTri !== label) {
                this.isValuelistDirty.set(true);
            }
            row.giaTri = label;
        }
    }

    private buildGiaTriPayload(): PreservationCriteriaValue[] {
        if (!this.isValuelist()) {
            return [];
        }
        return this.valuelistRows()
            .map((row, index) => ({
                maGiaTri: (row.maGiaTri || '').trim(),
                giaTri: (row.giaTri || '').trim(),
                sortOrder: index + 1,
            }))
            .filter((row) => row.maGiaTri || row.giaTri);
    }

    private validateValuelist(): boolean {
        if (!this.isValuelist()) {
            return true;
        }

        const rows = this.valuelistRows();
        const validRows = rows.filter((r) => r.maGiaTri?.trim() || r.giaTri?.trim());
        if (validRows.length === 0) {
            this.toastService.error(
                this.translate.instant('common.error') || 'Lỗi',
                'Vui lòng nhập ít nhất 1 dòng giá trị cho kiểu dữ liệu này'
            );
            return false;
        }
        for (let i = 0; i < rows.length; i++) {
            const r = rows[i];
            if (!(r.maGiaTri?.trim() && r.giaTri?.trim())) {
                this.toastService.error(
                    this.translate.instant('common.error') || 'Lỗi',
                    `Dòng ${i + 1} trong bảng giá trị không được để trống Mã giá trị hoặc Tên giá trị`
                );
                return false;
            }
            if (
                utf8ByteLength(r.maGiaTri.trim()) > this.maxLength.giaTriCell ||
                utf8ByteLength(r.giaTri.trim()) > this.maxLength.giaTriCell
            ) {
                this.toastService.error(
                    this.translate.instant('common.error') || 'Lỗi',
                    `Dòng ${i + 1} trong bảng giá trị không được quá ${this.maxLength.giaTriCell} byte mỗi ô (chữ có dấu chiếm 2–3 byte mỗi ký tự)`
                );
                return false;
            }
        }
        return true;
    }

    /** Submit form */
    handleSubmit(): void {
        if (this.form.invalid) {
            this.form.markAllAsTouched();
            this.focusFirstInvalid();
            return;
        }
        if (!this.validateValuelist()) {
            return;
        }

        const raw = this.form.getRawValue();
        const loaiHangVal = raw.loaiHang?.trim() || undefined;
        const categoryId = loaiHangVal ? this.categoryNameToId.get(loaiHangVal) : undefined;
        const payload: PreservationCriteriaRequest = {
            maChiTieu: raw.maChiTieu ?? '',
            tenChiTieu: raw.tenChiTieu ?? '',
            loaiHang: loaiHangVal,
            goodsCategoryId: categoryId,
            tenHang: raw.tenHang ?? undefined,
            loaiChiTieu: raw.loaiChiTieu ?? undefined,
            loaiKiemTra: raw.loaiKiemTra ?? undefined,
            kieuDuLieu: raw.kieuDuLieu ?? '',
            giaTri: this.buildGiaTriPayload(),
            donViDo: raw.donViDo ?? undefined,
            trangThaiHl: raw.trangThaiHl ?? PRESERVATION_CRITERIA_STATUS.ACTIVE,
            moTa: raw.moTa ?? undefined,
            batBuoc: !!raw.batBuoc,
            chiTieuHeThong: !!raw.chiTieuHeThong,
        };

        this.submitting.set(true);
        const request =
            this.isEdit() && this.editData
                ? this.service.update({ ...payload, id: this.editData.id })
                : this.service.create(payload);

        request.subscribe({
            next: (record) => {
                this.submitting.set(false);
                this.closeImmediately({ record, savedMode: this.mode() });
            },
            error: (err: unknown) => {
                this.submitting.set(false);
                // Request tắt toast toàn cục (SKIP_ERROR_TOAST): mã trùng ⇒ popup tại chỗ, lỗi khác ⇒ toast với nội dung từ backend
                const detail = this.errorDetail(err);
                if (/đã tồn tại|already exists/i.test(detail)) {
                    this.showDuplicateCodePopup(payload.maChiTieu);
                    return;
                }
                this.toastService.error(
                    this.translate.instant('common.error') || 'Lỗi',
                    detail || 'Thao tác không thành công',
                );
            },
        });
    }

    /**
     * Chặn đóng popup khi còn dữ liệu nhập dở — hỏi "Xác nhận thoát" trước.
     */
    private installUnsavedChangesGuard(): void {
        this.dialogRef.close = (result?: unknown): void => {
            if (!this.hasUnsavedChanges()) {
                this.closeImmediately(result);
                return;
            }
            this.confirmExit(result);
        };
    }

    private hasUnsavedChanges(): boolean {
        return this.form.dirty || this.isValuelistDirty();
    }

    private confirmExit(result?: unknown): void {
        this.dialogService
            .openDialog(DialogConfirmComponent, {
                title: this.translate.instant('preservationCriteria.message.exitConfirmTitle'),
                description: this.translate.instant('preservationCriteria.message.exitConfirmDesc'),
                iconType: DIALOG_ICON_ENUM.WARNING,
                btnCancelLabel: 'common.cancel',
                btnConfirmLabel: 'common.confirm',
                submitHandler: (ref: DynamicDialogRef) => {
                    ref.close(true);
                    this.closeImmediately(result);
                },
                closeHandler: (ref: DynamicDialogRef) => ref.close(false),
            })
            .subscribe();
    }

    /** Đóng dialog */
    handleCancel(): void {
        this.dialogRef.close(null);
    }
}

