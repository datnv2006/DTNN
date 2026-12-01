/**
 * Hằng số của cây tiến trình (nhập và xuất dùng chung một store) — bộ bước dưới nhánh đọc từ BPMN, không khai ở đây.
 * Chỉ node "Kết thúc" không nằm trong BPMN nên nhãn/khoá theo chiều khai ở đây.
 */

export const IMPORT_END_STEP_KEY = 'ket-thuc-nhap-hang';
export const IMPORT_END_LABEL = 'Kết thúc nhập hàng';
export const EXPORT_END_STEP_KEY = 'ket-thuc-xuat-hang';
export const EXPORT_END_LABEL = 'Kết thúc xuất hàng';

/**
 * Cây xuất (quyet-dinh-xuat-giao-nhiem-vu.md §3.3, §4.1): mọi Quyết định của đợt nằm dưới một node nhóm
 * "Quyết định/Công văn xuất hàng" có "+" lập QĐ mới; node từng QĐ ghi `QĐ/CV` + Đơn vị ban hành.
 */
export const EXPORT_DECISION_GROUP_ID = 'qd-xuat-nhom';
/** Node QĐ chưa lưu (vừa bấm "+" ở node nhóm, hoặc đang ở màn lập mới QĐ). */
export const EXPORT_DECISION_NEW_ID = 'qd-xuat-moi';
/** Nhãn node nhóm khi BPMN chưa khai `treeLabel` cho bước Quyết định. */
export const EXPORT_DECISION_GROUP_LABEL = 'Quyết định/Công văn xuất hàng';
export const EXPORT_DECISION_NODE_PREFIX = 'QĐ/CV';
/** Đơn vị ban hành của QĐ (trường động trả trong `attrs` của cây). */
export const EXPORT_DECISION_ORG_FIELD = 'ISSUING_ORG_NAME';

/** Khoá trường (FIELD_KEY) cây điền sẵn khi lập mới. */
export const IMPORT_DECISION_FIELD = {
  /** Số QĐ cấp trên trên QĐ con / số QĐ giao nhiệm vụ trên chứng từ của nhánh (liên kết vai DECISION). */
  parentDecisionNo: 'DECISION_NO',
  /** Chi cục của nhánh vừa bấm "+" trên QĐ đầu nhánh — lọc Số quyết định theo đúng Chi cục đó. */
  branchUnitId: 'BRANCH_UNIT_ID',
  /** Loại kiểm tra (cột DOC_HEADER.INSPECTION_KIND, gửi qua attrs). */
  inspectionKind: 'INSPECTION_KIND',
  /** Số hợp đồng của nhánh — chỉ điền cho biên bản / phiếu QLCL, khi nhánh có đúng một hợp đồng. */
  contractNo: 'CONTRACT_NO',
} as const;

/** Ô kho của chứng từ lập theo nhà kho (BC kiểm kê chọn thẳng nhà kho) — điền sẵn nhà kho của dòng trên cây. */
export const IMPORT_STOREHOUSE_FIELD = 'WAREHOUSE_ID';

/**
 * Nhóm chứng từ QLCL (`DOC_TYPE.DOC_GROUP`, QL-chat-luong/0-Thiet-ke-tong-quan.md "Lập trên cây nhập / xuất", chốt 23/10/2026):
 * lập từ cây thì Số hợp đồng + Số quyết định tự điền theo nhánh và KHOÁ. Nhóm khác: Số QĐ điền sẵn nhưng vẫn đổi được (§4.4.1).
 */
export const QUALITY_DOC_GROUP = 'QUALITY';

/** Chú thích nút "+" ở node Chi cục chưa bắt đầu (0-thiet-ke-tong-quan.md:308). */
export const IMPORT_START_LABEL = 'Bắt đầu thực hiện nhập hàng';
/** Chú giải nút "+" ở QĐ xuất cấp Chi cục chưa mở bộ hồ sơ (quyet-dinh-xuat-giao-nhiem-vu.md:71). */
export const EXPORT_OPEN_LABEL = 'Hiển thị bộ hồ sơ đi kèm';

/** Loại quyết định (trường `DECISION_KIND` trong `attrs` của cây) mà chứng từ của nhánh ưu tiên lấy số — docs §4.4.1. */
export const IMPORT_ASSIGN_DECISION_KIND = 'Quyết định giao nhiệm vụ nhập hàng cho các điểm kho';
export const IMPORT_DECISION_KIND_FIELD = 'DECISION_KIND';

/** Chứng từ chưa có Loại kiểm tra coi như Trước khi nhập kho — khớp gateway BPMN. */
export const IMPORT_DEFAULT_INSPECTION_KIND = '0';

/**
 * Badge node Chi cục chỉ đọc dưới QĐ Cục thay thế: Chi cục có cả ở bảng phân bổ QĐ cũ nên tiếp tục nhập trên nhánh QĐ cũ
 * (0-thiet-ke-tong-quan.md §4.3.2, BA chốt vòng 7).
 */
export function importContinuedLabel(docNo?: string | null): string {
  const no = docNo?.trim();
  return no ? `Nhập trên QĐ ${no}` : 'Chỉ đọc';
}
