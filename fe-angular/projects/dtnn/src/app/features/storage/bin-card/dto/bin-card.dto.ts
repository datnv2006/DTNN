import type { BinCardDialogMode, BinCardSubmitRequest } from './bin-card-common.dto';

/**
 * Kiểu của màn **Thẻ kho** (Lưu kho, mẫu S21-H). Tên field giữ ĐÚNG tên DTO Java
 * (`BinCardDto` / `BinCardLineDto` / `BinCardVoucherDto` của `import-service`).
 */

/** Loại phiếu = `STOCK_VOUCHER.DIRECTION`. */
export type BinCardDirection = 'IMPORT' | 'EXPORT';

/** Một dòng "Bảng chi tiết" — hàng hóa của phiếu, readonly. */
export interface BinCardLine {
  ledgerId?: number | null;
  goodsId?: number | null;
  goodsName: string | null;
  goodsCode: string | null;
  uom: string | null;
  unitPrice: number | null;
  /** Số lượng nhập/xuất */
  qty: number | null;
  /** Tồn sau phát sinh */
  stockQty: number | null;
}

/** Phiếu nguồn của thẻ (dựng từ bản ghi) — các ô readonly + Bảng chi tiết + bản in đọc từ đây. */
export interface BinCardVoucher {
  voucherId: number;
  voucherNo: string;
  direction: BinCardDirection;
  /** `yyyy-MM-dd` */
  voucherDate?: string | null;
  voucherIoDate?: string | null;
  contractNo?: string | null;
  contractDate?: string | null;
  warehouseId?: number | null;
  unitPrice?: number | null;
  lines: BinCardLine[];
}

/** Một thẻ kho như backend trả về (kèm field chỉ đọc suy từ phiếu / cây kho). */
export interface BinCardRecord {
  /** Alias của `stockCardId` — base facade/bảng chọn nhiều dòng cần `id`. */
  id: number;
  stockCardId: number;
  cardNo?: string | null;
  /** `yyyy-MM-dd` */
  cardDate?: string | null;
  /** Lô, hoặc Ngăn khi bỏ trống Lô */
  warehouseId?: number | null;
  voucherDirection?: BinCardDirection | null;
  voucherNo?: string | null;
  /** Mặt hàng của dòng đầu trên thẻ — chỉ đọc */
  goodsId?: number | null;
  /** Thủ kho — BE lấy `WAREHOUSE.KEEPER` của Nhà kho khi lưu */
  keeper?: string | null;
  description?: string | null;
  unitPrice?: number | null;
  approvalStatus?: string | null;
  /**
   * BE tính: người đang đăng nhập được Hủy không — chỉ người đã Phê duyệt gần nhất (quy-uoc-ql-nk.md); thẻ chưa ghi
   * người duyệt (trình duyệt bên ngoài / duyệt trước 28/10) thì ai cũng Hủy được, như prototype.
   */
  cancellable?: boolean | null;
  lines: BinCardLine[];

  goodsCategoryId?: number | null;
  voucherId?: number | null;
  voucherDate?: string | null;
  voucherIoDate?: string | null;
  contractNo?: string | null;
  contractDate?: string | null;

  branchName?: string | null;
  siteName?: string | null;
  buildingName?: string | null;
  compartmentName?: string | null;
  lotName?: string | null;
  siteId?: number | null;
  buildingId?: number | null;
  compartmentId?: number | null;
  lotId?: number | null;
  goodsName?: string | null;
  uom?: string | null;
  qty?: number | null;
  stockQty?: number | null;
  /** Mã QHNS của Chi cục */
  budgetRelCode?: string | null;

  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Payload create/update — dòng chi tiết, đơn giá, ngày phiếu… backend tự lấy theo phiếu. */
/** Kết quả Tổng hợp thẻ — hai danh sách rỗng = không có phiếu nào cần tổng hợp. */
export interface BinCardSummary {
  createdVoucherNos: string[];
  /** Phiếu không lập được thẻ (không quy về đúng một ngăn/lô, thiếu đơn giá…) kèm lý do. */
  skipped: { voucherNo: string; reason: string }[];
}

/** Sửa thẻ — chỉ Diễn giải (the-kho.md §Chỉnh sửa); mọi trường khác backend giữ theo phiếu nguồn. */
export interface BinCardRequest {
  stockCardId?: number | null;
  description: string | null;
}

export interface BinCardSearchCriteria {
  goodsCategoryId?: number | null;
  keyword?: string | null;
  goodsName?: string | null;
  voucherDirection?: string | null;
  voucherNo?: string | null;
  approvalStatus?: string | null;
  /** `yyyy-MM-dd` */
  cardDateFrom?: string | null;
  cardDateTo?: string | null;
}

/** Dữ liệu truyền xuống trang chi tiết. */
export interface BinCardFormData {
  mode: BinCardDialogMode;
  goodsCategoryId: number | null;
  editData?: BinCardRecord;
}

/**
 * Kết quả `saved`. "Lưu và gửi duyệt" chọn hình thức trình ký TRƯỚC rồi mới lưu (the-kho.md:134) nên
 * kết quả của popup đi kèm ở `submit` — facade gửi duyệt ngay sau khi lưu xong.
 */
export interface BinCardSavedResult {
  record: BinCardRecord | null;
  savedMode: 'add' | 'edit';
  submit?: BinCardSubmitRequest & { file: File | null };
}

/** Dữ liệu bản in S21-H — dựng từ bản ghi đã lưu hoặc từ form đang nhập. */
export interface BinCardPrintData {
  branchName: string;
  siteName: string;
  buildingName: string;
  compartmentName: string;
  lotName: string;
  /** Mã QHNS của Chi cục */
  budgetRelCode: string | null;
  cardDate: string | null;
  voucherDirection: BinCardDirection | null;
  voucherNo: string | null;
  voucherDate: string | null;
  voucherIoDate: string | null;
  contractNo: string | null;
  contractDate: string | null;
  description: string | null;
  /** Thủ kho — thẻ đã lưu lấy từ bản ghi, thẻ chưa lưu lấy qua `printInfo` */
  keeper: string | null;
  lines: BinCardLine[];
  /** Có giá trị = hiện PDF backend sinh/lưu thay cho bản dựng HTML */
  pdfBlob?: Blob | null;
}

/** Mã QHNS + Thủ kho suy từ Ngăn/Lô (`GET /bin-card/print-info`). */
export interface BinCardPrintInfo {
  budgetRelCode?: string | null;
  keeper?: string | null;
}
