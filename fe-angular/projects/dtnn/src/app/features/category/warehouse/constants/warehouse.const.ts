import type { WarehouseLevel } from '../dto/warehouse.dto';

/**
 * Mã nhận diện từng request.
 *
 * Đây không phải URL API. Project sử dụng request ID
 * để interceptor nhận biết từng loại request.
 */
export const WAREHOUSE_REQUEST_ID = {
    tree: 'WAREHOUSE_TREE',
    detail: 'WAREHOUSE_DETAIL',
    search: 'WAREHOUSE_SEARCH',
    create: 'WAREHOUSE_CREATE',
    update: 'WAREHOUSE_UPDATE',
    delete: 'WAREHOUSE_DELETE',
    attachmentList: 'WAREHOUSE_ATTACHMENT_LIST',
    attachmentUpload: 'WAREHOUSE_ATTACHMENT_UPLOAD',
    attachmentDownload: 'WAREHOUSE_ATTACHMENT_DOWNLOAD',
    attachmentDelete: 'WAREHOUSE_ATTACHMENT_DELETE',
    importTemplate: 'WAREHOUSE_IMPORT_TEMPLATE',
    importPreview: 'WAREHOUSE_IMPORT_PREVIEW',
    importApply: 'WAREHOUSE_IMPORT_APPLY',
    export: 'WAREHOUSE_EXPORT',
} as const;

/**
 * Mã chức năng để kiểm quyền (`*cdtnnHasPermission`).
 */
export const WAREHOUSE_PERMISSION = {
    CREATE: 'WAREHOUSE_CREATE',
    UPDATE: 'WAREHOUSE_UPDATE',
    DELETE: 'WAREHOUSE_DELETE',
    IMPORT: 'WAREHOUSE_IMPORT',
    EXPORT: 'WAREHOUSE_EXPORT',
    ATTACHMENT_UPLOAD: 'WAREHOUSE_ATTACHMENT_UPLOAD',
    ATTACHMENT_DOWNLOAD: 'WAREHOUSE_ATTACHMENT_DOWNLOAD',
    ATTACHMENT_DELETE: 'WAREHOUSE_ATTACHMENT_DELETE',
} as const;

/**
 * Trạng thái hiệu lực của bản ghi danh mục.
 */
export const WAREHOUSE_STATUS = {
    /** Bản ghi đang có hiệu lực. */
    active: 1,

    /** Bản ghi đã hết hiệu lực. */
    inactive: 0,
} as const;

/**
 * Khóa từ điển tương ứng với từng mã cấp.
 *
 * Dùng để dịch thẻ cấp trên cây và tiêu đề form theo ngôn ngữ hiện tại.
 */
export const WAREHOUSE_LEVEL_LABEL_KEY: Record<WarehouseLevel, string> = {
    ['DEPT']: 'warehouse.level.dept',
    ['BRANCH']: 'warehouse.level.branch',
    ['SITE']: 'warehouse.level.site',
    ['BUILDING']: 'warehouse.level.building',
    ['COMPARTMENT']: 'warehouse.level.compartment',
    ['LOT']: 'warehouse.level.lot',
};

/**
 * Xác định cấp con hợp lệ của node đang chọn.
 *
 * Ví dụ:
 * - Chọn Cục thì chỉ được thêm Chi cục.
 * - Chọn Điểm kho thì chỉ được thêm Nhà kho.
 * - Chọn Lô thì không còn cấp con.
 */
export const WAREHOUSE_CHILD_LEVEL: Partial<
    Record<WarehouseLevel, WarehouseLevel>
> = {
    ['DEPT']: 'BRANCH',
    ['BRANCH']: 'SITE',
    ['SITE']: 'BUILDING',
    ['BUILDING']: 'COMPARTMENT',
    ['COMPARTMENT']: 'LOT',
};

/**
 * Xác định cấp cha theo cấp hiện tại.
 *
 * Dùng cho nhãn "Tên cấp trên" ở cả chế độ thêm mới, xem và sửa;
 * không phụ thuộc parentNode đang trỏ vào node cha hay chính bản ghi hiện tại.
 */
export const WAREHOUSE_PARENT_LEVEL: Partial<
    Record<WarehouseLevel, WarehouseLevel>
> = {
    ['BRANCH']: 'DEPT',
    ['SITE']: 'BRANCH',
    ['BUILDING']: 'SITE',
    ['COMPARTMENT']: 'BUILDING',
    ['LOT']: 'COMPARTMENT',
};

/** Tùy chọn danh mục dùng chung lấy từ AP_DOMAIN. */
export interface WarehouseDomainOption {
    code: string;
    value: string;
    label: string;
}
