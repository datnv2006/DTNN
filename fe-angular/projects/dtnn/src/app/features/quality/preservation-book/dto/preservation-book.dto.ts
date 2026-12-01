import type {
  QualityApprovalStatus,
  QualityDialogMode,
  QualityPagingParams,
  QualitySubmitRequest,
} from '../../shared/dto/quality-common.dto';

/**
 * Sổ theo dõi bảo quản — Mẫu M05-HD (`PRESERVATION_BOOK`).
 *
 * Trang bìa lưu MỘT nút kho lá (`warehouseId` = Lô/Ngăn); Điểm kho và Kho SUY NGƯỢC qua
 * `PARENT_ID` của cây kho — đúng map DB của hanx
 * (`PRESERVATION_BOOK.WAREHOUSE_ID ▸ WAREHOUSE (đi lên PARENT_ID tới WH_LEVEL=SITE/BUILDING)`).
 * Vì vậy DTO không có `siteId`/`buildingId`: hai ô đó là ô CHỌN trên form, không phải dữ liệu lưu.
 */
export interface PreservationBook {
  id: number;
  /** Số quyết định nhập — ô dẫn của bản 06/10–13/10, nay chỉ còn ở sổ lập trước 14/10 (đọc được, không còn nhập). */
  decisionNo?: string | null;
  /** Số hợp đồng — ô dẫn trang bìa, bắt buộc (BA 14/10, câu 16). Chọn → tự điền Loại hàng + Tên hàng + 4 ô tách. */
  contractNo?: string | null;
  /** Số sổ — backend sinh theo quy tắc Danh mục chứng từ, dạng `STD-0001-2026-CCKVX-QLCL`. */
  bookNo?: string | null;
  warehouseId?: number | null;
  branchName?: string | null;
  siteName?: string | null;
  buildingName?: string | null;
  /** Ngăn + Lô ghép một chuỗi — tiêu đề panel nhật ký và bản in M05-HD. */
  binName?: string | null;
  /** Cột "Ngăn" / "Lô" tách riêng (đặc tả 30/09). */
  compartmentName?: string | null;
  lotName?: string | null;
  /** Id các cấp vị trí kho — CHỈ ĐỌC, để form Sửa đổ lại cascade. */
  siteId?: number | null;
  buildingId?: number | null;
  compartmentId?: number | null;
  lotId?: number | null;
  /** Lô hàng tồn gắn với sổ. */
  inventoryLotId?: number | null;
  goodsId?: number | null;
  goodsName?: string | null;
  goodsCategoryId?: number | null;
  goodsCategoryName?: string | null;
  /** Năm sản xuất / Xuất xứ / Mùa vụ theo dòng hàng của hợp đồng — CHỈ ĐỌC (`SYNC_CONTRACT_GOODS`). */
  manufactureYear?: number | null;
  origin?: string | null;
  cropSeason?: string | null;
  keeperUserId?: number | null;
  keeper?: string | null;
  /** Cán bộ kiểm tra — backend tự điền theo tài khoản lập sổ, CHỈ ĐỌC (đặc tả 12/10). */
  inspectorUserId?: number | null;
  inspector?: string | null;
  qty?: number | null;
  uom?: string | null;
  /** Thời gian nhập kho từ — đến. */
  importFromDate?: string | null;
  importToDate?: string | null;
  /** Quy cách phẩm chất. */
  qualitySpec?: string | null;
  preservationMethod?: string | null;
  approvalStatus?: QualityApprovalStatus | null;
  /** Người đăng nhập đang là người được giao bước ký chờ xử lý — CHỈ ĐỌC, quyết định hiện Phê duyệt/Từ chối. */
  canSign?: boolean | null;
  /** Cảnh báo backend kèm kết quả (vd ký xong nhưng còn lưu ý) — CHỈ ĐỌC. */
  warning?: string | null;
  /** Chân ký vừa được ghi nhận ở lần Phê duyệt (vd "Thủ kho") — chỉ có trong kết quả Phê duyệt. */
  signedStepName?: string | null;
  /** `INTERNAL` = gửi duyệt trong hệ thống, `EXTERNAL` = văn bản đã duyệt bên ngoài. */
  signSubmitMode?: string | null;
  extApprovalNo?: string | null;
  extApprovalDate?: string | null;
  note?: string | null;
  /** Trạng thái sổ: `chua-mo` / `da-mo` / `da-dong` — đổi qua Đóng sổ / Mở lại sổ. */
  logStatus?: PreservationLogStatus | null;
  /** Ngày mở sổ = ngày bìa sổ được duyệt — CHỈ ĐỌC, backend tính (chữ ký cuối / Ngày phê duyệt bên ngoài). */
  openedDate?: string | null;
  closedAt?: string | null;
  reopenedAt?: string | null;
  /**
   * Sổ Đã đóng mà đã có sổ hiệu lực KHÁC cho cùng lô/ngăn/kho + mặt hàng — CHỈ ĐỌC, backend tính ở danh sách và màn Xem.
   * Bật thì ẨN nút "Mở lại sổ" (md dòng 49, 147).
   */
  reopenBlocked?: boolean | null;
  /** Số lần ghi chép — sổ đã có ghi chép thì không được xóa. */
  logCount?: number | null;
  /** Tổng số BB/phiếu (DOC_HEADER + PRESERVATION_LOG) theo đặc tả tra-cuu-nhat-ky-bao-quan.md:142. */
  totalDocCount?: number | null;
  /** Lý do từ chối mới nhất — CHỈ ĐỌC, backend đọc từ `DOC_STATUS_LOG.REASON`. */
  rejectReason?: string | null;
  /**
   * "Bảng chữ ký" 4 ô của bìa sổ (THỦ KHO · TRƯỞNG ĐIỂM KHO · TRƯỞNG PHÒNG KTBQ · CHI CỤC TRƯỞNG) — CHỈ ĐỌC, luôn đủ 4 ô theo
   * thứ tự bản in. Sổ Đã duyệt từ trước (chưa ghi nhận từng chân) trả đủ 4 ô đã ký, không có họ tên.
   */
  signSlots?: PreservationBookSignSlot[] | null;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
  logs?: PreservationLog[];
}

export type PreservationLogStatus = 'chua-mo' | 'da-mo' | 'da-dong';

/** Một ô của Bảng chữ ký bìa sổ: SIGNED (đã ký số) · REJECTED (bị Từ chối) · PENDING (chưa ký). */
export interface PreservationBookSignSlot {
  /** Khóa bước ký: thuKho · truongDiemKho · truongPhongKtbq · ktChiCucTruong. */
  role: string;
  status: 'SIGNED' | 'REJECTED' | 'PENDING';
  signerName?: string | null;
  signedAt?: string | null;
}

/** Trạng thái một dòng nhật ký (đặc tả 12/10): chỉ Đã duyệt / Đã hủy. */
export type PreservationLogRowStatus = 'DA_DUYET' | 'DA_HUY';

/** Loại kiểm tra của một lần ghi — mã `AP_DOMAIN TYPE=CHECK_TYPE`. */
export type PreservationCheckType = 'NGAY' | 'TUAN' | 'THANG' | 'QUY' | 'NAM' | 'DOT_XUAT';

/**
 * Một lần ghi chép bảo quản (`PRESERVATION_LOG`) — trang 2–3 của mẫu M05-HD.
 *
 * Cột trên lưới theo đặc tả 30/09: Ngày kiểm tra · Loại kiểm tra · Người thực hiện · Nội dung kiểm
 * tra · Ghi chú & Cảnh báo. Kết quả từng chỉ tiêu nằm ở `items`.
 */
export interface PreservationLog {
  id?: number;
  bookId?: number;
  /** Ngày GIỜ kiểm tra, ISO `yyyy-MM-ddTHH:mm:ss`. */
  logDate?: string | null;
  checkType?: PreservationCheckType | null;
  content?: string | null;
  performer?: string | null;
  /** Chức danh / vị trí người thực hiện. */
  performerPosition?: string | null;
  /** Tóm tắt backend tự tính, vd "8/9 chỉ tiêu đạt". */
  result?: string | null;
  /** Ghi chú / nhận xét của cán bộ kiểm tra. */
  note?: string | null;
  /** Kết quả xử lý sự cố — CHỈ ĐỌC, nhập ở popup "Nhập kết quả xử lý sự cố". */
  incidentHandling?: string | null;
  /** Ô "Có sự cố" người dùng tick ở popup Ghi chép (đặc tả 21/10) — gửi khi Thêm/Sửa ghi chép. */
  hasIncident?: boolean | null;
  /** Phạm vi xử lý — CHỈ ĐỌC. */
  incidentScope?: PreservationIncidentScope | null;
  /** Hình thức trình cấp trên (khi Ngoài thẩm quyền Chi cục) — CHỈ ĐỌC. */
  incidentSubmitForm?: PreservationIncidentSubmitForm | null;
  /**
   * Đối tượng có sự cố — CHỈ Sổ Vật tư - thiết bị, CHỈ ĐỌC (nhập ở popup "Nhập kết quả xử lý sự cố", So-bao-quan.md 28/10).
   * null = chưa nhập kết quả xử lý hoặc sổ Lương thực / Muối.
   */
  incidentTarget?: PreservationIncidentTarget | null;
  /** Id phụ kiện có sự cố (khi `incidentTarget = ACCESSORY`) — CHỈ ĐỌC. */
  incidentAccessoryId?: number | null;
  /** "Tên (Mã)" phụ kiện lưu sẵn lúc nhập — hiện cả khi phụ kiện sau đó hết hiệu lực. CHỈ ĐỌC. */
  incidentAccessoryName?: string | null;
  /** Số lượng hàng hóa / phụ kiện có sự cố — CHỈ ĐỌC. */
  incidentQty?: number | null;
  /** Trạng thái xử lý — CHỈ ĐỌC: không có sự cố = null. */
  incidentStatus?: PreservationIncidentStatus | null;
  incidentResolvedAt?: string | null;
  incidentResolvedBy?: string | null;
  /** File tài liệu đính kèm kết quả xử lý — CHỈ ĐỌC. */
  incidentFiles?: PreservationIncidentFile[] | null;
  items?: PreservationLogItem[];
  /** Đã ký số chưa (`DOC_SIGNATURE`, OWNER_TABLE='PRESERVATION_LOG') — CHỈ ĐỌC, ký qua API riêng. */
  signed?: boolean | null;
  /** Họ tên người ký — cột "Ký và ghi tên" của bản in. */
  signerName?: string | null;
  signedAt?: string | null;
  /**
   * Mã PIN ký số — CHỈ GHI: đặc tả 12/10 "Bắt buộc đã ký số mới cho lưu", backend ký cùng lúc lưu và không
   * lưu PIN. Modal Ghi chép điền khi bấm "Ký số ngay".
   */
  pin?: string | null;
  /** Trạng thái dòng nhật ký — CHỈ ĐỌC: `DA_DUYET` (đã ký = đã lưu) hoặc `DA_HUY` (đã hủy). */
  status?: PreservationLogRowStatus | null;
  /** Lý do hủy — có khi Đã hủy. */
  cancelReason?: string | null;
  cancelledBy?: string | null;
  cancelledAt?: string | null;
  /** CHỈ ở client: dòng đã lưu nhưng vừa sửa, cần gửi lại khi Lưu sổ. */
  dirty?: boolean;
}

/** Phạm vi xử lý sự cố: Trong / Ngoài thẩm quyền Chi cục. */
export type PreservationIncidentScope = 'IN_AUTHORITY' | 'OUT_AUTHORITY';
/** Hình thức trình cấp trên: Tờ trình / Công văn. */
export type PreservationIncidentSubmitForm = 'TO_TRINH' | 'CONG_VAN';
/** Đối tượng có sự cố của Sổ Vật tư - thiết bị: chính Hàng hóa của sổ / một Phụ kiện của hàng hóa. */
export type PreservationIncidentTarget = 'GOODS' | 'ACCESSORY';
/** Trạng thái xử lý của dòng có sự cố: Đang xử lý (chưa nhập kết quả) / Đã xử lý. */
export type PreservationIncidentStatus = 'DANG_XU_LY' | 'DA_XU_LY';

/** Một file đính kèm kết quả xử lý sự cố (`DOCUMENT` gắn vào dòng nhật ký). */
export interface PreservationIncidentFile {
  documentId: number;
  fileId?: number | null;
  fileName?: string | null;
  fileSize?: number | null;
}

/** Body API Lưu kết quả xử lý sự cố — `documentIds` là TOÀN BỘ file sau khi sửa (id vắng mặt bị gỡ). */
export interface PreservationIncidentRequest {
  /**
   * Khối "Đối tượng có sự cố" — CHỈ gửi với Sổ Vật tư - thiết bị. Sổ Lương thực / Muối KHÔNG gửi 4 trường này (BE lưu null).
   */
  incidentTarget?: PreservationIncidentTarget | null;
  /** Bắt buộc khi `incidentTarget = ACCESSORY`. */
  incidentAccessoryId?: number | null;
  /** "Tên (Mã)" phụ kiện đã chọn — BE lưu sẵn để phụ kiện hết hiệu lực vẫn hiện. */
  incidentAccessoryName?: string | null;
  /** Không bắt buộc; có nhập thì là số nguyên > 0. */
  incidentQty?: number | null;
  incidentScope: PreservationIncidentScope;
  incidentSubmitForm: PreservationIncidentSubmitForm | null;
  incidentHandling: string;
  documentIds: number[];
}

/**
 * Một phụ kiện chọn được ở ô "Phụ kiện" của popup Nhập kết quả xử lý sự cố — nguồn là "Danh sách bộ phận/phụ kiện" (tab Phụ
 * kiện, chỉ phụ kiện còn Hiệu lực). Danh mục đó CHƯA có trong BE/FE/DB nên hiện chưa có dòng nào (xem `accessoryOptions`).
 */
export interface PreservationAccessoryOption {
  id: number;
  code?: string | null;
  name: string;
}

/** Dữ liệu popup "Nhập kết quả xử lý sự cố". */
export interface PreservationIncidentDialogData {
  log: PreservationLog;
  /**
   * Sổ Vật tư - thiết bị: popup có thêm khối đầu Đối tượng có sự cố / Phụ kiện / Số lượng (So-bao-quan.md 28/10); sổ Lương
   * thực / Muối: không có khối này.
   */
  showAccessoryBlock?: boolean;
  /** Danh sách phụ kiện chọn được cho hàng hóa của sổ — truyền HÀM vì service của màn khai ở route (như `save`). */
  loadAccessories?: () => import('rxjs').Observable<PreservationAccessoryOption[]>;
  /** Upload 1 file → `documentId`. Truyền hàm: service của màn khai ở route, popup mở qua dialog gốc không thấy. */
  uploadFile: (file: File) => import('rxjs').Observable<number>;
  /** Lưu kết quả (đã có `documentIds`) → dòng nhật ký sau khi lưu. */
  save: (body: PreservationIncidentRequest) => import('rxjs').Observable<PreservationLog>;
  /** Xem/tải file đã đính kèm. */
  openFile: (file: PreservationIncidentFile) => void;
}

/** Kết quả một chỉ tiêu trong lần ghi (`PRESERVATION_LOG_ITEM`) — bản chụp bộ chỉ tiêu lúc ghi. */
export interface PreservationLogItem {
  id?: number;
  criteriaId?: number | null;
  seqNo?: number | null;
  /** `CAM_QUAN` / `KY_THUAT` / `HOA_LY` / `DIEU_KIEN_BQ`. */
  indicatorType?: string | null;
  criteriaName?: string | null;
  measureUnit?: string | null;
  requirement?: string | null;
  measuredValue?: string | null;
  iotValue?: string | null;
  iotAt?: string | null;
  /** Đạt 1 / Không đạt 0; null = chưa tích. */
  isPass?: number | null;
  failReason?: string | null;
}

/** Một chỉ tiêu của Danh mục chỉ tiêu sổ bảo quản nạp vào modal Ghi chép. */
export interface PreservationCriteriaOption {
  criteriaId: number;
  criteriaCode?: string | null;
  criteriaName?: string | null;
  /** NUMBER / TEXT / DATE / BOOL / DROPDOWN / MULTISELECT / CHECKLIST. */
  dataType?: string | null;
  measureUnit?: string | null;
  checkType?: string | null;
  indicatorType?: string | null;
  requirement?: string | null;
  values?: { code: string; label: string }[];
}

export type PreservationBookRequest = Omit<PreservationBook, 'id'> & { id?: number };

/** Payload popup "Hình thức gửi duyệt" — cùng kiểu với các chứng từ khác của phân hệ. */
/** Kết quả popup Hình thức gửi duyệt — `file` là bản scan văn bản phê duyệt (chỉ khi Bên ngoài). */
export type PreservationBookSubmitRequest = QualitySubmitRequest & { file?: File | null };

/**
 * Bộ lọc màn danh sách — 1 ô tìm nhanh + 8 ô lọc nâng cao của đặc tả.
 *
 * `siteId` lọc theo CẢ CÂY CON: sổ gắn vào nút Lô/Ngăn nên so trực tiếp với id điểm kho không bao
 * giờ khớp (backend tự mở rộng ra các nút con).
 */
export interface PreservationBookSearchCriteria {
  /** Chỉ 2 field theo đặc tả: Số sổ và Loại hàng. */
  keyword?: string | null;
  siteId?: number | null;
  /** Ô "Số lô/ngăn/kho" — khớp gần đúng theo tên nút kho của sổ. */
  binName?: string | null;
  /** Thanh chọn cụm "Loại hàng": các loại hàng thuộc cụm đang chọn; null = không lọc theo cụm. */
  goodsCategoryIds?: number[] | null;
  goodsName?: string | null;
  /** Khớp nếu sổ có ít nhất 1 lần ghi chép đúng loại kiểm tra. */
  checkType?: string | null;
  keeper?: string | null;
  /** Ô "Số lượng" là MỘT ô chữ, khớp chứa (md dòng 22) — đã chuẩn hóa bằng `normalizeQtyKeyword`. */
  qtyKeyword?: string | null;
  preservationMethod?: string | null;
  approvalStatus?: QualityApprovalStatus | null;
  /** Khoảng "Thời gian nhập". */
  fromDate?: string | null;
  toDate?: string | null;
}

export type PreservationBookSearchParams = PreservationBookSearchCriteria & QualityPagingParams;

export interface PreservationBookFormDialogData {
  mode: QualityDialogMode;
  editData?: PreservationBook;
  /**
   * Cụm Loại hàng đang chọn trên màn danh sách = cụm của sổ đang mở. Quyết định popup Nhập kết quả xử lý sự cố có khối Đối
   * tượng có sự cố hay không (chỉ `VAT_TU`). Cụm là khái niệm phía FE (bảng gán `PRESERVATION_CLUSTER` + tên loại hàng) nên
   * backend không biết.
   */
  cluster?: import('../constants/preservation-book.const').PreservationCluster;
}

export interface PreservationLogDialogData {
  mode: QualityDialogMode;
  book: PreservationBook;
  editData?: PreservationLog;
  /**
   * Nạp chỉ tiêu theo Loại kiểm tra. Truyền HÀM thay vì để modal tự inject service: service của màn
   * khai ở `providers` của route, modal mở qua dialog service gốc nên không thấy được.
   */
  loadCriteria?: (checkType: string) => import('rxjs').Observable<PreservationCriteriaOption[]>;
  /** Loại kiểm tra lấy từ Danh mục dùng chung; không truyền thì dùng 6 giá trị của đặc tả. */
  checkTypeOptions?: { value: string; label: string }[];
  /** Cho hiện nút "Hủy bản ghi" ở chế độ Xem (ghi chép đã ký, chưa hủy, sổ đã lưu). */
  allowCancel?: boolean;
  /** Mở/tải file đính kèm kết quả xử lý sự cố (nút "Xem file" ở khung Xử lý sự cố). */
  openIncidentFile?: (file: PreservationIncidentFile) => void;
  /**
   * Nạp Họ tên + chức danh thủ kho phụ trách (ô Người thực hiện / Chức danh của ghi chép MỚI, chỉ đọc). Truyền
   * HÀM vì cùng lý do với {@link loadCriteria}: service của màn khai ở `providers` của route.
   */
  loadPerformer?: () => import('rxjs').Observable<PreservationPerformerInfo>;
}

/** Người thực hiện ghi chép = thủ kho phụ trách lô/ngăn/kho (So-bao-quan.md: "Tự điền theo thủ kho phụ trách"). */
export interface PreservationPerformerInfo {
  name?: string | null;
  position?: string | null;
}

/**
 * Popup ký số: `book` = "Phê duyệt — Ký số" bìa sổ (Chứng từ · Loại chữ ký số · Chứng thư số · Mã PIN); `log` = "Ký số ghi
 * chép" (chỉ Mã PIN); `submit` = "Gửi duyệt — Ký số" (Loại chữ ký số · Chứng thư số · Mã PIN, nút "Ký số và gửi duyệt") — người
 * lập ký khi Gửi duyệt trong hệ thống; `approve` = "Phê duyệt — Ký số" của chứng từ khác Sổ BQ (không có dòng "Chứng từ",
 * dòng hướng dẫn do nơi gọi truyền qua `hintKey`).
 */
export type PreservationSignMode = 'book' | 'log' | 'submit' | 'approve';

export interface PreservationSignDialogData {
  mode: PreservationSignMode;
  /** Số sổ — dòng "Chứng từ: <Số sổ>" (khóa) của popup Phê duyệt — Ký số. */
  bookNo?: string | null;
  /** Khóa i18n dòng hướng dẫn đầu popup (đã dịch ở nơi gọi) — mặc định theo `mode`. */
  hintKey?: string | null;
}

/** Kết quả modal Ghi chép: lưu (record có `pin`) hoặc yêu cầu Hủy ghi chép đã ký (`cancelReason`). */
export interface PreservationLogDialogResult {
  record?: PreservationLog;
  savedMode?: import('../../shared/dto/quality-common.dto').QualityDialogMode;
  cancelReason?: string;
}

/** Dữ liệu popup "Xem trước bản in M05-HD" — sổ + nhật ký đã nạp sẵn. */
export interface PreservationBookPrintDialogData {
  book: PreservationBook;
  logs: PreservationLog[];
  /** Ẩn cụm Phê duyệt / Từ chối khi mở từ panel nhật ký (chỉ xem/in). */
  readOnly?: boolean;
}

/** Hành động người dùng chọn trong popup Xem trước. */
export type PreservationBookPrintAction = 'approve' | 'reject';

/**
 * Dữ liệu TỰ ĐIỀN trang bìa khi chọn Kho + Lô/Ngăn (`GET /preservation-book/stock-info`).
 *
 * ⚠️ `goodsCategoryId`/`goodsId`/`qty`/`uom`/`importFromDate`/`importToDate`/`qualitySpec` hiện
 * LUÔN null: 3 bảng khối kho (`STOCK_INVENTORY`, `STOCK_INVENTORY_DETAIL`, `STOCK_MOVEMENT`) đang
 * 0 dòng trên DEV vì là bảng suy ra từ chứng từ và chưa có code ghi. `keeper`,
 * `preservationMethod` và tên các cấp kho thì lấy được ngay từ danh mục kho.
 */
export interface PreservationStockInfo {
  stockInventoryId?: number | null;
  goodsId?: number | null;
  goodsName?: string | null;
  goodsCategoryId?: number | null;
  goodsCategoryName?: string | null;
  qty?: number | null;
  uom?: string | null;
  importFromDate?: string | null;
  importToDate?: string | null;
  qualitySpec?: string | null;
  preservationMethod?: string | null;
  /** Họ và tên thủ kho (không phải tên đăng nhập). */
  keeper?: string | null;
  /** Chức danh thủ kho: chức vụ trong tài khoản, không có thì "Thủ kho". Trống khi chưa khai thủ kho. */
  keeperPosition?: string | null;
  siteName?: string | null;
  buildingName?: string | null;
  binName?: string | null;
}

/**
 * Một DÒNG HÀNG của hợp đồng cho ô "Số hợp đồng" (`GET /preservation-book/contracts`, nguồn `SYNC_CONTRACT` +
 * `SYNC_CONTRACT_GOODS`). Hợp đồng nhiều dòng hàng thì mỗi dòng một lựa chọn, khóa = `contractNo|goodsId`
 * (BA 14/10, câu 16 — thay ô Số quyết định nhập của bản 06/10).
 */
export interface PreservationContractOption {
  key: string;
  label: string;
  contractNo: string;
  contractDate?: string | null;
  summary?: string | null;
  goodsCategoryId?: number | null;
  /** Tên loại hàng — để ô Loại hàng vẫn hiện được khi loại đó không còn nằm trong danh sách chọn (loại hết hiệu lực). */
  goodsCategoryName?: string | null;
  goodsId?: number | null;
  goodsName?: string | null;
  /** Năm SX / Xuất xứ / Mùa vụ của dòng hàng hợp đồng — tự điền 3 ô tách ngay khi chọn. */
  manufactureYear?: number | null;
  origin?: string | null;
  cropSeason?: string | null;
  /** Đơn vị tính (kg / Tấn…) theo Danh mục mặt hàng — tự điền ô Đơn vị tính ngay khi chọn. */
  uom?: string | null;
}
