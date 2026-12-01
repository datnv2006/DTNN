export type MinistryDirection = 'IMPORT' | 'EXPORT';

/** Một lựa chọn danh mục Bộ/Ngành; `label` dạng "Mã — Tên". */
export interface MinistryOption {
  id: number | null;
  code: string;
  name: string;
  label: string;
  /** Đơn vị tính — chỉ có ở tên hàng. */
  uom: string | null;
}

/** Một nút kho dưới gốc Bộ/Ngành; `label` là TÊN kho (FE ghép `Mã — Tên`). */
export interface MinistryWarehouseOption {
  value: number;
  label: string;
  code: string | null;
  /** Nút cha — có thì FE dựng cây, không có thì mọi nút nằm phẳng ở cấp gốc. */
  parentId?: number | null;
}

/** N = số ngày có hiệu lực, M = số ngày khóa sửa/hủy; mặc định 7. */
export interface MinistryParams {
  validDays: number;
  lockDays: number;
}
