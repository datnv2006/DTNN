import { Location } from '@angular/common';
import { Component, computed, ElementRef, inject, OnDestroy, OnInit, signal, ViewChild } from '@angular/core';
import type { TemplateRef } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
    CmmButtonComponent,
    CmmCheckboxComponent,
    CmmDialogComponent,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CDTNNTableModule,
} from '@cdtnn-core/ui';
import type { ColumnDefinition } from '@cdtnn-core/ui';

import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { WarehouseFormComponent } from '../../components/warehouse-form/warehouse-form.component';
import { WarehouseTreeComponent } from '../../components/warehouse-tree/warehouse-tree.component';
import { WAREHOUSE_LEVEL_LABEL_KEY, WAREHOUSE_PERMISSION } from '../../constants/warehouse.const';
import type { WarehouseLevel, WarehouseSavePayload, WarehouseTreeNode } from '../../dto/warehouse.dto';
import { WarehouseFacade } from '../../warehouse.facade';

/** Trang ghép cây kho, form chi tiết và chuyển sự kiện cho Facade. */
@Component({
    selector: 'cdtnn-warehouse-management',
    standalone: true,
    imports: [
        FormsModule,
        TranslatePipe,
        HasPermissionDirective,
        CmmButtonComponent,
        CmmCheckboxComponent,
        CmmDialogComponent,
        CmmHeadingDirective,
        CmmSearchInputComponent,
        CmmSelectComponent,
        CmmTextDirective,
        CDTNNTableModule,
        WarehouseTreeComponent,
        WarehouseFormComponent,
    ],
    templateUrl: './warehouse-management.component.html',
    styleUrl: './warehouse-management.component.scss',
})
export class WarehouseManagementComponent implements OnInit, OnDestroy {
    readonly permissions = WAREHOUSE_PERMISSION;
    @ViewChild('importInput') importInput?: ElementRef<HTMLInputElement>;
    @ViewChild('importIssueTypeColTemplate', { static: true }) importIssueTypeColTemplate!: TemplateRef<unknown>;
    importLevel: WarehouseLevel | '' = '';
    importDialogOpen = false;
    readonly searchText = signal('');
    importIssueColumns: ColumnDefinition[][] = [];

    readonly importLevels: Array<{ value: WarehouseLevel; labelKey: string }> = [
        { value: 'DEPT', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.DEPT },
        { value: 'BRANCH', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.BRANCH },
        { value: 'SITE', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.SITE },
        { value: 'BUILDING', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.BUILDING },
        { value: 'COMPARTMENT', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.COMPARTMENT },
        { value: 'LOT', labelKey: WAREHOUSE_LEVEL_LABEL_KEY.LOT },
    ];

    get importLevelOptions(): Array<{ value: WarehouseLevel; label: string }> {
        return this.importLevels.map((l) => ({
            value: l.value,
            label: this.translate.instant(l.labelKey),
        }));
    }

    private readonly facade = inject(WarehouseFacade);
    private readonly location = inject(Location);
    private readonly translate = inject(TranslateService);
    private readonly route = inject(ActivatedRoute);

    readonly treeNodes = this.facade.filteredTreeNodes;
    readonly selectedNode = this.facade.selectedNode;
    readonly selectedWarehouse = this.facade.selectedWarehouse;
    readonly mode = this.facade.mode;
    readonly showInactive = this.facade.showInactive;
    readonly loadingTree = this.facade.loadingTree;
    readonly loadingDetail = this.facade.loadingDetail;
    readonly saving = this.facade.saving;
    readonly importPreview = this.facade.importPreview;
    readonly importIssues = computed(() => {
        const result = this.importPreview()?.result;
        if (!result) {
            return [];
        }
        return [
            ...result.errors.map((message) => ({ typeKey: 'warehouse.importResult.error', message, severity: 'error' as const })),
            ...result.warnings.map((message) => ({ typeKey: 'warehouse.importResult.warning', message, severity: 'warning' as const })),
        ];
    });

    ngOnInit(): void {
        // cdtnn-table chỉ render ô ở thân bảng cho cột có `index`, thiếu thì cột trống.
        this.importIssueColumns = [
            [
                {
                    header: 'warehouse.importResult.type',
                    field: 'typeKey',
                    index: 1,
                    customTemplate: this.importIssueTypeColTemplate,
                    width: '7rem',
                    tdClassName: 'p-2',
                    thClassName: 'p-2 text-left',
                },
                {
                    header: 'warehouse.importResult.content',
                    field: 'message',
                    index: 2,
                    noEllipsis: true,
                    tdClassName: 'p-2 break-words whitespace-normal leading-relaxed text-gray-800',
                    thClassName: 'p-2 text-left',
                },
            ],
        ];
        const preferredId = this.positiveId(this.route.snapshot.queryParamMap.get('warehouseId'));
        this.facade.init(preferredId ?? undefined);
    }

    private positiveId(value: string | null): number | null {
        if (!value || !/^[1-9]\d*$/.test(value)) {
            return null;
        }
        const id = Number(value);
        return Number.isSafeInteger(id) ? id : null;
    }

    ngOnDestroy(): void {
        this.facade.destroy();
    }

    goBack(): void {
        this.location.back();
    }

    handleSelectNode(node: WarehouseTreeNode): void {
        this.facade.selectNode(node);
    }
    handleCreate(): void {
        this.facade.startCreate();
    }
    handleEdit(): void {
        this.facade.startEdit();
    }
    handleCancel(): void {
        this.facade.cancel();
    }
    handleSave(payload: WarehouseSavePayload): void {
        this.facade.save(payload);
    }

    /** Xóa kho sử dụng DialogConfirmComponent và CrudFeedbackService chuẩn Core. */
    handleDelete(): void {
        if (!this.selectedWarehouse() || this.saving()) {
            return;
        }
        this.facade.confirmDelete();
    }

    /** Chỉ lọc cây khi bấm icon tìm kiếm hoặc nhấn Enter, không lọc realtime. */
    handleSearch(): void {
        this.facade.setKeyword(this.searchText().trim());
    }

    /** Xóa từ khóa trong ô nhập và bỏ lọc cây theo từ khóa đó. */
    clearSearch(): void {
        this.searchText.set('');
        this.handleSearch();
    }

    handleShowInactiveChange(checked: boolean): void {
        this.facade.setShowInactive(checked);
    }

    handleImport(): void {
        this.importLevel = '';
        this.importDialogOpen = true;
    }

    closeImportDialog(): void {
        this.importDialogOpen = false;
        this.importLevel = '';
    }

    handleDownloadTemplate(): void {
        if (this.importLevel) {
            this.facade.downloadImportTemplate(this.importLevel);
        }
    }

    handleChooseImportFile(): void {
        if (this.importLevel) {
            this.importInput?.nativeElement.click();
        }
    }

    handleImportFile(event: Event): void {
        const input = event.target as HTMLInputElement;
        const file = input.files?.[0];
        if (file && this.importLevel) {
            this.facade.importFile(this.importLevel, file);
            this.importDialogOpen = false;
        }
        input.value = '';
    }

    closeImportResult(): void {
        this.facade.cancelImportPreview();
    }

    confirmImportResult(): void {
        this.facade.confirmImportPreview();
    }

    downloadImportLog(): void {
        this.facade.downloadPreviewLog();
    }

    handleExport(): void {
        this.facade.exportFile(this.facade.keyword(), this.showInactive());
    }
}
