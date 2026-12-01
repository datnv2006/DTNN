import type {
  QualityAttachment,
  QualityDialogMode,
  QualityOption,
  QualityPagingParams,
} from '../../shared/dto/quality-common.dto';

/**
 * Bộ chỉ tiêu chất lượng (`QUALITY_CRITERIA_SET`).
 *
 * Tên field khớp `QualityCriteriaSetDto` của `control-quality` — riêng `id` là alias của
 * `criteriaSetId` để dùng chung được `cdtnn-row-actions` và các helper phân trang vốn giả định
 * khóa chính tên `id`; service chịu trách nhiệm map 2 chiều.
 */
export interface QualityCriteriaSet {
  id: number;
  criteriaCode: string;
  criteriaSetName: string;
  /** `HANG` | `KHO` — backend ép theo màn, không có ô trên UI. */
  criteriaGroup?: string | null;
  goodsCategoryId?: number | null;
  /** Tên loại hàng — CHỈ ĐỌC, backend tra từ `GOODS_CATEGORY`. */
  goodsCategoryName?: string | null;
  /** Mặt hàng áp dụng (ô "Tên hàng hóa") — lưu KHÓA xuống `GOODS_ID`. */
  goodsId?: number | null;
  /** Tên mặt hàng — CHỈ ĐỌC, backend tra từ `GOODS` theo `goodsId`. */
  goodsName?: string | null;
  /**
   * Mã hàng DTQG của mặt hàng — CHỈ ĐỌC. Là "Mã bộ chỉ tiêu" hiển thị ở màn Yêu cầu về nhà kho (md 12/10); `criteriaCode`
   * là mã nội bộ duy nhất và không còn hiển thị ở màn đó.
   */
  goodsCode?: string | null;
  /** Loại hình kho áp dụng — chỉ dùng ở màn Chỉ tiêu kho. */
  warehouseTypeId?: number | null;
  warehouseTypeName?: string | null;
  /** `NhapHang` | `XuatHang` (cột `APPLY_SCOPE`). */
  applyScope?: string | null;
  /** Loại hạt ("Gạo hạt dài", "Thóc hạt ngắn"…) — chỉ hiện khi mặt hàng là thóc/gạo. */
  riceType?: string | null;
  /** Tỉ lệ tấm — chỉ gạo mới có. */
  brokenRate?: string | null;
  version?: string | null;
  /** ISO `yyyy-MM-dd`. */
  effectiveDate?: string | null;
  expiryDate?: string | null;
  legalDoc?: string | null;
  note?: string | null;
  /**
   * 1 = hiệu lực, 0 = hết hiệu lực — CHỈ ĐỌC.
   *
   * Backend tính lại từ `expiryDate` mỗi lần ghi (prototype để ô này readonly), nên gửi lên cũng
   * không có tác dụng.
   */
  status: number;
  /**
   * Hình thức bảo quản (`QUALITY_CRITERIA_SET_METHOD`) — nhiều dòng, chỉ màn Chỉ tiêu kho dùng.
   */
  preservationMethods?: string[];
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Một dòng chỉ tiêu trong bộ (`QUALITY_CRITERIA_ITEM`). */
export interface QualityCriteriaItem {
  id?: number;
  criteriaSetId?: number;
  /** Ô "Loại chỉ tiêu" ("Chỉ tiêu cảm quan", "Chỉ tiêu hóa lý"…) — cột `SECTION_TITLE`. */
  sectionTitle?: string | null;
  sectionType?: string | null;
  itemCode?: string | null;
  name: string;
  /** Ô "Yêu cầu" — giá trị quy định dạng chữ ("≤ 14", "Màu tự nhiên đặc trưng của gạo"). */
  requirement?: string | null;
  uom?: string | null;
  /** Cột `TEST_METHOD` ("PP xác định") — không nhập trên form; chỉ giữ để dòng cũ không mất. */
  testMethod?: string | null;
  specValue?: string | null;
  condition?: string | null;
  limit1?: string | null;
  limit2?: string | null;
  /**
   * Ô "Tiêu chuẩn áp dụng" — KHÓA sang danh mục QCVN-TCVN (`REGULATION_TYPE_ID`). DB không có cột
   * chữ (đã bỏ `REGULATION_TEXT`), nên combobox chỉ tìm-và-chọn, không gõ tự do.
   */
  regulationTypeId?: number | null;
  /**
   * Nhãn của `regulationTypeId` — CHỈ ĐỂ HIỂN THỊ, service tra từ danh mục QCVN-TCVN khi nạp lưới;
   * dòng cũ chưa có khóa thì rơi về `testMethod`. Không gửi lên backend.
   */
  regulationName?: string | null;
  ruleType?: string | null;
  ruleMin?: number | null;
  ruleMax?: number | null;
  ruleVal?: number | null;
  ruleBase?: number | null;
  ruleTol?: number | null;
  note?: string | null;
}

/**
 * Payload create/update của bộ chỉ tiêu — bỏ các field chỉ đọc.
 *
 * `goodsCategoryName`/`goodsName`/`status` KHÔNG có ở đây: backend tự suy ra, gửi lên chỉ tốn
 * băng thông và tạo ảo giác là client điều khiển được chúng.
 */
export interface QualityCriteriaSetRequest {
  id?: number;
  criteriaCode: string;
  criteriaSetName: string;
  criteriaGroup?: string | null;
  goodsCategoryId?: number | null;
  goodsId?: number | null;
  warehouseTypeId?: number | null;
  applyScope?: string | null;
  riceType?: string | null;
  brokenRate?: string | null;
  effectiveDate?: string | null;
  expiryDate?: string | null;
  legalDoc?: string | null;
  note?: string | null;
  preservationMethods?: string[];
}

/** Điều kiện lọc của màn danh sách (khớp `QualityCriteriaSetFilterRequest` phía backend). */
export interface QualityCriteriaSearchCriteria {
  /** Tìm nhanh theo mã hoặc tên bộ chỉ tiêu. */
  keyword?: string | null;
  /** Luôn được facade ép theo màn đang mở, người dùng không sửa trực tiếp. */
  criteriaGroup?: string | null;
  goodsCategoryId?: number | null;
  goodsId?: number | null;
  /**
   * Tên hàng cấp cuối của node đang chọn trên cây (node lá = 1 id, node cha = mọi lá con). `undefined`/`null` = không
   * lọc theo cây; mảng RỖNG = node không có hàng nào nên không có dòng nào.
   */
  goodsIds?: number[] | null;
  applyScope?: string | null;
  status?: number | null;
}

export type QualityCriteriaSearchParams = QualityCriteriaSearchCriteria & QualityPagingParams;

/** Dữ liệu truyền vào trang thêm/sửa bộ chỉ tiêu. */
export interface QualityCriteriaFormData {
  mode: QualityDialogMode;
  /** Tên hàng cấp cuối đang chọn trên cây — chỉ có khi Thêm mới ở màn có cây; form khoá Mã/Loại hàng/Tên hàng theo đây. */
  goodsNode?: QualityCriteriaGoodsNode;
  /**
   * `true` = màn có cây Loại hàng → Tên hàng: form khoá Mã/Loại hàng/Tên hàng/Ngày hiệu lực/Văn bản pháp lý, Ngày hết
   * hiệu lực không bắt buộc, không có vùng chỉ tiêu con và không hỏi xác nhận khi Hủy (md 12/10 và 21/10).
   */
  goodsTree: boolean;
  /** `true` = màn Chỉ tiêu kho: hiện ô Hình thức bảo quản, ẩn Loại hạt/Tỉ lệ tấm. */
  warehouseScope: boolean;
  /** Nhóm ép vào payload khi lưu (`HANG` hoặc `KHO`). */
  criteriaGroup: string;
  editData?: QualityCriteriaSet;
}

/** Tên hàng cấp cuối đã chọn trên cây (đủ để form hiện Mã/Loại hàng/Tên hàng và gửi khoá khi lưu). */
export interface QualityCriteriaGoodsNode {
  goodsId: number;
  goodsCode: string;
  goodsName: string;
  categoryId: number;
  categoryName: string;
}

/**
 * "Chỗ chứa" lưới chỉ tiêu con mà facade ghi kết quả vào sau khi popup thêm/sửa/xóa một dòng.
 *
 * Hai nơi cùng dùng popup này nhưng giữ lưới ở hai chỗ khác nhau: panel bung dưới bảng master giữ
 * trong store, còn trang Thêm mới/Chỉnh sửa bộ chỉ tiêu (vùng 2 của tài liệu nghiệp vụ) giữ trong
 * component. Facade chỉ cần biết đọc/ghi/báo đang tải — không cần biết lưới nằm ở đâu.
 */
export interface QualityCriteriaItemGridSink {
  items(): QualityCriteriaItem[];
  setItems(rows: QualityCriteriaItem[]): void;
  setLoading(loading: boolean): void;
}

/**
 * Dữ liệu truyền vào dialog thêm/sửa một dòng chỉ tiêu.
 *
 * ⚠️ Dialog mở qua PrimeNG `DialogService` nên nhận injector GỐC, KHÔNG thấy provider khai ở route
 * (`QualityOptionService`…) — inject vào là `NullInjectorError` và popup không hiện. Vì vậy mọi
 * danh mục dialog cần đều do facade nạp sẵn rồi truyền qua đây.
 */
export interface QualityCriteriaItemDialogData {
  mode: QualityDialogMode;
  warehouseScope: boolean;
  criteriaSet: QualityCriteriaSet;
  editData?: QualityCriteriaItem;
  /** Mã chỉ tiêu đã dùng trong bộ — để chặn trùng ngay trên form, không đợi backend trả lỗi. */
  usedItemCodes: string[];
  /** Ô "Loại chỉ tiêu" — Danh mục dùng chung `LOAI_CHI_TIEU` (đã rơi về mốc prototype nếu rỗng). */
  sectionOptions: QualityOption<string>[];
  /** Ô "Tiêu chuẩn áp dụng" — danh mục QCVN-TCVN, value là `REGULATION_TYPE_ID`. */
  regulationOptions: QualityOption<number>[];
  /** Ô "Đơn vị" — Danh mục dùng chung `UNIT` (value = label = ký hiệu, vì `UOM` lưu chữ). Màn kho không có ô này. */
  uomOptions?: QualityOption<string>[];
}

/**
 * Một dòng của khối "TÀI LIỆU ĐÍNH KÈM".
 *
 * Một dòng = một `DOCUMENT` (nội dung) + tối đa một `DOCUMENT_FILE` (tệp). Dòng chưa lưu thì
 * `documentId` rỗng và `file` giữ tệp người dùng vừa chọn.
 */
export interface QualityCriteriaAttachmentRow {
  /** Khóa tạm phía FE để `@for` theo dõi dòng trước khi có `documentId`. */
  key: string;
  documentId?: number | null;
  fileId?: number | null;
  /** Cột "Nội dung". */
  description: string;
  /** Cột "Tên file" — tên tệp đã lưu hoặc tệp vừa chọn. */
  fileName: string;
  /** Tệp mới chọn, chưa upload. */
  file?: File | null;
}

/**
 * Kết quả nhập từ file (`QualityCriteriaImportResultDto` phía backend).
 *
 * `errors` là lý do BỎ QUA của từng dòng, kèm số dòng trong file — hiện nguyên văn cho người nhập
 * sửa đúng dòng, đừng rút gọn thành một câu "có lỗi".
 */
export interface QualityCriteriaImportResult {
  imported: number;
  skipped: number;
  errors: string[];
}

/** Đính kèm của bộ chỉ tiêu — dùng lại kiểu chung của phân hệ. */
export type QualityCriteriaAttachment = QualityAttachment;
