import { Location } from '@angular/common';
import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { CmmButtonComponent } from '@cdtnn-core/ui';

import { GoodsFormComponent } from '../../components/goods-form/goods-form.component';
import { GoodsTreeComponent } from '../../components/goods-tree/goods-tree.component';
import { GoodsCategoryViewComponent } from '../../components/goods-category-view/goods-category-view.component';
import type { GoodsCategoryTreeNode, GoodsChildDto, GoodsSubmitPayload, GoodsTreeNode } from '../../dto/goods.dto';
import { MINISTRY_OPTIONS } from '../../constants/goods.const';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { GoodsFacade } from '../../goods.facade';

@Component({
    selector: 'cdtnn-goods-detail',
    standalone: true,
    imports: [GoodsTreeComponent, GoodsFormComponent, GoodsCategoryViewComponent, TranslatePipe, CmmButtonComponent],
    templateUrl: './goods-detail.component.html',
    styleUrl: './goods-detail.component.scss',
})
export class GoodsDetailComponent implements OnInit, OnDestroy {
    importDialogOpen = false;

    private readonly facade = inject(GoodsFacade);
    private readonly location = inject(Location);
    private readonly apDomainService = inject(ApDomainService);

    readonly treeNodes = this.facade.goodsTree;
    readonly selectedNode = this.facade.selectedNode;
    readonly selectedGoods = this.facade.selectedGoods;
    readonly goodsChildren = this.facade.goodsChildren;
    readonly selectedCategory = this.facade.selectedCategory;
    readonly mode = this.facade.mode;
    readonly showInactive = this.facade.showInactive;
    readonly loadingTree = this.facade.loadingTree;
    readonly loadingDetail = this.facade.loadingDetail;
    readonly loadingChildren = this.facade.loadingChildren;
    readonly saving = this.facade.saving;
    ministryOptions = computed(() => this.ministryOptionsState());
    private readonly ministryOptionsState = signal(MINISTRY_OPTIONS);

    ngOnInit(): void {
        this.facade.init();
        this.apDomainService.getByTypeActive('MINISTRY').subscribe({
            next: rows => {
                if (rows.length > 0) {
                    this.ministryOptionsState.set(rows.map(row => ({ value: row.code, label: row.name })));
                }
            },
        });
    }

    ngOnDestroy(): void { this.facade.destroy(); }

    goBack(): void { this.location.back(); }
    handleSelectGoods(event: { goods: GoodsTreeNode; category: GoodsCategoryTreeNode }): void { this.facade.selectGoods(event.goods, event.category); }
    handleSelectCategory(category: GoodsCategoryTreeNode): void { this.facade.selectCategory(category); }
    handleCreate(category?: GoodsCategoryTreeNode | null): void { this.facade.startCreate(category ?? this.selectedCategory()); }
    handleEdit(): void { this.facade.startEdit(); }
    handleCancel(isDirty: boolean): void { this.facade.cancel(isDirty); }
    handleSave(payload: GoodsSubmitPayload): void { this.facade.save(payload); }
    handleImport(): void { this.facade.openImportDialog(); }
    handleExport(): void { this.facade.exportExcel(); }
    handleDelete(): void { this.facade.deleteSelected(); }
    handleSearch(event: Event): void { this.facade.setKeyword((event.target as HTMLInputElement).value); }
    handleShowInactive(showInactive: boolean): void { this.facade.setShowInactive(showInactive); }
    handleSelectGoodsChild(child: GoodsChildDto): void { this.facade.selectGoodsChild(child); }
}