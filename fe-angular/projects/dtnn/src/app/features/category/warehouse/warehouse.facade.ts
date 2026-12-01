import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';

import { WAREHOUSE_CHILD_LEVEL, WAREHOUSE_STATUS } from './constants/warehouse.const';
import type { WarehouseLevel, WarehouseTreeNode, WarehouseSavePayload } from './dto/warehouse.dto';
import { catchError, map, of, switchMap } from 'rxjs';
import { WarehouseService, downloadBase64File } from './services/warehouse.service';
import { WarehouseStore } from './store/warehouse.store';
import { saveBlobResponse } from '../../report-config/shared/services/file-download.util';

/** Điều phối luồng Component -> API -> Store cho màn Danh mục kho. */
@Injectable()
export class WarehouseFacade extends FacadeRegistry {
    // Service chịu trách nhiệm tạo HTTP request.
    private readonly service = inject(WarehouseService);
    // Store giữ state để Page chỉ cần đọc signal.
    private readonly store = inject(WarehouseStore);
    // Toast hiển thị kết quả nghiệp vụ cho người dùng.
    private readonly toastService = inject(ToastService);
    private readonly translate = inject(TranslateService);
    private readonly feedback = inject(CrudFeedbackService);

    readonly treeNodes = this.store.getTreeNodes;
    readonly filteredTreeNodes = this.store.getFilteredTreeNodes;
    readonly selectedNode = this.store.getSelectedNode;
    readonly selectedWarehouse = this.store.getSelectedWarehouse;
    readonly mode = this.store.getMode;
    readonly keyword = this.store.getKeyword;
    readonly showInactive = this.store.getShowInactive;
    readonly loadingTree = this.store.getLoadingTree;
    readonly loadingDetail = this.store.getLoadingDetail;
    readonly saving = this.store.getSaving;
    readonly importPreview = this.store.getImportPreview;

    init(preferredId?: number): void { this.loadTree(preferredId); }
    destroy(): void { this.store.reset(); }

    /** Tải cây và chọn lại bản ghi vừa thao tác nếu có. */
    loadTree(preferredId?: number): void {
        this.store.setLoadingTree(true);
        this.service.getTree().subscribe({
            next: (nodes) => {
                this.store.setTreeNodes(nodes);
                this.store.setLoadingTree(false);
                const node = (preferredId ? this.findNode(nodes, preferredId) : null)
                    ?? this.findFirstVisible(nodes);
                node ? this.selectNode(node) : this.store.clearSelection();
            },
            error: (error) => {
                this.store.setTreeNodes([]);
                this.store.setLoadingTree(false);
                this.store.clearSelection();
                this.showError(error, 'warehouse.message.loadTreeFailed');
            },
        });
    }

    selectNode(node: WarehouseTreeNode): void {
        // Ghi nhận node trước khi gọi chi tiết để giao diện đánh dấu dòng được chọn.
        this.store.setSelectedNode(node);
        this.store.setSelectedWarehouse(null);
        this.store.setMode('view');
        this.store.setLoadingDetail(true);
        this.service.getById(node.id).subscribe({
            next: (warehouse) => {
                // Bỏ response cũ nếu người dùng đã chọn node khác.
                if (this.store.getSelectedNode()?.id !== node.id) {
                    return;
                }
                this.store.setSelectedWarehouse(warehouse);
                this.store.setLoadingDetail(false);
            },
            error: (error) => {
                // Bỏ qua lỗi của request cũ nếu người dùng đã chọn node khác.
                if (this.store.getSelectedNode()?.id !== node.id) {
                    return;
                }
                this.store.setSelectedWarehouse(null);
                this.store.setLoadingDetail(false);
                this.showError(error, 'warehouse.message.loadDetailFailed');
            },
        });
    }

    setKeyword(keyword: string): void { this.store.setKeyword(keyword); }
    setShowInactive(show: boolean): void { this.store.setShowInactive(show); }

    startCreate(): void {
        const parent = this.store.getSelectedNode();
        // Cấp của bản ghi mới được suy ra từ node cha theo WAREHOUSE_CHILD_LEVEL.
        // Nếu node cha đã là cấp cuối thì không được phép tạo thêm con.
        if (parent && !WAREHOUSE_CHILD_LEVEL[parent.whLevel]) {
            this.toastService.error(this.translate.instant('warehouse.message.lowestLevelNoChild'));
            return;
        }
        this.store.setSelectedWarehouse(null);
        this.store.setMode('create');
    }

    startEdit(): void {
        const warehouse = this.store.getSelectedWarehouse();
        if (!warehouse) {
            this.toastService.error(this.translate.instant('warehouse.message.selectToEdit'));
            return;
        }
        if (warehouse.status === WAREHOUSE_STATUS.inactive) {
            this.toastService.error(
                this.translate.instant('warehouse.message.cannotEdit'),
                this.translate.instant('warehouse.message.inactiveRecord'),
            );
            return;
        }
        this.store.setMode('edit');
    }

    cancel(): void {
        const node = this.store.getSelectedNode();
        node ? this.selectNode(node) : this.store.clearSelection();
    }

    save(payload: WarehouseSavePayload): void {
        const { request, files } = payload;
        const mode = this.store.getMode();
        if (mode === 'view') {
            return;
        }
        this.store.setSaving(true);
        // Dùng chung một luồng subscribe; chỉ thay API theo chế độ của form.
        const operation = mode === 'create'
            ? this.service.create(request)
            : this.service.update(request);
        operation.pipe(
            switchMap((saved) => files.length === 0
                ? of({ saved, attachmentUploadFailed: false })
                : this.service.uploadAttachments(saved.id, files).pipe(
                    map(() => ({ saved, attachmentUploadFailed: false })),
                    // Bản ghi kho đã commit trước khi upload. Chuyển lỗi upload
                    // thành kết quả riêng để không báo nhầm rằng lưu kho thất bại.
                    catchError(() => of({ saved, attachmentUploadFailed: true })),
                )),
        ).subscribe({
            next: ({ saved, attachmentUploadFailed }) => {
                this.store.setSaving(false);
                const successMessageKey = mode === 'create'
                    ? 'warehouse.message.createSuccess'
                    : 'warehouse.message.updateSuccess';
                this.toastService.success(
                    this.translate.instant(successMessageKey),
                    attachmentUploadFailed
                        ? this.translate.instant('warehouse.message.attachmentUploadFailed')
                        : undefined,
                );
                // Tải lại cây để nhận dữ liệu mới nhất và chọn lại bản ghi vừa lưu.
                this.loadTree(saved.id);
            },
            error: (error) => {
                this.store.setSaving(false);
                this.showError(error, mode === 'create'
                    ? 'warehouse.message.createFailed'
                    : 'warehouse.message.updateFailed');
            },
        });
    }

    /**
     * Xác nhận xóa mềm dùng chung qua CrudFeedbackService (CommonDialogService/DialogConfirmComponent của Core).
     */
    confirmDelete(): void {
        const warehouse = this.store.getSelectedWarehouse();
        if (!warehouse) {
            return;
        }
        this.feedback.confirmSoftDelete({
            delete$: () => this.service.delete(warehouse.id),
            successKey: 'warehouse.message.deleteSuccess',
            onDone: () => {
                this.store.clearSelection();
                this.loadTree();
            },
        });
    }

    deleteSelected(): void {
        const warehouse = this.store.getSelectedWarehouse();
        if (!warehouse) {
            return;
        }
        // Backend thực hiện xóa mềm bằng cách chuyển STATUS của kho về 0.
        this.store.setSaving(true);
        this.service.delete(warehouse.id).subscribe({
            next: () => {
                this.store.setSaving(false);
                this.toastService.success(this.translate.instant('warehouse.message.deleteSuccess'));
                this.store.clearSelection();
                this.loadTree();
            },
            error: (error) => {
                this.store.setSaving(false);
                this.showError(error, 'warehouse.message.deleteFailed');
            },
        });
    }

    notifyUnavailable(feature: string): void {
        this.toastService.error(
            this.translate.instant('warehouse.message.featureUnavailable', { feature }),
            this.translate.instant('warehouse.message.featureUnavailableDetail'),
        );
    }

    downloadImportTemplate(level: WarehouseLevel): void {
        const slug: Record<WarehouseLevel, string> = {
            DEPT: 'cuc', BRANCH: 'chi-cuc', SITE: 'diem-kho', BUILDING: 'nha-kho',
            COMPARTMENT: 'ngan', LOT: 'lo',
        };
        this.service.downloadImportTemplate(level).subscribe({
            next: (response) => saveBlobResponse(response, `mau-danh-muc-kho-${slug[level]}.xlsx`),
            error: (error) => this.showError(error, 'warehouse.message.downloadTemplateFailed'),
        });
    }

    importFile(level: WarehouseLevel, file: File): void {
        this.store.setSaving(true);
        this.service.importFile(level, file, false).subscribe({
            next: (preview) => {
                this.store.setSaving(false);
                this.store.setImportPreview({ level, file, result: preview });
            },
            error: (error) => {
                this.store.setSaving(false);
                this.showError(error, 'warehouse.message.importPreviewFailed');
            },
        });
    }

    /** Đóng bảng kết quả kiểm tra mà không ghi dữ liệu. */
    cancelImportPreview(): void {
        if (!this.store.getSaving()) {
            this.store.clearImportPreview();
        }
    }

    /** Dùng lại file đã kiểm tra để gọi API nhập chính thức. */
    confirmImportPreview(): void {
        const preview = this.store.getImportPreview();
        if (!preview || this.store.getSaving()) {
            return;
        }
        this.store.clearImportPreview();
        this.applyImport(preview.level, preview.file);
    }

    exportFile(keyword: string, showInactive: boolean): void {
        this.store.setSaving(true);
        this.service.exportFile(keyword, showInactive).subscribe({
            next: (response) => {
                this.store.setSaving(false);
                const now = new Date();
                const year = now.getFullYear();
                const month = String(now.getMonth() + 1).padStart(2, '0');
                const day = String(now.getDate()).padStart(2, '0');
                const exportDate = `${year}${month}${day}`;
                saveBlobResponse(response, `danh-muc-kho-${exportDate}.xlsx`);
                this.toastService.success(this.translate.instant('warehouse.message.exportSuccess'));
            },
            error: (error) => {
                this.store.setSaving(false);
                this.showError(error, 'warehouse.message.exportFailed');
            },
        });
    }

    /** Tải file log kết quả kiểm tra khi đang ở màn preview. */
    downloadPreviewLog(): void {
        const preview = this.store.getImportPreview();
        if (preview?.result?.fileContent) {
            downloadBase64File(
                preview.result.fileContent,
                preview.result.fileName || `log_kiem_tra_kho_${preview.level}.xlsx`,
            );
        }
    }

    private applyImport(level: WarehouseLevel, file: File): void {
        this.store.setSaving(true);
        this.service.importFile(level, file, true).subscribe({
            next: (result) => {
                this.store.setSaving(false);
                if (result.fileContent) {
                    downloadBase64File(
                        result.fileContent,
                        result.fileName || `log_import_kho_${level}.xlsx`,
                    );
                }
                this.toastService.success(
                    this.translate.instant('warehouse.message.importSuccess'),
                    this.translate.instant('warehouse.message.importSuccessDetail', {
                        added: result.added,
                        updated: result.updated,
                        skipped: result.skipped,
                    }),
                );
                this.loadTree();
            },
            error: (error) => {
                this.store.setSaving(false);
                this.showError(error, 'warehouse.message.importFailed');
            },
        });
    }

    private findNode(nodes: WarehouseTreeNode[], id: number): WarehouseTreeNode | null {
        // Tìm đệ quy vì bản ghi có thể nằm ở bất kỳ độ sâu nào trong cây.
        for (const node of nodes) {
            if (node.id === id) {
                return node;
            }
            const child = this.findNode(node.children ?? [], id);
            if (child) {
                return child;
            }
        }
        return null;
    }

    private findFirstVisible(nodes: WarehouseTreeNode[]): WarehouseTreeNode | null {
        return nodes.find((node) => this.store.getShowInactive()
            || node.status === WAREHOUSE_STATUS.active) ?? null;
    }

    private showError(error: unknown, fallbackKey: string): void {
        // Lỗi HTTP đã được AppInterceptor hiện toast; hiện thêm ở đây là báo 2 lần.
        if (error instanceof HttpErrorResponse) {
            return;
        }
        const response = error as {
            error?: { error?: string; message?: string };
            message?: string;
        };
        const detail = response.error?.error || response.error?.message || response.message || '';
        this.toastService.error(this.translate.instant(fallbackKey), detail, { sticky: true });
    }
}
