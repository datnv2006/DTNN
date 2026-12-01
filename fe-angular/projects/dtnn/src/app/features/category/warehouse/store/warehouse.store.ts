import {
    computed,
    Injectable,
    signal,
} from '@angular/core';

import { StoreBase } from '@core/base/store';

import type {
    Warehouse,
    WarehouseFormMode,
    WarehouseImportResult,
    WarehouseLevel,
    WarehouseTreeNode,
} from '../dto/warehouse.dto';
import { WAREHOUSE_STATUS } from '../constants/warehouse.const';

/**
 * Store quản lý toàn bộ trạng thái của màn Danh mục kho.
 *
 * Store chỉ có nhiệm vụ:
 * - Lưu state.
 * - Cung cấp state cho component đọc.
 * - Cập nhật hoặc reset state.
 *
 * Store không:
 * - Gọi API.
 * - Hiển thị toast.
 * - Điều khiển router.
 */
@Injectable()
export class WarehouseStore extends StoreBase {
    /** Preview nhập Excel đang chờ người dùng xác nhận ghi dữ liệu. */
    private readonly importPreview = signal<{
        level: WarehouseLevel;
        file: File;
        result: WarehouseImportResult;
    } | null>(null);

    /**
     * Toàn bộ cây kho backend trả về.
     *
     * Đây là signal private nên component không thể
     * gọi treeNodes.set(...) trực tiếp.
     */
    private readonly treeNodes =
        signal<WarehouseTreeNode[]>([]);

    /**
     * Node đang được chọn trên cây.
     *
     * Đây là dữ liệu rút gọn của cây, không phải
     * thông tin Warehouse đầy đủ.
     */
    private readonly selectedNode =
        signal<WarehouseTreeNode | null>(null);

    /**
     * Thông tin đầy đủ của node đang xem.
     *
     * Dữ liệu này lấy từ:
     * GET /warehouse/{id}
     */
    private readonly selectedWarehouse =
        signal<Warehouse | null>(null);

    /** Chế độ hoạt động của form bên phải. */
    private readonly mode =
        signal<WarehouseFormMode>('view');

    /** Từ khóa người dùng nhập vào ô tìm kiếm. */
    private readonly keyword = signal('');

    /** Trạng thái checkbox hiển thị thêm các bản ghi hết hiệu lực. */
    private readonly showInactive = signal(false);

    /** true khi đang gọi API lấy cây kho. */
    private readonly loadingTree = signal(false);

    /** true khi đang gọi API lấy chi tiết một node. */
    private readonly loadingDetail = signal(false);

    /** true khi đang gọi API thêm hoặc cập nhật. */
    private readonly saving = signal(false);

    /*
     * =========================================================
     * COMPUTED STATE
     * =========================================================
     */

    /** Danh sách node của cây kho. */
    readonly getTreeNodes = computed(
        () => this.treeNodes(),
    );

    /** Cây đã lọc theo từ khóa và tùy chọn hiển thị bản ghi hết hiệu lực. */
    readonly getFilteredTreeNodes = computed(() => {
        const keyword = this.normalize(this.keyword());
        const showInactive = this.showInactive();

        const filterNodes = (
            nodes: WarehouseTreeNode[],
        ): WarehouseTreeNode[] => nodes.flatMap((node) => {
            const children = filterNodes(node.children ?? []);
            const active =
                showInactive || node.status === WAREHOUSE_STATUS.active;
            const matches =
                !keyword ||
                this.normalize(node.code).includes(keyword) ||
                this.normalize(node.name).includes(keyword);

            // Giữ node cha nếu một node con khớp để cây không mất đường dẫn.
            return active && (matches || children.length > 0)
                ? [{ ...node, children }]
                : [];
        });

        return filterNodes(this.treeNodes());
    });

    /** Node đang được chọn trên cây. */
    readonly getSelectedNode = computed(
        () => this.selectedNode(),
    );

    /** Thông tin chi tiết của node đang chọn. */
    readonly getSelectedWarehouse = computed(
        () => this.selectedWarehouse(),
    );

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

    /** Dữ liệu có đang được lưu không. */
    readonly getSaving = computed(
        () => this.saving(),
    );

    /** Kết quả kiểm tra file và file gốc dùng khi người dùng xác nhận nhập. */
    readonly getImportPreview = computed(
        () => this.importPreview(),
    );

    /**
     * Cho biết form đang ở chế độ chỉ xem.
     *
     * Component có thể dùng:
     * @if (store.isViewMode()) { ... }
     */
    readonly isViewMode = computed(
        () => this.mode() === 'view',
    );

    /**
     * Cho biết form đang ở chế độ thêm mới.
     */
    readonly isCreateMode = computed(
        () => this.mode() === 'create',
    );

    /**
     * Cho biết form đang ở chế độ cập nhật.
     */
    readonly isEditMode = computed(
        () => this.mode() === 'edit',
    );

    /*
     * =========================================================
     * SETTERS
     * =========================================================
     *
     * Facade sử dụng các method này để cập nhật Store.
     */

    /**
     * Lưu cây kho backend trả về.
     *
     * @param nodes Danh sách node gốc của cây.
     */
    setTreeNodes(nodes: WarehouseTreeNode[]): void {
        this.treeNodes.set(nodes);
    }

    /**
     * Lưu node được người dùng chọn trên cây.
     *
     * Truyền null khi cần bỏ chọn node.
     */
    setSelectedNode(
        node: WarehouseTreeNode | null,
    ): void {
        this.selectedNode.set(node);
    }

    /**
     * Lưu thông tin chi tiết backend trả về.
     *
     * Truyền null khi:
     * - Chưa chọn node.
     * - Đang chuyển sang chế độ thêm mới.
     * - Không tải được chi tiết.
     */
    setSelectedWarehouse(
        warehouse: Warehouse | null,
    ): void {
        this.selectedWarehouse.set(warehouse);
    }

    /**
     * Chuyển chế độ của form.
     */
    setMode(mode: WarehouseFormMode): void {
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

    setImportPreview(
        preview: { level: WarehouseLevel; file: File; result: WarehouseImportResult } | null,
    ): void {
        this.importPreview.set(preview);
    }

    clearImportPreview(): void {
        this.importPreview.set(null);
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
        this.selectedWarehouse.set(null);
        this.mode.set('view');
    }

    /**
     * Đưa Store về trạng thái ban đầu.
     *
     * StoreBase bắt buộc các Store con phải triển khai reset().
     */
    override reset(): void {
        this.treeNodes.set([]);
        this.selectedNode.set(null);
        this.selectedWarehouse.set(null);
        this.mode.set('view');
        this.keyword.set('');
        this.showInactive.set(false);
        this.loadingTree.set(false);
        this.loadingDetail.set(false);
        this.saving.set(false);
        this.importPreview.set(null);
    }

    /** Chuẩn hóa để tìm kiếm không phân biệt hoa/thường, giữ nguyên dấu tiếng Việt. */
    private normalize(value: string): string {
        return (value ?? '')
            .trim()
            .toUpperCase();
    }
}
