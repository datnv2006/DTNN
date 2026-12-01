// =============================================================================
// Khớp từng field với backend `category-service` (DocTypeDto + 7 DTO con) — xem
// backend/category-service/src/main/java/com/fis/category/dto/DocType*.java
// =============================================================================

export interface DocTypeFieldParam {
  docTypeFieldParamId?: number;
  paramName: string;
  fromFieldKey?: string | null;
  fixedValue?: string | null;
  sortOrder?: number;
}

export interface DocTypeGridParam {
  docTypeGridParamId?: number;
  paramName: string;
  fromFieldKey?: string | null;
  fixedValue?: string | null;
  sortOrder?: number;
}

/** Tab "Khối trên form". */
export interface DocTypeSection {
  docTypeSectionId?: number;
  sectionCode: string;
  name: string;
  /** Tương thích ngược với các hàm render form cũ hoặc API trả sectionName */
  sectionName?: string;
  sortOrder?: number;
  /** Ngừng dùng từ 29/10 — luôn `FIELDS`; lưới gắn khối qua `DocTypeGrid.sectionCode`. Chỉ còn để đọc cấu hình cũ. */
  kind: string;
  gridKey?: string | null;
  colCount?: number;
  collapsible?: number;
  defaultOpen?: number;
  visibleWhen?: string | null;
  status?: number;
}

/** Tab "Lưới trong form" — mỗi lưới tự mang cột (cols) + tham số (params) của nó. */
export interface DocTypeGrid {
  docTypeGridId?: number;
  gridKey: string;
  name: string;
  /** Khối chứa lưới (DOC_TYPE_SECTION.SECTION_CODE) — một khối trộn trường + nhiều lưới (29/10). */
  sectionCode?: string | null;
  /** Vị trí trong khối = số trường của khối đứng trước lưới (0 = đầu khối); trống = cuối khối. */
  sortOrder?: number | null;
  /** Khoá một cột của lưới: mỗi giá trị vẽ thành 1 bảng con (vd CRITERIA_GROUP). */
  groupByField?: string | null;
  /** Điều kiện hiện riêng của lưới; lưới hiện khi điều kiện của khối VÀ của lưới cùng đúng. Rỗng = luôn hiện. */
  visibleWhen?: string | null;
  allowAddRow?: number;
  allowDelRow?: number;
  minRows?: number | null;
  maxRows?: number | null;
  allowImportXls?: number;
  /** MANUAL | PARENT | API | STOCK. */
  sourceKind: string;
  sourceRef?: string | null;
  hasTotalRow?: number;
  status?: number;
  /** Mã các khoá trường làm cột của lưới, theo đúng thứ tự hiển thị. */
  cols: string[];
  params?: DocTypeGridParam[];
}

/** Tab "Trường trên form" — CHỈ trường vùng đầu form (GRID_KEY=NULL). */
export interface DocTypeField {
  docTypeFieldId?: number;
  fieldKey: string;
  sectionCode?: string | null;
  sortOrder?: number;
  colSpan?: number;
  label?: string | null;
  placeholder?: string | null;
  widget: string;
  sourceKind?: string | null;
  sourceRef?: string | null;
  dependsOn?: string | null;
  clearOnParentChange?: number;
  visibleWhen?: string | null;
  readonlyWhen?: string | null;
  defaultExpr?: string | null;
  status?: number;
  params?: DocTypeFieldParam[];
  /** Đọc kèm từ DOC_FIELD_KEY — chỉ hiển thị, bỏ qua khi ghi. */
  dataType?: string;
  /** Đọc kèm từ DOC_FIELD_KEY.IS_LOCKED — chỉ hiển thị, bỏ qua khi ghi. */
  isLocked?: number;
  /** Đọc kèm từ DOC_FIELD_KEY.LINK_TYPE (`/render`) — vd DECISION: ô số chứng từ cha, cây tiến trình điền sẵn. */
  linkType?: string | null;
  value?: any;
  defaultValue?: unknown;
}

/** Tab "Luật kiểm tra". */
export interface DocFieldRule {
  docFieldRuleId?: number;
  /** Khoá trường bị áp luật (đầu form hoặc cột lưới của chính chứng từ này). */
  fieldKey: string;
  /** Lưới chứa cột bị áp luật; null = ô đầu form. Dùng cả khi cấu hình lẫn render. */
  gridKey?: string | null;
  /** REQUIRED|MIN|MAX|MIN_LEN|MAX_LEN|REGEX|COMPARE|UNIQUE|EXPR. */
  ruleKind: string;
  ruleParam?: string | null;
  compareField?: string | null;
  compareOp?: string | null;
  applyWhen?: string | null;
  msgKey?: string | null;
  severity?: string;
  sortOrder?: number;
  status?: number;
}

export interface DocTypeLookupMap {
  docTypeLookupMapId?: number;
  jsonPath: string;
  fieldKey: string;
  transform?: string | null;
  sortOrder?: number;
  status?: number;
}

/** Tab "Lấy dữ liệu ngoài" — nhập MỘT trường thì gọi API rồi điền NHIỀU trường khác. */
export interface DocTypeLookup {
  docTypeLookupId?: number;
  triggerField: string;
  endpointCode: string;
  /** KEEP_SNAPSHOT | REFETCH | ASK. */
  onEditMode?: string;
  /** FILL_IF_EMPTY | OVERWRITE. */
  fillMode?: string;
  /** Điều kiện áp dụng (cú pháp APPLY_WHEN, vd `INSPECTION_KIND <> '0'`); trống = luôn chạy. */
  applyWhen?: string | null;
  status?: number;
  map?: DocTypeLookupMap[];
  /**
   * Chỉ có ở response `/render` của config-engine-service (không kèm `endpointCode`/`map`): FIELD_KEY các ô sẽ được điền.
   */
  fillFields?: string[];
}

/** Tab "Mẫu in" — một dòng ánh xạ placeholder ↔ trường. */
export interface DocTemplateField {
  docTemplateFieldId?: number;
  placeholder: string;
  /** HEADER|ATTR|SIGNATURE|SYSTEM. */
  sourceKind: string;
  fieldKey?: string | null;
  /** Khác NULL = placeholder nằm trong vùng lặp của lưới này. */
  gridKey?: string | null;
  formatPattern?: string | null;
  transform?: string | null;
  defaultText?: string | null;
  sortOrder?: number;
  status?: number;
}

/** Tab "Màn danh sách" — cấu hình riêng cho chính chứng từ này. */
export interface DocTypeListCol {
  docTypeListColId?: number;
  fieldKey: string;
  label?: string | null;
  sortOrder?: number;
  isSortable?: number;
  isDefault?: number;
  widthPx?: number | null;
  inQuickSearch?: number;
  inAdvFilter?: number;
  filterOp?: string | null;
  filterSortOrder?: number | null;
  filterLabel?: string | null;
  clickAction?: string | null;
  clickTarget?: string | null;
  status?: number;
}

/** Badge "Cấu hình" ở màn danh sách — set theo lô, KHÔNG nạp full chi tiết cho từng dòng. */
export interface DocTypeConfigCount {
  sectionCount: number;
  fieldCount: number;
  gridCount: number;
  templateFieldCount: number;
  listColCount: number;
  missingTemplate: boolean;
}

export interface DocType {
  docTypeId?: number;
  code: string;
  name: string;
  description?: string | null;
  /** Nhóm chứng từ = tab ở màn danh sách; mã `AP_DOMAIN` `TYPE=DOC_GROUP`. null = không thuộc tab nào. */
  docGroup?: string | null;
  /** `render` có bản ghi: mã NHÓM hàng đã lưu (attr GOODS_CATEGORY_CODE) — khôi phục ngữ cảnh khi mở chứng từ cũ không qua menu. */
  categoryCode?: string | null;
  numberingRule?: string;
  status: number;
  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;

  // ===== Tab "Hành vi nghiệp vụ" =====
  /** NONE|IN|OUT|TRANSFER|ADJUST. */
  stockEffect?: string;
  /** APPROVED|CONFIRMED|CREATED. */
  stockPostOn?: string;
  requireApproval?: number;
  /** DOC_TYPE.EXT_SIGN_ENDPOINT — mã điểm kết nối "Gửi đi" ký qua QLVB; null/rỗng = ký trong hệ thống. */
  extSignEndpoint?: string | null;

  // ===== Tab "Mẫu in" (3 cột phẳng của DOC_TYPE; danh sách ánh xạ ở templateFields) =====
  templatePath?: string | null;
  templateEngine?: string;
  outputFormat?: string;

  // ===== Cấu hình lồng — null = "không nạp/không đổi", [] = "xoá hết" (xem *Sync.replace ở BE) =====
  sections?: DocTypeSection[];
  grids?: DocTypeGrid[];
  fields?: DocTypeField[];
  rules?: DocFieldRule[];
  lookups?: DocTypeLookup[];
  templateFields?: DocTemplateField[];
  listCols?: DocTypeListCol[];

  configCount?: DocTypeConfigCount;
}

/** Backend nhận nguyên `DocTypeDto` cho cả create/update — không có shape request riêng. */
export type DocTypeRequest = DocType;

/**
 * Payload "Lưu cấu hình" — phần CẤU HÌNH của một chứng từ đã có. Thông tin chung (Mã · Tên · Nguyên
 * tắc sinh số · Mô tả · Trạng thái) chỉ đọc nên không nằm trong kiểu này; backend cũng chặn nếu
 * request cố mang giá trị khác với DB.
 */
export type DocTypeConfigRequest = Omit<DocType, 'code' | 'name' | 'description' | 'numberingRule' | 'status'> & {
  docTypeId: number;
};

/** Nhân bản cấu hình: chép phần cấu hình của chứng từ gốc sang chứng từ ĐÃ CÓ (không tạo chứng từ mới). */
export interface DocTypeCopyConfigRequest {
  sourceCode: string;
  targetCode: string;
}

export interface DocTypeSearchCriteria {
  /**
   * Tìm kiếm nhanh theo mã hoặc tên chứng từ.
   */
  keyword?: string | null;
  code?: string | null;
  name?: string | null;
  status?: number | null;
  /** NONE|IN|OUT|TRANSFER|ADJUST — bộ lọc "Tác động kho" trên màn Hệ thống. */
  stockEffect?: string | null;
}

export interface DocTypeSearchParams extends DocTypeSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface DocTypePageResponse {
  content: DocType[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

export type DocTypeDialogMode = 'add' | 'edit' | 'copy' | 'view';

export interface DocTypeFormDialogData {
  mode: DocTypeDialogMode;
  editData?: DocType;
  statusOptions?: {
    label: string;
    value: number;
  }[];
}
