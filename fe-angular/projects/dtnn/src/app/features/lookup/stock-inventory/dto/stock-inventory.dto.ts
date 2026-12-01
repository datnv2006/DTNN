/** Một dòng vùng E — mirror `StockInventoryDto` (inventory-service). `totalQty = availableQty + holdQty` (BR1). */
export interface StockInventory {
  id: number;
  warehouseId: number | null;
  goodsId: number | null;
  goodsCategoryName: string | null;
  goodsCode: string | null;
  goodsName: string | null;
  branchName: string | null;
  siteName: string | null;
  buildingName: string | null;
  compartmentName: string | null;
  lotName: string | null;
  totalQty: number;
  availableQty: number;
  holdQty: number;
  uom: string | null;
  /** `GOODS.MANAGE_SERIAL = 1` — dòng mở được vùng F. */
  manageSerial: boolean;
}

/** Một serial vùng F — mirror `StockInventorySerialDto`. Ngày giữ nguyên chuỗi `yyyy-MM-dd` của API. */
export interface StockInventorySerial {
  id: number;
  serialNo: string;
  warrantyStartDate: string | null;
  warrantyEndDate: string | null;
  exportable: boolean;
  holdReason: string | null;
}

/** Ba chiều lọc giao nhau (BR9). */
export interface StockInventoryCriteria {
  keyword?: string;
  warehouseId?: number | null;
  goodsIds?: number[];
}

export interface StockInventoryPageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

/** `GET /category/api/warehouse/tree`. */
export interface WarehouseTreeNodeDto {
  id: number;
  code: string | null;
  name: string;
  whLevel: string;
  parentId: number | null;
  children?: WarehouseTreeNodeDto[];
}

/** `GET /category/api/goods/tree` — gốc là Loại hàng, con là mặt hàng/quy cách. */
export interface GoodsTreeNodeDto {
  id: number;
  code: string | null;
  name: string;
  children?: GoodsTreeNodeDto[];
}

export interface GoodsCategoryTreeDto {
  id: number;
  code: string | null;
  name: string;
  goodsList?: GoodsTreeNodeDto[];
}
