export interface DocHeaderDto {
  docHeaderId?: number;
  direction?: string;
  docNo?: string;
  docTypeCode?: string;
  numberingTicket?: string;
  docTypeName?: string;
  /** Lá menu động lúc tạo — BE tra MENU_ITEM_PROCESS (menu × loại hàng × hình thức) để ghim quy trình duyệt */
  menuCode?: string;
  /** Loại hàng hoá (GOODS_CATEGORY) đang chọn ở lá menu */
  categoryCode?: string;
  orgUnitId?: number;
  deadlineDate?: string;
  storageDuration?: number;
  signSubmitMode?: string;
  planYear?: number;
  approvedDate?: string;
  dispatchNo?: string;
  method?: string;
  orderNo?: string;
  contractNo?: string;
  contractSignDate?: string;
  startDate?: string;
  endDate?: string;
  abstractText?: string;
  note?: string;
  conclusion?: string;
  approvalStatus?: string;
  status?: number;
  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
  /** Số kế hoạch */
  planNo?: string;
  /** Số quyết định */
  decisionNo?: string;
  /** Số chứng từ */
  voucherNo?: string;
  /** Trạng thái thực hiện (ChuaThucHien/DangThucHien/HoanThanh) — BE suy ra; null nếu loại chứng từ không theo dõi */
  executionStatus?: string | null;
  readOnlyRecord?: boolean | null;
  /** Người đang xem được giao bước đang chờ ⇒ được Phê duyệt / Từ chối (BE tính từ task Flowable) */
  canSign?: boolean | null;
  /** Bản Chờ duyệt được Hủy văn bản theo loại chứng từ (BE `DocTypePolicyService`) */
  allowCancelWhilePending?: boolean | null;
  /**
   * Nhánh của chứng từ đã Kết thúc nhập hàng ⇒ không Hủy được (quy-uoc-ql-nk.md §4) — BE trả ở chi tiết + danh sách, chỉ đọc.
   * Chứng từ lập sau mốc Kết thúc (Báo cáo kết quả) không khoá.
   */
  cancelLocked?: boolean | null;
  /**
   * Tài khoản DUY NHẤT được Hủy bản Đã duyệt chiều nhập (người duyệt cấp cuối / người cập nhật kết quả duyệt ngoài — BA chốt
   * vòng 8 Q8); null = không giới hạn. BE trả ở chi tiết + dòng danh sách có nút Hủy; FE ẩn Hủy với người khác, BE vẫn chặn.
   */
  cancelUser?: string | null;
  /** Loại một bản / nhánh (cấu hình BE) chưa Từ chối / Đã hủy ⇒ không Nhân bản (BA chốt vòng 9 Q12); BE vẫn chặn. */
  cloneLocked?: boolean | null;
  /** Thao tác đã ghi nhận nhưng còn việc dở cần báo (vd Phê duyệt xong chưa giao được bước kế) */
  warning?: string | null;
  /** Các trường động (EAV) từ DOC_ATTR: Map<FIELD_KEY, VALUE> */
  attrs?: Record<string, string>;
  /** Tên của cột ô chọn trên danh sách (`FIELD_KEY → tên`), chỉ có khi tìm kiếm gửi `withLabels` — thiếu khoá thì hiện `attrs`. */
  attrLabels?: Record<string, string>;
  /** Dữ liệu lưới động từ DOC_GRID_ATTR: Map<GRID_KEY, rows[]> */
  gridAttrs?: Record<string, Array<Record<string, string>>>;
  /** Chữ ký điện tử của các cấp duyệt */
  signatures?: any[];
  /** Liên kết chứng từ (cha/con) */
  crossRefs?: any[];
  /** Văn bản đã sinh từ mẫu MinIO (PDF base64) — chỉ có khi gọi byId với includeDocument=true */
  document?: {
    fileName: string;
    contentType: string;
    base64Content: string;
  };
  /** Lỗi khi sinh văn bản (chưa gắn mẫu, dịch vụ PDF lỗi...) — vẫn trả chi tiết, lý do lỗi ở đây */
  documentError?: string;
}

/** Body gửi duyệt — `PUT /{id}/submit` hoặc phần `submit` của `/save-and-submit`. */
export interface DocSubmitRequest {
  signSubmitMode: 'INTERNAL' | 'EXTERNAL';
  /** Loại chữ ký số khi INTERNAL — bắt buộc nếu chứng từ có >1 hình thức (1 hình thức thì BE tự lấy). */
  signMethod?: 'SIM' | 'USB' | 'REMOTE';
  /** Số văn bản phê duyệt — bắt buộc khi EXTERNAL */
  extApprovalNo?: string | null;
  /** Ngày phê duyệt `yyyy-MM-dd` — bắt buộc khi EXTERNAL */
  extApprovalDate?: string | null;
  /** Id văn bản phê duyệt đã tải lên (`/documents/upload`) — bắt buộc khi EXTERNAL */
  documentIds?: number[];
}

/** Đích liên kết của một dòng danh sách theo một vai (cột REF_DOC). Đích ngoài hệ thống chỉ có `linkDocNo`. */
export interface DocRefLinkDto {
  docHeaderId: number;
  linkType: string;
  linkDocHeaderId?: number | null;
  linkDocTypeCode?: string | null;
  linkDocNo?: string | null;
}

/** Một ô lọc nâng cao gửi BE; toán tử BE tự lấy từ `DOC_TYPE_LIST_COL.FILTER_OP` của khoá. */
export interface DocFieldFilterParam {
  fieldKey: string;
  value?: string;
  values?: string[];
  from?: string;
  to?: string;
}

export interface DocHeaderSearchParams {
  direction: string;
  keyword?: string;
  docNo?: string;
  docTypeCode?: string;
  planYear?: number;
  approvalStatus?: string;
  /** Mã hình thức (AP_DOMAIN) — màn mở từ lá menu động lọc theo ô Hình thức đang chọn. */
  method?: string;
  /** Quy trình của tổ hợp Loại hàng × Hình thức đang chọn (`MENU_ITEM_PROCESS.PROCESS_KEY`). */
  processKey?: string;
  /** Loại kiểm tra (cột DOC_HEADER.INSPECTION_KIND) — tab thuộc nhóm KTCL trước / sau nhập kho. */
  inspectionKind?: string;
  /** Mã loại hàng (`GOODS_CATEGORY.CATEGORY_CODE`, vd `LT` / `MUOI`) — BE lọc theo hàng của hợp đồng gắn với chứng từ. */
  goodsGroup?: string;
  /** Quý (Định kỳ, `1`..`12`) — BE lọc theo ô `INSPECTION_PERIOD_NO` ở DOC_ATTR. Màn QLCL Lương thực / Muối gửi `1`..`4`. */
  inspectionPeriodNo?: string;
  /** Ngày kiểm tra (Đột xuất, `yyyy-MM-dd`) — BE lọc theo ô `INSPECTION_FROM_DATE` ở DOC_ATTR. */
  inspectionDate?: string;
  /** Trạng thái duyệt BE loại khỏi danh sách (vd `['DaHuy']`: màn QLCL không hiện bản Đã hủy). */
  excludeApprovalStatuses?: string[];
  /** Lọc nâng cao theo cột `DOC_TYPE_LIST_COL.IN_ADV_FILTER` (cần `docTypeCode`). */
  fieldFilters?: DocFieldFilterParam[];
  /** BE trả kèm `attrLabels` (tên của cột ô chọn thay vì mã/ID) — cần `docTypeCode`. */
  withLabels?: boolean;
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Một node cây bước — `WfNode` của bpm-service (`GET /bpm/read/flow-definition/{flowId}`). Chỉ khai field màn này đọc. */
export interface WfNode {
  wfStepId: number;
  stepKey: string;
  label: string;
  treeLabel?: string | null;
  nodeType?: string;
  /** Mã `DOC_TYPE` khai ở property `docType` của bước trên màn Thiết kế quy trình. */
  docType?: string | null;
  /** Nhóm nhân bản: `CHILDREN` (theo QĐ con) hoặc `GRID:<mã>.<lưới>.<cột>` (theo giá trị cột trong lưới QĐ cha). */
  repeatSource?: string | null;
  /** Nhóm nhánh không bắt buộc QĐ đầu nhánh (property `branchHeadOptional`), vd nhánh kiểm kê. */
  branchHeadOptional?: boolean | null;
  /** Điều kiện áp dụng, vd `INSPECTION_KIND=1`. */
  appliesWhen?: string | null;
  treeWhen?: string | null;
  finishWhen?: string | null;
  /** bpm: `subProcess` không có `userTask` (vd Nhập hàng vào kho) — bước không có chuỗi ký / vòng đời văn bản. */
  noSignChain?: boolean | null;
  children?: WfNode[];
}

export interface WfDefinition {
  flowId: string;
  flowName?: string;
  rootNodes?: WfNode[];
}

/** Một bước có mở chứng từ, đã làm phẳng theo thứ tự luồng. */
export interface ProcessStepDoc {
  stepKey: string;
  label: string;
  docType: string;
  /** Loại kiểm tra của nhóm `appliesWhen=INSPECTION_KIND=<mã>` — cùng mã chứng từ (BBLM, BBBGM) tách tab theo đây. */
  inspectionKind?: string;
}

export interface DocHeaderPageResponse {
  content?: DocHeaderDto[];
  pageNumber?: number;
  pageSize?: number;
  totalElements?: number;
  totalPages?: number;
}
export interface DocPreviewContent {
  docHeaderId: number;
  revision: string | null;
  editable: boolean;
  readOnlyReason?: string | null;
  fields: Array<{ fieldKey: string; label: string; html: string }>;
}

export interface DocPreviewContentRequest {
  revision: string | null;
  contents: Record<string, string>;
}
