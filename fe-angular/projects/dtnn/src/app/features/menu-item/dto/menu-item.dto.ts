export interface MenuItemProcess {
  id?: number;
  menuCode?: string;
  /** `GOODS_CATEGORY.CATEGORY_CODE` — chỉ để chọn quy trình (cột `CATEGORY_CODE`, đổi từ GOODS_CLASS 29/09). */
  categoryCode?: string;
  method?: string;
  processKey: string;
  label?: string;
  sortOrder?: number;
  status?: number;
  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
}

export interface MenuItem {
  id: number;
  code: string;
  parentCode?: string | null;
  label: string;
  icon?: string | null;
  route?: string | null;
  docTypeCode?: string | null;
  docTypeName?: string | null;
  moduleCode: string;
  sortOrder: number;
  permission?: string | null;
  status: number;
  procs?: MenuItemProcess[];
  procCount?: number;
  /** Mục con — chỉ có ở API cây runtime `menu-item/tree`. */
  children?: MenuItem[];
  /** Cấp bậc trong cây (0: gốc, 1: con cấp 1, 2: cháu...). */
  level?: number;
  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
}

export interface MenuItemSearchCriteria {
  keyword?: string | null;
  code?: string | null;
  label?: string | null;
  moduleCode?: string | null;
  parentCode?: string | null;
  status?: number | null;
  rootOnly?: boolean | null;
}

export interface MenuItemSearchParams extends MenuItemSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface MenuItemPageResponse {
  content: MenuItem[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

export interface MenuItemSummary {
  totalItems: number;
  totalRoots: number;
  totalProcessItems: number;
  totalProcesses: number;
}

export type MenuItemDialogMode = 'add' | 'edit' | 'view';

export interface MenuItemFormDialogData {
  mode: MenuItemDialogMode;
  editData?: MenuItem;
  rootGroups?: MenuItem[];
  allItems?: MenuItem[];
}
