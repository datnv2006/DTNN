export const GOODS_REQUEST_ID = {

    SEARCH: 'GOODS_SEARCH',
    CREATE: 'GOODS_CREATE',
    UPDATE: 'GOODSE_UPDATE',
    DELETE: 'GOODS_DELETE',
    GET_GOODS_DETAIL: 'GET_GOODS_DETAIL',
    GET_CHILDREN: 'GET_GOODS_CHILDREN',
    GET_TREE: 'GET_TREE',
    EXPORT_EXCEL: 'GOODS_EXPORT_EXCEL',
    IMPORT_EXCEL: 'GOODS_IMPORT_EXCEL',
} as const;

export const GOODS_STATUS = {
    /** Bản ghi đang có hiệu lực. */
    active: 1,

    /** Bản ghi đã hết hiệu lực. */
    inactive: 0,
} as const;

export const GOODS_CATEGORY_OPTIONS = [
    { value: 'FOOD', label: 'Lương thực' },
    { value: 'SALT', label: 'Muối' },
    { value: 'FUEL', label: 'Nhiên liệu' },
    { value: 'MATERIAL', label: 'Vật tư, thiết bị' },
    { value: 'EXPLOSIVE', label: 'Vật liệu nổ công nghiệp' },
    { value: 'RESCUE', label: 'Vật tư, thiết bị cứu hộ' },
    { value: 'OTHER', label: 'Khác' },
];

export const UOM_OPTIONS = [
    { value: '', label: 'Không chọn' },
    { value: 'KG', label: 'kg' },
    { value: 'TAN', label: 'Tấn' },
    { value: 'CAI', label: 'Cái' },
    { value: 'BO', label: 'Bộ' },
    { value: 'M2', label: 'm²' },
    { value: 'LIT', label: 'Lít' },
    { value: 'BAO', label: 'Bao' },
];

export const MANAGING_LEVEL_OPTIONS = [
    { value: 'DEPT', label: 'Chi cục dự trữ' },
    { value: 'BRANCH', label: 'Cục dự trữ nhà nước' },
];

export const INSURANCE_GROUP_OPTIONS = [
    { value: '', label: '— Không chọn —' },
    { value: 'FOOD', label: 'Lương thực' },
    { value: 'SALT', label: 'Muối' },
    { value: 'FUEL', label: 'Nhiên liệu' },
    { value: 'MATERIAL', label: 'Vật tư, thiết bị' },
];

export const SCOPE_OPTIONS = [
    { value: 'GENERAL_RESERVE', label: 'TCDT' },
    { value: 'MINISTRY', label: 'Bộ, Ngành' },
];

export const STATUS_OPTIONS = [
    { value: 1, label: 'Hiệu lực' },
    { value: 0, label: 'Hết hiệu lực' },
];

export const MINISTRY_OPTIONS = [
    { value: 'BTC', label: 'BTC - Bộ Tài chính' },
    { value: 'BQP', label: 'BQP - Bộ Quốc phòng' },
    { value: 'BCT', label: 'BCT - Bộ Công Thương' },
];

export const REGULATION_TYPE_OPTIONS = [];

export const maxLength = { name: 255, code: 50, description: 1000 };
