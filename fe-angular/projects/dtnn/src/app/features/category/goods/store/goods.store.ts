import { computed, Injectable, signal } from "@angular/core";
import { StoreBase } from "@core/base/store";
import { Goods, GoodsCategoryTreeNode, GoodsChildDto, GoodsFormMode, GoodsTreeNode } from "../dto/goods.dto";

@Injectable()
export class GoodsStore extends StoreBase {
    private readonly goodsTree = signal<GoodsCategoryTreeNode[]>([]);

    private readonly detail = signal<Goods | null>(null);

    private readonly goodsChildren = signal<GoodsChildDto[]>([]);

    private readonly loading = signal(false);

    private readonly selectedNode = signal<GoodsTreeNode | null>(null);
    private readonly selectedCategory = signal<GoodsCategoryTreeNode | null>(null);

    private readonly selectedGoods = signal<Goods | null>(null);

    private readonly mode =
        signal<GoodsFormMode>('view');

    private readonly keyword = signal('');

    private readonly showInactive = signal(false);

    private readonly loadingTree = signal(false);

    private readonly loadingDetail = signal(false);

    private readonly loadingChildren = signal(false);

    private readonly saving = signal(false);


    /** Node đang được chọn trên cây. */
    readonly getSelectedNode = computed(
        () => this.selectedNode(),
    );

    /** Thông tin chi tiết của node đang chọn. */
    readonly getSelectedGoods = computed(
        () => this.selectedGoods(),
    );
    readonly getSelectedCategory = computed(() => this.selectedCategory());

    readonly getGoodsChildren = computed(() => this.goodsChildren());

    /** Chế độ hiện tại của form. */
    readonly getMode = computed(
        () => this.mode(),
    );

    /** Từ khóa đang tìm kiếm. */
    readonly getKeyword = computed(
        () => this.keyword(),
    );

    /** Có đang hiển thị bản ghi hết hiệu lực không. */
    readonly getShowInactive = computed(
        () => this.showInactive(),
    );

    /** Cây có đang được tải không. */
    readonly getLoadingTree = computed(
        () => this.loadingTree(),
    );

    /** Chi tiết có đang được tải không. */
    readonly getLoadingDetail = computed(
        () => this.loadingDetail(),
    );

    readonly getLoadingChildren = computed(() => this.loadingChildren());

    /** Dữ liệu có đang được lưu không. */
    readonly getSaving = computed(
        () => this.saving(),
    );

    getGoodsTree = computed(() => this.goodsTree());

    getDetail = computed(() => this.detail());

    getLoading = computed(() => this.loading());

    setGoodsTree(tree: GoodsCategoryTreeNode[]): void {
        this.goodsTree.set(tree);
    }

    setDetail(detail: Goods | null): void {
        this.detail.set(detail);
    }

    setLoading(loading: boolean): void {
        this.loading.set(loading);
    }

    setSelectedNode(
        node: GoodsTreeNode | null,
    ): void {
        this.selectedNode.set(node);
    }

    setSelectedCategory(category: GoodsCategoryTreeNode | null): void { this.selectedCategory.set(category); }

    /**
     * Lưu thông tin chi tiết backend trả về.
     *
     * Truyền null khi:
     * - Chưa chọn node.
     * - Đang chuyển sang chế độ thêm mới.
     * - Không tải được chi tiết.
     */
    setSelectedGoods(
        goods: Goods | null,
    ): void {
        this.selectedGoods.set(goods);
    }

    setGoodsChildren(children: GoodsChildDto[]): void {
        this.goodsChildren.set(children);
    }

    setLoadingChildren(loading: boolean): void {
        this.loadingChildren.set(loading);
    }

    /**
     * Chuyển chế độ của form.
     */
    setMode(mode: GoodsFormMode): void {
        this.mode.set(mode);
    }

    /**
     * Cập nhật từ khóa tìm kiếm.
     */
    setKeyword(keyword: string): void {
        this.keyword.set(keyword);
    }

    /**
     * Cập nhật checkbox hiển thị hết hiệu lực.
     */
    setShowInactive(show: boolean): void {
        this.showInactive.set(show);
    }

    /**
     * Bật/tắt loading cây kho.
     */
    setLoadingTree(loading: boolean): void {
        this.loadingTree.set(loading);
    }

    /**
     * Bật/tắt loading chi tiết.
     */
    setLoadingDetail(loading: boolean): void {
        this.loadingDetail.set(loading);
    }

    /**
     * Bật/tắt trạng thái đang lưu.
     */
    setSaving(saving: boolean): void {
        this.saving.set(saving);
    }

    /*
     * =========================================================
     * CLEAR METHODS
     * =========================================================
     */

    /**
     * Xóa thông tin node đang chọn.
     *
     * Dùng khi:
     * - Người dùng bỏ chọn node.
     * - Node vừa bị xóa.
     * - Tải lại toàn bộ màn hình.
     */
    clearSelection(): void {
        this.selectedNode.set(null);
        this.selectedCategory.set(null);
        this.selectedGoods.set(null);
        this.goodsChildren.set([]);
        this.loadingChildren.set(false);
        this.mode.set('view');
    }

    /**
     * Đưa Store về trạng thái ban đầu.
     *
     * StoreBase bắt buộc các Store con phải triển khai reset().
     */
    override reset(): void {
        this.goodsTree.set([]);
        this.selectedNode.set(null);
        this.selectedCategory.set(null);
        this.selectedGoods.set(null);
        this.goodsChildren.set([]);
        this.mode.set('view');
        this.keyword.set('');
        this.showInactive.set(false);
        this.loadingTree.set(false);
        this.loadingDetail.set(false);
        this.loadingChildren.set(false);
        this.saving.set(false);

    }

    /** Chuẩn hóa để tìm kiếm không phân biệt hoa/thường và dấu tiếng Việt. */
    private normalize(value: string): string {
        return value
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .trim()
            .toUpperCase();
    }

}