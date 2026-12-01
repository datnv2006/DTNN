import { inject, Injectable } from "@angular/core";
import { FacadeRegistry } from "@core/base/facade-registry";
import { GoodsService } from "./services/goods.service";
import { GoodsStore } from "./store/goods.store";
import { CommonDialogService, DIALOG_ICON_ENUM, DialogConfirmComponent, ToastService } from "@cdtnn-core/ui";
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { TranslateService } from "@ngx-translate/core";
import { GoodsCategoryTreeNode, GoodsChildDto, GoodsSubmitPayload, GoodsTreeNode } from "./dto/goods.dto";
import { GOODS_STATUS } from "./constants/goods.const";
import { GoodsImportDialogComponent } from './components/goods-import-dialog/goods-import-dialog.component';

@Injectable()
export class GoodsFacade extends FacadeRegistry {
    private createParentId: number | null = null;

    destroy(): void {
        this.createParentId = null;
        this.store.reset();
    }

    private readonly service =
        inject(GoodsService);

    private readonly store =
        inject(GoodsStore);

    private readonly dialogService =
        inject(CommonDialogService);

    private readonly translate =
        inject(TranslateService);

    private readonly toastService =
        inject(ToastService);

    private readonly feedback =
        inject(CrudFeedbackService);

    readonly goodsTree = this.store.getGoodsTree;

    readonly detail = this.store.getDetail;

    readonly selectedNode = this.store.getSelectedNode;
    readonly selectedGoods = this.store.getSelectedGoods;
    readonly goodsChildren = this.store.getGoodsChildren;
    readonly selectedCategory = this.store.getSelectedCategory;
    readonly mode = this.store.getMode;
    readonly keyword = this.store.getKeyword;
    readonly showInactive = this.store.getShowInactive;
    readonly loadingTree = this.store.getLoadingTree;
    readonly loadingDetail = this.store.getLoadingDetail;
    readonly loadingChildren = this.store.getLoadingChildren;
    readonly saving = this.store.getSaving;

    init(): void {
        this.loadGoodsTree();
    }

    private loadGoodsTree(refreshSelection = false): void {
        this.store.setLoadingTree(true);
        this.service.getTree().subscribe({
            next: (tree) => {
                const categories = tree ?? [];
                this.store.setGoodsTree(categories);
                this.store.setLoadingTree(false);
                if (refreshSelection) {
                    this.refreshSelectionAfterImport(categories);
                }
            },
            error: () => {
                this.store.setLoadingTree(false);
            }
        });
    }

    private refreshSelectionAfterImport(categories: GoodsCategoryTreeNode[]): void {
        const mode = this.store.getMode();
        const currentCategory = this.store.getSelectedCategory();
        const currentNode = this.store.getSelectedNode();
        const categoryId = currentCategory?.id ?? currentNode?.goodsCategoryId;
        const updatedCategory = categoryId == null ? null : categories.find((category) => category.id === categoryId) ?? null;

        if (mode === 'view' && currentNode) {
            this.refreshSelectedGoodsAfterImport(updatedCategory, currentNode);
            return;
        }

        if (mode === 'categoryView' && currentCategory) {
            this.refreshSelectedCategoryAfterImport(updatedCategory);
            return;
        }

        this.refreshOtherSelectionAfterImport(updatedCategory, currentNode);
    }

    private refreshSelectedGoodsAfterImport(
        updatedCategory: GoodsCategoryTreeNode | null,
        currentNode: GoodsTreeNode,
    ): void {
        const updatedNode = updatedCategory ? this.findNode(updatedCategory.goodsList, currentNode.id) : null;
        if (updatedCategory && updatedNode) {
            this.selectGoods(updatedNode, updatedCategory);
        } else {
            this.store.clearSelection();
        }
    }

    private refreshSelectedCategoryAfterImport(updatedCategory: GoodsCategoryTreeNode | null): void {
        if (updatedCategory) {
            this.store.setSelectedCategory(updatedCategory);
        } else {
            this.store.clearSelection();
        }
    }

    private refreshOtherSelectionAfterImport(
        updatedCategory: GoodsCategoryTreeNode | null,
        currentNode: GoodsTreeNode | null,
    ): void {
        if (updatedCategory) {
            this.store.setSelectedCategory(updatedCategory);
            const updatedNode = currentNode
                ? this.findNode(updatedCategory.goodsList, currentNode.id)
                : null;
            if (updatedNode) {
                this.store.setSelectedNode(updatedNode);
            }
        }
    }

    selectGoods(node: GoodsTreeNode, category: GoodsCategoryTreeNode): void {
        // Ghi nhận node trước khi gọi chi tiết để giao diện đánh dấu dòng được chọn.
        this.store.setSelectedCategory(category);
        this.store.setSelectedNode(node);
        this.store.setSelectedGoods(null);
        this.store.setMode('view');
        this.store.setLoadingDetail(true);
        this.store.setGoodsChildren([]);
        this.store.setLoadingChildren(true);
        this.loadChildren(node.id);
        this.service.getDetail(node.id).subscribe({
            next: (goods) => {
                // Bỏ response cũ nếu người dùng đã chọn node khác.
                if (this.store.getSelectedNode()?.id !== node.id) {
                    return;
                }
                this.store.setSelectedGoods(goods);
                this.store.setLoadingDetail(false);
            },
            error: () => {
                this.store.setSelectedGoods(null);
                this.store.setLoadingDetail(false);
            },
        });
    }

    selectCategory(category: GoodsCategoryTreeNode): void {
        this.store.setSelectedCategory(category);
        this.store.setSelectedNode(null);
        this.store.setSelectedGoods(null);
        this.store.setGoodsChildren([]);
        this.store.setLoadingChildren(false);
        this.store.setMode('categoryView');
    }

    selectGoodsChild(child: GoodsChildDto): void {
        for (const category of this.store.getGoodsTree()) {
            const node = this.findNode(category.goodsList, child.id);
            if (node) {
                this.selectGoods(node, category);
                return;
            }
        }
        this.toastService.error(this.translate.instant('goods.message.notFound'));
    }

    private loadChildren(goodsId: number): void {
        this.service.getChildren(goodsId).subscribe({
            next: children => {
                if (this.store.getSelectedNode()?.id !== goodsId) {
                    return;
                }
                this.store.setGoodsChildren(children ?? []);
                this.store.setLoadingChildren(false);
            },
            error: () => {
                if (this.store.getSelectedNode()?.id !== goodsId) {
                    return;
                }
                this.store.setGoodsChildren([]);
                this.store.setLoadingChildren(false);
                this.toastService.error(this.translate.instant('goods.message.loadChildrenFailed'));
            },
        });
    }

    setKeyword(keyword: string): void { this.store.setKeyword(keyword); }
    setShowInactive(show: boolean): void { this.store.setShowInactive(show); }

    openImportDialog(): void {
        this.dialogService
            .openDialog(GoodsImportDialogComponent, {}, { width: '560px' })
            .subscribe((result: unknown) => {
                if (!result) {
                    return;
                }
                this.toastService.success(this.translate.instant('goods.import.success'));
                this.loadGoodsTree(true);
            });
    }

    exportExcel(): void {
        this.service.exportExcel().subscribe({
            next: response => {
                const blob = response.body;
                if (!blob) {
                    this.toastService.error(this.translate.instant('goods.message.exportEmpty'));
                    return;
                }
                const url = URL.createObjectURL(blob);
                const link = document.createElement('a');
                link.href = url;
                link.download = `danh-sach-hang-hoa-${new Date().toISOString().slice(0, 10)}.xlsx`;
                link.click();
                URL.revokeObjectURL(url);
                this.toastService.success(this.translate.instant('goods.message.exportSuccess'));
            },
            error: () => undefined,
        });
    }

    startCreate(category: GoodsCategoryTreeNode | null = null): void {
        const selectedNode = this.store.getSelectedNode();
        const selectedCategory = this.store.getSelectedCategory();
        const targetCategory = category ?? selectedCategory;

        if (targetCategory?.status === GOODS_STATUS.inactive) {
            this.createParentId = null;
            this.toastService.warn(this.translate.instant('goods.message.createInInactiveCategory'));
            return;
        }
        if (selectedNode && selectedCategory?.id === targetCategory?.id
            && selectedNode.status === GOODS_STATUS.inactive) {
            this.createParentId = null;
            this.toastService.warn(this.translate.instant('goods.message.createUnderInactiveGoods'));
            return;
        }

        this.createParentId = selectedNode && selectedCategory?.id === targetCategory?.id
            ? selectedNode.id
            : null;
        this.store.setSelectedCategory(targetCategory);
        this.store.setSelectedGoods(null);
        this.store.setGoodsChildren([]);
        this.store.setLoadingChildren(false);
        this.store.setMode('create');
    }

    startEdit(): void {
        const goods = this.store.getSelectedGoods();
        if (!goods) {
            this.toastService.error(this.translate.instant('goods.message.selectGoodsToEdit'));
            return;
        }
        if (goods.status === GOODS_STATUS.inactive) {
            this.toastService.error(
                this.translate.instant('goods.message.editInactiveTitle'),
                this.translate.instant('goods.message.editInactiveDetail'),
            );
            return;
        }
        this.store.setMode('edit');
    }

    cancel(isDirty = false): void {
        if (isDirty) {
            this.dialogService.openDialog(DialogConfirmComponent, {
                title: this.translate.instant('goods.message.exitConfirmTitle'),
                description: this.translate.instant('goods.message.exitConfirmDesc'),
                iconType: DIALOG_ICON_ENUM.WARNING,
                btnCancelLabel: 'Tiếp tục chỉnh sửa',
                btnConfirmLabel: 'Thoát',
                submitHandler: (dialogRef: DynamicDialogRef) => {
                    dialogRef.close(true);
                    this.discardChanges();
                },
                closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
            }).subscribe();
            return;
        }
        this.discardChanges();
    }

    private discardChanges(): void {
        this.createParentId = null;
        const node = this.store.getSelectedNode();
        const category = this.store.getSelectedCategory();
        node && category ? this.selectGoods(node, category) : this.store.clearSelection();
    }

    save(payload: GoodsSubmitPayload): void {
        const mode = this.store.getMode();
        if (mode === 'view') {
            return;
        }
        const selectedCategory = this.store.getSelectedCategory();
        const selectedGoods = this.store.getSelectedGoods();
        const categoryChanged = mode === 'create'
            ? payload.goodsCategoryId !== selectedCategory?.id
            : payload.goodsCategoryId !== selectedGoods?.goodsCategoryId;
        let parentId = payload.parentId ?? selectedGoods?.parentId ?? null;
        if (categoryChanged) {
            parentId = null;
        } else if (mode === 'create') {
            parentId = this.createParentId;
        }
        const goodsPayload: GoodsSubmitPayload = {
            ...payload,
            parentId,
        };
        this.store.setSaving(true);
        const operation = mode === 'create'
            ? this.service.create(goodsPayload)
            : this.service.update(goodsPayload);

        operation.subscribe({
            next: (saved) => {
                this.store.setSaving(false);
                this.toastService.success(mode === 'create'
                    ? this.translate.instant('goods.message.createSuccess')
                    : this.translate.instant('goods.message.updateSuccess'));
                if (mode === 'create') {
                    this.createParentId = null;
                }
                this.loadGoodsTree();
                if (saved?.id) {
                    this.selectGoods({
                        id: saved.id,
                        name: saved.name,
                        code: saved.code,
                        goodsCategoryId: saved.goodsCategoryId,
                        manageSerial: saved.manageSerial,
                        scope: saved.scope,
                        parentId: saved.parentId,
                        children: [],
                    }, this.store.getSelectedCategory()!);
                } else {
                    this.store.setMode('view');
                }
            },
            error: () => {
                this.store.setSaving(false);
            },
        });
    }

    deleteSelected(): void {
        const goods = this.store.getSelectedGoods();
        if (!goods) {
            return;
        }
        if ((this.store.getSelectedNode()?.children?.length ?? 0) > 0) {
            this.toastService.warn(this.translate.instant('goods.message.deleteHasChildren'));
            return;
        }
        this.feedback.confirmSoftDelete({
            delete$: () => this.service.delete(goods.id),
            successKey: 'goods.message.deleteSuccess',
            onDone: () => {
                this.store.clearSelection();
                this.loadGoodsTree();
            },
        });
    }


    private findNode(nodes: GoodsTreeNode[], id: number): GoodsTreeNode | null {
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

    private findFirstVisible(nodes: GoodsTreeNode[]): GoodsTreeNode | null {
        return nodes.find((node) => this.store.getShowInactive()
            || node.status === GOODS_STATUS.active) ?? null;
    }
}
