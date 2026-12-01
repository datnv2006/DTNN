/**
 * Các cấp trong cây danh mục kho.
 *
 * Tài liệu nghiệp vụ yêu cầu sáu cấp:
 * Cục → Chi cục → Điểm kho → Nhà kho → Ngăn → Lô.
 *
 * Chú ý: backend hiện tại chưa có `BIN` trong LEVEL_ORDER.
 * Cần xác nhận lại với người phụ trách backend trước khi
 * triển khai chức năng thêm Ngăn và Lô.
 */
export type WarehouseLevel = 'DEPT' | 'BRANCH' | 'SITE' | 'BUILDING' | 'COMPARTMENT' | 'LOT';

/** Giới hạn độ dài dùng chung cho form thêm/sửa danh mục kho. */
export const WAREHOUSE_MAX_LENGTH = {
    code: 30,
    name: 255,
    address: 500,
    usageState: 30,
    structureType: 50,
    capacity: 50,
    techCondition: 20,
    keeper: 100,
    aisle: 50,
    lotOccupancy: 30,
    province: 100,
    preservationCondition: 2000,
    note: 2000,
} as const;

export interface WarehouseAttachment {
    id: number;
    warehouseId: number;
    fileName: string;
    contentType?: string | null;
    fileSize: number;
    createdBy?: string | null;
    createdAt?: string | null;
}

export interface WarehouseSavePayload {
    request: WarehouseRequest;
    files: File[];
}

export interface WarehouseImportResult {
    applied: boolean;
    totalRows: number;
    added: number;
    updated: number;
    skipped: number;
    warnings: string[];
    errors: string[];
    fileContent?: string;
    fileName?: string;
}

/**
 * Chế độ hoạt động của form bên phải.
 *
 * view: chỉ xem, tất cả trường bị khóa.
 * create: tạo mới, cho phép nhập dữ liệu.
 * edit: cập nhật bản ghi đang chọn.
 */
export type WarehouseFormMode = 'view' | 'create' | 'edit';

export interface WarehouseTreeNode {
    id: number;
    code: string;
    name: string;
    whLevel: WarehouseLevel;
    parentId: number | null;
    sortOrder: number | null;
    status: number;
    children: WarehouseTreeNode[];
}


/**
 * Thông tin đầy đủ của một kho.
 *
 * API tương ứng:
 * GET /category/api/warehouse/{id}
 *
 * Interface này được đối chiếu từ WarehouseDto.java
 * của backend.
 */
export interface Warehouse {
    id: number;
    code: string;
    name: string;

    parentId: number | null;
    parentName?: string | null;
    parentCode?: string | null;

    whLevel: WarehouseLevel;

    address?: string | null;
    gpsLongitude?: number | null;
    gpsLatitude?: number | null;

    usageState?: string | null;
    structureType?: string | null;
    buildArea?: number | null;
    designCapacity?: number | null;
    usableCapacity?: number | null;
    /** Legacy API field retained for compatibility with existing CAPACITY data. */
    capacity?: string | null;
    completionYear?: number | null;
    techCondition?: string | null;

    keeper?: string | null;
    aisle?: string | null;
    area?: number | null;
    lotOccupancy?: string | null;
    preservationCondition?: string | null;

    province?: string | null;
    note?: string | null;
    sortOrder?: number | null;
    status: number;

    createdAt?: string | null;
    createdBy?: string | null;
    updatedAt?: string | null;
    updatedBy?: string | null;
}


/**
 * Payload frontend gửi lên khi thêm hoặc sửa kho.
 *
 * Không chứa:
 * - parentName, parentCode
 * - createdAt, createdBy
 * - updatedAt, updatedBy
 *
 * Vì các trường này do backend quản lý.
 */
export interface WarehouseRequest {
    /**
     * Khi tạo mới không có id.
     * Khi cập nhật bắt buộc phải có id.
     */
    id?: number;

    code: string;
    name: string;
    parentId: number | null;
    whLevel: WarehouseLevel;

    address?: string | null;
    gpsLongitude?: number | null;
    gpsLatitude?: number | null;

    usageState?: string | null;
    structureType?: string | null;
    buildArea?: number | null;
    designCapacity?: number | null;
    usableCapacity?: number | null;
    /** Legacy API field retained for compatibility with existing CAPACITY data. */
    capacity?: string | null;
    completionYear?: number | null;
    techCondition?: string | null;

    keeper?: string | null;
    aisle?: string | null;
    area?: number | null;
    lotOccupancy?: string | null;
    preservationCondition?: string | null;

    province?: string | null;
    note?: string | null;
    sortOrder?: number | null;
    status: number;
}


/** 
* Các điều kiện tìm kiếm backend hỗ trợ.
 */
export interface WarehouseSearchCriteria {
    code?: string;
    name?: string;
    whLevel?: WarehouseLevel;
    status?: number;
    keyword?: string;
}

/**
 * Điều kiện tìm kiếm kèm phân trang và sắp xếp.
 */
export interface WarehouseSearchParams
    extends WarehouseSearchCriteria {
    /**
     * API Warehouse dùng page bắt đầu từ 1.
     * Ví dụ trang đầu tiên gửi page = 1.
     */
    page: number;

    /** Số bản ghi trên một trang. */
    pageSize: number;

    /** Tên field cần sắp xếp. */
    sortField?: string;

    /** ASC hoặc DESC. */
    sortDirection?: string;
}

/**
 * Response phân trang backend trả về.
 */
export interface WarehousePageResponse {
    content: Warehouse[];
    totalElements: number;
    totalPages: number;
    pageNumber: number;
    pageSize: number;
    numberOfElements: number;
}
