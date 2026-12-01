export interface StockMovementFilter {
  movementId?: number;
  keyword?: string;
  warehouseId?: number | null;
  goodsCategoryId?: number | null;
  goodsId?: number | null;
  movementType?: 'IMPORT' | 'EXPORT' | null;
  fromDate?: string | null;
  toDate?: string | null;
}
export interface StockMovement {
  id: number;
  warehouseId: number;
  goodsId: number;
  goodsCategoryName: string | null;
  goodsCode: string | null;
  goodsName: string | null;
  siteName: string | null;
  buildingName: string | null;
  compartmentName: string | null;
  lotName: string | null;
  quantity: number;
  uom: string | null;
  movementType: 'IMPORT' | 'EXPORT';
  movementDate: string;
  voucherId: number;
  voucherNo: string;
}
export interface StockMovementDocument {
  id: number;
  docTypeCode: string;
  docTypeName: string;
  docNo: string;
  docDate: string | null;
  creator: string | null;
}
