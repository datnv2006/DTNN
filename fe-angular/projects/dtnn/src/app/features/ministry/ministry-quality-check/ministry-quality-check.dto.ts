export interface MinistryQualityCheckDto {
  checkId: number;
  ministryCode: string | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  warehouseId: number | null;
  inspectionKind: string | null;
  checkDate: string | null;
  inspectorName: string | null;
  minutesNo: string | null;
  checkResult: string | null;
  statusDesc: string | null;
  note: string | null;
}

export interface MinistryQualityCheckFilter {
  keyword: string;
  ministryCode: string;
  goodsCategoryId: number | null;
  goodsId: number | null;
  warehouseId: number | null;
  inspectionKind: string;
  checkDateFrom: string;
  checkDateTo: string;
  inspectorName: string;
  minutesNo: string;
  checkResult: string;
  statusDesc: string;
}

export interface MinistryQualityCheckPageResponse {
  content: MinistryQualityCheckDto[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

export interface MinistryGoodsCategoryOption {
  value?: number | null;
  label?: string | null;
  code?: string | null;
  id?: number | null;
  goodsCategoryId?: number | null;
  categoryCode?: string | null;
  categoryName?: string | null;
  goodsCategoryName?: string | null;
  goodsClassName?: string | null;
}

export interface MinistryGoodsOption {
  value?: number | null;
  label?: string | null;
  id?: number | null;
  goodsId?: number | null;
  code?: string | null;
  goodsCode?: string | null;
  name?: string | null;
  goodsName?: string | null;
}

export interface MinistryWarehouseOption {
  value?: number | null;
  label?: string | null;
  code?: string | null;
  id?: number | null;
  warehouseId?: number | null;
  warehouseCode?: string | null;
  warehouseLabel?: string | null;
  name?: string | null;
  warehouseName?: string | null;
  whCode?: string | null;
  whName?: string | null;
}
